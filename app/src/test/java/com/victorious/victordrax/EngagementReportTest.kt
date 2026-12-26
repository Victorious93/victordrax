package com.victorious.victordrax

import com.victorious.victordrax.audit.AuditEvent
import com.victorious.victordrax.audit.AuditHash
import com.victorious.victordrax.db.AuditEntry
import com.victorious.victordrax.db.Authorization
import com.victorious.victordrax.db.Engagement
import com.victorious.victordrax.db.Finding
import com.victorious.victordrax.db.Note
import com.victorious.victordrax.db.ToolRun
import com.victorious.victordrax.report.EngagementReport
import com.victorious.victordrax.report.EngagementReportData
import org.junit.Assert.*
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone

class EngagementReportTest {
    private val utc = TimeZone.getTimeZone("UTC")
    private val auth = Engagement(id = 1, name = "Acme Q4", client = "Acme", scope = "10.0.0.0/24\napp.acme.test",
        authorizedBy = "Jane CISO", authorizedDate = 1_700_000_000_000, authDocUri = "content://doc/1", createdAt = 1)
    private fun f(id: Long, title: String, sev: String, status: String = "OPEN") =
        Finding(id = id, engagementId = 1, title = title, severity = sev, status = status, createdAt = id * 1000)

    private fun md(
        e: Engagement = auth,
        fs: List<Finding> = emptyList(),
        runs: List<ToolRun> = emptyList(),
        notes: List<Note> = emptyList(),
        audit: List<AuditEntry> = emptyList(),
    ) = EngagementReport.markdown(EngagementReportData(e, fs, runs, notes, generatedAt = 1_700_000_000_000, audit = audit), utc)

    @Test fun legalNoticeAndScopeAtTop() {
        val m = md()
        val legal = m.indexOf("Legal / authorization notice")
        val exec = m.indexOf("## Executive Summary")
        val authScope = m.indexOf("## Authorization & Scope")
        assertTrue(legal in 0 until exec)
        assertTrue(m.contains(LEGAL_NOTICE.replace("\n", " ").trim()))
        assertTrue(exec < authScope)
        assertTrue(authScope < m.indexOf("## Findings"))
        assertTrue(m.contains("- `10.0.0.0/24`") && m.contains("- `app.acme.test`"))
    }

    @Test fun unauthorizedWarns() {
        val m = md(auth.copy(authDocUri = ""))
        assertTrue(m.contains("NO AUTHORIZATION RECORDED"))
        assertFalse(m.contains("Jane CISO"))
        assertTrue(md().contains("**Authorized by:** Jane CISO"))
        assertTrue(md().contains("**End date:** not set"))
        assertTrue(md().contains("**Status:** End date required"))
    }

    @Test fun executiveSummaryAndAuthorizationScope() {
        val m = md(auth.copy(scope = "10.0.0.0/24\n2001:db8::1\napp.acme.test", authorizationEndsAt = 1_800_000_000_000))
        assertTrue(m.contains("## Executive Summary"))
        assertTrue(m.contains("**Authorizer:** Jane CISO"))
        assertTrue(m.contains("**Scope entries:** 3"))
        assertTrue(m.contains("**Findings total:** 0"))
        assertTrue(m.contains("## Authorization & Scope"))
        assertTrue(m.contains("**Document:** content://doc/1"))
        assertTrue(m.contains("`2001:db8::1`") && m.contains("`app.acme.test`") && m.contains("`10.0.0.0/24`"))
        assertTrue(m.contains("**Window:**"))
    }

    @Test fun reportsInclusiveEndDateAndExpiredState() {
        val end = Authorization.exclusiveEndOfPickedDay(
            Calendar.getInstance(utc).apply {
                clear()
                set(2026, Calendar.DECEMBER, 13, 0, 0, 0)
                set(Calendar.MILLISECOND, 0)
            }.timeInMillis,
            utc,
        )
        val active = md(auth.copy(authorizationEndsAt = end))
        assertTrue(active.contains("**End date:** 2026-12-13"))
        assertTrue(active.contains("**Status:** Active"))
        val expired = md(auth.copy(authorizationEndsAt = 1_700_000_000_000L))
        assertTrue(expired.contains("**Status:** Expired"))
    }

    @Test fun emptyScopeAndNoData() {
        val m = md(auth.copy(scope = ""))
        assertTrue(m.contains("(no scope recorded)"))
        assertTrue(m.contains("(none recorded)"))
        assertTrue(m.contains("(no findings)"))
        assertTrue(m.contains("## Audit Trail & Integrity"))
        assertFalse(m.contains("## Notes"))
    }

