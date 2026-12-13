package com.victorious.victordrax.data

import java.net.Inet4Address
import java.net.InetAddress

/** IPv4 addresses for a hostname. Empty when lookup fails. Never throws. */
object Inet4Resolver {
    fun resolve(hostname: String): List<String> = runCatching {
        InetAddress.getAllByName(hostname)
            .mapNotNull { (it as? Inet4Address)?.hostAddress }
            .distinct()
    }.getOrDefault(emptyList())
}
