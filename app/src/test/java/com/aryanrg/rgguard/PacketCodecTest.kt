package com.aryanrg.rgguard

import com.aryanrg.rgguard.firewall.PacketCodec
import com.aryanrg.rgguard.threat.ThreatCategory
import com.aryanrg.rgguard.threat.ThreatIntel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PacketCodecTest {
    @Test fun udpRoundTrip() {
        val src = byteArrayOf(10, 0, 0, 2); val dst = byteArrayOf(1, 1, 1, 1)
        val pkt = PacketCodec.buildUdp(src, dst, 12345, 53, byteArrayOf(1, 2, 3))
        val parsed = PacketCodec.parseIp(pkt, pkt.size)!!
        assertEquals(PacketCodec.PROTO_UDP, parsed.protocol)
        assertEquals(12345, PacketCodec.u16(parsed.raw, parsed.payloadOffset))
        assertEquals(53, PacketCodec.u16(parsed.raw, parsed.payloadOffset + 2))
    }
    @Test fun tcpSynAckFlags() {
        val src = byteArrayOf(1, 1, 1, 1); val dst = byteArrayOf(10, 0, 0, 2)
        val pkt = PacketCodec.buildTcp(src, dst, 443, 40000, 100, 201,
            PacketCodec.TCP_SYN or PacketCodec.TCP_ACK)
        val parsed = PacketCodec.parseIp(pkt, pkt.size)!!
        assertEquals(0x12, parsed.raw[parsed.payloadOffset + 13].toInt() and 0xFF)
        assertEquals(100L, PacketCodec.u32(parsed.raw, parsed.payloadOffset + 4))
    }
    @Test fun dnsDomainParseAndNxDomain() {
        // Minimal DNS query for ads.doubleclick.net
        val q = mutableListOf<Byte>(0, 1, 1, 0, 0, 1, 0, 0, 0, 0, 0, 0)
        for (label in listOf("ads", "doubleclick", "net")) {
            q.add(label.length.toByte()); label.forEach { q.add(it.code.toByte()) }
        }
        q.add(0); q.add(0); q.add(1); q.add(0); q.add(1)
        val bytes = q.toByteArray()
        assertEquals("ads.doubleclick.net", PacketCodec.dnsQueryDomain(bytes, 0, bytes.size))
        val resp = PacketCodec.dnsNxDomainResponse(bytes, 0, bytes.size)
        assertTrue(resp[2].toInt() and 0x80 != 0)
        assertEquals(3, resp[3].toInt() and 0x0F)
    }
    @Test fun threatCategories() {
        assertEquals(ThreatCategory.AD, ThreatIntel.categorize("ads.doubleclick.net", emptySet()))
        assertEquals(ThreatCategory.TRACKER, ThreatIntel.categorize("graph.facebook.com", emptySet()))
        assertEquals(ThreatCategory.CUSTOM, ThreatIntel.categorize("x.evil.example", setOf("evil.example")))
        assertNull(ThreatIntel.categorize("example.org", emptySet()))
    }
}
