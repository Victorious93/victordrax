package com.victorious.victordrax.diag

import com.victorious.victordrax.data.DEFAULT_INSTALL_PATH
import com.victorious.victordrax.data.DEFAULT_RUN_OUTPUT_DIR
import com.victorious.victordrax.data.Validation
import com.victorious.victordrax.install.PortableCore
import com.victorious.victordrax.lite.OperatingMode
import com.victorious.victordrax.privilege.PrivilegeBackend
import com.victorious.victordrax.privilege.PrivilegeMode

enum class CheckStatus(val label: String) { PASS("Pass"), WARN("Warn"), FAIL("Fail"), OPTIONAL("Optional") }

data class CheckItem(
    val id: String,
    val title: String,
    val status: CheckStatus,
    val detail: String,
    val hint: String,
)

data class SelfCheckReport(
    val checks: List<CheckItem>,
    val markdown: String,
) {
    val passCount: Int get() = checks.count { it.status == CheckStatus.PASS }
    val warnCount: Int get() = checks.count { it.status == CheckStatus.WARN }
    val failCount: Int get() = checks.count { it.status == CheckStatus.FAIL }
    val optionalCount: Int get() = checks.count { it.status == CheckStatus.OPTIONAL }
    val liteReady: Boolean get() = failCount == 0 && checks.any { it.id == "lite" && it.status == CheckStatus.PASS }
}

/**
 * Facts the screen collected. [evaluate] maps them to pass / warn / fail.
 * Defaults describe an empty device so a missing fact fails closed.
 */
data class SelfCheckInput(
    val sdk: Int = 0,
    val androidRelease: String = "",
    val abis: List<String> = emptyList(),
    val deviceModel: String = "",
    val appVersion: String = "",
    val privilegeMode: PrivilegeMode = PrivilegeMode.AUTO,
    val suPresent: Boolean = false,
    val shizukuLabel: String = "Not installed",
    val shizukuGranted: Boolean = false,
    val shizukuUid: Int = -1,
    val activeBackend: PrivilegeBackend = PrivilegeBackend.NONE,
    val canChroot: Boolean = false,
    val victorSuiteInstalled: Boolean = false,
    val victorSuiteVersion: String? = null,
    val runCommandGranted: Boolean = false,
    val installPath: String = DEFAULT_INSTALL_PATH,
    val coreMarker: Boolean = false,
    val chrootShell: Boolean = false,
    val coreArchives: List<String> = emptyList(),
    /** True when uid 0 actually answered file tests, so a missing core is a real miss. */
    val rootPathsChecked: Boolean = false,
    val toolbox: PortableCore.Report = PortableCore.classify(emptySet()),
    val moduleProp: Boolean = false,
    val moduleId: String? = null,
    val moduleVersion: String? = null,
    val moduleHelper: Boolean = false,
    val captureDir: String = DEFAULT_RUN_OUTPUT_DIR,
    val captureExists: Boolean = false,
    val captureReadable: Boolean = false,
    /** Null on API 33+, where READ_EXTERNAL_STORAGE is not used. */
    val readStorageGranted: Boolean? = null,
    val notificationsGranted: Boolean = false,
    val workManagerReady: Boolean = false,
    val nmapWhich: String? = null,
    val nmapVersion: String? = null,
    val nmapChrootBinary: Boolean = false,
    val nmapChrootVersion: String? = null,
    val operatingMode: OperatingMode = OperatingMode.AUTO,
    val liteActive: Boolean = false,
)

/**
 * Pure pass / warn / fail mapping and the Markdown report.
 * The report keeps the device model and version strings. It does not include scan output,
 * authorization records, or anything that is not a short version token or a safe path.
 */
object SelfCheck {
    const val MIN_SDK = 26
    private val SUPPORTED_ABI = setOf("arm64-v8a", "x86_64")
    private val ABI = Regex("[a-z0-9][a-z0-9_-]{0,31}")
    private val RELEASE = Regex("[0-9][0-9A-Za-z.]{0,8}")
    private val TOKEN = Regex("[A-Za-z0-9][A-Za-z0-9._+-]{0,39}")
    private val SHIZUKU_LABELS = setOf(
        "Not installed",
        "Installed, not running",
        "Unsupported (pre-v11)",
        "Running, permission denied",
        "Granted",
    )

