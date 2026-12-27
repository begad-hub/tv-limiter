package com.tv.speedlimiter

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Intent
import android.net.IpPrefix
import android.net.VpnService
import android.os.Build
import android.os.ParcelFileDescriptor
import android.util.Log
import io.nekohasekai.libbox.*
import java.lang.reflect.InvocationHandler
import java.lang.reflect.Method
import java.lang.reflect.Proxy
import java.net.InetAddress
import java.util.concurrent.atomic.AtomicBoolean

class ThrottleVpnService : VpnService() {
    companion object {
        const val ACTION_START = "com.tv.speedlimiter.START"
        const val ACTION_STOP = "com.tv.speedlimiter.STOP"
        const val ACTION_UPDATE_RATE = "com.tv.speedlimiter.UPDATE_RATE"
        const val EXTRA_RATE_MBPS = "rate_mbps"
        private const val CHANNEL_ID = "tv_speed_limiter_vpn"
        private const val NOTIFICATION_ID = 1001
        private const val TAG = "TVSpeedLimiter"
        @Volatile var isRunning = false
            private set
    }

    private var commandServer: CommandServer? = null
    private var tunDescriptor: ParcelFileDescriptor? = null
    private val stopping = AtomicBoolean(false)

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> stopEngine()
            ACTION_UPDATE_RATE -> reloadProfile(intent.getIntExtra(EXTRA_RATE_MBPS, 2))
            ACTION_START, null -> {
                val rate = intent?.getIntExtra(EXTRA_RATE_MBPS, 2) ?: 2
                startForeground(NOTIFICATION_ID, buildNotification("Starting $rate Mbps limiter"))
                startEngine(rate)
            }
        }
        return START_NOT_STICKY
    }

    private fun startEngine(rate: Int) {
        if (commandServer != null) { reloadProfile(rate); return }
        if (!getSharedPreferences("tv_speed_limiter", MODE_PRIVATE).getBoolean("engine_setup_ok", false)) {
            fail("Embedded engine setup failed. Reinstall the app or check its build.")
            return
        }
        try {
            stopping.set(false)
            val server = Libbox.newCommandServer(createCommandServerHandler(), createPlatformInterface())
                ?: error("libbox did not create a command server")
            commandServer = server
            server.start()
            reloadProfile(rate)
        } catch (error: Throwable) {
            Log.e(TAG, "Failed to start embedded VPN engine", error)
            fail(error.message ?: "Could not start VPN engine")
        }
    }

    private fun reloadProfile(rate: Int) {
        if (rate !in listOf(2, 4, 6)) return
        val server = commandServer
        if (server == null) {
            startEngine(rate)
            return
        }
        try {
            val config = assets.open("tv-${rate}mbps-sing-box-extended.json").bufferedReader().use { it.readText() }
            Libbox.checkConfig(config)
            server.startOrReloadService(config, OverrideOptions())
            getSharedPreferences("tv_speed_limiter", MODE_PRIVATE).edit()
                .putInt("selected_mbps", rate).putBoolean("vpn_running", true).apply()
            isRunning = true
            updateNotification("Active: $rate Mbps upload + download cap")
        } catch (error: Throwable) {
            Log.e(TAG, "Failed to load $rate Mbps profile", error)
            fail(error.message ?: "Could not load speed profile")
        }
    }

    private fun createPlatformInterface(): PlatformInterface {
        val type = PlatformInterface::class.java
        val invocation = InvocationHandler { _, method, args ->
            val values = args ?: emptyArray()
            when (method.name) {
                "openTun" -> establishTun(values[0] as TunOptions)
                "autoDetectInterfaceControl", "bindInterfaceControl" -> { protect(values[0] as Int); null }
                "usePlatformAutoDetectInterfaceControl" -> true
                "getInterfaces" -> networkInterfaceIterator()
                "underNetworkExtension", "underAppStore", "includeAllNetworks", "usePlatformBridge", "usePlatformShell" -> false
                "tailscaleHostname" -> Build.MODEL ?: "Android TV"
                "readWIFIState" -> Libbox.newWIFIState("", "")
                "localDNSTransport" -> null
                "sendNotification", "cancelNotification", "clearDNSCache", "registerMyInterface",
                "startDefaultInterfaceMonitor", "closeDefaultInterfaceMonitor", "startNeighborMonitor",
                "closeNeighborMonitor" -> null
                "toString" -> "TV Speed Limiter PlatformInterface"
                "hashCode" -> System.identityHashCode(this)
                "equals" -> this === values.firstOrNull()
                else -> defaultValue(method)
            }
        }
        return Proxy.newProxyInstance(type.classLoader, arrayOf(type), invocation) as PlatformInterface
    }

    private fun createCommandServerHandler(): CommandServerHandler {
        val type = CommandServerHandler::class.java
        val invocation = InvocationHandler { _, method, args ->
            when (method.name) {
                "getSystemProxyStatus" -> SystemProxyStatus()
                "serviceStop" -> {
                    closeTun()
                    isRunning = false
                    getSharedPreferences("tv_speed_limiter", MODE_PRIVATE).edit().putBoolean("vpn_running", false).apply()
                    null
                }
                "serviceReload", "setSystemProxyEnabled", "triggerNativeCrash", "writeDebugMessage" -> null
                "connectSSHAgent" -> -1
                "toString" -> "TV Speed Limiter CommandServerHandler"
                "hashCode" -> System.identityHashCode(this)
                "equals" -> this === (args ?: emptyArray()).firstOrNull()
                else -> defaultValue(method)
            }
        }
        return Proxy.newProxyInstance(type.classLoader, arrayOf(type), invocation) as CommandServerHandler
    }

    private fun establishTun(options: TunOptions): Int {
        val builder = Builder().setSession("TV Speed Limiter").setMtu(options.mtu)
            .addDisallowedApplication(packageName)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) builder.setMetered(false)
        val address4 = options.inet4Address.toRouteList()
        val address6 = options.inet6Address.toRouteList()
        address4.forEach { builder.addAddress(it.address(), it.prefix()) }
        address6.forEach { builder.addAddress(it.address(), it.prefix()) }
        if (options.autoRoute) {
            options.dnsServerAddress.forEachString { if (it.isNotBlank()) builder.addDnsServer(it) }
            val v4 = options.inet4RouteAddress.toRouteList().ifEmpty { options.inet4RouteRange.toRouteList() }
            val v6 = options.inet6RouteAddress.toRouteList().ifEmpty { options.inet6RouteRange.toRouteList() }
            if (v4.isEmpty() && address4.isNotEmpty()) builder.addRoute("0.0.0.0", 0)
            if (v6.isEmpty() && address6.isNotEmpty()) builder.addRoute("::", 0)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                v4.forEach { builder.addRoute(IpPrefix(InetAddress.getByName(it.address()), it.prefix())) }
                v6.forEach { builder.addRoute(IpPrefix(InetAddress.getByName(it.address()), it.prefix())) }
                options.inet4RouteExcludeAddress.forEachRoute {
                    builder.excludeRoute(IpPrefix(InetAddress.getByName(it.address()), it.prefix()))
                }
                options.inet6RouteExcludeAddress.forEachRoute {
                    builder.excludeRoute(IpPrefix(InetAddress.getByName(it.address()), it.prefix()))
                }
            } else {
                v4.forEach { builder.addRoute(it.address(), it.prefix()) }
                v6.forEach { builder.addRoute(it.address(), it.prefix()) }
            }
            options.includePackage.forEachString { name -> if (name.isNotBlank()) runCatching { builder.addAllowedApplication(name) } }
            options.excludePackage.forEachString { name -> if (name.isNotBlank()) runCatching { builder.addDisallowedApplication(name) } }
        }
        val established = builder.establish() ?: error("Android did not grant the VPN interface")
        closeTun()
        tunDescriptor = established
        return established.fd
    }

    private fun RoutePrefixIterator.forEachRoute(action: (RoutePrefix) -> Unit) { while (hasNext()) action(next()) }
    private fun RoutePrefixIterator.toRouteList(): List<RoutePrefix> {
        val result = mutableListOf<RoutePrefix>()
        while (hasNext()) result += next()
        return result
    }
    private fun StringIterator.forEachString(action: (String) -> Unit) { while (hasNext()) action(next()) }

    private fun networkInterfaceIterator(): NetworkInterfaceIterator {
        val interfaces = java.net.NetworkInterface.getNetworkInterfaces()?.toList().orEmpty().mapNotNull { source ->
            runCatching {
                val item = io.nekohasekai.libbox.NetworkInterface()
                item.index = source.index
                item.mtu = runCatching { source.mtu }.getOrDefault(0)
                item.name = source.name
                item.addresses = stringIterator(source.interfaceAddresses.mapNotNull { entry ->
                    val address = entry.address.hostAddress?.substringBefore('%') ?: return@mapNotNull null
                    "$address/${entry.networkPrefixLength}"
                })
                item.flags = 0
                item.type = Libbox.InterfaceTypeOther
                item.dnsServer = stringIterator(emptyList())
                item.gateway = stringIterator(emptyList())
                item.metered = false
                item
            }.getOrNull()
        }
        val type = NetworkInterfaceIterator::class.java
        var index = 0
        return Proxy.newProxyInstance(type.classLoader, arrayOf(type)) { _, method, _ ->
            when (method.name) {
                "hasNext" -> index < interfaces.size
                "next" -> if (index < interfaces.size) interfaces[index++] else null
                else -> defaultValue(method)
            }
        } as NetworkInterfaceIterator
    }

    private fun stringIterator(values: List<String>): StringIterator {
        val type = StringIterator::class.java
        var index = 0
        return Proxy.newProxyInstance(type.classLoader, arrayOf(type)) { _, method, _ ->
            when (method.name) {
                "hasNext" -> index < values.size
                "len" -> values.size
                "next" -> if (index < values.size) values[index++] else ""
                else -> defaultValue(method)
            }
        } as StringIterator
    }

    private fun defaultValue(method: Method): Any? = when (method.returnType) {
        java.lang.Boolean.TYPE -> false
        java.lang.Integer.TYPE -> 0
        java.lang.Long.TYPE -> 0L
        java.lang.Float.TYPE -> 0f
        java.lang.Double.TYPE -> 0.0
        else -> null
    }

    private fun closeTun() { try { tunDescriptor?.close() } catch (_: Exception) { }; tunDescriptor = null }

    private fun stopEngine() {
        if (!stopping.compareAndSet(false, true)) return
        isRunning = false
        getSharedPreferences("tv_speed_limiter", MODE_PRIVATE).edit().putBoolean("vpn_running", false).apply()
        try { commandServer?.closeService() } catch (error: Exception) { Log.w(TAG, "Error closing libbox service", error) }
        closeTun()
        try { commandServer?.close() } catch (_: Exception) { }
        commandServer = null
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun fail(message: String) { Log.e(TAG, message); updateNotification("Error: $message"); stopEngine() }
    override fun onRevoke() { stopEngine(); super.onRevoke() }
    override fun onDestroy() { stopEngine(); super.onDestroy() }

    private fun buildNotification(text: String): Notification {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(CHANNEL_ID, "TV Speed Limiter", NotificationManager.IMPORTANCE_LOW)
            getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
            return Notification.Builder(this, CHANNEL_ID).setContentTitle("TV Speed Limiter").setContentText(text)
                .setSmallIcon(android.R.drawable.stat_sys_upload_done).setOngoing(true).build()
        }
        @Suppress("DEPRECATION")
        return Notification.Builder(this).setContentTitle("TV Speed Limiter").setContentText(text)
            .setSmallIcon(android.R.drawable.stat_sys_upload_done).build()
    }
    private fun updateNotification(text: String) {
        getSystemService(NotificationManager::class.java).notify(NOTIFICATION_ID, buildNotification(text))
    }
}
