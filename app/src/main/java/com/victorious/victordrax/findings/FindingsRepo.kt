package com.victorious.victordrax.findings

import com.victorious.victordrax.audit.AuditLog
import com.victorious.victordrax.db.AppDb
import com.victorious.victordrax.db.Authorization
import com.victorious.victordrax.db.Finding
import com.victorious.victordrax.db.ToolRun
import com.victorious.victordrax.capture.RunCapture
import com.victorious.victordrax.data.ShellResult
import kotlinx.coroutines.flow.Flow

sealed interface SaveResult {
    data class Saved(val id: Long) : SaveResult
    data class Rejected(val reason: String) : SaveResult
}

/**
 * Findings + tool-run repository (manual DI: construct with [AppDb.get]). Enforces the authorization
 * model: findings can only be created or edited for an engagement with a complete authorization record.
 */
class FindingsRepo(private val db: AppDb, private val clock: () -> Long = System::currentTimeMillis) {
    fun observe(engagementId: Long): Flow<List<Finding>> = db.findings().forEngagement(engagementId)
    suspend fun list(engagementId: Long): List<Finding> = db.findings().forEngagementOnce(engagementId)
    fun runs(engagementId: Long): Flow<List<ToolRun>> = db.toolRuns().forEngagement(engagementId)

    suspend fun save(f: Finding): SaveResult {
        if (f.title.isBlank()) return SaveResult.Rejected("A finding needs a title.")
        val e = db.engagements().get(f.engagementId) ?: return SaveResult.Rejected("Engagement not found.")
        if (!e.isAuthorized) return SaveResult.Rejected("Engagement \"${e.name}\" has no complete authorization record (who, date, document).")
        val clean = f.copy(title = f.title.trim(), tags = FindingLogic.normalizeTags(f.tags), target = f.target.trim(),
            severity = f.sev.label, status = f.state.name)
        return if (clean.id == 0L) {
            val id = db.findings().insert(clean)
            AuditLog.findingAdded(db, clean.copy(id = id))
            SaveResult.Saved(id)
        } else {
            val updated = clean.copy(updatedAt = clock())
            db.findings().update(updated)
            AuditLog.findingUpdated(db, updated)
            SaveResult.Saved(clean.id)
        }
    }

    suspend fun delete(f: Finding) = db.findings().delete(f)

    /**
     * Records a launched tool/workflow step against an engagement (only if authorized). Returns the run
     * id or null. When [outputPath] is set, the run is marked as capturing output into that file; the
     * app can later [attachOutput] once VictorSuite has written it.
     */
    suspend fun recordRun(engagementId: Long, label: String, command: String, source: String = "tool", target: String = "", outputPath: String = ""): Long? {
        val e = db.engagements().get(engagementId) ?: return null
        val denial = Authorization.denial(e, "unauthorized", clock())
        if (denial != null) {
            AuditLog.runDecision(db, engagementId, "$source:$label", target, allowed = false, detail = denial)
            return null
        }
        val id = db.toolRuns().insert(ToolRun(engagementId = engagementId, label = label, command = command, source = source, target = target, startedAt = clock(), outputPath = outputPath))
        AuditLog.runDecision(db, engagementId, "$source:$label", target, allowed = true)
        return id
    }

    /** Set (or clear) the capture-file path on an existing run. */
    suspend fun setRunOutputPath(runId: Long, path: String): Boolean {
        val run = db.toolRuns().get(runId) ?: return false
        db.toolRuns().update(run.copy(outputPath = path)); return true
    }

    /** Parse a captured log ([RunCapture]) and store its output + exit code on the run. Returns true if updated. */
    suspend fun attachOutput(runId: Long, rawLog: String): Boolean {
        val run = db.toolRuns().get(runId) ?: return false
        val parsed = RunCapture.parse(rawLog)
        db.toolRuns().update(run.copy(
            output = parsed.output,
            exitCode = parsed.exitCode,
            finishedAt = if (parsed.finished) clock() else run.finishedAt,
        ))
        return true
    }

    /** Store output from a non-interactive Privilege.exec run directly (no capture file needed). */
    suspend fun completeRunFromExec(runId: Long, result: ShellResult): Boolean {
        val run = db.toolRuns().get(runId) ?: return false
        db.toolRuns().update(run.copy(output = result.out.trimEnd(), exitCode = result.code, finishedAt = clock()))
        return true
    }

    companion object {
        /** Unsaved finding pre-filled from a tool/workflow run. */
        fun draftFromRun(r: ToolRun): Finding = Finding(
            engagementId = r.engagementId,
            title = "${r.label}: ",
            severity = "Info",
            target = r.target,
            tags = if (r.source.startsWith("workflow")) "workflow" else "tool",
            evidence = buildString {
                append("$ ").append(r.command)
                if (r.output.isNotBlank()) append("\n").append(r.output.trimEnd())
            },
            sourceRunId = r.id,
        )
    }
}
