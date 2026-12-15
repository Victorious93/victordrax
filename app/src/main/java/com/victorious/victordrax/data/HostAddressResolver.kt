package com.victorious.victordrax.data

import java.net.Inet4Address
import java.net.Inet6Address
import java.net.InetAddress

/**
 * Addresses a hostname resolves to, IPv4 and IPv6. IPv6 results are compressed lowercase.
 * Empty when lookup fails. Never throws. Callers pass a fake of the same shape in tests.
 */
object HostAddressResolver {
    fun resolve(hostname: String): List<String> = runCatching {
        InetAddress.getAllByName(hostname).mapNotNull { addr ->
            when (addr) {
                is Inet4Address -> addr.hostAddress
                is Inet6Address -> addr.address.takeIf { it.size == 16 }?.let(Scope::formatIpv6)
                else -> null
            }
        }.distinct()
    }.getOrDefault(emptyList())
}
