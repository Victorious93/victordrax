package com.victorious.victordrax.data

/**
 * Hostname scope entries match by name. A name in scope can still resolve to an address that no
 * IP or CIDR entry covers. This warns; it does not refuse a target the operator confirms.
 */
object ScopeAddressWarning {
    const val HOSTNAME_NOTE =
        "Hostname scope entries are matched by name and may resolve to addresses outside the authorized range."

    /** IPv4 and CIDR lines only. Hostname entries do not cover an address. */
    fun addressEntries(scope: List<String>): List<String> =
        scope.map { it.trim() }.filter { Scope.isIpv4(it) || Scope.isCidr(it) }

    /** Resolved addresses that no IP or CIDR scope entry contains. Order kept, duplicates dropped. */
    fun outsideAddresses(resolvedIps: List<String>, scope: List<String>): List<String> {
        val covered = addressEntries(scope)
        val seen = LinkedHashSet<String>()
        for (raw in resolvedIps) {
            val ip = raw.trim()
            if (!Scope.isIpv4(ip)) continue
            if (!Scope.targetInScope(ip, covered)) seen.add(ip)
        }
        return seen.toList()
    }

    fun warningMessage(hostname: String, outside: List<String>): String? {
        if (outside.isEmpty()) return null
        return "\"$hostname\" resolves to ${outside.joinToString(", ")}, which is outside this engagement's IP and CIDR scope. " +
            "$HOSTNAME_NOTE Continue only if that address is covered by your written authorization."
    }

    /**
     * Warning for a scan target, or null when there is nothing to confirm.
     * IP and CIDR targets are not resolved. A failed or empty lookup does not warn and does not block.
     */
    fun warnForTarget(target: String, scope: List<String>, resolve: (String) -> List<String>): String? {
        val host = Scope.hostOf(target)
        if (host.isBlank() || Scope.isIpv4(host) || Scope.isCidr(host) || !Scope.isHostname(host)) return null
        val ips = runCatching { resolve(host) }.getOrDefault(emptyList())
        return warningMessage(host, outsideAddresses(ips, scope))
    }
}
