package com.victorious.victordrax.beef

import com.victorious.victordrax.data.Scope
import com.victorious.victordrax.data.Validation
import com.victorious.victordrax.db.Authorization
import com.victorious.victordrax.db.Engagement
import com.victorious.victordrax.workflow.RunGuard

/**
 * Authorization / scope gating for BeEF operations, built on the same engagement model and
 * scope rules as [com.victorious.victordrax.workflow.Playbooks.guard].
 *
 * BeEF operations must be tied to an authorized engagement:
 *  - starting/stopping BeEF and connecting to the API require an authorized engagement,
 *  - launching a module against a hooked browser requires every non-blank identifier BeEF
 *    reported — IP, domain, and the host of the page URI — to be inside the engagement scope.
 *    An in-scope domain does not excuse an out-of-scope IP.
 *
 * This is an operator control panel for the user's OWN authorized engagements; it deliberately
 * has no auto-exploit, mass-hook or stealth behaviour.
 */
object BeefGuard {
    /** Gate for connecting to / controlling the operator's BeEF server. */
    fun guardServer(engagement: Engagement?, now: Long = System.currentTimeMillis()): RunGuard {
        if (engagement == null) return RunGuard.Blocked("Select an engagement first.")
        Authorization.denial(engagement, "The engagement has no authorization record. Record written authorization before using BeEF.", now)
            ?.let { return RunGuard.Blocked(it) }
        return RunGuard.Ok
    }

    /** Gate for launching a module against a specific hooked browser. */
    fun guardModule(engagement: Engagement?, hook: HookedBrowser?, now: Long = System.currentTimeMillis()): RunGuard {
        when (val base = guardServer(engagement, now)) { is RunGuard.Blocked -> return base; RunGuard.Ok -> {} }
        if (hook == null) return RunGuard.Blocked("Select a hooked browser first.")
        val scope = engagement!!.scopeList()
        val identifiers = listOf(
            "IP" to hook.ip.trim(),
            "domain" to hook.domain.trim(),
            "page host" to Scope.hostOf(hook.pageUri),
        ).filter { it.second.isNotBlank() }
        if (identifiers.isEmpty()) return RunGuard.Blocked("The hooked browser has no resolvable host to scope-check.")
        for ((label, value) in identifiers) {
            if (!Scope.inScope(value, scope)) {
                return RunGuard.Blocked("Hooked browser $label '$value' is outside the engagement scope.")
            }
        }
        return RunGuard.Ok
    }

    /**
     * What the hook poll should do after re-reading the engagement.
     * Any failed server guard stops the poll and asks the operator to stop BeEF.
     * A process that is already running is left for the operator to quit.
     */
    data class PollDecision(val stopAndOffer: Boolean, val reason: String?)

    fun pollDecision(engagement: Engagement?, now: Long = System.currentTimeMillis()): PollDecision =
        when (val g = guardServer(engagement, now)) {
            RunGuard.Ok -> PollDecision(stopAndOffer = false, reason = null)
            is RunGuard.Blocked -> PollDecision(stopAndOffer = true, reason = g.reason)
        }
}

/**
 * Pure builders for the shell commands VictorDrax sends to VictorSuite (Termux/ANDRAX-NG) to
 * install, start and stop BeEF. Kept pure so they are unit-tested. The commands are plain BeEF
 * project commands run inside the operator's own environment — nothing destructive or hidden.
 */
object BeefCommands {
    /** `cd <dir> && ./beef` — start BeEF from its install dir. */
    fun start(installDir: String): String {
        require(Validation.isSafePath(installDir)) { "unsafe install dir" }
        return "cd ${installDir} && ./beef"
    }

    /** Stop any running beef process (ruby/beef). */
    fun stop(): String = "pkill -f beef || echo 'no beef process found'"

    /** Show the generated config (creds/port) so the operator can copy them into the app. */
    fun showConfig(installDir: String): String {
        require(Validation.isSafePath(installDir)) { "unsafe install dir" }
        return "cat ${installDir}/config.yaml"
    }

    /**
     * Guided install steps for BeEF inside the Termux/ANDRAX environment. A full automatic
     * install is NOT reliable in Termux (ruby gems with native extensions), so these are shown
     * as explicit, copyable steps for the operator to run and verify.
     */
    data class Step(val label: String, val command: String)

    fun installSteps(installDir: String): List<Step> {
        val dir = if (Validation.isSafePath(installDir)) installDir else BeefConfig.DEFAULT_INSTALL_DIR
        return listOf(
            Step("Install prerequisites", "pkg install -y git ruby ruby-dev make clang libffi openssl sqlite"),
            Step("Clone BeEF", "git clone https://github.com/beefproject/beef ${dir}"),
            Step("Enter the BeEF directory", "cd ${dir}"),
            Step("Install Ruby bundler", "gem install bundler"),
            Step("Install BeEF gems", "bundle install"),
            Step("First run (generates config.yaml)", "cd ${dir} && ./beef"),
        )
    }
}
