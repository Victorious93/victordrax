package com.victorious.victordrax.data

import java.net.URI

/**
 * Target / scope validation. Guarantees a workflow, scan or tool-form command can only ever run
 * against a target inside an authorized engagement's scope. Pure (no Android deps) so it is unit
 * tested. Merges the batch-2 validation API (isValidScopeEntry / targetInScope …) with the Top-10
 * tool-suite helpers (hostOf / inScope, which also accept URLs, host:port and *.wildcard entries).
 *
 * A scope line can be:
 *  - an exact host, IPv4 or IPv6 address   (example.com, 10.0.0.5, 2001:db8::1)
 *  - a domain (matches the host and any sub-domain)  (example.com matches api.example.com)
 *  - a wildcard domain                    (*.example.com)
 *  - an IPv4 or IPv6 CIDR range           (10.0.0.0/24, 2001:db8::/32)
 *
 * IPv6 text is compared in compressed lowercase form (RFC 5952). An IPv6 CIDR is the network
 * address of that prefix. IPv4 and IPv6 never match each other.
 */
object Scope {
    private val HOSTNAME = Regex("^(?=.{1,253}$)([A-Za-z0-9](?:[A-Za-z0-9-]{0,61}[A-Za-z0-9])?)(\\.[A-Za-z0-9](?:[A-Za-z0-9-]{0,61}[A-Za-z0-9])?)*$")

    /** Result of checking a scope text box. [text] is the normalized form when [invalid] is empty. */
    data class NormalizedScope(val text: String, val invalid: List<String>)

    fun isIpv4(s: String): Boolean {
        val p = s.split('.')
        if (p.size != 4) return false
        return p.all { it.isNotEmpty() && it.length <= 3 && it.all(Char::isDigit) && it.toInt() in 0..255 && (it == "0" || !it.startsWith("0")) }
    }

    /** True for a textual IPv6 address, including a bracketed literal. Zone ids are rejected. */
    fun isIpv6(s: String): Boolean = parseIpv6(s) != null

    fun isIpLiteral(s: String): Boolean = isIpv4(s) || isIpv6(s)

    /** Accepts "a.b.c.d/n" (0<=n<=32) and "ipv6/n" (0<=n<=128). */
    fun isCidr(s: String): Boolean = isIpv4Cidr(s) || isIpv6Cidr(s)

    fun isIpv4Cidr(s: String): Boolean {
        val i = s.indexOf('/'); if (i <= 0) return false
        val ip = s.substring(0, i); val bits = s.substring(i + 1)
        return isIpv4(ip) && bits.isNotEmpty() && bits.all(Char::isDigit) && bits.toInt() in 0..32
    }

    fun isIpv6Cidr(s: String): Boolean {
        val i = s.indexOf('/'); if (i <= 0) return false
        val ip = s.substring(0, i); val bits = s.substring(i + 1)
        return isIpv6(ip) && bits.isNotEmpty() && bits.all(Char::isDigit) && bits.toInt() in 0..128
    }

    fun isHostname(s: String): Boolean =
        !isIpv4(s) && !isIpv6(s) && HOSTNAME.matches(s) && s.any { it == '.' || it.isLetter() }

    /** A scope entry is valid if it is an IPv4/IPv6 address, a CIDR block, a hostname or a *.wildcard domain. */
    fun isValidScopeEntry(s: String): Boolean =
        s.isNotBlank() && (isIpLiteral(s) || isCidr(s) || isHostname(s) || (s.startsWith("*.") && isHostname(s.substring(2))))

    fun isValidTarget(s: String): Boolean = s.isNotBlank() && (isIpLiteral(s) || isCidr(s) || isHostname(s))

    /**
     * Canonical IPv4 (unchanged) or compressed lowercase IPv6. Null when [s] is not an address.
     * Bracketed literals are accepted.
     */
    fun canonicalIp(s: String): String? {
        val t = s.trim()
        if (isIpv4(t)) return t
        val bytes = parseIpv6(t) ?: return null
        return formatIpv6(bytes)
    }

    /** One scope line, trimmed and canonical. Hostnames are lowercased. IPv6 CIDR is the network address. */
    fun normalizeScopeEntry(raw: String): String {
        val s = raw.trim()
        if (isIpv4(s)) return s
        canonicalIp(s)?.let { return it }
        if (isIpv4Cidr(s)) {
            val ip = s.substringBefore('/')
            val bits = s.substringAfter('/').toInt()
            return "$ip/$bits"
        }
        if (isIpv6Cidr(s)) {
            val bits = s.substringAfter('/').toInt()
            val bytes = parseIpv6(s.substringBefore('/')) ?: return s
            return "${formatIpv6(mask(bytes, bits))}/$bits"
        }
        if (s.startsWith("*.") && isHostname(s.substring(2))) return "*." + s.substring(2).lowercase()
        if (isHostname(s)) return s.lowercase()
        return s
    }