    fun evaluate(raw: SelfCheckInput): SelfCheckReport {
        val input = sanitize(raw)
        val checks = buildList {
            if (input.liteActive) add(liteReady(input))
            add(android(input))
            add(privilege(input))
            add(victorSuite(input))
            add(core(input))
            add(toolbox(input))
            add(module(input))
            add(storage(input))
            add(schedules(input))
            add(nmap(input))
        }
        return SelfCheckReport(checks, markdown(input, checks))
    }

    fun errorReport(reason: String): SelfCheckReport {
        val why = reason.takeIf { TOKEN.matches(it) } ?: "error"
        val item = CheckItem(
            id = "self-check",
            title = "Self-check",
            status = CheckStatus.FAIL,
            detail = "The check stopped ($why).",
            hint = "Open Self-check again. If it still stops, send this report and the step you were on.",
        )
        val header = header(device = "unknown", release = "unknown", sdk = "unknown", abis = "unknown", app = "unknown")
        return SelfCheckReport(listOf(item), header + body(listOf(item)))
    }

    fun sharedStorage(path: String): Boolean {
        if (!Validation.isSafePath(path)) return false
        return path == "/sdcard" || path.startsWith("/sdcard/") ||
            path == "/storage/emulated/0" || path.startsWith("/storage/emulated/0/")
    }

    private fun sanitize(raw: SelfCheckInput): SelfCheckInput {
        val archives = raw.coreArchives.map { it.substringAfterLast('/') }.filter { PortableCore.isCoreFileName(it) }.distinct().sorted()
        return raw.copy(
            androidRelease = raw.androidRelease.trim().takeIf { RELEASE.matches(it) }.orEmpty(),
            abis = raw.abis.map { it.trim() }.filter { ABI.matches(it) }.distinct(),
            deviceModel = label(raw.deviceModel),
            appVersion = raw.appVersion.trim().takeIf { TOKEN.matches(it) }.orEmpty(),
            shizukuLabel = raw.shizukuLabel.takeIf { it in SHIZUKU_LABELS } ?: "unknown",
            victorSuiteVersion = raw.victorSuiteVersion?.trim()?.takeIf { TOKEN.matches(it) },
            installPath = raw.installPath.takeIf { Validation.isSafePath(it) } ?: "",
            coreArchives = archives,
            moduleId = raw.moduleId?.takeIf { Regex("[a-z0-9][a-z0-9._-]{0,31}").matches(it) },
            moduleVersion = raw.moduleVersion?.trim()?.takeIf { TOKEN.matches(it) },
            captureDir = raw.captureDir.takeIf { Validation.isSafePath(it) } ?: "",
            nmapWhich = raw.nmapWhich?.takeIf { DiagParse.toolPath(it) },
            nmapVersion = raw.nmapVersion?.trim()?.takeIf { TOKEN.matches(it) },
            nmapChrootVersion = raw.nmapChrootVersion?.trim()?.takeIf { TOKEN.matches(it) },
        )
    }

    private fun label(raw: String): String {
        val cleaned = raw.replace(Regex("[\\p{Cntrl}]"), " ").trim()
        val ok = Regex("[A-Za-z0-9][A-Za-z0-9 ._+()/-]{0,59}")
        val clipped = cleaned.take(60)
        if ('=' !in clipped && ok.matches(clipped)) return clipped
        return cleaned.split(' ', '\t').firstOrNull { it.isNotEmpty() && '=' !in it && ok.matches(it) } ?: "unknown"
    }

    private fun android(input: SelfCheckInput): CheckItem {
        val primary = input.abis.firstOrNull().orEmpty()
        val abiOk = primary in SUPPORTED_ABI
        val release = input.androidRelease.ifBlank { "unknown" }
        val sdkText = if (input.sdk in 1..99) input.sdk.toString() else "unknown"
        val abiText = if (input.abis.isEmpty()) "unknown" else input.abis.joinToString(", ")
        val detail = "${input.deviceModel}. Android $release (API $sdkText). ABI: $abiText."
        val (status, hint) = when {
            input.sdk < MIN_SDK -> CheckStatus.FAIL to
                "VictorDrax needs Android 8 (API 26) or newer."
            primary.isEmpty() -> CheckStatus.WARN to
                "The ABI could not be read. The optional root module supports arm64-v8a and x86_64."
            !abiOk -> CheckStatus.WARN to
                "The optional root module supports arm64-v8a and x86_64. This ABI can still run the app. The module installer will stop."
            else -> CheckStatus.PASS to ""
        }
        return CheckItem("android", "Android version and ABI", status, detail, hint)
    }