    @Test fun runsListedChronologicallyWithTimestamps() {
        val runs = listOf(
            ToolRun(id = 2, engagementId = 1, label = "nikto", command = "nikto -h x | tee", source = "tool", target = "", startedAt = 1_700_000_600_000),
            ToolRun(id = 1, engagementId = 1, label = "nmap", command = "nmap -sV 10.0.0.1", source = "workflow:Recon", target = "10.0.0.1", startedAt = 1_700_000_000_000),
        )
        val m = md(runs = runs)
        assertTrue(m.indexOf("| nmap |") < m.indexOf("| nikto |"))
        assertTrue(m.contains("2023-11-14 22:13 UTC"))
        assertTrue(m.contains("workflow:Recon"))
        assertTrue(m.contains("nikto -h x \\| tee")) // pipes escaped in table
        assertTrue(m.contains("**Tool/workflow runs:** 2"))
    }

    @Test fun findingsGroupedBySeverityInOrder() {
        val fs = listOf(f(1, "Info leak", "Info"), f(2, "SQLi", "Critical"), f(3, "XSS", "Medium"), f(4, "RCE", "Critical", "CONFIRMED"))
        val m = md(fs = fs)
        val crit = m.indexOf("### Critical (2)"); val med = m.indexOf("### Medium (1)"); val info = m.indexOf("### Info (1)")
        assertTrue(crit in 0 until med && med < info)
        assertFalse(m.contains("### High"))
        assertTrue(m.indexOf("SQLi") in crit until med && m.indexOf("RCE") in crit until med)
        assertTrue(m.contains("| Critical | 2 |") && m.contains("| High | 0 |"))
        assertTrue(m.contains("**Status:** Confirmed"))
    }

    @Test fun findingDetailsAndNotes() {
        val fx = f(1, "Weak TLS", "Low").copy(target = "app.acme.test", tags = "tls,crypto", description = "TLS 1.0 enabled",
            evidence = "$ sslscan app\nTLSv1.0 enabled", evidencePaths = "content://e/1", remediation = "Disable TLS 1.0")
        val m = md(fs = listOf(fx), notes = listOf(Note(engagementId = 1, text = "kickoff\ncall", createdAt = 1_700_000_000_000)))
        listOf("**Target:** `app.acme.test`", "**Tags:** tls, crypto", "TLS 1.0 enabled", "```\n$ sslscan app\nTLSv1.0 enabled\n```",
            "- content://e/1", "**Impact / Remediation:** Disable TLS 1.0", "## Notes", "kickoff call",
            "**Description**").forEach { assertTrue(it, m.contains(it)) }
        assertTrue(m.trimEnd().endsWith("_Generated by VictorDrax. Authorized testing only._"))
    }

    @Test fun findingsLinkRunOutput() {
        val run = ToolRun(id = 7, engagementId = 1, label = "nmap", command = "nmap -sV 10.0.0.5", target = "10.0.0.5",
            startedAt = 1_700_000_000_000, output = "22/tcp open ssh")
        val fx = f(1, "SSH exposed", "High").copy(sourceRunId = 7, description = "OpenSSH reachable", remediation = "Restrict SSH")
        val m = md(fs = listOf(fx), runs = listOf(run))
        assertTrue(m.contains("**Linked run:** nmap"))
        assertTrue(m.contains("22/tcp open ssh"))
        assertTrue(m.contains("**Description**"))
        assertTrue(m.contains("OpenSSH reachable"))
    }

    @Test fun auditTrailReportsVerifiedChain() {
        val hash1 = AuditHash.entryHash(1, 1, 1_700_000_000_000, AuditEvent.ENGAGEMENT_CREATED, "Engagement created: Acme Q4", AuditHash.GENESIS)
        val audit = listOf(
            AuditEntry(id = 1, engagementId = 1, seq = 1, timestamp = 1_700_000_000_000, eventType = AuditEvent.ENGAGEMENT_CREATED,
                summary = "Engagement created: Acme Q4", prevHash = AuditHash.GENESIS, entryHash = hash1),
        )
        val m = md(audit = audit)
        assertTrue(m.contains("## Audit Trail & Integrity"))
        assertTrue(m.contains("**Audit entries:** 1"))
        assertTrue(m.contains("**Chain verification:** Verified"))
        assertTrue(m.contains(hash1))
        assertTrue(m.contains("### Logged events"))
        assertTrue(m.contains("ENGAGEMENT_CREATED"))
    }

    @Test fun auditTrailReportsTamper() {
        val audit = listOf(
            AuditEntry(id = 1, engagementId = 1, seq = 1, timestamp = 1, eventType = AuditEvent.ENGAGEMENT_CREATED,
                summary = "Engagement created: Acme Q4", prevHash = AuditHash.GENESIS, entryHash = "deadbeef"),
        )
        val m = md(audit = audit)
        assertTrue(m.contains("**Chain verification:** Tampered"))
        assertTrue(m.contains("sequence 1"))
    }

    @Test fun safeFileName() {
        assertEquals("VictorDrax-Acme_Q4_x-report.pdf", EngagementReport.fileName(auth.copy(name = "Acme Q4/x"), "pdf"))
        assertEquals("VictorDrax-engagement-report.md", EngagementReport.fileName(auth.copy(name = "///"), "md"))
    }
}
