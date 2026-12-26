package com.victorious.victordrax.diag

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat
import androidx.work.WorkManager
import com.victorious.victordrax.BuildConfig
import com.victorious.victordrax.data.Root
import com.victorious.victordrax.data.Settings
import com.victorious.victordrax.data.ShellResult
import com.victorious.victordrax.data.Validation
import com.victorious.victordrax.install.PortableCore
import com.victorious.victordrax.install.PortableScan
import com.victorious.victordrax.install.ToolboxProbe
import com.victorious.victordrax.lite.LiteCapabilities
import com.victorious.victordrax.lite.LiteMode
import com.victorious.victordrax.privilege.Privilege
import com.victorious.victordrax.privilege.PrivilegeBackend
import com.victorious.victordrax.privilege.PrivilegeMode
import com.victorious.victordrax.privilege.PrivilegeResolver
import com.victorious.victordrax.schedule.ScheduleNotifier
import com.victorious.victordrax.shizuku.ShizukuGate
import com.victorious.victordrax.shizuku.ShizukuShell
import com.victorious.victordrax.shizuku.ShizukuStatus
import com.victorious.victordrax.terminal.VictorSuiteLauncher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import java.util.concurrent.TimeUnit

/** Collects on-device facts, then hands them to [SelfCheck.evaluate]. Read-only. */
object DeviceSelfCheck {
    suspend fun collect(ctx: Context, settings: Settings): SelfCheckReport = withContext(Dispatchers.IO) {
        val snap = Privilege.snapshot(ctx, settings.privilegeMode)
        val caps = LiteCapabilities.read(ctx, settings)
        val liteActive = LiteMode.isLite(settings.operatingMode, caps)
        val shell = PrivilegeDiagShell(settings.privilegeMode)
        val probe = DiagProbe.run(
            shell,
            DiagProbe.Request(settings.installPath, PortableCore.MARKER, snap.canChroot),
        )
        val merged = probe.exists + directPaths(settings.installPath)
        val install = settings.installPath.takeIf { Validation.isSafePath(it) }.orEmpty()
        val marker = if (install.isEmpty()) "" else "$install/${PortableCore.MARKER}"
        val propText = readModuleProp(probe.modulePropText)
        val prop = DiagParse.moduleProp(propText.orEmpty())
        val archives = PortableScan.scan().map { it.substringAfterLast('/') }
        val capture = File(settings.runOutputDir)
        SelfCheck.evaluate(
            SelfCheckInput(
                sdk = Build.VERSION.SDK_INT,
                androidRelease = Build.VERSION.RELEASE ?: "",
                abis = Build.SUPPORTED_ABIS?.toList().orEmpty(),
                deviceModel = deviceModel(),
                appVersion = BuildConfig.VERSION_NAME,
                privilegeMode = settings.privilegeMode,
                suPresent = snap.suPresent,
                shizukuLabel = ShizukuGate.label(snap.shizuku),
                shizukuGranted = snap.shizuku == ShizukuStatus.GRANTED,
                shizukuUid = snap.shizukuUid,
                activeBackend = snap.backend,
                canChroot = snap.canChroot,
                victorSuiteInstalled = VictorSuiteLauncher.isAvailable(ctx),
                victorSuiteVersion = victorSuiteVersion(ctx),
                runCommandGranted = VictorSuiteLauncher.hasPermission(ctx),
                installPath = settings.installPath,
                coreMarker = marker.isNotEmpty() && marker in merged,
                chrootShell = install.isNotEmpty() && "$install/bin/sh" in merged,
                coreArchives = archives,
                rootPathsChecked = snap.canChroot && probe.shellResponded,
                toolbox = PortableCore.classify(merged),
                moduleProp = DiagPaths.MODULE_PROP in merged,
                moduleId = prop.id,
                moduleVersion = prop.version,
                moduleHelper = DiagPaths.MODULE_HELPER in merged,
                captureDir = settings.runOutputDir,
                captureExists = runCatching { capture.isDirectory }.getOrDefault(false),
                captureReadable = runCatching { capture.isDirectory && capture.canRead() }.getOrDefault(false),
                readStorageGranted = readStorageGranted(ctx),
                notificationsGranted = ScheduleNotifier.canPost(ctx),
                workManagerReady = runCatching { WorkManager.getInstance(ctx); true }.getOrDefault(false),
                nmapWhich = probe.nmapWhich,
                nmapVersion = probe.nmapVersion,
                nmapChrootBinary = install.isNotEmpty() &&
                    ("$install/usr/bin/nmap" in merged || "$install/bin/nmap" in merged),
                nmapChrootVersion = probe.nmapChrootVersion,
                operatingMode = settings.operatingMode,
                liteActive = liteActive,
            ),
        )
    }