    private fun liteReady(input: SelfCheckInput): CheckItem {
        val detail = "Lite Mode (No-Root) is active (${input.operatingMode.label}). " +
            "TCP connect scanner, HTTP/TLS inspector, DNS lookup, Nmap XML import, findings, " +
            "offline CVE lookup, explain-only AI helper, audit log, and reports work without su, Shizuku, or the ANDRAX-NG core."
        val hint = if (input.sdk >= MIN_SDK) "" else "VictorDrax needs Android 8 (API 26) or newer."
        val status = if (input.sdk >= MIN_SDK) CheckStatus.PASS else CheckStatus.FAIL
        return CheckItem("lite", "Lite mode ready", status, detail, hint)
    }

    private fun privilege(input: SelfCheckInput): CheckItem {
        val shizukuRoot = input.shizukuGranted && input.shizukuUid == 0
        val shizukuAdb = input.shizukuGranted && input.shizukuUid != 0
        val available = when {
            input.suPresent -> "root (su)"
            shizukuRoot -> "Shizuku (uid 0)"
            shizukuAdb -> "Shizuku (uid ${input.shizukuUid})"
            else -> "none"
        }
        val modeBlocksRoot = input.privilegeMode == PrivilegeMode.NONE && (input.suPresent || input.shizukuGranted)
        val modeWantsMissingSu = input.privilegeMode == PrivilegeMode.ROOT && !input.suPresent
        val modeWantsMissingShizuku = input.privilegeMode == PrivilegeMode.SHIZUKU && !input.shizukuGranted
        val detail = buildString {
            append("Configured mode: ${input.privilegeMode.label}. ")
            append("Available: $available. ")
            append("Shizuku: ${input.shizukuLabel}. ")
            append("Active backend: ${input.activeBackend.name}. ")
            append(if (input.canChroot) "Chroot: available." else "Chroot: needs uid 0.")
        }
        val (status, hint) = when {
            modeBlocksRoot -> CheckStatus.WARN to
                "Privilege mode is Unprivileged. Set Settings → Privilege mode to Auto or Root before the device test."
            modeWantsMissingSu && (shizukuRoot || shizukuAdb) -> CheckStatus.WARN to
                "Privilege mode is Root only, and su was not found. Switch the mode to Auto, or install su."
            modeWantsMissingSu && !input.shizukuGranted -> CheckStatus.FAIL to
                "Privilege mode is Root only, and su was not found. Install Magisk, KernelSU, or APatch, then set the mode to Auto."
            modeWantsMissingShizuku && input.suPresent -> CheckStatus.WARN to
                "Privilege mode is Shizuku only. su is on the device. Grant Shizuku in Settings, or switch the mode to Auto."
            input.suPresent || shizukuRoot -> CheckStatus.PASS to ""
            shizukuAdb -> CheckStatus.WARN to
                "Shizuku is running as uid ${input.shizukuUid} (ADB). Chroot needs uid 0. Use su, or start Shizuku with Sui."
            input.shizukuLabel != "Not installed" && input.shizukuLabel != "unknown" -> CheckStatus.WARN to
                "Shizuku is on the device and is not granted. Start it, then grant it in Settings. Or install su."
            else -> CheckStatus.FAIL to
                "No root (su) or Shizuku was found. Install Magisk, KernelSU, or APatch, or install Shizuku and grant it in Settings."
        }
        if (input.liteActive && status != CheckStatus.PASS) {
            return CheckItem(
                "privilege",
                "Privilege",
                CheckStatus.OPTIONAL,
                "$detail Optional for Full mode.",
                "Lite mode does not need root or Shizuku. Install su or Shizuku only if you want Full mode.",
            )
        }
        return CheckItem("privilege", "Privilege", status, detail, hint)
    }

