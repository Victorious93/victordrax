package com.victorious.victordrax.install

import com.victorious.victordrax.data.Validation
import com.victorious.victordrax.privilege.PrivilegeBackend
import com.victorious.victordrax.terminal.TerminalRequest
import com.victorious.victordrax.terminal.VictorSuiteLauncher

/**
 * ANDRAX-NG Portable core install: locate a user-supplied `*.tar.xz.cpt` and build the
 * VictorSuite unpack script. No core archive and no BusyBox binary live in this repo.
 *
 * Unpack prefers VictorSuite's own tar and xz. BusyBox already on the device is only a
 * fallback inside that script. toybox is reported, not used: its tar does not extract xz.
 */
object PortableCore {
    const val CORE_SUFFIX = ".tar.xz.cpt"
    const val MARKER = ".victorious_installed"
    const val VICTOR_SUITE_BIN = "/data/data/com.termux/files/usr/bin"
    const val VICTOR_SUITE_TAR = "$VICTOR_SUITE_BIN/tar"
    const val VICTOR_SUITE_XZ = "$VICTOR_SUITE_BIN/xz"
    const val INSTALL_DOCS = "https://andraxsnakesecurity.github.io/andrax-documentation/install-and-update"
    const val OFFICIAL_SITE = "https://snakesecurity.org/"
    const val BASE_FILES = "https://github.com/snakesec/andrax-base-files"
    /** osm0sis android-busybox-ndk, the MagiskBusyBox module source. Link only. */
    const val MAGISK_BUSYBOX = "https://github.com/osm0sis/android-busybox-ndk"

    val BUSYBOX_CANDIDATES = listOf(
        "/data/adb/magisk/busybox",
        "/data/adb/modules/busybox-ndk/system/xbin/busybox",
        "/data/adb/modules/busybox-ndk/system/bin/busybox",
        "/system/xbin/busybox",
        "/system/bin/busybox",
    )

    /** Paths [com.victorious.victordrax.install.ToolboxProbe] and self-check both stat. */
    val TOOLBOX_PATHS = BUSYBOX_CANDIDATES + listOf(
        "/system/bin/toybox",
        "/system/bin/tar",
        VICTOR_SUITE_TAR,
        VICTOR_SUITE_XZ,
    )
    val DOWNLOAD_DIRS = listOf("/storage/emulated/0/Download", "/sdcard/Download")

    const val MISSING =
        "No ANDRAX-NG core file (*.tar.xz.cpt) was found in Download/. Download the official " +
            "Portable package from SNAKE Security only, unzip it, and place the core file in the phone " +
            "Download folder. If scoped storage hides Download, use Choose core file."

    const val NO_EXTRACTOR =
        "No xz-capable tar found. VictorSuite tar is missing and no BusyBox binary was found. " +
            "toybox is not used for xz archives. Optional fallback: install osm0sis MagiskBusyBox " +
            "from its project page. This app does not bundle BusyBox."

    const val UNRESOLVED_PICK =
        "Could not resolve a filesystem path for that file. VictorSuite needs a real path. " +
            "Place the *.tar.xz.cpt in Download/ and scan again."

    data class Report(
        val busybox: String?,
        val busyboxKind: String?,
        val toybox: String?,
        val systemTar: String?,
        val victorSuiteTar: Boolean,
        val victorSuiteXz: Boolean,
    )

    sealed interface CoreChoice {
        data object Missing : CoreChoice
        data class One(val path: String) : CoreChoice
        data class Several(val paths: List<String>) : CoreChoice
    }

    sealed interface Prepare {
        data class Ready(val request: TerminalRequest) : Prepare
        data class Blocked(val reason: String) : Prepare
    }

    private val CORE_NAME = Regex("^[A-Za-z0-9._-]+\\.tar\\.xz\\.cpt$", RegexOption.IGNORE_CASE)

    /** Basename only. Same character set as a safe path segment, and longer than the suffix. */
    fun isCoreFileName(name: String): Boolean = CORE_NAME.matches(name) && name.length > CORE_SUFFIX.length

    fun isSafeCorePath(path: String): Boolean {
        if (!Validation.isSafePath(path) || !path.lowercase().endsWith(CORE_SUFFIX)) return false
        val parts = path.split('/')
        if (parts.size < 2 || parts.drop(1).any { it.isEmpty() }) return false
        return isCoreFileName(parts.last())
    }

    /** `primary:Download/name.tar.xz.cpt` or `raw:/absolute/name.tar.xz.cpt` from SAF. */
    fun fromDocumentId(docId: String): String? {
        val id = docId.trim()
        val path = when {
            id.startsWith("primary:") -> "/storage/emulated/0/" + id.removePrefix("primary:")
            id.startsWith("raw:") -> id.removePrefix("raw:")
            else -> return null
        }
        return path.takeIf { isSafeCorePath(it) }
    }

    fun joinDownload(dir: String, name: String): String? {
        if (!Validation.isSafePath(dir) || !isCoreFileName(name)) return null
        return "$dir/$name".takeIf { isSafeCorePath(it) }
    }

    fun choose(paths: List<String>): CoreChoice {
        val safe = paths.map { it.trim() }.filter { isSafeCorePath(it) }.distinct().sorted()
        return when (safe.size) {
            0 -> CoreChoice.Missing
            1 -> CoreChoice.One(safe[0])
            else -> CoreChoice.Several(safe)
        }
    }

