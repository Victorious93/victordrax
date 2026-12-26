package com.victorious.victordrax.audit

import com.victorious.victordrax.db.AuditEntry

/** Result of walking an engagement's hash chain. */
sealed class AuditVerifyResult {
    data class Verified(val entryCount: Int, val headHash: String) : AuditVerifyResult()
    data class Tampered(val seq: Int, val reason: String) : AuditVerifyResult()

    val isVerified: Boolean get() = this is Verified
    val label: String get() = if (isVerified) "Verified" else "Tampered"
}

/**
 * Checks that [entries] form an intact chain for one engagement.
 * Reports the first missing or mismatched sequence number.
 */
object AuditLogVerifier {
    fun verify(engagementId: Long, entries: List<AuditEntry>): AuditVerifyResult {
        if (entries.isEmpty()) return AuditVerifyResult.Verified(0, AuditHash.GENESIS)

        val ordered = entries.sortedWith(compareBy<AuditEntry> { it.seq }.thenBy { it.id })
        var expectedSeq = 1
        var expectedPrev = AuditHash.GENESIS

        for (row in ordered) {
            if (row.engagementId != engagementId) {
                return AuditVerifyResult.Tampered(row.seq, "Entry belongs to a different engagement.")
            }
            if (row.seq != expectedSeq) {
                return AuditVerifyResult.Tampered(
                    expectedSeq,
                    if (row.seq > expectedSeq) "Missing sequence $expectedSeq."
                    else "Unexpected sequence ${row.seq}; expected $expectedSeq.",
                )
            }
            if (row.prevHash != expectedPrev) {
                return AuditVerifyResult.Tampered(row.seq, "Previous hash does not match at sequence ${row.seq}.")
            }
            val computed = AuditHash.entryHash(
                row.engagementId, row.seq, row.timestamp, row.eventType, row.summary, row.prevHash,
            )
            if (computed != row.entryHash) {
                return AuditVerifyResult.Tampered(row.seq, "Entry hash mismatch at sequence ${row.seq}.")
            }
            expectedPrev = row.entryHash
            expectedSeq++
        }
        return AuditVerifyResult.Verified(ordered.size, expectedPrev)
    }
}