    /** Split, validate and normalize a multi-line scope. Invalid lines are returned unchanged in [NormalizedScope.invalid]. */
    fun normalizeScopeText(raw: String): NormalizedScope {
        val lines = raw.lines().map { it.trim() }.filter { it.isNotEmpty() }
        val invalid = lines.filter { !isValidScopeEntry(it) }
        if (invalid.isNotEmpty()) return NormalizedScope(raw, invalid)
        return NormalizedScope(lines.joinToString("\n") { normalizeScopeEntry(it) }, emptyList())
    }

    private fun ipToLong(ip: String): Long =
        ip.split('.').fold(0L) { acc, o -> (acc shl 8) or o.toLong() }

    private fun inIpv4Cidr(ip: String, cidr: String): Boolean {
        if (!isIpv4(ip) || !isIpv4Cidr(cidr)) return false
        val slash = cidr.indexOf('/')
        val base = cidr.substring(0, slash); val bits = cidr.substring(slash + 1).toInt()
        val mask = if (bits == 0) 0L else (-1L shl (32 - bits)) and 0xFFFFFFFFL
        return (ipToLong(ip) and mask) == (ipToLong(base) and mask)
    }

    private fun inIpv6Cidr(ip: String, cidr: String): Boolean {
        if (!isIpv6Cidr(cidr)) return false
        val ipBytes = parseIpv6(ip) ?: return false
        val bits = cidr.substringAfter('/').toInt()
        val base = parseIpv6(cidr.substringBefore('/')) ?: return false
        return mask(ipBytes, bits).contentEquals(mask(base, bits))
    }

    /**
     * True if [target] is covered by at least one entry in [scope].
     * IP targets match an identical address or any containing CIDR of the same family.
     * Hostnames match case-insensitively (exact, or a subdomain of a scope hostname). Wildcard
     * entries (*.example.com) match any strict subdomain.
     */
    fun targetInScope(target: String, scope: List<String>): Boolean {
        val t = target.trim()
        if (!isValidTarget(t)) return false
        val tIp = canonicalIp(t)
        for (raw in scope) {
            val e = raw.trim()
            when {
                e.startsWith("*.") -> {
                    val suffix = e.substring(1).lowercase()            // ".example.com"
                    val lt = t.lowercase()
                    if (lt.endsWith(suffix) && lt != suffix.removePrefix(".")) return true
                }
                isIpv4Cidr(e) && isIpv4(t) -> if (inIpv4Cidr(t, e)) return true
                isIpv6Cidr(e) && tIp != null && isIpv6(t) -> if (inIpv6Cidr(t, e)) return true
                isCidr(e) && isCidr(t) -> {
                    val tb = t.substringAfter('/').toInt(); val eb = e.substringAfter('/').toInt()
                    val base = t.substringBefore('/')
                    val inside = when {
                        isIpv4Cidr(e) && isIpv4Cidr(t) -> inIpv4Cidr(base, e)
                        isIpv6Cidr(e) && isIpv6Cidr(t) -> inIpv6Cidr(base, e)
                        else -> false
                    }
                    if (tb >= eb && inside) return true
                }
                isIpv4(e) && isIpv4(t) -> if (e == t) return true
                isIpv6(e) && tIp != null && canonicalIp(e) == tIp -> return true
                isHostname(e) && isHostname(t) -> {
                    val le = e.lowercase(); val lt = t.lowercase()
                    if (lt == le || lt.endsWith(".$le")) return true
                }
            }
        }
        return false
    }

    // --- Top-10 tool-suite helpers ---------------------------------------------------------

    /** Extract the bare host from a target that may be a URL, host:port, [IPv6]:port, or plain host/IP. */
    fun hostOf(target: String): String {
        var t = target.trim()
        if (t.isEmpty()) return ""
        if ("://" in t) {
            runCatching { URI(t).host }.getOrNull()?.let { h ->
                if (h.isNotBlank()) return presentHost(stripBrackets(h))
            }
            t = t.substringAfter("://")
        }
        if (t.startsWith("[")) {
            val end = t.indexOf(']')
            if (end > 1) return presentHost(t.substring(1, end))
        }
        t = t.substringBefore('/').substringBefore('?').substringBefore('#')
        t = t.substringAfterLast('@')
        if (t.count { it == ':' } == 1) t = t.substringBefore(':')
        return presentHost(t)
    }

