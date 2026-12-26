package com.victorious.victordrax.cve

/**
 * Loose version compare for banners such as `7.2p2`, `2.4.49`, `1.0.1g`, `9.8`.
 * OpenSSH `pN` and OpenSSL letter suffixes are kept as a trailing component.
 */
object CveVersion {
    private val TOKEN = Regex("""(?i)(\d+(?:\.\d+){0,4}[a-z]?(?:p\d+)?)""")

    data class Parsed(val parts: List<Int>, val raw: String)

    fun parse(raw: String): Parsed? {
        val t = raw.trim().lowercase()
            .removePrefix("openssh_")
            .removePrefix("openssh ")
            .substringBefore(' ')
            .substringBefore('-')
        if (t.isEmpty()) return null
        val m = TOKEN.find(t) ?: return null
        val token = m.value
        val letter = token.lastOrNull()?.takeIf { it in 'a'..'z' && !token.contains('p') }
        val pIdx = token.indexOf('p')
        val numeric = when {
            letter != null -> token.dropLast(1)
            pIdx > 0 -> token.substring(0, pIdx)
            else -> token
        }
        val nums = numeric.split('.').mapNotNull { it.toIntOrNull() }
        if (nums.isEmpty()) return null
        val extra = when {
            letter != null -> letter - 'a' + 1
            pIdx > 0 -> token.substring(pIdx + 1).toIntOrNull() ?: 0
            else -> 0
        }
        return Parsed(nums + extra, token)
    }

    fun compare(a: String, b: String): Int? {
        val pa = parse(a) ?: return null
        val pb = parse(b) ?: return null
        val n = maxOf(pa.parts.size, pb.parts.size)
        for (i in 0 until n) {
            val d = (pa.parts.getOrElse(i) { 0 }) - (pb.parts.getOrElse(i) { 0 })
            if (d != 0) return d
        }
        return 0
    }

    fun inRange(version: String, range: CveVersionRange): Boolean {
        range.minInclusive?.let { min ->
            val c = compare(version, min) ?: return false
            if (c < 0) return false
        }
        range.maxInclusive?.let { max ->
            val c = compare(version, max) ?: return false
            if (c > 0) return false
        }
        range.maxExclusive?.let { max ->
            val c = compare(version, max) ?: return false
            if (c >= 0) return false
        }
        return true
    }

    fun matchesAny(version: String, ranges: List<CveVersionRange>): Boolean =
        ranges.isEmpty() || ranges.any { inRange(version, it) }

    /** First version-like token in [text], preferring one that follows a product alias. IPv4 addresses are ignored. */
    fun findVersion(text: String, aliases: List<String>): String? {
        val lower = text.lowercase()
        for (alias in aliases.sortedByDescending { it.length }) {
            val i = lower.indexOf(alias.lowercase())
            if (i < 0) continue
            val window = text.substring(i, minOf(text.length, i + alias.length + 32))
            firstVersionToken(window)?.let { return it }
        }
        return firstVersionToken(text)
    }

    private fun firstVersionToken(text: String): String? =
        TOKEN.findAll(text).map { it.value }.firstOrNull { !looksLikeIpv4(it) }

    private fun looksLikeIpv4(token: String): Boolean {
        val parts = token.split('.')
        return parts.size == 4 && parts.all { it.toIntOrNull() in 0..255 }
    }
}
