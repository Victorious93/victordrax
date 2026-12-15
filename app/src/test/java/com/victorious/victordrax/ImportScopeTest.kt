package com.victorious.victordrax

import com.victorious.victordrax.data.ImportScope
import com.victorious.victordrax.scan.ScanParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ImportScopeTest {
    private val scope = listOf("10.0.0.0/24", "2001:db8::/32", "lab.example.com")

    @Test fun flagsAddressesOutsideEitherFamily() {
        val hosts = listOf(
            ImportScope.Host("10.0.0.5", "db.lab.example.com"),
            ImportScope.Host("10.1.1.1", "lab.example.com"),
            ImportScope.Host("2001:db8::5", ""),
            ImportScope.Host("2001:DB8:ffff::1", "edge.lab"),
            ImportScope.Host("2001:db9::1", "lab.example.com"),
            ImportScope.Host("2001:db9::1", "again"),
        )
        assertTrue(ImportScope.inScope("10.0.0.5", "nope.example", scope))
        assertTrue(ImportScope.inScope("2001:DB8::5", "", scope))
        assertFalse(ImportScope.inScope("8.8.8.8", "lab.example.com", scope))
        assertFalse(ImportScope.inScope("2001:db9::1", "lab.example.com", scope))
        assertTrue(ImportScope.inScope("", "api.lab.example.com", scope))
        assertFalse(ImportScope.inScope("", "other.example", scope))

        val outside = ImportScope.outsideHosts(hosts, scope)
        assertEquals(listOf("10.1.1.1", "2001:db9::1"), outside.map { it.address })
        assertEquals(ImportScope.FindingGate.ALLOW, ImportScope.findingGate("10.0.0.5", "", scope))
        assertEquals(ImportScope.FindingGate.CONFIRM, ImportScope.findingGate("8.8.8.8", "lab.example.com", scope))
        assertEquals(ImportScope.FindingGate.CONFIRM, ImportScope.findingGate("2001:db9::1", "", scope))
        val msg = ImportScope.outsideMessage(outside)
        assertTrue(msg!!.contains("10.1.1.1"))
        assertTrue(msg.contains("2001:db9::1"))
        assertTrue(msg.contains("not added as findings"))
        assertNull(ImportScope.outsideMessage(emptyList()))
    }

    @Test fun nmapImportRowsAreFlaggedWithoutBecomingFindings() {
        val xml = """
            <nmaprun>
              <host><status state="up"/>
                <address addr="10.0.0.8" addrtype="ipv4"/>
                <hostnames><hostname name="ok.lab.example.com"/></hostnames>
                <ports><port protocol="tcp" portid="22"><state state="open"/><service name="ssh"/></port></ports>
              </host>
              <host><status state="up"/>
                <address addr="203.0.113.9" addrtype="ipv4"/>
                <hostnames><hostname name="lab.example.com"/></hostnames>
                <ports><port protocol="tcp" portid="80"><state state="open"/><service name="http"/></port></ports>
              </host>
              <host><status state="up"/>
                <address addr="2001:db8::20" addrtype="ipv6"/>
                <ports><port protocol="tcp" portid="443"><state state="open"/><service name="https"/></port></ports>
              </host>
            </nmaprun>
        """.trimIndent()
        val table = ScanParser.parse("scan.xml", xml)
        val hosts = table.rows.map { ImportScope.Host(it.host, it.hostname) }
        val outside = ImportScope.outsideHosts(hosts, scope)
        assertEquals(listOf("203.0.113.9"), outside.map { it.address })
        assertTrue(outside.single().hostname == "lab.example.com")
        assertEquals(ImportScope.FindingGate.CONFIRM, ImportScope.findingGate("203.0.113.9", "lab.example.com", scope))
        assertEquals(ImportScope.FindingGate.ALLOW, ImportScope.findingGate("2001:db8::20", "", scope))
        assertTrue(table.rows.none { it.host == "203.0.113.9" && it.service == "finding" })
    }
}