    /** True when [target] (a plain host/IP, host:port or URL) resolves to a host inside [scope]. */
    fun inScope(target: String, scope: List<String>): Boolean {
        val host = hostOf(target)
        if (host.isBlank() || scope.isEmpty()) return false
        return targetInScope(host, scope)
    }

    private fun presentHost(s: String): String = canonicalIp(s) ?: s.lowercase()

    private fun stripBrackets(s: String): String {
        val t = s.trim()
        return if (t.startsWith("[") && t.endsWith("]") && t.length > 2) t.substring(1, t.length - 1) else t
    }

    /** 16 bytes, or null. Accepts compressed text, an IPv4 tail, and a bracketed literal. */
    internal fun parseIpv6(input: String): ByteArray? {
        var s = input.trim()
        if (s.length > 64) return null
        s = stripBrackets(s)
        if (s.isEmpty() || s.contains('%') || s.contains('/') || !s.contains(':')) return null
        val expanded = expandIpv4Tail(s) ?: return null
        if (expanded.count { it == ':' } > 8) return null
        val doubleAt = expanded.indexOf("::")
        if (doubleAt >= 0 && expanded.indexOf("::", doubleAt + 2) >= 0) return null
        val groups = IntArray(8)
        if (doubleAt < 0) {
            val parts = expanded.split(':')
            if (parts.size != 8) return null
            for (i in parts.indices) groups[i] = parseGroup(parts[i]) ?: return null
        } else {
            val leftStr = expanded.substring(0, doubleAt)
            val rightStr = expanded.substring(doubleAt + 2)
            val left = if (leftStr.isEmpty()) emptyList() else leftStr.split(':')
            val right = if (rightStr.isEmpty()) emptyList() else rightStr.split(':')
            if (left.any { it.isEmpty() } || right.any { it.isEmpty() }) return null
            if (left.size + right.size >= 8) return null
            var i = 0
            for (p in left) groups[i++] = parseGroup(p) ?: return null
            i += 8 - left.size - right.size
            for (p in right) groups[i++] = parseGroup(p) ?: return null
        }
        val bytes = ByteArray(16)
        for (i in 0 until 8) {
            bytes[i * 2] = (groups[i] ushr 8).toByte()
            bytes[i * 2 + 1] = (groups[i] and 0xFF).toByte()
        }
        return bytes
    }

    /** RFC 5952: lowercase, no leading zeros, longest zero run (first on a tie) compressed when length >= 2. */
    internal fun formatIpv6(bytes: ByteArray): String {
        require(bytes.size == 16)
        val groups = IntArray(8) { i ->
            ((bytes[i * 2].toInt() and 0xFF) shl 8) or (bytes[i * 2 + 1].toInt() and 0xFF)
        }
        var bestStart = -1
        var bestLen = 0
        var i = 0
        while (i < 8) {
            if (groups[i] == 0) {
                val start = i
                while (i < 8 && groups[i] == 0) i++
                val len = i - start
                if (len > bestLen) { bestLen = len; bestStart = start }
            } else i++
        }
        val compress = bestLen >= 2
        val sb = StringBuilder()
        var idx = 0
        while (idx < 8) {
            if (compress && idx == bestStart) {
                sb.append("::")
                idx += bestLen
                continue
            }
            if (sb.isNotEmpty() && sb.last() != ':') sb.append(':')
            sb.append(groups[idx].toString(16))
            idx++
        }
        return sb.toString()
    }

    private fun expandIpv4Tail(s: String): String? {
        val lastColon = s.lastIndexOf(':')
        if (lastColon < 0) return s
        val tail = s.substring(lastColon + 1)
        if ('.' !in tail) return s
        if (!isIpv4(tail)) return null
        val p = tail.split('.')
        val hi = (p[0].toInt() shl 8) or p[1].toInt()
        val lo = (p[2].toInt() shl 8) or p[3].toInt()
        return s.substring(0, lastColon + 1) + hi.toString(16) + ":" + lo.toString(16)
    }

    private fun parseGroup(g: String): Int? {
        if (g.isEmpty() || g.length > 4) return null
        if (!g.all { it in '0'..'9' || it in 'a'..'f' || it in 'A'..'F' }) return null
        return g.toInt(16)
    }

    private fun mask(bytes: ByteArray, bits: Int): ByteArray {
        val out = bytes.copyOf()
        val full = bits / 8
        val rem = bits % 8
        if (rem != 0 && full < out.size) {
            val keep = (0xFF shl (8 - rem)) and 0xFF
            out[full] = (out[full].toInt() and keep).toByte()
        }
        val from = if (rem == 0) full else full + 1
        for (i in from until out.size) out[i] = 0
        return out
    }
}
