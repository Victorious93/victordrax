package com.victorious.victordrax.diag

import com.victorious.victordrax.data.Validation

/**
 * The only commands self-check may run.
 * Each one is a version flag, `which`, `test`, or a read of the root-module marker.
 * Nothing here takes a scan target, mounts a filesystem, or writes a file.
 */
object DiagArgv {
    private val WHICH_NAMES = setOf("nmap", "busybox", "toybox", "su")
    private val TEST_FLAGS = setOf("-e", "-f", "-d", "-r", "-w", "-x")
    private val CHROOT_NMAP = setOf("/usr/bin/nmap", "/bin/nmap")

    fun which(name: String): List<String> = listOf("which", name)
    fun toyboxWhich(name: String): List<String> = listOf("toybox", "which", name)
    fun busyboxWhich(name: String): List<String> = listOf("busybox", "which", name)
    fun nmapVersion(): List<String> = listOf("nmap", "-V")
    fun test(flag: String, path: String): List<String> = listOf("test", flag, path)
    fun chrootNmapVersion(installPath: String, binary: String): List<String> =
        listOf("chroot", installPath, binary, "-V")
    fun readModuleProp(): List<String> = listOf("cat", DiagPaths.MODULE_PROP)

    fun allowed(argv: List<String>): Boolean = when (argv.size) {
        2 -> (argv[0] == "which" && argv[1] in WHICH_NAMES) ||
            (argv[0] == "nmap" && argv[1] == "-V") ||
            (argv[0] == "cat" && argv[1] == DiagPaths.MODULE_PROP)
        3 -> (argv[0] == "toybox" && argv[1] == "which" && argv[2] in WHICH_NAMES) ||
            (argv[0] == "busybox" && argv[1] == "which" && argv[2] in WHICH_NAMES) ||
            (argv[0] == "test" && argv[1] in TEST_FLAGS && Validation.isSafePath(argv[2]))
        4 -> argv[0] == "chroot" &&
            Validation.isSafePath(argv[1]) &&
            argv[2] in CHROOT_NMAP &&
            argv[3] == "-V"
        else -> false
    }
}

/** Fixed locations. Install-path children are added only when the path is safe. */
object DiagPaths {
    const val MODULE_DIR = "/data/adb/modules/victordrax"
    const val MODULE_PROP = "$MODULE_DIR/module.prop"
    const val MODULE_HELPER = "$MODULE_DIR/system/bin/victordrax-chroot"
    const val MODULE_ID = "victordrax"

    fun underInstall(installPath: String, marker: String): List<String> {
        if (!Validation.isSafePath(installPath)) return emptyList()
        return listOf(
            "$installPath/$marker",
            "$installPath/bin/sh",
            "$installPath/usr/bin/nmap",
            "$installPath/bin/nmap",
        ).filter { Validation.isSafePath(it) }
    }
}
