package com.victorious.victordrax.cve

import com.victorious.victordrax.db.Finding
import com.victorious.victordrax.scan.ScanRow
import org.junit.Assert.*
import org.junit.Test
import java.io.File

class CveCatalogTest {
    private val bundledText = File("src/main/assets/cve/catalog.json").readText()
    private val catalog = CveCatalog.parse(bundledText)

    @Test fun bundledCatalogLoadsAndHasRequiredProducts() {
        assertTrue(catalog.entries.size >= 30)
        val products = catalog.entries.map { it.product.lowercase() }.toSet()
        listOf("openssh", "apache httpd", "nginx", "openssl", "samba", "smb", "vsftpd", "redis",
            "postgresql", "mysql", "apache tomcat", "wordpress", "android webview").forEach {
            assertTrue("missing product $it", products.any { p -> p.contains(it) || it.contains(p) })
        }
    }

    @Test fun bundledEntriesAreWellFormedAndNotFake() {
        val ids = catalog.entries.map { it.id }
        assertEquals(ids.size, ids.toSet().size)
        catalog.entries.forEach { e ->
            if (e.isCve) {
                assertTrue(e.id, e.id.matches(Regex("""CVE-\d{4}-\d{4,}""")))
                assertNotNull(e.cvss)
                assertTrue(e.cvss!! in 0.0..10.0)
                assertTrue(e.cvssSource.isNotBlank())
            } else {
                assertTrue(e.id.startsWith("ADV-"))
                assertNull(e.cvss)
            }
            assertTrue(e.summary.isNotBlank())
            assertTrue(e.remediation.isNotEmpty())
            assertFalse(e.summary.contains("CVE-2099-"))
        }
        assertEquals(8.1, catalog.byId("CVE-2024-6387")!!.cvss)
        assertEquals(7.5, catalog.byId("CVE-2014-0160")!!.cvss)
        assertEquals(9.8, catalog.byId("CVE-2021-41773")!!.cvss)
        assertEquals(9.8, catalog.byId("CVE-2011-2523")!!.cvss)
        assertEquals(10.0, catalog.byId("CVE-2022-0543")!!.cvss)
        assertEquals(9.8, catalog.byId("CVE-2020-1938")!!.cvss)
    }

    @Test fun malformedImportedJsonIsRejected() {
        assertThrows(CveCatalog.InvalidCatalog::class.java) { CveCatalog.parse("{not json", imported = true) }
        assertThrows(CveCatalog.InvalidCatalog::class.java) {
            CveCatalog.parse("""{"schemaVersion":1,"entries":[]}""", imported = true)
        }
        assertThrows(CveCatalog.InvalidCatalog::class.java) {
            CveCatalog.parse(
                """{"schemaVersion":1,"entries":[{"id":"CVE-FAKE","kind":"cve","title":"x","severity":"High","cvss":7.5,"cvssSource":"NVD","product":"x","affected":"x","summary":"x","remediation":["Upgrade."]}]}""",
                imported = true,
            )
        }
        assertThrows(CveCatalog.InvalidCatalog::class.java) {
            CveCatalog.parse(
                """{"schemaVersion":1,"entries":[{"id":"CVE-2024-6387","kind":"cve","title":"x","severity":"Low","cvss":8.1,"cvssSource":"NVD","product":"OpenSSH","affected":"x","summary":"x","remediation":["Upgrade."]}]}""",
                imported = true,
            )
        }
        val huge = "x".repeat(CveCatalog.MAX_IMPORT_BYTES + 10)
        assertThrows(CveCatalog.InvalidCatalog::class.java) { CveCatalog.parse(huge, imported = true) }
    }

    @Test fun validImportedPackIsAccepted() {
        val pack = """
            {"schemaVersion":1,"source":"lab pack","entries":[{
              "id":"CVE-2024-6387","kind":"cve","title":"OpenSSH race","severity":"High","cvss":8.1,
              "cvssVector":"CVSS:3.1/AV:N/AC:H/PR:N/UI:N/S:U/C:H/I:H/A:H","cvssSource":"NVD",
              "product":"OpenSSH","aliases":["openssh"],"affected":"8.5p1 to 9.7p1",
              "summary":"Signal handler race in sshd.","remediation":["Upgrade OpenSSH."]
            }]}
        """.trimIndent()
        val loaded = CveCatalog.parse(pack, imported = true)
        assertEquals(1, loaded.entries.size)
        val merged = CveCatalog.merge(catalog, loaded)
        assertEquals(catalog.entries.size, merged.entries.size)
    }

    @Test fun matchByCveIdAndServiceVersion() {
        val byId = CveMatcher.matchText(catalog, "Confirmed CVE-2014-0160 on the TLS listener")
        assertTrue(byId.any { it.entry.id == "CVE-2014-0160" && it.reason == CveMatchReason.CVE_ID })

        val ssh = CveMatcher.matchService(catalog, "ssh", "OpenSSH", "7.2p2")
        assertTrue(ssh.any { it.entry.id == "CVE-2018-15473" })
        assertFalse(ssh.any { it.entry.id == "CVE-2024-6387" })

        val regress = CveMatcher.matchService(catalog, "ssh", "OpenSSH", "8.9p1")
        assertTrue(regress.any { it.entry.id == "CVE-2024-6387" })

        val apache = CveMatcher.matchScanRow(catalog, ScanRow(host = "10.0.0.8", service = "http", product = "Apache httpd", version = "2.4.49"))
        assertTrue(apache.any { it.entry.id == "CVE-2021-41773" })

        val finding = Finding(engagementId = 1, title = "Outdated OpenSSH on 10.0.0.5", severity = "High",
            evidence = "Banner shows OpenSSH 7.2.")
        val hits = CveMatcher.matchFinding(catalog, finding)
        assertTrue(hits.any { it.entry.id == "CVE-2018-15473" })

        val dnsmasq = CveMatcher.matchScanRow(catalog, ScanRow(host = "192.168.56.1", service = "domain", product = "dnsmasq", version = "2.89"))
        assertFalse(dnsmasq.any { it.entry.id == "CVE-2021-23017" })
        val nginx = CveMatcher.matchScanRow(catalog, ScanRow(host = "192.168.56.2", service = "http", product = "nginx", version = "1.22.1"))
        assertFalse(nginx.any { it.entry.id == "CVE-2021-23017" })
    }

    @Test fun insertRemediationAddsCatalogSteps() {
        val entry = catalog.byId("CVE-2014-0160")!!
        val text = CveMatcher.insertRemediation("", entry)
        assertTrue(text.contains("CVE-2014-0160"))
        assertTrue(text.contains("Upgrade OpenSSL"))
        assertEquals(text, CveMatcher.insertRemediation(text, entry))
    }
}
