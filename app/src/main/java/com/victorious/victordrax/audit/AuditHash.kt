package com.victorious.victordrax.audit

import java.security.MessageDigest

/**
 * Canonical SHA-256 hash chain for engagement audit rows.
 *
 * Canonical payload (UTF-8), fields in this order, each on its own line:
 * `engagementId`, `seq`, `timestamp`, `eventType`, `summary`, `prevHash`.
 * [GENESIS] is 64 hex zeros and is the `prevHash` of sequence 1.
 */
object AuditHash {
    const val GENESIS = "0000000000000000000000000000000000000000000000000000000000000000"

    fun canonical(
        engagementId: Long,
        seq: Int,
        timestamp: Long,
        eventType: String,
        summary: String,
        prevHash: String,
    ): String = buildString {
        append(engagementId).append('\n')
        append(seq).append('\n')
        append(timestamp).append('\n')
        append(eventType).append('\n')
        append(summary).append('\n')
        append(prevHash)
    }

    fun entryHash(
        engagementId: Long,
        seq: Int,
        timestamp: Long,
        eventType: String,
        summary: String,
        prevHash: String,
    ): String = sha256Hex(canonical(engagementId, seq, timestamp, eventType, summary, prevHash))

    fun sha256Hex(text: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(text.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { b -> "%02x".format(b) }
    }
}
