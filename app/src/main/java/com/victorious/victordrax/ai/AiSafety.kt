package com.victorious.victordrax.ai

/**
 * Explain-only safety policy. The helper never runs tools, never builds payloads, and never
 * changes engagement scope or authorization. Remote replies are filtered before they are shown.
 */
object AiSafety {
    const val BADGE = "Explain-only · Never runs tools"

    const val SYSTEM_PROMPT =
        "You are an explain-only defensive writing assistant for authorized security assessments. " +
            "Explain findings in plain language, suggest a remediation order, and draft report text. " +
            "Never provide exploit code, payloads, attack commands, or instructions to compromise systems. " +
            "Never tell the operator to run tools or shells. Never change scope or authorization. " +
            "If asked for offensive steps, refuse and give defensive remediation only. " +
            "Keep answers in English."

    private val BLOCKED = listOf(
        "msfvenom", "exploit/", "meterpreter", "reverse shell", "bind shell",
        "/bin/sh -c", "bash -i", "nc -e", "powershell -enc", "curl | sh", "wget | sh",
        "msfconsole", "set payload",
    )

    fun looksOffensive(text: String): Boolean {
        val t = text.lowercase()
        return BLOCKED.any { it in t }
    }

    /** Drop a remote reply that contains offensive material and replace it with a refusal. */
    fun sanitize(reply: String): String {
        val trimmed = reply.trim()
        if (trimmed.isEmpty()) return "The assistant returned an empty reply."
        if (looksOffensive(trimmed)) {
            return "The remote assistant reply was blocked because it was not limited to defensive explanation and remediation."
        }
        return trimmed.take(8_000)
    }

    /**
     * Source-level guard used by unit tests: the AI helper packages must not mention tool launchers
     * or shell execution APIs.
     */
    val FORBIDDEN_HOOKS = listOf(
        "TerminalLauncher",
        "VictorSuite",
        "RUN_COMMAND",
        "Runtime.getRuntime",
        "ProcessBuilder",
        "Privilege.exec",
        "ToolLaunchGate",
        "PayloadBuilder",
    )
}
