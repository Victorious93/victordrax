package com.victorious.victordrax.audit

/**
 * Strips secrets from audit summaries. Passwords, tokens and similar values must never be stored.
 */
object AuditRedact {
    private val KEYED = Regex(
        """(?i)\b(password|passwd|pwd|secret|token|api[_-]?key|authorization|beef[_-]?pass(?:word)?)\b\s*[:=]\s*\S+""",
    )
    private val BEARER = Regex("""(?i)\bBearer\s+\S+""")

    fun summary(raw: String): String {
        var s = raw.replace('\n', ' ').replace('\r', ' ').trim()
        s = KEYED.replace(s) { m -> "${m.groupValues[1]}=[redacted]" }
        s = BEARER.replace(s, "Bearer [redacted]")
        return s.take(2_000)
    }
}
