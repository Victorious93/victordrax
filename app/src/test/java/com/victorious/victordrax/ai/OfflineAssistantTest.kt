package com.victorious.victordrax.ai

import com.victorious.victordrax.cve.CveCatalog
import com.victorious.victordrax.db.Engagement
import com.victorious.victordrax.db.Finding
import org.junit.Assert.*
import org.junit.Test
import java.io.File

class OfflineAssistantTest {
    private val catalog = CveCatalog.parse(File("src/main/assets/cve/catalog.json").readText())
    private val engagement = Engagement(id = 1, name = "Lab", client = "ACME", scope = "10.0.0.0/24")
    private val findings = listOf(
        Finding(id = 1, engagementId = 1, title = "Outdated OpenSSH", severity = "High",
            target = "10.0.0.5:22", evidence = "OpenSSH 7.2", description = "SSH banner is old."),
        Finding(id = 2, engagementId = 1, title = "Directory listing", severity = "Low", target = "https://lab.acme.test"),
        Finding(id = 3, engagementId = 1, title = "Heartbleed", severity = "Critical",
            evidence = "CVE-2014-0160", target = "https://lab.acme.test"),
    )

    @Test fun explainFindingIsPlainLanguageAndDefensive() {
        val text = OfflineAssistant.explainFinding(findings[0], catalog)
        assertTrue(text.contains("What it means"))
        assertTrue(text.contains("Business and security impact"))
        assertTrue(text.contains("How to fix it"))
        assertTrue(text.contains(AiSafety.BADGE))
        assertFalse(AiSafety.looksOffensive(text))
        assertTrue(text.contains("CVE-2018-15473") || text.contains("OpenSSH"))
    }

    @Test fun priorityPutsCriticalFirst() {
        val order = OfflineAssistant.prioritize(findings, catalog)
        assertEquals(3L, order.first().finding.id)
        assertEquals(1, order.first().rank)
        val draft = OfflineAssistant.priorityDraft(findings, catalog)
        assertTrue(draft.contains("Suggested remediation order"))
        assertTrue(draft.indexOf("Heartbleed") < draft.indexOf("Directory listing"))
    }

    @Test fun executiveSummaryDraftMentionsEngagement() {
        val text = OfflineAssistant.executiveSummary(engagement, findings, catalog)
        assertTrue(text.contains("Lab"))
        assertTrue(text.contains("Fix these first"))
        assertTrue(text.contains(AiSafety.BADGE))
        assertFalse(AiSafety.looksOffensive(text))
    }

    @Test fun helperSourcesHaveNoToolExecutionHooks() {
        val roots = listOf(
            File("src/main/java/com/victorious/victordrax/ai"),
            File("src/main/java/com/victorious/victordrax/cve"),
        )
        roots.forEach { dir ->
            dir.walkTopDown().filter { it.extension == "kt" && it.name != "AiSafety.kt" }.forEach { file ->
                val src = file.readText()
                AiSafety.FORBIDDEN_HOOKS.forEach { hook ->
                    if (hook == "VictorSuite") {
                        assertFalse("${file.name} imports a launcher", src.contains("terminal.TerminalLauncher") || src.contains("RUN_COMMAND"))
                    } else {
                        assertFalse("${file.name} contains $hook", src.contains(hook))
                    }
                }
            }
        }
    }

    @Test fun remoteSanitizeBlocksOffensiveReplies() {
        val blocked = AiSafety.sanitize("Run msfvenom to build a payload")
        assertTrue(blocked.contains("blocked"))
        assertEquals("Upgrade OpenSSH and retest.", AiSafety.sanitize("Upgrade OpenSSH and retest."))
    }
}
