package com.tv.speedlimiter

import android.net.IpPrefix
import android.net.VpnService
import android.os.Build
import android.os.ParcelFileDescriptor
import io.nekohasekai.libbox.RoutePrefix
import io.nekohasekai.libbox.RoutePrefixIterator
import io.nekohasekai.libbox.StringIterator
import io.nekohasekai.libbox.TunOptions
import java.net.InetAddress

/** Builds the Android TUN interface from libbox's requested tunnel options. */
internal object VpnTunnelBuilder {
    fun establish(service: VpnService, options: TunOptions): ParcelFileDescriptor {
        val builder = service.Builder()
            .setSession("TV Speed Limiter")
            .setMtu(options.mtu)
            .addDisallowedApplication(service.packageName)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) builder.setMetered(false)

        val address4 = options.inet4Address.toRouteList()
        val address6 = options.inet6Address.toRouteList()
        address4.forEach { builder.addAddress(it.address(), it.prefix()) }
        address6.forEach { builder.addAddress(it.address(), it.prefix()) }

        if (options.autoRoute) {
            options.dnsServerAddress.forEachString {
                if (it.isNotBlank()) builder.addDnsServer(it)
            }
            val routes4 = options.inet4RouteAddress.toRouteList()
                .ifEmpty { options.inet4RouteRange.toRouteList() }
            val routes6 = options.inet6RouteAddress.toRouteList()
                .ifEmpty { options.inet6RouteRange.toRouteList() }

            if (routes4.isEmpty() && address4.isNotEmpty()) builder.addRoute("0.0.0.0", 0)
            if (routes6.isEmpty() && address6.isNotEmpty()) builder.addRoute("::", 0)

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                routes4.forEach { builder.addRoute(IpPrefix(InetAddress.getByName(it.address()), it.prefix())) }
                routes6.forEach { builder.addRoute(IpPrefix(InetAddress.getByName(it.address()), it.prefix())) }
                options.inet4RouteExcludeAddress.forEachRoute {
                    builder.excludeRoute(IpPrefix(InetAddress.getByName(it.address()), it.prefix()))
                }
                options.inet6RouteExcludeAddress.forEachRoute {
                    builder.excludeRoute(IpPrefix(InetAddress.getByName(it.address()), it.prefix()))
                }
            } else {
                routes4.forEach { builder.addRoute(it.address(), it.prefix()) }
                routes6.forEach { builder.addRoute(it.address(), it.prefix()) }
            }

            options.includePackage.forEachString { name ->
                if (name.isNotBlank()) runCatching { builder.addAllowedApplication(name) }
            }
            options.excludePackage.forEachString { name ->
                if (name.isNotBlank()) runCatching { builder.addDisallowedApplication(name) }
            }
        }

        return builder.establish() ?: error("Android did not grant the VPN interface")
    }

    private fun RoutePrefixIterator.forEachRoute(action: (RoutePrefix) -> Unit) {
        while (hasNext()) action(next())
    }

    private fun RoutePrefixIterator.toRouteList(): List<RoutePrefix> =
        buildList { while (hasNext()) add(next()) }

    private fun StringIterator.forEachString(action: (String) -> Unit) {
        while (hasNext()) action(next())
    }
}
