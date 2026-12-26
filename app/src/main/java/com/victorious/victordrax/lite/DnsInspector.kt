package com.victorious.victordrax.lite

import com.victorious.victordrax.data.HostAddressResolver
import com.victorious.victordrax.data.Scope
import com.victorious.victordrax.data.ScopeAddressWarning
import java.net.InetAddress

data class ResolvedAddress(
    val ip: String,
    val family: String,
    val inAddressScope: Boolean,
)

data class DnsInspectResult(
    val query: String,
    val a: List<ResolvedAddress>,
    val aaaa: List<ResolvedAddress>,
    val ptr: List<String>,
    val notes: List<String>,
) {
    val allIps: List<ResolvedAddress> get() = a + aaaa
    fun summary(): String = buildString {
        appendLine("DNS inspect $query")
        a.forEach { appendLine("A ${it.ip} ${scopeWord(it.inAddressScope)}") }
        aaaa.forEach { appendLine("AAAA ${it.ip} ${scopeWord(it.inAddressScope)}") }
        ptr.forEach { appendLine("PTR $it") }
        notes.forEach { appendLine(it) }
    }

    private fun scopeWord(inside: Boolean) = if (inside) "(in IP/CIDR scope)" else "(outside IP/CIDR scope)"
}

interface DnsResolver {
    fun addresses(host: String): List<String>
    fun reverse(ip: String): List<String>
}

object SystemDnsResolver : DnsResolver {
    override fun addresses(host: String): List<String> = HostAddressResolver.resolve(host)

    override fun reverse(ip: String): List<String> = runCatching {
        val addr = InetAddress.getByName(ip)
        val name = addr.canonicalHostName?.trim().orEmpty()
        if (name.isEmpty() || name.equals(ip, true) || name.equals(addr.hostAddress, true)) emptyList()
        else listOf(name)
    }.getOrDefault(emptyList())
}

/**
 * Resolves A, AAAA, and reverse PTR records and marks each address against the engagement's
 * IP/CIDR scope. Hostname scope entries do not cover an address.
 */
object DnsInspector {
    fun inspect(query: String, scope: List<String>, resolver: DnsResolver): DnsInspectResult {
        val host = Scope.hostOf(query).ifBlank { query.trim() }
        val notes = mutableListOf<String>()
        val covered = ScopeAddressWarning.addressEntries(scope)
        val ips = when {
            Scope.isIpLiteral(host) -> listOfNotNull(Scope.canonicalIp(host))
            else -> resolver.addresses(host).mapNotNull { Scope.canonicalIp(it) }.distinct()
        }
        if (ips.isEmpty()) notes += "No A or AAAA records were returned."
        val records = ips.map { ip ->
            ResolvedAddress(
                ip = ip,
                family = if (Scope.isIpv6(ip)) "AAAA" else "A",
                inAddressScope = covered.isNotEmpty() && Scope.targetInScope(ip, covered),
            )
        }
        if (covered.isEmpty()) notes += "This engagement has no IP or CIDR scope entries, so resolved addresses cannot be matched to a range."
        val outside = records.filter { !it.inAddressScope }
        if (outside.isNotEmpty() && covered.isNotEmpty()) {
            notes += "Resolved addresses outside IP/CIDR scope: ${outside.joinToString { it.ip }}."
        }
        val ptrNames = linkedSetOf<String>()
        val reverseTargets = if (Scope.isIpLiteral(host)) listOf(Scope.canonicalIp(host) ?: host) else ips
        reverseTargets.forEach { ip -> ptrNames += resolver.reverse(ip) }
        if (ptrNames.isEmpty()) notes += "No PTR record was returned."
        return DnsInspectResult(
            query = host,
            a = records.filter { it.family == "A" },
            aaaa = records.filter { it.family == "AAAA" },
            ptr = ptrNames.toList(),
            notes = notes,
        )
    }
}