    private fun victorSuite(input: SelfCheckInput): CheckItem {
        val version = input.victorSuiteVersion ?: "version unknown"
        val (status, detail, hint) = when {
            !input.victorSuiteInstalled -> Triple(
                CheckStatus.FAIL,
                "VictorSuite is not installed.",
                "Install VictorSuite, then in VictorSuite set allow-external-apps and restart it. In VictorDrax open Terminal and grant RUN_COMMAND.",
            )
            !input.runCommandGranted -> Triple(
                CheckStatus.WARN,
                "VictorSuite $version is installed. RUN_COMMAND is not granted.",
                "Open Terminal and grant RUN_COMMAND. In VictorSuite, allow-external-apps must be true, then restart VictorSuite.",
            )
            else -> Triple(
                CheckStatus.PASS,
                "VictorSuite $version is installed. RUN_COMMAND is granted.",
                "",
            )
        }
        if (input.liteActive && status != CheckStatus.PASS) {
            return CheckItem(
                "victorsuite",
                "VictorSuite",
                CheckStatus.OPTIONAL,
                "$detail Optional for Full mode.",
                "Lite tools run inside VictorDrax. Install VictorSuite only if you want Full-mode terminal launches.",
            )
        }
        return CheckItem("victorsuite", "VictorSuite", status, detail, hint)
    }

    private fun core(input: SelfCheckInput): CheckItem {
        val path = input.installPath.ifBlank { "the install path" }
        val archives = input.coreArchives
        val (status, detail, hint) = when {
            input.installPath.isBlank() -> Triple(
                CheckStatus.FAIL,
                "The install path in Settings is not a safe absolute path.",
                "Set Settings → Install path to a plain absolute path such as /data/local/andrax.",
            )
            input.coreMarker -> Triple(
                CheckStatus.PASS,
                "Core marker found at $path/${PortableCore.MARKER}.",
                "",
            )
            input.chrootShell -> Triple(
                CheckStatus.WARN,
                "A chroot shell is at $path/bin/sh. The install marker is missing.",
                "Open More → Install environment and tap Check install. The marker is $path/${PortableCore.MARKER}.",
            )
            archives.isNotEmpty() -> Triple(
                CheckStatus.WARN,
                "The core is not unpacked. Download has ${archives.joinToString(", ")}.",
                "Open More → Install environment, scan Download, and unpack the core in VictorSuite. Stay in that session until it finishes, then tap Check install.",
            )
            !input.rootPathsChecked && path.startsWith("/data/") -> Triple(
                CheckStatus.WARN,
                "Could not read $path. This app cannot see that directory without uid 0.",
                "Set Privilege mode to Auto and allow su, or Shizuku via Sui, then run Self-check again.",
            )
            else -> Triple(
                CheckStatus.FAIL,
                "No core marker at $path, and no .tar.xz.cpt archive in Download.",
                "Download the official ANDRAX-NG Portable package from SNAKE Security only. Unzip it and place the .tar.xz.cpt file in Download, then unpack it from Install environment.",
            )
        }
        if (input.liteActive && status != CheckStatus.PASS) {
            return CheckItem(
                "core",
                "ANDRAX-NG core",
                CheckStatus.OPTIONAL,
                "$detail Optional for Full mode.",
                "Lite mode does not need the ANDRAX-NG core. Unpack it only if you want Full-mode tools.",
            )
        }
        return CheckItem("core", "ANDRAX-NG core", status, detail, hint)
    }

    private fun toolbox(input: SelfCheckInput): CheckItem {
        val report = input.toolbox
        val busy = report.busybox?.let { "$it (${report.busyboxKind})" } ?: "not found"
        val toy = report.toybox ?: "not found"
        val vs = when {
            report.victorSuiteTar && report.victorSuiteXz -> "VictorSuite tar and xz are visible."
            report.victorSuiteTar -> "VictorSuite tar is visible. xz beside it was not."
            else -> "VictorSuite tar is not visible to this app. The unpack session checks it again."
        }
        val detail = "BusyBox: $busy. toybox: $toy. $vs VictorDrax does not bundle BusyBox."
        val (status, hint) = when {
            report.busybox != null -> CheckStatus.PASS to ""
            report.toybox != null -> CheckStatus.WARN to
                "toybox is on the device. It is not used to unpack xz archives. BusyBox was not found. Unpack still tries VictorSuite tar. Optional fallback: install osm0sis MagiskBusyBox from its project page."
            else -> CheckStatus.WARN to
                "BusyBox and toybox were not found. Unpack still tries VictorSuite tar. Optional fallback: install osm0sis MagiskBusyBox from its project page."
        }
        return CheckItem("toolbox", "BusyBox and toybox", status, detail, hint)
    }