    private fun directPaths(installPath: String): Set<String> {
        val extra = DiagPaths.underInstall(installPath, PortableCore.MARKER) +
            listOf(DiagPaths.MODULE_PROP, DiagPaths.MODULE_HELPER)
        val seen = extra.filter { path ->
            Validation.isSafePath(path) && runCatching { File(path).exists() }.getOrDefault(false)
        }
        return (ToolboxProbe.existing() + seen).toSet()
    }

    private fun readModuleProp(fromShell: String?): String? {
        val file = File(DiagPaths.MODULE_PROP)
        val direct = if (runCatching { file.isFile && file.canRead() }.getOrDefault(false)) {
            runCatching { file.readText().take(4000) }.getOrNull()
        } else null
        return direct ?: fromShell
    }

    private fun deviceModel(): String {
        val parts = listOf(Build.MANUFACTURER, Build.MODEL)
            .map { it?.trim().orEmpty() }
            .filter { it.isNotEmpty() && !it.equals("unknown", true) }
            .distinct()
        return parts.joinToString(" ")
    }

    private fun victorSuiteVersion(ctx: Context): String? = runCatching {
        ctx.packageManager.getPackageInfo(VictorSuiteLauncher.PACKAGE, 0).versionName
    }.getOrNull()

    private fun readStorageGranted(ctx: Context): Boolean? {
        if (Build.VERSION.SDK_INT >= 33) return null
        return ContextCompat.checkSelfPermission(ctx, Manifest.permission.READ_EXTERNAL_STORAGE) ==
            PackageManager.PERMISSION_GRANTED
    }
}

/**
 * Diagnostic shell for the resolved privilege backend.
 * Root and Shizuku receive a quote-joined argv. The unprivileged path uses [ProcessBuilder] argv.
 */
internal class PrivilegeDiagShell(private val mode: PrivilegeMode) : DiagShell {
    override suspend fun exec(argv: List<String>): ShellResult {
        if (!DiagArgv.allowed(argv)) return ShellResult(127, "rejected")
        val su = Root.suBinaryPresent()
        val granted = ShizukuGate.isGranted()
        return when (PrivilegeResolver.resolve(mode, su, granted)) {
            PrivilegeBackend.ROOT -> elevated { Root.exec(VictorSuiteLauncher.shJoin(argv)) }
            PrivilegeBackend.SHIZUKU -> elevated { ShizukuShell.exec(VictorSuiteLauncher.shJoin(argv)) }
            PrivilegeBackend.NONE -> local(argv)
        }
    }

    private suspend fun elevated(block: suspend () -> ShellResult): ShellResult {
        val result = withTimeoutOrNull(5_000) { block() } ?: return ShellResult(-1, "timed out")
        return result.copy(out = result.out.take(4096))
    }

    private fun local(argv: List<String>): ShellResult = runCatching {
        val process = ProcessBuilder(argv).redirectErrorStream(true).start()
        if (!process.waitFor(3, TimeUnit.SECONDS)) {
            process.destroyForcibly()
            return ShellResult(-1, "timed out")
        }
        val buf = ByteArray(4096)
        val n = process.inputStream.read(buf).coerceAtLeast(0)
        ShellResult(process.exitValue(), String(buf, 0, n, Charsets.UTF_8))
    }.getOrElse { ShellResult(-1, "unavailable") }
}
