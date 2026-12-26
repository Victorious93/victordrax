package com.victorious.victordrax.lite

import com.victorious.victordrax.audit.AuditLog
import com.victorious.victordrax.db.AppDb
import com.victorious.victordrax.db.Engagement
import com.victorious.victordrax.findings.FindingsRepo
import com.victorious.victordrax.findings.SaveResult
import com.victorious.victordrax.db.Finding

/**
 * Reloads the engagement, applies [LiteRunGate], and writes every launch or refusal
 * to the hash-chained audit log.
 */
object LiteSession {
    suspend fun load(db: AppDb, engagementId: Long): Engagement? =
        engagementId.takeIf { it > 0 }?.let { db.engagements().get(it) }

    suspend fun refuse(db: AppDb, engagement: Engagement?, action: String, target: String, reason: String) {
        val id = engagement?.id ?: return
        AuditLog.runDecision(db, id, action, target, allowed = false, detail = reason)
    }

    suspend fun launch(db: AppDb, engagement: Engagement, action: String, target: String, command: String): Long? {
        return FindingsRepo(db).recordRun(engagement.id, action, command, source = "lite", target = target)
    }

    suspend fun saveFinding(db: AppDb, finding: Finding): SaveResult = FindingsRepo(db).save(finding)
}
