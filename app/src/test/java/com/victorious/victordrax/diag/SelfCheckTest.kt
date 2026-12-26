package com.victorious.victordrax.diag

import com.victorious.victordrax.data.ShellResult
import com.victorious.victordrax.install.PortableCore
import com.victorious.victordrax.lite.OperatingMode
import com.victorious.victordrax.privilege.PrivilegeBackend
import com.victorious.victordrax.privilege.PrivilegeMode
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SelfCheckTest {
    @Test fun argvAllowListRejectsScansAndInjection() {
        assertTrue(DiagArgv.allowed(DiagArgv.which("nmap")))
        assertTrue(DiagArgv.allowed(DiagArgv.nmapVersion()))
        assertTrue(DiagArgv.allowed(DiagArgv.toyboxWhich("nmap")))
        assertTrue(DiagArgv.allowed(DiagArgv.busyboxWhich("busybox")))
        assertTrue(DiagArgv.allowed(DiagArgv.test("-e", "/data/local/andrax")))
        assertTrue(DiagArgv.allowed(DiagArgv.test("-r", "/sdcard/VictorDrax/runs")))
        assertTrue(DiagArgv.allowed(DiagArgv.chrootNmapVersion("/data/local/andrax", "/usr/bin/nmap")))
        assertTrue(DiagArgv.allowed(DiagArgv.chrootNmapVersion("/data/local/andrax", "/bin/nmap")))
        assertTrue(DiagArgv.allowed(DiagArgv.readModuleProp()))

        assertFalse(DiagArgv.allowed(listOf("nmap", "-sV", "10.0.0.1")))
        assertFalse(DiagArgv.allowed(listOf("nmap", "-sS", "192.168.1.1")))
        assertFalse(DiagArgv.allowed(listOf("nmap", "127.0.0.1")))
        assertFalse(DiagArgv.allowed(listOf("nmap", "--version")))
        assertFalse(DiagArgv.allowed(listOf("nmap", "-V", "scanme.nmap.org")))
        assertFalse(DiagArgv.allowed(DiagArgv.test("-e", "/tmp/x;id")))
        assertFalse(DiagArgv.allowed(DiagArgv.test("-e", "relative")))
        assertFalse(DiagArgv.allowed(DiagArgv.chrootNmapVersion("/data/local/andrax;id", "/usr/bin/nmap")))
        assertFalse(DiagArgv.allowed(listOf("chroot", "/data/local/andrax", "/usr/bin/nmap", "-sV")))
        assertFalse(DiagArgv.allowed(listOf("cat", "/etc/passwd")))
        assertFalse(DiagArgv.allowed(listOf("rm", "-rf", "/")))
        assertFalse(DiagArgv.allowed(emptyList()))
    }

    @Test fun parsersKeepOnlyAPathOrAVersionToken() {
        assertEquals("/usr/bin/nmap", DiagParse.whichPath("not found\n/usr/bin/nmap\n"))
        assertEquals("/data/local/andrax/usr/bin/nmap", DiagParse.whichPath("  /data/local/andrax/usr/bin/nmap  \n"))
        assertNull(DiagParse.whichPath(""))
        assertNull(DiagParse.whichPath("nmap not found\n"))
        assertNull(DiagParse.whichPath("/tmp/nmap;id\n"))
        assertNull(DiagParse.whichPath("/home/someone/nmap\n"))

        assertEquals("7.94", DiagParse.nmapVersion("Nmap version 7.94 ( https://nmap.org )\npassword=hunter2\n"))
        assertEquals("7.95SVN", DiagParse.nmapVersion("Starting\nNmap version 7.95SVN\n"))
        assertNull(DiagParse.nmapVersion("password=hunter2"))
        assertNull(DiagParse.nmapVersion(""))

        val prop = DiagParse.moduleProp(
            """
            # comment
            id=victordrax
            name=VictorDrax Root Module
            version=v0.1.0
            password=hunter2
            description=helper
            """.trimIndent(),
        )
        assertEquals("victordrax", prop.id)
        assertEquals("v0.1.0", prop.version)
        assertNull(DiagParse.moduleProp("id=Not A Module\nversion=v0.1.0;rm").id)
        assertNull(DiagParse.moduleProp("version=v0.1.0;rm").version)
        assertTrue(DiagParse.fileExists(0))
        assertFalse(DiagParse.fileExists(1))
    }

    @Test fun readyPhonePassesEveryCheck() {
        val report = SelfCheck.evaluate(ready())
        assertEquals(9, report.checks.size)
        report.checks.forEach { assertEquals(it.id, CheckStatus.PASS, it.status) }
        assertEquals(9, report.passCount)
        assertEquals(0, report.failCount)
        assertTrue(report.markdown.contains("Google Pixel 7"))
        assertTrue(report.markdown.contains("Android: 14 (API 34)"))
        assertTrue(report.markdown.contains("0.2.0"))
        assertTrue(report.markdown.contains("7.94"))
        assertTrue(report.markdown.contains("Magisk built-in"))
        assertTrue(report.markdown.contains("SNAKE Security"))
        assertTrue(report.markdown.contains("Authorized testing only"))
        assertFalse(report.markdown.contains("content://"))
    }

    @Test fun liteModeMarksFullStackOptionalAndLooksReady() {
        val lite = SelfCheck.evaluate(
            SelfCheckInput(
                sdk = 34,
                androidRelease = "14",
                abis = listOf("arm64-v8a"),
                deviceModel = "Pixel Lite",
                appVersion = "0.2.0",
                privilegeMode = PrivilegeMode.AUTO,
                operatingMode = OperatingMode.AUTO,
                liteActive = true,
                notificationsGranted = true,
                workManagerReady = true,
                captureDir = "/sdcard/VictorDrax/runs",
                captureExists = true,
                captureReadable = true,
            ),
        )
        assertEquals(CheckStatus.PASS, status(lite, "lite"))
        assertTrue(detail(lite, "lite").contains("Lite Mode (No-Root)"))
        assertEquals(CheckStatus.OPTIONAL, status(lite, "privilege"))
        assertEquals(CheckStatus.OPTIONAL, status(lite, "victorsuite"))
        assertEquals(CheckStatus.OPTIONAL, status(lite, "core"))
        assertEquals(CheckStatus.OPTIONAL, status(lite, "module"))
        assertEquals(CheckStatus.OPTIONAL, status(lite, "nmap"))
        assertEquals(0, lite.failCount)
        assertTrue(lite.liteReady)
        assertTrue(lite.markdown.contains("Lite mode ready"))
        assertTrue(hint(lite, "privilege").contains("Lite mode"))
    }

    @Test fun emptyDeviceFailsClosed() {
        val report = SelfCheck.evaluate(SelfCheckInput())
        assertEquals(CheckStatus.FAIL, status(report, "android"))
        assertEquals(CheckStatus.FAIL, status(report, "privilege"))
        assertEquals(CheckStatus.FAIL, status(report, "victorsuite"))
        assertEquals(CheckStatus.WARN, status(report, "core"))
        assertEquals(CheckStatus.WARN, status(report, "toolbox"))
        assertEquals(CheckStatus.WARN, status(report, "module"))
        assertEquals(CheckStatus.WARN, status(report, "storage"))
        assertEquals(CheckStatus.FAIL, status(report, "schedules"))
        assertEquals(CheckStatus.WARN, status(report, "nmap"))
        assertTrue(detail(report, "core").contains("uid 0"))
    }

    @Test fun privilegeStatusFollowsWhatIsActuallyAvailable() {
        assertEquals(CheckStatus.PASS, status(SelfCheck.evaluate(ready()), "privilege"))
        assertEquals(
            CheckStatus.PASS,
            status(SelfCheck.evaluate(ready().copy(suPresent = false, shizukuGranted = true, shizukuUid = 0, shizukuLabel = "Granted", activeBackend = PrivilegeBackend.SHIZUKU)), "privilege"),
        )
        val adb = SelfCheck.evaluate(ready().copy(
            suPresent = false, shizukuGranted = true, shizukuUid = 2000, shizukuLabel = "Granted",
            activeBackend = PrivilegeBackend.SHIZUKU, canChroot = false,
        ))
        assertEquals(CheckStatus.WARN, status(adb, "privilege"))
        assertTrue(hint(adb, "privilege").contains("uid 0"))

        val none = SelfCheck.evaluate(ready().copy(privilegeMode = PrivilegeMode.NONE, activeBackend = PrivilegeBackend.NONE, canChroot = false))
        assertEquals(CheckStatus.WARN, status(none, "privilege"))
        assertTrue(hint(none, "privilege").contains("Auto"))

        val noRoot = SelfCheck.evaluate(ready().copy(
            suPresent = false, activeBackend = PrivilegeBackend.NONE, canChroot = false, shizukuLabel = "Not installed",
        ))
        assertEquals(CheckStatus.FAIL, status(noRoot, "privilege"))

        val shizukuStopped = SelfCheck.evaluate(ready().copy(
            suPresent = false, shizukuLabel = "Installed, not running", activeBackend = PrivilegeBackend.NONE, canChroot = false,
        ))
        assertEquals(CheckStatus.WARN, status(shizukuStopped, "privilege"))
    }

    @Test fun victorSuiteNeedsInstallAndPermission() {
        val missing = SelfCheck.evaluate(ready().copy(victorSuiteInstalled = false, runCommandGranted = false, victorSuiteVersion = null))
        assertEquals(CheckStatus.FAIL, status(missing, "victorsuite"))
        val ungranted = SelfCheck.evaluate(ready().copy(runCommandGranted = false))
        assertEquals(CheckStatus.WARN, status(ungranted, "victorsuite"))
        assertTrue(detail(ungranted, "victorsuite").contains("0.9.1"))
        assertTrue(hint(ungranted, "victorsuite").contains("RUN_COMMAND"))
    }

    @Test fun coreMarkerArchiveAndHiddenPath() {
        assertEquals(CheckStatus.PASS, status(SelfCheck.evaluate(ready()), "core"))
        val archive = SelfCheck.evaluate(ready().copy(coreMarker = false, chrootShell = false, coreArchives = listOf("andrax-ng-core.tar.xz.cpt")))
        assertEquals(CheckStatus.WARN, status(archive, "core"))
        assertTrue(detail(archive, "core").contains("andrax-ng-core.tar.xz.cpt"))
        assertTrue(hint(archive, "core").contains("Install environment"))

        val missing = SelfCheck.evaluate(ready().copy(coreMarker = false, chrootShell = false, rootPathsChecked = true, coreArchives = emptyList()))
        assertEquals(CheckStatus.FAIL, status(missing, "core"))
        assertTrue(hint(missing, "core").contains("SNAKE Security"))

        val hidden = SelfCheck.evaluate(ready().copy(coreMarker = false, chrootShell = false, rootPathsChecked = false))
        assertEquals(CheckStatus.WARN, status(hidden, "core"))

        val shellOnly = SelfCheck.evaluate(ready().copy(coreMarker = false, chrootShell = true))
        assertEquals(CheckStatus.WARN, status(shellOnly, "core"))
        assertTrue(hint(shellOnly, "core").contains("Check install"))
    }

    @Test fun toolboxReusesBusyBoxClassification() {
        val magisk = SelfCheck.evaluate(ready())
        assertEquals(CheckStatus.PASS, status(magisk, "toolbox"))
        assertTrue(detail(magisk, "toolbox").contains("/data/adb/magisk/busybox"))
        assertTrue(detail(magisk, "toolbox").contains("Magisk built-in"))

        val module = PortableCore.classify(setOf("/data/adb/modules/busybox-ndk/system/xbin/busybox"))
        assertEquals("Magisk module", module.busyboxKind)
        assertEquals(CheckStatus.PASS, status(SelfCheck.evaluate(ready().copy(toolbox = module)), "toolbox"))

        val toy = SelfCheck.evaluate(ready().copy(toolbox = PortableCore.classify(setOf("/system/bin/toybox"))))
        assertEquals(CheckStatus.WARN, status(toy, "toolbox"))
        assertTrue(hint(toy, "toolbox").contains("toybox"))
        assertTrue(hint(toy, "toolbox").contains("MagiskBusyBox"))

        val none = SelfCheck.evaluate(ready().copy(toolbox = PortableCore.classify(emptySet())))
        assertEquals(CheckStatus.WARN, status(none, "toolbox"))
    }

    @Test fun rootModuleMarker() {
        assertEquals(CheckStatus.PASS, status(SelfCheck.evaluate(ready()), "module"))
        val absent = SelfCheck.evaluate(ready().copy(moduleProp = false, moduleId = null, moduleVersion = null, moduleHelper = false))
        assertEquals(CheckStatus.WARN, status(absent, "module"))
        assertTrue(hint(absent, "module").contains("victordrax-root-module"))
        val wrong = SelfCheck.evaluate(ready().copy(moduleId = "other"))
        assertEquals(CheckStatus.WARN, status(wrong, "module"))
        val noHelper = SelfCheck.evaluate(ready().copy(moduleHelper = false))
        assertEquals(CheckStatus.WARN, status(noHelper, "module"))
    }

    @Test fun storageCoversBothAppsAndDropsUnsafePaths() {
        assertEquals(CheckStatus.PASS, status(SelfCheck.evaluate(ready()), "storage"))
        assertTrue(detail(SelfCheck.evaluate(ready()), "storage").contains("Shared storage: yes"))
        assertTrue(SelfCheck.sharedStorage("/sdcard/VictorDrax/runs"))
        assertTrue(SelfCheck.sharedStorage("/storage/emulated/0/Download"))
        assertFalse(SelfCheck.sharedStorage("/data/local/andrax"))

        val privateDir = SelfCheck.evaluate(ready().copy(captureDir = "/data/data/com.victorious.victordrax/files"))
        assertEquals(CheckStatus.FAIL, status(privateDir, "storage"))
        assertTrue(hint(privateDir, "storage").contains("shared storage"))

        val missingFolder = SelfCheck.evaluate(ready().copy(captureExists = false, captureReadable = false))
        assertEquals(CheckStatus.WARN, status(missingFolder, "storage"))

        val denied = SelfCheck.evaluate(ready().copy(captureReadable = false, captureExists = true, readStorageGranted = false))
        assertEquals(CheckStatus.WARN, status(denied, "storage"))
        assertTrue(hint(denied, "storage").contains("Import .log"))

        val leaked = SelfCheck.evaluate(ready().copy(captureDir = "/sdcard/VictorDrax/runs;token=abc"))
        assertEquals(CheckStatus.FAIL, status(leaked, "storage"))
        assertFalse(leaked.markdown.contains("token="))
        assertFalse(detail(leaked, "storage").contains("token="))
    }

    @Test fun schedulesNeedWorkManagerAndPreferNotifications() {
        assertEquals(CheckStatus.PASS, status(SelfCheck.evaluate(ready()), "schedules"))
        val quiet = SelfCheck.evaluate(ready().copy(notificationsGranted = false))
        assertEquals(CheckStatus.WARN, status(quiet, "schedules"))
        val dead = SelfCheck.evaluate(ready().copy(workManagerReady = false, notificationsGranted = true))
        assertEquals(CheckStatus.FAIL, status(dead, "schedules"))
    }

    @Test fun nmapStatusUsesVersionNotATarget() {
        val pass = SelfCheck.evaluate(ready())
        assertEquals(CheckStatus.PASS, status(pass, "nmap"))
        assertTrue(detail(pass, "nmap").contains("root (su)"))
        assertTrue(detail(pass, "nmap").contains("nmap -V"))
        assertFalse(detail(pass, "nmap").contains("-sV"))

        val host = SelfCheck.evaluate(ready().copy(nmapChrootVersion = null, nmapChrootBinary = false, nmapVersion = "7.80", nmapWhich = "/usr/bin/nmap"))
        assertEquals(CheckStatus.PASS, status(host, "nmap"))

        val coreMissingNmap = SelfCheck.evaluate(ready().copy(nmapChrootVersion = null, nmapChrootBinary = false, nmapVersion = null, nmapWhich = null))
        assertEquals(CheckStatus.FAIL, status(coreMissingNmap, "nmap"))

        val notInstalled = SelfCheck.evaluate(ready().copy(
            coreMarker = false, nmapChrootVersion = null, nmapChrootBinary = false, nmapVersion = null, nmapWhich = null,
        ))
        assertEquals(CheckStatus.WARN, status(notInstalled, "nmap"))

        val dumped = SelfCheck.evaluate(ready().copy(nmapChrootVersion = "7.94 ( https://nmap.org )\npassword=hunter2"))
        assertEquals(CheckStatus.WARN, status(dumped, "nmap"))
        assertFalse(dumped.markdown.contains("hunter2"))
        assertFalse(dumped.markdown.contains("nmap.org"))
    }

    @Test fun abiWarnsWhenTheModuleCannotInstall() {
        assertEquals(CheckStatus.WARN, status(SelfCheck.evaluate(ready().copy(abis = listOf("armeabi-v7a"))), "android"))
        assertEquals(CheckStatus.PASS, status(SelfCheck.evaluate(ready().copy(abis = listOf("x86_64"))), "android"))
        assertEquals(CheckStatus.FAIL, status(SelfCheck.evaluate(ready().copy(sdk = 25)), "android"))
    }

    @Test fun reportDropsSecretsAndKeepsModelAndVersions() {
        val nasty = ready().copy(
            deviceModel = "Pixel\npassword=hunter2",
            appVersion = "0.2.0;curl",
            victorSuiteVersion = "0.9;rm",
            shizukuLabel = "Granted password=hunter2",
            coreMarker = false,
            chrootShell = false,
            rootPathsChecked = true,
            coreArchives = listOf("../etc/passwd", "core.tar.xz.cpt;id", "andrax.tar.xz.cpt"),
            nmapWhich = "/usr/bin/nmap;id",
            moduleVersion = "v0.1.0 token=abc",
        )
        val report = SelfCheck.evaluate(nasty)
        assertFalse(report.markdown.contains("hunter2"))
        assertFalse(report.markdown.contains("token="))
        assertFalse(report.markdown.contains("curl"))
        assertFalse(report.markdown.contains("../etc"))
        assertFalse(report.markdown.contains(";id"))
        assertTrue(report.markdown.contains("Pixel"))
        assertTrue(report.markdown.contains("andrax.tar.xz.cpt"))
        assertTrue(report.checks.none { it.detail.contains("hunter2") || it.hint.contains("hunter2") })
    }

    @Test fun errorReportNamesTheExceptionClassOnly() {
        val report = SelfCheck.errorReport("IllegalStateException: /data/user/0/secret")
        assertEquals(CheckStatus.FAIL, report.checks.single().status)
        assertTrue(report.checks.single().detail.contains("(error)"))
        assertFalse(report.markdown.contains("/data/user"))
        assertFalse(report.markdown.contains("0/secret"))
    }

    @Test fun probeWithAFakeShellParsesVersionAndNeverScans() = runBlocking {
        val install = "/data/local/andrax"
        val shell = FakeDiagShell { argv ->
            when (argv) {
                DiagArgv.test("-e", "$install/usr/bin/nmap") -> ShellResult(0, "")
                DiagArgv.test("-e", DiagPaths.MODULE_PROP) -> ShellResult(0, "")
                DiagArgv.readModuleProp() -> ShellResult(0, "id=victordrax\nversion=v0.1.0\npassword=hunter2\n")
                DiagArgv.which("nmap") -> ShellResult(1, "not found")
                DiagArgv.toyboxWhich("nmap") -> ShellResult(1, "")
                DiagArgv.chrootNmapVersion(install, "/usr/bin/nmap") ->
                    ShellResult(0, "Nmap version 7.94 ( https://nmap.org )\npassword=hunter2\n")
                else -> ShellResult(1, "")
            }
        }
        val result = DiagProbe.run(shell, DiagProbe.Request(install, PortableCore.MARKER, canChroot = true))
        assertTrue(shell.calls.isNotEmpty())
        assertTrue(shell.calls.all { DiagArgv.allowed(it) })
        assertTrue(shell.calls.contains(DiagArgv.test("-e", "/data/adb/magisk/busybox")))
        assertTrue(shell.calls.contains(DiagArgv.test("-e", "/system/bin/toybox")))
        assertFalse(shell.calls.contains(DiagArgv.nmapVersion()))
        assertTrue(shell.calls.none { it.any { arg -> arg.contains("-sV") || arg.contains("-sS") || arg.contains("10.") } })
        assertEquals("7.94", result.nmapChrootVersion)
        assertNull(result.nmapVersion)
        assertTrue(result.shellResponded)
        val parsed = DiagParse.moduleProp(result.modulePropText!!)
        val report = SelfCheck.evaluate(ready().copy(moduleId = parsed.id, moduleVersion = parsed.version, nmapChrootVersion = result.nmapChrootVersion))
        assertEquals("victordrax", parsed.id)
        assertEquals("v0.1.0", parsed.version)
        assertFalse(report.markdown.contains("hunter2"))
        assertFalse(report.markdown.contains("nmap.org"))
        assertTrue(report.markdown.contains("7.94"))
    }

    @Test fun probeSkipsUnsafeInstallPathsAndChrootWhenUnprivileged() = runBlocking {
        val shell = FakeDiagShell { ShellResult(1, "") }
        val bad = "/data/local/andrax;id"
        DiagProbe.run(shell, DiagProbe.Request(bad, PortableCore.MARKER, canChroot = true))
        assertTrue(shell.calls.none { it.any { arg -> arg.contains(";") || arg.contains("id") } })
        assertTrue(shell.calls.none { it.firstOrNull() == "chroot" })
        assertTrue(shell.calls.all { DiagArgv.allowed(it) })

        val plain = FakeDiagShell { argv ->
            if (argv == DiagArgv.which("nmap")) ShellResult(0, "/usr/bin/nmap\n") else ShellResult(1, "")
        }
        val host = DiagProbe.run(plain, DiagProbe.Request("/data/local/andrax", PortableCore.MARKER, canChroot = false))
        assertEquals("/usr/bin/nmap", host.nmapWhich)
        assertNull(host.nmapVersion)
        assertTrue(plain.calls.contains(DiagArgv.nmapVersion()))
        assertTrue(plain.calls.none { it.firstOrNull() == "chroot" })
    }

    private class FakeDiagShell(private val reply: (List<String>) -> ShellResult) : DiagShell {
        val calls = mutableListOf<List<String>>()
        override suspend fun exec(argv: List<String>): ShellResult {
            calls += argv
            return reply(argv)
        }
    }

    private fun ready() = SelfCheckInput(
        sdk = 34,
        androidRelease = "14",
        abis = listOf("arm64-v8a", "armeabi-v7a"),
        deviceModel = "Google Pixel 7",
        appVersion = "0.2.0",
        privilegeMode = PrivilegeMode.AUTO,
        suPresent = true,
        shizukuLabel = "Not installed",
        activeBackend = PrivilegeBackend.ROOT,
        canChroot = true,
        victorSuiteInstalled = true,
        victorSuiteVersion = "0.9.1",
        runCommandGranted = true,
        installPath = "/data/local/andrax",
        coreMarker = true,
        chrootShell = true,
        rootPathsChecked = true,
        toolbox = PortableCore.classify(setOf("/data/adb/magisk/busybox", "/system/bin/toybox")),
        moduleProp = true,
        moduleId = "victordrax",
        moduleVersion = "v0.1.0",
        moduleHelper = true,
        captureDir = "/sdcard/VictorDrax/runs",
        captureExists = true,
        captureReadable = true,
        notificationsGranted = true,
        workManagerReady = true,
        nmapChrootBinary = true,
        nmapChrootVersion = "7.94",
    )

    private fun status(report: SelfCheckReport, id: String) = report.checks.first { it.id == id }.status
    private fun detail(report: SelfCheckReport, id: String) = report.checks.first { it.id == id }.detail
    private fun hint(report: SelfCheckReport, id: String) = report.checks.first { it.id == id }.hint
}
