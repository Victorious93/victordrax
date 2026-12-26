package com.victorious.victordrax.audit

import androidx.room.withTransaction
import com.victorious.victordrax.db.AppDb
import com.victorious.victordrax.db.AuditEntry
import com.victorious.victordrax.db.Authorization
import com.victorious.victordrax.db.Engagement
import com.victorious.victordrax.db.Finding

/** Event type names stored on each audit row. */
object AuditEvent {
    const val ENGAGEMENT_CREATED = "ENGAGEMENT_CREATED"
    const val AUTHORIZATION_SET = "AUTHORIZATION_SET"
    const val AUTHORIZATION_REAUTHORIZED = "AUTHORIZATION_REAUTHORIZED"
    const val SCOPE_ADDED = "SCOPE_ADDED"
    const val SCOPE_EDITED = "SCOPE_EDITED"
    const val SCOPE_REMOVED = "SCOPE_REMOVED"
    const val RUN_LAUNCHED = "RUN_LAUNCHED"
    const val RUN_REFUSED = "RUN_REFUSED"
    const val FINDING_ADDED = "FINDING_ADDED"
    const val FINDING_UPDATED = "FINDING_UPDATED"
}

/**
 * Append-only writer for the engagement audit log. Each insert takes the next sequence number
 * and links to the previous row's hash. Summaries are redacted before they are stored.
 */
object AuditLog {
    suspend fun append(
        db: AppDb,
        engagementId: Long,
        eventType: String,
        summary: String,
        timestamp: Long = System.currentTimeMillis(),
    ): AuditEntry = db.withTransaction {
        val last = db.audit().last(engagementId)
        val seq = (last?.seq ?: 0) + 1
        val prev = last?.entryHash ?: AuditHash.GENESIS
        val clean = AuditRedact.summary(summary)
        val hash = AuditHash.entryHash(engagementId, seq, timestamp, eventType, clean, prev)
        val row = AuditEntry(
            engagementId = engagementId,
            seq = seq,
            timestamp = timestamp,
            eventType = eventType,
            summary = clean,
            prevHash = prev,
            entryHash = hash,
        )
        val id = db.audit().insert(row)
        row.copy(id = id)
    }

    suspend fun engagementCreated(db: AppDb, e: Engagement) {
        append(db, e.id, AuditEvent.ENGAGEMENT_CREATED, "Engagement created: ${e.name.ifBlank { "(unnamed)" }}")
    }

    suspend fun authorization(
        db: AppDb,
        engagementId: Long,
        reauthorize: Boolean,
        who: String,
        date: Long,
        docUri: String,
        endsAt: Long?,
    ) {
        val type = if (reauthorize) AuditEvent.AUTHORIZATION_REAUTHORIZED else AuditEvent.AUTHORIZATION_SET
        val verb = if (reauthorize) "Re-authorized" else "Authorization set"
        append(
            db, engagementId, type,
            "$verb by $who; date=$date; document=$docUri; end=${Authorization.endDateLabel(endsAt)}",
        )
    }

    suspend fun scopeDiff(db: AppDb, engagementId: Long, before: List<String>, after: List<String>) {
        val old = before.map { it.trim() }.filter { it.isNotEmpty() }
        val new = after.map { it.trim() }.filter { it.isNotEmpty() }
        val removed = old.filter { it !in new }
        val added = new.filter { it !in old }
        // Pair leftover removals and additions as edits when both sides changed in one save.
        val paired = minOf(removed.size, added.size)
        for (i in 0 until paired) {
            append(db, engagementId, AuditEvent.SCOPE_EDITED, "Scope edited: ${removed[i]} → ${added[i]}")
        }
        removed.drop(paired).forEach { append(db, engagementId, AuditEvent.SCOPE_REMOVED, "Scope removed: $it") }
        added.drop(paired).forEach { append(db, engagementId, AuditEvent.SCOPE_ADDED, "Scope added: $it") }
    }

    suspend fun runDecision(
        db: AppDb,
        engagementId: Long,
        action: String,
        target: String,
        allowed: Boolean,
        detail: String = "",
    ) {
        val type = if (allowed) AuditEvent.RUN_LAUNCHED else AuditEvent.RUN_REFUSED
        val decision = if (allowed) "launched" else "refused"
        val tgt = target.ifBlank { "(none)" }
        val extra = if (detail.isBlank()) "" else "; $detail"
        append(db, engagementId, type, "$action $decision; target=$tgt; decision=$decision$extra")
    }

    suspend fun findingAdded(db: AppDb, f: Finding) {
        append(
            db, f.engagementId, AuditEvent.FINDING_ADDED,
            "Finding added: ${f.title} [${f.severity}] target=${f.target.ifBlank { "(none)" }}",
        )
    }

    suspend fun findingUpdated(db: AppDb, f: Finding) {
        append(
            db, f.engagementId, AuditEvent.FINDING_UPDATED,
            "Finding updated: ${f.title} [${f.severity}] status=${f.status} target=${f.target.ifBlank { "(none)" }}",
        )
    }

    fun exportText(engagementName: String, entries: List<AuditEntry>, result: AuditVerifyResult): String = buildString {
        appendLine("VictorDrax audit log: $engagementName")
        appendLine("Integrity: ${result.label}")
        when (result) {
            is AuditVerifyResult.Verified -> {
                appendLine("Entries: ${result.entryCount}")
                appendLine("Head SHA-256: ${result.headHash}")
            }
            is AuditVerifyResult.Tampered -> appendLine("First problem at sequence ${result.seq}: ${result.reason}")
        }
        appendLine()
        entries.sortedBy { it.seq }.forEach { e ->
            appendLine("#${e.seq} ${e.timestamp} ${e.eventType}")
            appendLine(e.summary)
            appendLine("prev=${e.prevHash}")
            appendLine("hash=${e.entryHash}")
            appendLine()
        }
        append("_Generated by VictorDrax. Authorized testing only._")
    }
}