    private fun module(input: SelfCheckInput): CheckItem {
        val version = input.moduleVersion?.let { " version $it" }.orEmpty()
        val helper = if (input.moduleHelper) "Helper victordrax-chroot: present." else "Helper victordrax-chroot: missing."
        val (status, detail, hint) = when {
            input.moduleProp && input.moduleId == DiagPaths.MODULE_ID && input.moduleHelper -> Triple(
                CheckStatus.PASS,
                "Root module installed (id ${DiagPaths.MODULE_ID}$version). $helper",
                "",
            )
            input.moduleProp && input.moduleId == DiagPaths.MODULE_ID -> Triple(
                CheckStatus.WARN,
                "module.prop says ${DiagPaths.MODULE_ID}$version. $helper",
                "The module marker is present and the helper is missing. Reinstall the module zip and reboot.",
            )
            input.moduleProp && input.moduleId != null -> Triple(
                CheckStatus.WARN,
                "A module.prop is at ${DiagPaths.MODULE_PROP} with id ${input.moduleId}. $helper",
                "Expected id ${DiagPaths.MODULE_ID}. Reinstall the VictorDrax root module.",
            )
            input.moduleProp -> Triple(
                CheckStatus.WARN,
                "module.prop is present and its id could not be read. $helper",
                "Run Self-check again with root or Shizuku (uid 0) so the marker file can be read.",
            )
            input.moduleHelper -> Triple(
                CheckStatus.WARN,
                "victordrax-chroot is present. module.prop was not found.",
                "Reinstall the root module so /data/adb/modules/victordrax/module.prop is in place, then reboot.",
            )
            else -> Triple(
                CheckStatus.WARN,
                "The optional root module is not installed.",
                "The app works without it. For this device test, flash victordrax-root-module from the CI artifact in Magisk, KernelSU, or APatch, then reboot.",
            )
        }
        if (input.liteActive && status != CheckStatus.PASS) {
            return CheckItem(
                "module",
                "Root module",
                CheckStatus.OPTIONAL,
                "$detail Optional for Full mode.",
                "The root module is optional. Lite mode does not use it.",
            )
        }
        return CheckItem("module", "Root module", status, detail, hint)
    }

    private fun storage(input: SelfCheckInput): CheckItem {
        if (input.captureDir.isBlank()) {
            return CheckItem(
                "storage",
                "Run output storage",
                CheckStatus.FAIL,
                "The capture folder in Settings is not a safe absolute path.",
                "Set Settings → Run output capture to a folder under /sdcard or /storage/emulated/0, such as /sdcard/VictorDrax/runs.",
            )
        }
        val shared = sharedStorage(input.captureDir)
        val readBit = when (input.readStorageGranted) {
            null -> "Storage permission: not required on this Android version."
            true -> "Storage permission: granted."
            false -> "Storage permission: not granted."
        }
        val detail = "Folder: ${input.captureDir}. Shared storage: ${if (shared) "yes" else "no"}. " +
            "This app can read it: ${if (input.captureReadable) "yes" else "no"}. " +
            "Folder exists: ${if (input.captureExists) "yes" else "no"}. $readBit " +
            "VictorSuite writes run logs only when the folder is on shared storage."
        val (status, hint) = when {
            !shared -> CheckStatus.FAIL to
                "That folder is outside shared storage, so VictorSuite cannot write run logs there. Use a path under /sdcard or /storage/emulated/0."
            input.captureReadable -> CheckStatus.PASS to ""
            input.readStorageGranted == false -> CheckStatus.WARN to
                "Allow storage access so this app can read logs VictorSuite writes. You can also use Findings → Import .log."
            !input.captureExists -> CheckStatus.WARN to
                "The folder is on shared storage, so both apps can use it, and it does not exist yet. The first captured run creates it. Until then, Import .log still works."
            else -> CheckStatus.WARN to
                "The folder is on shared storage, so VictorSuite can write it, and this app cannot read it yet. Use Findings → Import .log, or grant storage access on the installer screen."
        }
        return CheckItem("storage", "Run output storage", status, detail, hint)
    }

    private fun schedules(input: SelfCheckInput): CheckItem {
        val detail = "Notifications: ${if (input.notificationsGranted) "allowed" else "not allowed"}. " +
            "WorkManager: ${if (input.workManagerReady) "ready" else "not ready"}."
        val (status, hint) = when {
            !input.workManagerReady -> CheckStatus.FAIL to
                "WorkManager is not ready, so a schedule cannot be queued. Reopen the app. If this stays, reinstall the debug APK."
            !input.notificationsGranted -> CheckStatus.WARN to
                "Schedules can still run. Android will not show start and finish alerts until notifications are allowed."
            else -> CheckStatus.PASS to ""
        }
        return CheckItem("schedules", "Schedules", status, detail, hint)
    }

