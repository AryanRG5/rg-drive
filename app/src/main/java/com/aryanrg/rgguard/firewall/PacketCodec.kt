package com.aryanrg.rgguard.firewall

import java.net.InetAddress
import java.nio.ByteBuffer

/**
 * Minimal IPv4 / TCP / UDP / DNS packet codec for the local VPN.
 * Pure Kotlin (unit-tested). IPv6 is not routed into the VPN in v0.2.
 */
object PacketCodec {
    const val PROTO_TCP = 6
    const val PROTO_UDP = 17

    class IpPacket(
        val raw: ByteArray,
        val headerLength: Int,
        val protocol: Int,
        val srcIp: ByteArray,
        val dstIp: ByteArray,
        val totalLength: Int
    ) {
        val payloadOffset: Int get() = headerLength
        val payloadLength: Int get() = totalLength - headerLength
        fun srcAddress(): InetAddress = InetAddress.getByAddress(srcIp)
        fun dstAddress(): InetAddress = InetAddress.getByAddress(dstIp)
    }

    fun parseIp(buf: ByteArray, length: Int): IpPacket? {
        if (length < 20) return null
        val version = (buf[0].toInt() shr 4) and 0xF
        if (version != 4) return null
        val ihl = (buf[0].toInt() and 0xF) * 4
        if (ihl < 20 || ihl > length) return null
        val total = u16(buf, 2).coerceAtMost(length)
        if (total < ihl) return null
        return IpPacket(
            buf.copyOf(total), ihl, buf[9].toInt() and 0xFF,
            buf.copyOfRange(12, 16), buf.copyOfRange(16, 20), total
        )
    }

    fun u16(b: ByteArray, off: Int): Int =
        ((b[off].toInt() and 0xFF) shl 8) or (b[off + 1].toInt() and 0xFF)

    fun u32(b: ByteArray, off: Int): Long =
        ((b[off].toLong() and 0xFF) shl 24) or ((b[off + 1].toLong() and 0xFF) shl 16) or
            ((b[off + 2].toLong() and 0xFF) shl 8) or (b[off + 3].toLong() and 0xFF)

    fun putU16(b: ByteArray, off: Int, v: Int) {
        b[off] = (v shr 8).toByte(); b[off + 1] = v.toByte()
    }

    fun putU32(b: ByteArray, off: Int, v: Long) {
        b[off] = (v shr 24).toByte(); b[off + 1] = (v shr 16).toByte()
        b[off + 2] = (v shr 8).toByte(); b[off + 3] = v.toByte()
    }

    fun checksum(data: ByteArray, off: Int, len: Int, pseudo: ByteArray? = null): Int {
        var sum = 0L
        if (pseudo != null) {
            var i = 0
            while (i + 1 < pseudo.size) { sum += u16(pseudo, i); i += 2 }
        }
        var i = off
        val end = off + len
        while (i + 1 < end) { sum += u16(data, i); i += 2 }
        if (i < end) sum += (data[i].toInt() and 0xFF) shl 8
        while (sum shr 16 != 0L) sum = (sum and 0xFFFF) + (sum shr 16)
        return (sum.inv() and 0xFFFF).toInt()
    }

    private fun pseudoHeader(src: ByteArray, dst: ByteArray, proto: Int, len: Int): ByteArray {
        val p = ByteArray(12)
        src.copyInto(p, 0); dst.copyInto(p, 4)
        p[9] = proto.toByte(); putU16(p, 10, len)
        return p
    }

    /** Build an IPv4 packet carrying [payload] (already a TCP/UDP segment). */
    fun buildIp(src: ByteArray, dst: ByteArray, proto: Int, payload: ByteArray): ByteArray {
        val total = 20 + payload.size
        val out = ByteArray(total)
        out[0] = 0x45
        putU16(out, 2, total)
        putU16(out, 4, (System.nanoTime() and 0xFFFF).toInt())
        out[8] = 64
        out[9] = proto.toByte()
        src.copyInto(out, 12); dst.copyInto(out, 16)
        payload.copyInto(out, 20)
        putU16(out, 10, 0)
        putU16(out, 10, checksum(out, 0, 20))
        return out
    }

    fun buildUdp(srcIp: ByteArray, dstIp: ByteArray, srcPort: Int, dstPort: Int, data: ByteArray): ByteArray {
        val seg = ByteArray(8 + data.size)
        putU16(seg, 0, srcPort); putU16(seg, 2, dstPort)
        putU16(seg, 4, seg.size)
        data.copyInto(seg, 8)
        val pseudo = pseudoHeader(srcIp, dstIp, PROTO_UDP, seg.size)
        var cs = checksum(seg, 0, seg.size, pseudo)
        if (cs == 0) cs = 0xFFFF
        putU16(seg, 6, cs)
        return buildIp(srcIp, dstIp, PROTO_UDP, seg)
    }

    const val TCP_FIN = 0x01
    const val TCP_SYN = 0x02
    const val TCP_RST = 0x04
    const val TCP_PSH = 0x08
    const val TCP_ACK = 0x10

    fun buildTcp(
        srcIp: ByteArray, dstIp: ByteArray, srcPort: Int, dstPort: Int,
        seq: Long, ack: Long, flags: Int, data: ByteArray = ByteArray(0),
        window: Int = 65535
    ): ByteArray {
        val header = 20
        val seg = ByteArray(header + data.size)
        putU16(seg, 0, srcPort); putU16(seg, 2, dstPort)
        putU32(seg, 4, seq); putU32(seg, 8, ack)
        seg[12] = ((header / 4) shl 4).toByte()
        seg[13] = flags.toByte()
        putU16(seg, 14, window)
        data.copyInto(seg, header)
        val pseudo = pseudoHeader(srcIp, dstIp, PROTO_TCP, seg.size)
        putU16(seg, 16, checksum(seg, 0, seg.size, pseudo))
        return buildIp(srcIp, dstIp, PROTO_TCP, seg)
    }

    /** Extract the queried domain from a DNS query payload, or null. */
    fun dnsQueryDomain(data: ByteArray, off: Int, len: Int): String? {
        if (len < 13) return null
        val qd = u16(data, off + 4)
        if (qd < 1) return null
        var i = off + 12
        val end = off + len
        val parts = mutableListOf<String>()
        while (i < end) {
            val labelLen = data[i].toInt() and 0xFF
            if (labelLen == 0) break
            if (labelLen > 63 || i + 1 + labelLen > end) return null
            parts += String(data, i + 1, labelLen, Charsets.US_ASCII)
            i += 1 + labelLen
        }
        if (parts.isEmpty()) return null
        return parts.joinToString(".").lowercase()
    }

    /** DNS NXDOMAIN response for a query payload (blocked domain answer). */
    fun dnsNxDomainResponse(query: ByteArray, off: Int, len: Int): ByteArray {
        val resp = query.copyOfRange(off, off + len)
        if (resp.size < 12) return resp
        // QR=1, RA=1, RCODE=3 (NXDOMAIN); keep ID + question.
        resp[2] = (resp[2].toInt() or 0x80).toByte()
        resp[3] = ((resp[3].toInt() and 0xF0) or 0x80 or 3).toByte()
        putU16(resp, 6, 0); putU16(resp, 8, 0); putU16(resp, 10, 0)
        return resp
    }

    fun ipToString(ip: ByteArray): String = ip.joinToString(".") { (it.toInt() and 0xFF).toString() }

    fun wrap(bytes: ByteArray): ByteBuffer = ByteBuffer.wrap(bytes)
}
