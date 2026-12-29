package com.aryanrg.rgguard

import com.aryanrg.rgguard.scanner.SignatureScanner
import com.aryanrg.rgguard.threat.IpReputation
import com.aryanrg.rgguard.wireguard.WireGuardConfigParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Base64

class IntelModulesTest {

    private fun key(): String = Base64.getEncoder().encodeToString(ByteArray(32) { it.toByte() })

    @Test
    fun wireGuardConfigParses() {
        val config = WireGuardConfigParser.parse(
            "test.conf",
            """
            [Interface]
            PrivateKey = ${key()}
            Address = 10.0.0.2/32
            DNS = 1.1.1.1
            [Peer]
            PublicKey = ${key()}
            Endpoint = vpn.example.com:51820
            AllowedIPs = 0.0.0.0/0, ::/0
            PersistentKeepalive = 25
            """.trimIndent()
        )
        assertEquals("vpn.example.com:51820", config.endpoint)
        assertEquals(listOf("10.0.0.2/32"), config.addresses)
        assertEquals(1, config.peers.size)
    }

    @Test(expected = IllegalArgumentException::class)
    fun wireGuardRejectsBadKey() {
        WireGuardConfigParser.parse(
            "bad.conf",
            "[Interface]\nPrivateKey = notakey\nAddress = 10.0.0.2/32\n" +
                "[Peer]\nPublicKey = ${key()}\nAllowedIPs = 0.0.0.0/0"
        )
    }

    @Test
    fun signatureScanFindsKeyloggingCombo() {
        val bytes = "xx onAccessibilityEvent yy TYPE_VIEW_TEXT_CHANGED zz".toByteArray()
        val report = SignatureScanner.scanBytes("sample", bytes)
        assertTrue(report.matches.any { it.ruleId == "keylogging" && it.severity == 5 })
    }

    @Test
    fun signatureScanCleanFile() {
        val report = SignatureScanner.scanBytes("clean.txt", "hello world".toByteArray())
        assertTrue(report.matches.isEmpty())
    }

    @Test
    fun ipReputationClassifies() {
        assertEquals("Known public DNS resolver", IpReputation.check("8.8.8.8").category)
        assertEquals("Private LAN address", IpReputation.check("192.168.1.5").category)
        assertEquals("Loopback (this device)", IpReputation.check("127.0.0.1").category)
        assertTrue(IpReputation.check("999.1.1.1").category.startsWith("Invalid"))
    }
}
