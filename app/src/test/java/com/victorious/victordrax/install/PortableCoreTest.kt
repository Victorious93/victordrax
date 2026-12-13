package com.victorious.victordrax.install

import com.victorious.victordrax.privilege.PrivilegeBackend
import com.victorious.victordrax.terminal.VictorSuiteLauncher
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PortableCoreTest {
    private val core = "/storage/emulated/0/Download/andrax-ng-core.tar.xz.cpt"
    private val dest = "/data/local/andrax"

    @Test fun coreNames() {
        assertTrue(PortableCore.isCoreFileName("andrax-ng-core.tar.xz.cpt"))
        assertTrue(PortableCore.isCoreFileName("ANDRAX.TAR.XZ.CPT"))
        assertFalse(PortableCore.isCoreFileName("core.tar.xz"))
        assertFalse(PortableCore.isCoreFileName("core.tar.xz.cpt.txt"))
        assertFalse(PortableCore.isCoreFileName(".tar.xz.cpt"))
        assertFalse(PortableCore.isCoreFileName("../x.tar.xz.cpt"))
        assertFalse(PortableCore.isCoreFileName("a b.tar.xz.cpt"))
    }

    @Test fun safeCorePathRejectsTraversalAndInjection() {
        assertTrue(PortableCore.isSafeCorePath(core))
        assertFalse(PortableCore.isSafeCorePath("/storage/emulated/0/Download/../core.tar.xz.cpt"))
        assertFalse(PortableCore.isSafeCorePath("/storage/emulated/0/Download/core.tar.xz.cpt;id"))
        assertFalse(PortableCore.isSafeCorePath("/storage/emulated/0/Download//core.tar.xz.cpt"))
        assertFalse(PortableCore.isSafeCorePath("Download/core.tar.xz.cpt"))
        assertFalse(PortableCore.isSafeCorePath("/sdcard/Download/core.tar.xz"))
    }

    @Test fun documentId() {
        assertEquals(core, PortableCore.fromDocumentId("primary:Download/andrax-ng-core.tar.xz.cpt"))
        assertEquals(core, PortableCore.fromDocumentId("raw:$core"))
        assertNull(PortableCore.fromDocumentId("primary:Download/../../etc/passwd"))
        assertNull(PortableCore.fromDocumentId("primary:Download/core.tar.xz.cpt;id"))
        assertNull(PortableCore.fromDocumentId("primary:Documents/notes.txt"))
        assertNull(PortableCore.fromDocumentId("downloads:42"))
    }

    @Test fun chooseAndScan() {
        assertTrue(PortableCore.choose(emptyList()) is PortableCore.CoreChoice.Missing)
        val one = PortableCore.choose(listOf(core, "/tmp/nope"))
        assertTrue(one is PortableCore.CoreChoice.One)
        assertEquals(core, (one as PortableCore.CoreChoice.One).path)

        val a = "/storage/emulated/0/Download/a.tar.xz.cpt"
        val b = "/sdcard/Download/b.tar.xz.cpt"
        val several = PortableCore.choose(listOf(b, a, "/etc/passwd"))
        assertTrue(several is PortableCore.CoreChoice.Several)
        assertEquals(listOf(b, a).sorted(), (several as PortableCore.CoreChoice.Several).paths)

        val files = setOf(core)
        val names = mapOf(
            "/storage/emulated/0/Download" to listOf(
                "andrax-ng-core.tar.xz.cpt", "notes.txt", "evil.tar.xz.cpt.txt", "../x.tar.xz.cpt", "a b.tar.xz.cpt",
            ),
        )
        assertEquals(
            listOf(core),
            PortableCore.scanDirs(listNames = { names[it] }, isFile = { it in files }),
        )
        assertEquals(emptyList<String>(), PortableCore.scanDirs(listNames = { null }, isFile = { true }))
    }

    @Test fun classifyBusyBoxToyboxAndVictorSuite() {
        val none = PortableCore.classify(emptySet())
        assertNull(none.busybox)
        assertFalse(none.victorSuiteTar)
        assertTrue(PortableCore.describe(none, false).contains("BusyBox: not found"))
        assertTrue(PortableCore.describe(none, false).contains("toybox: not found"))
        assertTrue(PortableCore.describe(none, true).any { it.contains("not visible to this app") })

        val magisk = PortableCore.classify(setOf("/data/adb/magisk/busybox", "/system/bin/toybox", "/system/bin/busybox"))
        assertEquals("/data/adb/magisk/busybox", magisk.busybox)
        assertEquals("Magisk built-in", magisk.busyboxKind)
        assertEquals("/system/bin/toybox", magisk.toybox)

        val module = PortableCore.classify(setOf("/data/adb/modules/busybox-ndk/system/xbin/busybox"))
        assertEquals("Magisk module", module.busyboxKind)

        val vs = PortableCore.classify(setOf(PortableCore.VICTOR_SUITE_TAR, PortableCore.VICTOR_SUITE_XZ))
        assertTrue(vs.victorSuiteTar && vs.victorSuiteXz)
        assertTrue(PortableCore.describe(vs, true).contains("VictorSuite tar/xz: present"))
    }

    @Test fun unpackScriptUsesVictorSuiteTarThenBusyBox() {
        val inner = PortableCore.unpackInner(core, dest)
        assertFalse(inner.contains("\n"))
        assertTrue(inner.contains("Core file not found:"))
        assertTrue(inner.contains(PortableCore.VICTOR_SUITE_TAR))
        assertTrue(inner.contains("-xJvpf"))
        assertTrue(inner.contains(core))
        assertTrue(inner.contains(dest))
        assertTrue(inner.contains("$dest/${PortableCore.MARKER}"))
        assertTrue(inner.contains("/data/adb/magisk/busybox"))
        assertTrue(inner.contains("|| exit 4"))
        assertFalse(inner.contains("/system/bin/toybox"))
        assertFalse(inner.contains("ccrypt"))
        assertTrue(inner.indexOf(PortableCore.VICTOR_SUITE_TAR) < inner.indexOf("/data/adb/magisk/busybox"))
    }

    @Test fun rootRequestStaysOnTheHost() {
        val prepared = PortableCore.prepare(core, dest, PrivilegeBackend.ROOT, true)
        assertTrue(prepared is PortableCore.Prepare.Ready)
        val script = VictorSuiteLauncher.script((prepared as PortableCore.Prepare.Ready).request)
        assertTrue(script.contains("su -c "))
        assertTrue(script.contains(core))
        assertTrue(script.contains(dest))
        assertFalse(script.contains("chroot "))
        assertEquals("ANDRAX-NG core", (prepared).request.title)
        assertFalse((prepared).request.chroot)
    }

    @Test fun shizukuRequestUsesRish() {
        val prepared = PortableCore.prepare(core, dest, PrivilegeBackend.SHIZUKU, true)
        val script = VictorSuiteLauncher.script((prepared as PortableCore.Prepare.Ready).request)
        assertTrue(script.contains("rish -c "))
        assertFalse(script.contains("chroot "))
    }

    @Test fun blocksMissingCoreUnprivilegedAndAdbShizuku() {
        val missing = PortableCore.prepare(null, dest, PrivilegeBackend.ROOT, true)
        assertTrue(missing is PortableCore.Prepare.Blocked)
        assertTrue((missing as PortableCore.Prepare.Blocked).reason.contains("*.tar.xz.cpt"))

        val none = PortableCore.prepare(core, dest, PrivilegeBackend.NONE, false)
        assertTrue(none is PortableCore.Prepare.Blocked)
        assertTrue((none as PortableCore.Prepare.Blocked).reason.contains("uid 0"))

        val adb = PortableCore.prepare(core, dest, PrivilegeBackend.SHIZUKU, false)
        assertTrue(adb is PortableCore.Prepare.Blocked)
        assertTrue((adb as PortableCore.Prepare.Blocked).reason.contains("uid 2000"))
    }

    @Test(expected = IllegalArgumentException::class)
    fun requestRejectsInjection() {
        PortableCore.unpackInner("/storage/emulated/0/Download/core.tar.xz.cpt;reboot", dest)
    }

    @Test fun markerCommandUsesInstallPath() {
        assertEquals("test -f /data/local/andrax/.victorious_installed && echo installed", PortableCore.markerCommand(dest))
    }
}
