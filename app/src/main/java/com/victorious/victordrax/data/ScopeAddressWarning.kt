package com.victorious.victordrax.data

/**
 * Hostname scope entries match by name. A name in scope can still resolve to an address that no
 * IP or CIDR entry covers. This warns at run launch; it does not refuse a target the operator confirms.
 * IPv4 and IPv6 answers are both checked. A failed or empty lookup does not warn and does not block.
 */
object ScopeAddressWarning {
    const val HOSTNAME_NOTE =
        "Hostname scope entries are matched by name and may resolve to addresses outside the authorized range."

    data class Assessment(val hostname: String, val outside: List<String>, val message: String)

    /** IPv4, IPv6 and CIDR lines only. Hostname entries do not cover an address. */
    fun addressEntries(scope: List<String>): List<String> =
        scope.map { it.trim() }.filter { Scope.isIpLiteral(it) || Scope.isCidr(it) }

    /** Resolved addresses that no IP or CIDR scope entry contains. Canonical form, order kept, duplicates dropped. */
    fun outsideAddresses(resolvedIps: List<String>, scope: List<String>): List<String> {
        val covered = addressEntries(scope)
        val seen = LinkedHashSet<String>()
        for (raw in resolvedIps) {
            val ip = Scope.canonicalIp(raw.trim()) ?: continue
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
     * Launch-time check for a hostname target, or null when there is nothing to confirm.
     * IP and CIDR targets are not resolved. A failed or empty lookup does not warn and does not block.
     * [resolve] is the real resolver in the app and a fake in tests.
     */
    fun assess(target: String, scope: List<String>, resolve: (String) -> List<String>): Assessment? {
        val host = Scope.hostOf(target)
        if (host.isBlank() || Scope.isIpLiteral(host) || Scope.isCidr(host) || !Scope.isHostname(host)) return null
        val ips = runCatching { resolve(host) }.getOrDefault(emptyList())
        val outside = outsideAddresses(ips, scope)
        val message = warningMessage(host, outside) ?: return null
        return Assessment(host, outside, message)
    }

    fun warnForTarget(target: String, scope: List<String>, resolve: (String) -> List<String>): String? =
        assess(target, scope, resolve)?.message

    /**
     * Why a scheduled run must wait, or null when it may start.
     * [confirmedOutside] are addresses the operator already accepted for this schedule.
     * A newly resolved address outside the IP/CIDR scope still holds the run.
     */
    fun holdReason(
        target: String,
        scope: List<String>,
        resolved: List<String>,
        confirmedOutside: List<String>,
    ): String? {
        val host = Scope.hostOf(target)
        if (host.isBlank() || Scope.isIpLiteral(host) || Scope.isCidr(host) || !Scope.isHostname(host)) return null
        val confirmed = confirmedOutside.mapNotNull { Scope.canonicalIp(it) }.toSet()
        val fresh = outsideAddresses(resolved, scope).filter { it !in confirmed }
        return warningMessage(host, fresh)
    }
}
