package com.tv.speedlimiter

import android.net.VpnService
import android.os.Build
import io.nekohasekai.libbox.*
import java.lang.reflect.InvocationHandler
import java.lang.reflect.Method
import java.lang.reflect.Proxy

/** Adapts Android network information and VPN socket protection to libbox. */
internal class LibboxPlatformInterface(
    private val service: VpnService,
    private val openTun: (TunOptions) -> Int
) {
    fun create(): PlatformInterface {
        val type = PlatformInterface::class.java
        val invocation = InvocationHandler { _, method, args ->
            val values = args ?: emptyArray()
            when (method.name) {
                "openTun" -> openTun(values[0] as TunOptions)
                "autoDetectInterfaceControl", "bindInterfaceControl" -> {
                    service.protect(values[0] as Int)
                    null
                }
                "usePlatformAutoDetectInterfaceControl" -> true
                "getInterfaces" -> networkInterfaceIterator()
                "underNetworkExtension", "underAppStore", "includeAllNetworks",
                "usePlatformBridge", "usePlatformShell" -> false
                "tailscaleHostname" -> Build.MODEL ?: "Android TV"
                "readWIFIState" -> Libbox.newWIFIState("", "")
                "localDNSTransport" -> null
                "sendNotification", "cancelNotification", "clearDNSCache",
                "registerMyInterface", "startDefaultInterfaceMonitor",
                "closeDefaultInterfaceMonitor", "startNeighborMonitor",
                "closeNeighborMonitor" -> null
                "toString" -> "TV Speed Limiter PlatformInterface"
                "hashCode" -> System.identityHashCode(this)
                "equals" -> this === values.firstOrNull()
                else -> defaultValue(method)
            }
        }
        return Proxy.newProxyInstance(type.classLoader, arrayOf(type), invocation) as PlatformInterface
    }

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
}
