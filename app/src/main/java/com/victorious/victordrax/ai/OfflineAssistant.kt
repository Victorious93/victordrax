package com.victorious.victordrax.ai

import com.victorious.victordrax.cve.CveCatalog
import com.victorious.victordrax.cve.CveMatcher
import com.victorious.victordrax.db.Engagement
import com.victorious.victordrax.db.Finding
import com.victorious.victordrax.findings.sev
import com.victorious.victordrax.report.FindingReport
import com.victorious.victordrax.report.Severity

/**
 * Deterministic offline assistant. Uses engagement findings and the offline CVE catalog only.
 * No network, no tool execution.
 */
object OfflineAssistant {
    data class RankedFinding(
        val finding: Finding,
        val rank: Int,
        val reason: String,
    )

    fun explainFinding(finding: Finding, catalog: CveCatalog.Loaded): String {
        val matches = CveMatcher.matchFinding(catalog, finding)
        val sev = finding.sev.label
        val target = finding.target.ifBlank { "the recorded asset" }
        val impact = when (finding.sev) {
            Severity.CRITICAL -> "This is a critical issue. If it is confirmed, an attacker could take full control of $target or the data it holds."
            Severity.HIGH -> "This is a high-severity issue. It can expose sensitive data or let an attacker change how $target behaves."
            Severity.MEDIUM -> "This is a medium-severity issue. It weakens $target and should be fixed in the current remediation cycle."
            Severity.LOW -> "This is a low-severity issue. It is worth fixing, usually after higher-severity items."
            Severity.INFO -> "This is informational. It records a fact about $target rather than a confirmed weakness."
        }
        return buildString {
            appendLine("Finding: ${finding.title.ifBlank { "(untitled)" }}")
            appendLine("Severity: $sev")
            if (finding.target.isNotBlank()) appendLine("Target: ${finding.target}")
            appendLine()
            appendLine("What it means")
            appendLine(finding.description.ifBlank { finding.title.ifBlank { "The operator recorded a finding without a longer description." } })
            appendLine()
            appendLine("Business and security impact")
            appendLine(impact)
            if (matches.isNotEmpty()) {
                appendLine()
                appendLine("Offline catalog matches")
                matches.take(5).forEach { m ->
                    appendLine("- ${m.entry.id} (${m.entry.severity}): ${m.entry.summary}")
                }
            }
            appendLine()
            appendLine("How to fix it")
            val steps = finding.remediation.ifBlank {
                matches.firstOrNull()?.entry?.remediationText()
                    ?: "Confirm the finding, apply the vendor patch or configuration change, and retest."
            }
            appendLine(steps)
            appendLine()
            append(AiSafety.BADGE)
        }.trim()
    }

    fun prioritize(findings: List<Finding>, catalog: CveCatalog.Loaded): List<RankedFinding> {
        val scored = findings.map { f ->
            val matches = CveMatcher.matchFinding(catalog, f)
            val exposure = exposureScore(f, matches.isNotEmpty())
            Triple(f, exposure, matches)
        }.sortedWith(
            compareByDescending<Triple<Finding, Int, List<com.victorious.victordrax.cve.CveMatch>>> { it.second }
                .thenBy { it.first.sev.ordinal }
                .thenBy { it.first.id },
        )
        return scored.mapIndexed { i, (f, score, matches) ->
            val why = buildString {
                append(f.sev.label)
                if (f.target.isNotBlank()) append(" on ${f.target}")
                if (matches.isNotEmpty()) append("; catalog match ${matches.first().entry.id}")
                if (f.target.isNotBlank() && looksExposed(f.target)) append("; externally reachable target")
                append(" (score $score)")
            }
            RankedFinding(f, i + 1, why)
        }
    }

    fun priorityDraft(findings: List<Finding>, catalog: CveCatalog.Loaded): String {
        if (findings.isEmpty()) return "No findings are recorded, so there is no remediation order to suggest."
        return buildString {
            appendLine("Suggested remediation order")
            prioritize(findings, catalog).forEach { r ->
                appendLine("${r.rank}. [${r.finding.sev.label}] ${r.finding.title.ifBlank { "(untitled)" }} — ${r.reason}")
            }
            appendLine()
            append(AiSafety.BADGE)
        }.trim()
    }

    fun executiveSummary(engagement: Engagement, findings: List<Finding>, catalog: CveCatalog.Loaded): String {
        val base = FindingReport.executiveSummary(engagement, findings)
        val order = prioritize(findings, catalog).take(3)
        return buildString {
            appendLine("Executive summary for ${engagement.name}")
            if (engagement.client.isNotBlank()) appendLine("Client: ${engagement.client}")
            appendLine()
            appendLine(base)
            if (order.isNotEmpty()) {
                appendLine()
                appendLine("Fix these first:")
                order.forEach { appendLine("- ${it.finding.title.ifBlank { "(untitled)" }} (${it.finding.sev.label})") }
            }
            appendLine()
            appendLine("This draft is advisory. The operator should review it before it is added to the report.")
            append(AiSafety.BADGE)
        }.trim()
    }

    fun remediationParagraph(finding: Finding, catalog: CveCatalog.Loaded): String {
        val matches = CveMatcher.matchFinding(catalog, finding)
        val steps = finding.remediation.ifBlank {
            matches.firstOrNull()?.entry?.remediation?.joinToString(" ")
                ?: "Confirm the issue, apply the vendor fix, and retest."
        }
        return "Remediation for ${finding.title.ifBlank { "this finding" }}: $steps"
    }

    private fun exposureScore(f: Finding, catalogHit: Boolean): Int {
        var s = when (f.sev) {
            Severity.CRITICAL -> 50
            Severity.HIGH -> 40
            Severity.MEDIUM -> 30
            Severity.LOW -> 20
            Severity.INFO -> 10
        }
        if (catalogHit) s += 8
        if (f.target.isNotBlank() && looksExposed(f.target)) s += 6
        if (f.status.equals("CONFIRMED", true)) s += 4
        if (f.status.equals("FIXED", true) || f.status.equals("WONT_FIX", true)) s -= 20
        return s
    }

    private fun looksExposed(target: String): Boolean {
        val t = target.lowercase()
        return t.startsWith("http://") || t.startsWith("https://") ||
            t.contains(":80") || t.contains(":443") || t.contains(":22") || t.contains(":445")
    }
}
