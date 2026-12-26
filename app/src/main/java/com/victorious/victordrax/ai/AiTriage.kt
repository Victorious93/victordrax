package com.victorious.victordrax.ai

import com.victorious.victordrax.cve.CveCatalog
import com.victorious.victordrax.db.Engagement
import com.victorious.victordrax.db.Finding

/**
 * Explain-only triage facade. Tries the optional local endpoint when enabled, otherwise uses the
 * offline assistant. Never launches tools or changes scope.
 */
object AiTriage {
    enum class Task { EXPLAIN, PRIORITIZE, EXECUTIVE_SUMMARY, REMEDIATION }

    data class Outcome(val text: String, val usedRemote: Boolean, val fallbackReason: String? = null)

    fun runOffline(
        task: Task,
        engagement: Engagement,
        findings: List<Finding>,
        catalog: CveCatalog.Loaded,
        finding: Finding? = null,
    ): String = when (task) {
        Task.EXPLAIN -> OfflineAssistant.explainFinding(finding ?: findings.firstOrNull() ?: emptyFinding(engagement.id), catalog)
        Task.PRIORITIZE -> OfflineAssistant.priorityDraft(findings, catalog)
        Task.EXECUTIVE_SUMMARY -> OfflineAssistant.executiveSummary(engagement, findings, catalog)
        Task.REMEDIATION -> OfflineAssistant.remediationParagraph(finding ?: findings.firstOrNull() ?: emptyFinding(engagement.id), catalog)
    }

    fun run(
        task: Task,
        engagement: Engagement,
        findings: List<Finding>,
        catalog: CveCatalog.Loaded,
        config: AiEndpointConfig,
        client: RemoteAiClient = RemoteAiClient(),
        finding: Finding? = null,
    ): Outcome {
        val offline = runOffline(task, engagement, findings, catalog, finding)
        if (!config.enabled) return Outcome(offline, usedRemote = false)
        val prompt = remotePrompt(task, engagement, findings, finding, offline)
        val remote = client.complete(config, prompt)
        return if (remote.ok) Outcome(remote.text, usedRemote = true)
        else Outcome(offline, usedRemote = false, fallbackReason = remote.text)
    }

    private fun remotePrompt(
        task: Task,
        engagement: Engagement,
        findings: List<Finding>,
        finding: Finding?,
        offlineDraft: String,
    ): String = buildString {
        appendLine("Task: ${task.name.lowercase().replace('_', ' ')}")
        appendLine("Engagement: ${engagement.name}")
        appendLine("Finding count: ${findings.size}")
        finding?.let {
            appendLine("Finding title: ${it.title}")
            appendLine("Severity: ${it.severity}")
            appendLine("Target: ${it.target}")
            appendLine("Description: ${it.description}")
            appendLine("Remediation already recorded: ${it.remediation}")
        }
        appendLine("Offline draft to refine (defensive only):")
        appendLine(offlineDraft)
        appendLine("Reply with defensive explanation or report language only.")
    }

    private fun emptyFinding(engagementId: Long) =
        Finding(engagementId = engagementId, title = "(no finding selected)", severity = "Info")
}
