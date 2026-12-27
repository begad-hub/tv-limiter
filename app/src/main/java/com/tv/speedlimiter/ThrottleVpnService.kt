package com.tv.speedlimiter

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Intent
import android.net.VpnService
import android.os.Build
import android.os.ParcelFileDescriptor
import android.util.Log
import io.nekohasekai.libbox.*
import java.lang.reflect.InvocationHandler
import java.lang.reflect.Method
import java.lang.reflect.Proxy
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

    private fun createPlatformInterface(): PlatformInterface =
        LibboxPlatformInterface(this, ::establishTun).create()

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
        val established = VpnTunnelBuilder.establish(this, options)
        closeTun()
        tunDescriptor = established
        return established.fd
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
