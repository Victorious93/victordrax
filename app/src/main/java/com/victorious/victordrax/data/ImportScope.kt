package com.victorious.victordrax.data

/**
 * Flags hosts in imported scan data that sit outside an engagement's scope.
 * An IP address is authoritative: a hostname that is in scope does not pull an
 * out-of-range address in. Hostname-only rows are matched by name.
 * This does not write findings. Saving one for an out-of-scope host needs [FindingGate.CONFIRM].
 */
object ImportScope {
    data class Host(val address: String, val hostname: String = "") {
        val label: String get() = when {
            address.isNotBlank() && hostname.isNotBlank() -> "$address ($hostname)"
            address.isNotBlank() -> address
            else -> hostname
        }
    }

    enum class FindingGate { ALLOW, CONFIRM }

    /** True when this imported host is covered by [scope]. */
    fun inScope(address: String, hostname: String, scope: List<String>): Boolean {
        if (scope.isEmpty()) return false
        val addr = address.trim()
        val name = hostname.trim()
        if (Scope.isIpLiteral(addr) || Scope.isCidr(addr)) return Scope.targetInScope(addr, scope)
        if (addr.isNotBlank() && Scope.isHostname(addr)) return Scope.targetInScope(addr, scope)
        if (name.isNotBlank() && (Scope.isIpLiteral(name) || Scope.isCidr(name) || Scope.isHostname(name))) {
            return Scope.targetInScope(name, scope)
        }
        return false
    }

    fun findingGate(address: String, hostname: String, scope: List<String>): FindingGate =
        if (inScope(address, hostname, scope)) FindingGate.ALLOW else FindingGate.CONFIRM

    /** Distinct hosts that are not in [scope], first-seen order. Blank rows are dropped. */
    fun outsideHosts(hosts: List<Host>, scope: List<String>): List<Host> {
        val seen = LinkedHashSet<String>()
        val out = ArrayList<Host>()
        for (h in hosts) {
            if (inScope(h.address, h.hostname, scope)) continue
            val key = Scope.canonicalIp(h.address.trim())
                ?: h.address.trim().lowercase().ifBlank { h.hostname.trim().lowercase() }
            if (key.isEmpty() || !seen.add(key)) continue
            out += h
        }
        return out
    }

    fun outsideMessage(outside: List<Host>): String? {
        if (outside.isEmpty()) return null
        val names = outside.joinToString(", ") { it.label }
        return "${outside.size} host(s) outside this engagement's scope: $names. " +
            "They stay visible for review and are not added as findings unless you confirm each one."
    }
}