    private fun nmap(input: SelfCheckInput): CheckItem {
        val runner = when (input.activeBackend) {
            PrivilegeBackend.ROOT -> "root (su)"
            PrivilegeBackend.SHIZUKU -> "Shizuku"
            PrivilegeBackend.NONE -> "unprivileged"
        }
        val version = input.nmapChrootVersion ?: input.nmapVersion
        val where = when {
            input.nmapChrootVersion != null -> "in the chroot"
            input.nmapVersion != null -> "on the runner PATH"
            else -> null
        }
        val binary = if (input.nmapChrootBinary) "Chroot binary: present." else "Chroot binary: not found."
        val pathBit = input.nmapWhich?.let { " which: $it." }.orEmpty()
        val versionBit = if (version != null && where != null) " nmap $version $where." else ""
        val detail = "Runner: $runner.$versionBit $binary$pathBit This check uses which and nmap -V only."
        val (status, hint) = when {
            version != null -> CheckStatus.PASS to ""
            input.nmapChrootBinary -> CheckStatus.WARN to
                "The nmap binary is in the chroot and nmap -V did not return a version. Run Self-check again with uid 0, or open Packages and confirm nmap is installed."
            input.nmapWhich != null -> CheckStatus.WARN to
                "which found nmap and nmap -V did not return a version. Confirm the binary runs inside the ANDRAX-NG chroot."
            input.coreMarker -> CheckStatus.FAIL to
                "The core marker is present and nmap was not found in the chroot or on the runner PATH. Install nmap from Packages, or check the core install again."
            else -> CheckStatus.WARN to
                "nmap was not found. It ships inside the ANDRAX-NG core. Unpack the core, then run Self-check again."
        }
        if (input.liteActive && status != CheckStatus.PASS) {
            return CheckItem(
                "nmap",
                "nmap",
                CheckStatus.OPTIONAL,
                "$detail Optional for Full mode. Lite mode uses the built-in TCP connect scanner.",
                "Install nmap with the ANDRAX-NG core only if you want Full-mode scans. You can still import Nmap XML.",
            )
        }
        return CheckItem("nmap", "nmap", status, detail, hint)
    }

    private fun markdown(input: SelfCheckInput, checks: List<CheckItem>): String {
        val release = input.androidRelease.ifBlank { "unknown" }
        val sdk = if (input.sdk in 1..99) input.sdk.toString() else "unknown"
        val abis = if (input.abis.isEmpty()) "unknown" else input.abis.joinToString(", ")
        val app = input.appVersion.ifBlank { "unknown" }
        return header(input.deviceModel, release, sdk, abis, app) + body(checks)
    }

    private fun header(device: String, release: String, sdk: String, abis: String, app: String): String = buildString {
        appendLine("# VictorDrax self-check")
        appendLine()
        appendLine("Authorized testing only. These are local checks. No network scan was run.")
        appendLine("This report has the device model and versions. It has no engagement data and no secrets.")
        appendLine()
        appendLine("- Device: $device")
        appendLine("- Android: $release (API $sdk)")
        appendLine("- ABI: $abis")
        appendLine("- App: $app")
        appendLine()
        appendLine("ANDRAX by Weidsom Nascimento / The Cracker Technology. ANDRAX-NG by SNAKE Security.")
        appendLine("VictorDrax is Apache-2.0 and is not affiliated with SNAKE Security.")
        appendLine()
    }

    private fun body(checks: List<CheckItem>): String = buildString {
        val pass = checks.count { it.status == CheckStatus.PASS }
        val warn = checks.count { it.status == CheckStatus.WARN }
        val fail = checks.count { it.status == CheckStatus.FAIL }
        val optional = checks.count { it.status == CheckStatus.OPTIONAL }
        appendLine("$pass pass, $warn warn, $fail fail, $optional optional.")
        appendLine()
        for (item in checks) {
            appendLine("## ${item.title}")
            appendLine()
            appendLine("**${item.status.label}.** ${oneLine(item.detail)}")
            if (item.hint.isNotBlank()) {
                appendLine()
                appendLine(oneLine(item.hint))
            }
            appendLine()
        }
    }

    private fun oneLine(text: String): String =
        text.replace("|", "/").replace(Regex("[\\p{Cntrl}]"), " ").trim()
}