    fun scanDirs(
        dirs: List<String> = DOWNLOAD_DIRS,
        listNames: (String) -> List<String>?,
        isFile: (String) -> Boolean,
    ): List<String> {
        val out = LinkedHashSet<String>()
        for (dir in dirs) {
            if (!Validation.isSafePath(dir)) continue
            val names = listNames(dir) ?: continue
            for (name in names) {
                val path = joinDownload(dir, name) ?: continue
                if (isFile(path)) out += path
            }
        }
        return out.sorted()
    }

    fun classify(existing: Set<String>): Report {
        val bb = BUSYBOX_CANDIDATES.firstOrNull { it in existing }
        return Report(
            busybox = bb,
            busyboxKind = bb?.let { busyboxKind(it) },
            toybox = "/system/bin/toybox".takeIf { it in existing },
            systemTar = "/system/bin/tar".takeIf { it in existing },
            victorSuiteTar = VICTOR_SUITE_TAR in existing,
            victorSuiteXz = VICTOR_SUITE_XZ in existing,
        )
    }

    fun busyboxKind(path: String): String = when {
        path.contains("/busybox-ndk/") -> "Magisk module"
        path.startsWith("/data/adb/magisk/") -> "Magisk built-in"
        else -> "system"
    }

    fun describe(report: Report, victorSuiteInstalled: Boolean): List<String> = buildList {
        add(if (victorSuiteInstalled) "VictorSuite: installed" else "VictorSuite: not installed")
        add(
            when {
                report.victorSuiteTar && report.victorSuiteXz -> "VictorSuite tar/xz: present"
                report.victorSuiteTar -> "VictorSuite tar: present; xz: not found beside it"
                victorSuiteInstalled ->
                    "VictorSuite tar/xz: not visible to this app. The unpack session checks them."
                else -> "VictorSuite tar/xz: unavailable"
            },
        )
        add(report.busybox?.let { "BusyBox: $it (${report.busyboxKind})" } ?: "BusyBox: not found")
        add(
            report.toybox?.let { "toybox: $it (status only; not used to unpack xz)" }
                ?: "toybox: not found",
        )
        add(report.systemTar?.let { "system tar: $it" } ?: "system tar: not found")
        add("Unpack uses VictorSuite tar/xz. BusyBox on the device is only a fallback. Nothing is bundled.")
    }

    fun blockReason(corePath: String?, installPath: String, backend: PrivilegeBackend, canChroot: Boolean): String? =
        when {
            corePath.isNullOrBlank() -> MISSING
            !isSafeCorePath(corePath) -> "That core path is not a safe *.tar.xz.cpt file."
            !Validation.isSafePath(installPath) ->
                "Install path contains unsupported characters. Change it in Settings."
            backend == PrivilegeBackend.NONE ->
                "Unpack needs uid 0. Set Privilege mode to Auto or Root and grant su, or use Shizuku via Sui."
            !canChroot && backend == PrivilegeBackend.SHIZUKU -> VictorSuiteLauncher.ADB_SHIZUKU_NO_CHROOT
            !canChroot -> "Unpack needs uid 0 (root su, or Shizuku via Sui)."
            else -> null
        }

    fun markerCommand(installPath: String): String {
        require(Validation.isSafePath(installPath)) { "install path rejected" }
        return "test -f $installPath/$MARKER && echo installed"
    }

    /** Host-side unpack script (no chroot). One line, quote-safe, exits before writing the marker on failure. */
    fun unpackInner(corePath: String, installPath: String): String {
        require(isSafeCorePath(corePath)) { "core path rejected" }
        require(Validation.isSafePath(installPath)) { "install path rejected" }
        val coreQ = q(corePath)
        val destQ = q(installPath)
        val tarQ = q(VICTOR_SUITE_TAR)
        val pathQ = q("$VICTOR_SUITE_BIN:/system/bin:/system/xbin")
        val markerQ = q("$installPath/$MARKER")
        val extract = buildString {
            append("if [ -x $tarQ ]; then $tarQ -xJvpf $coreQ -C $destQ || exit 4; ")
            for (bb in BUSYBOX_CANDIDATES) {
                val b = q(bb)
                append("elif [ -x $b ]; then $b tar -xJvpf $coreQ -C $destQ || exit 4; ")
            }
            append("else echo ${q(NO_EXTRACTOR)}; exit 3; fi")
        }
        return "echo ${q("Unpacking ANDRAX-NG core. Stay in this session. This can take up to an hour.")}; " +
            "if [ ! -f $coreQ ]; then echo ${q("Core file not found: $corePath")}; exit 1; fi; " +
            "export PATH=$pathQ; mkdir -p $destQ || exit 4; $extract; " +
            "touch $markerQ; echo ${q("ANDRAX-NG core installed.")}"
    }

    fun request(corePath: String, installPath: String, backend: PrivilegeBackend, canChroot: Boolean): TerminalRequest {
        require(backend != PrivilegeBackend.NONE && canChroot) { "uid 0 required" }
        val elevated = VictorSuiteLauncher.elevate(backend, unpackInner(corePath, installPath))
        return TerminalRequest(
            command = null,
            title = "ANDRAX-NG core",
            chroot = false,
            chrootPath = installPath,
            argv = listOf("bash", "-c", elevated),
            backend = PrivilegeBackend.NONE,
            canChroot = true,
        )
    }

    fun prepare(corePath: String?, installPath: String, backend: PrivilegeBackend, canChroot: Boolean): Prepare {
        val path = corePath
        val reason = blockReason(path, installPath, backend, canChroot)
        return when {
            reason != null -> Prepare.Blocked(reason)
            path == null -> Prepare.Blocked(MISSING)
            else -> Prepare.Ready(request(path, installPath, backend, canChroot))
        }
    }

    private fun q(s: String) = VictorSuiteLauncher.shQuote(s)
}
