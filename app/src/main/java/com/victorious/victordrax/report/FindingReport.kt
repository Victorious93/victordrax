package com.victorious.victordrax.report

import com.victorious.victordrax.db.AuditEntry
import com.victorious.victordrax.db.Engagement
import com.victorious.victordrax.db.Finding
import com.victorious.victordrax.db.ToolRun
import java.io.OutputStream
import java.util.TimeZone

/** Pro report: findings with severity, CVSS, evidence, remediation; exec summary; branded PDF + Markdown. */
object FindingReport {
    /** Count by severity, ordered Critical→Info. Pure; unit tested. */
    fun severityCounts(findings: List<Finding>): Map<Severity, Int> =
        Severity.entries.associateWith { s -> findings.count { Severity.fromLabel(it.severity) == s } }

    /** Highest severity present, or INFO when empty. Pure. */
    fun topSeverity(findings: List<Finding>): Severity =
        findings.map { Severity.fromLabel(it.severity) }.minByOrNull { it.ordinal } ?: Severity.INFO

    fun executiveSummary(e: Engagement, findings: List<Finding>): String {
        if (e.execSummary.isNotBlank()) return e.execSummary
        if (findings.isEmpty()) return "No findings were recorded for ${e.name}."
        val counts = severityCounts(findings).filterValues { it > 0 }
            .entries.joinToString(", ") { "${it.value} ${it.key.label}" }
        return "Assessment of ${e.name} (${e.client}) identified ${findings.size} finding(s): $counts. " +
            "The highest-severity issue is ${topSeverity(findings).label}."
    }

    fun markdown(
        e: Engagement,
        findings: List<Finding>,
        tz: TimeZone = TimeZone.getDefault(),
        runs: List<ToolRun> = emptyList(),
        audit: List<AuditEntry> = emptyList(),
    ): String = EngagementReport.markdown(
        EngagementReportData(e, findings, runs, generatedAt = System.currentTimeMillis(), audit = audit),
        tz,
    )

    fun writePdf(
        e: Engagement,
        findings: List<Finding>,
        out: OutputStream,
        tz: TimeZone = TimeZone.getDefault(),
        logo: android.graphics.drawable.Drawable? = null,
        runs: List<ToolRun> = emptyList(),
        audit: List<AuditEntry> = emptyList(),
    ) {
        EngagementReport.writePdf(
            EngagementReportData(e, findings, runs, generatedAt = System.currentTimeMillis(), audit = audit),
            out, tz, logo,
        )
    }
}
