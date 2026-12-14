package com.victorious.victordrax.diag

import com.victorious.victordrax.data.ShellResult
import com.victorious.victordrax.data.Validation
import com.victorious.victordrax.install.PortableCore

/** One allow-listed diagnostic command. Callers only pass argv that [DiagArgv.allowed] accepts. */
fun interface DiagShell {
    suspend fun exec(argv: List<String>): ShellResult
}

/**
 * Runs the fixed self-check command list and keeps only parsed facts.
 * Callers pass an install path; unsafe paths are never sent to the shell.
 */
object DiagProbe {
    data class Request(val installPath: String, val markerName: String, val canChroot: Boolean)

    data class Result(
        val exists: Set<String>,
        val modulePropText: String?,
        val nmapWhich: String?,
        val nmapVersion: String?,
        val nmapChrootVersion: String?,
        /** True when the shell returned a real exit code, so a missing file is meaningful. */
        val shellResponded: Boolean,
    )

    suspend fun run(shell: DiagShell, request: Request): Result {
        val exists = linkedSetOf<String>()
        var responded = false

        suspend fun runArgv(argv: List<String>): ShellResult {
            if (!DiagArgv.allowed(argv)) return ShellResult(127, "rejected")
            val result = shell.exec(argv)
            if (result.code >= 0 && result.out != "timed out") responded = true
            return result
        }

        val paths = PortableCore.TOOLBOX_PATHS +
            listOf(DiagPaths.MODULE_PROP, DiagPaths.MODULE_HELPER) +
            DiagPaths.underInstall(request.installPath, request.markerName)
        for (path in paths) {
            if (runArgv(DiagArgv.test("-e", path)).code == 0) exists += path
        }

        var whichPath = which(runArgv(DiagArgv.which("nmap")))
        if (whichPath == null) whichPath = which(runArgv(DiagArgv.toyboxWhich("nmap")))
        if (whichPath == null && exists.any { it in PortableCore.BUSYBOX_CANDIDATES }) {
            whichPath = which(runArgv(DiagArgv.busyboxWhich("nmap")))
        }

        val install = request.installPath.takeIf { Validation.isSafePath(it) }
        val whichInChroot = install != null && whichPath != null && whichPath.startsWith("$install/")
        val hostVersion = if (whichPath != null && !whichInChroot) {
            version(runArgv(DiagArgv.nmapVersion()))
        } else null

        val chrootVersion = if (request.canChroot && install != null) {
            val binary = when {
                "$install/usr/bin/nmap" in exists -> "/usr/bin/nmap"
                "$install/bin/nmap" in exists -> "/bin/nmap"
                else -> null
            }
            if (binary == null) null else version(runArgv(DiagArgv.chrootNmapVersion(install, binary)))
        } else null

        val propText = if (DiagPaths.MODULE_PROP in exists) {
            val cat = runArgv(DiagArgv.readModuleProp())
            if (cat.code == 0) cat.out.take(4000) else null
        } else null

        return Result(
            exists = exists,
            modulePropText = propText,
            nmapWhich = whichPath,
            nmapVersion = hostVersion,
            nmapChrootVersion = chrootVersion,
            shellResponded = responded,
        )
    }

    private fun which(result: ShellResult): String? =
        if (result.code == 0) DiagParse.whichPath(result.out) else null

    private fun version(result: ShellResult): String? =
        if (result.code == 0) DiagParse.nmapVersion(result.out) else null
}
