package com.aryanrg.rgguard.firewall

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.ConnectivityManager
import android.net.VpnService
import android.os.Build
import android.os.ParcelFileDescriptor
import androidx.core.app.NotificationCompat
import com.aryanrg.rgguard.MainActivity
import com.aryanrg.rgguard.model.ProtectionMode
import com.aryanrg.rgguard.threat.ThreatCategory
import com.aryanrg.rgguard.threat.BlocklistStore
import com.aryanrg.rgguard.threat.ThreatIntel
import com.aryanrg.rgguard.trust.TrustStore
import java.io.FileInputStream
import java.io.FileOutputStream
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import kotlin.concurrent.thread

/**
 * RG Guard local firewall/DNS (Phase 2, RethinkDNS-style architecture
 * reference; original code, Apache-2.0).
 *
 * A local VpnService: traffic stays on the phone, is checked against
 * user rules + local threat lists, then forwarded. Nothing is sent to
 * any RG Guard server (there is none). Only one Android VPN can run at
 * a time, so enabling this replaces any other VPN app while it is on.
 *
 * Enforcement by mode:
 *  - Monitor Only (default): log only, except rules the user set
 *    explicitly (per-app internet off / custom blocked domain).
 *  - Balanced: also block known malware domains.
 *  - Strict: also block tracker + ad domains.
 * Apps are never deleted, disabled or modified.
 */
class GuardVpnService : VpnService() {

    private var tun: ParcelFileDescriptor? = null
    private var outStream: FileOutputStream? = null
    @Volatile private var running = false
    private val ioPool = Executors.newCachedThreadPool()
    private val logPool = Executors.newSingleThreadExecutor()
    private val udpSessions = ConcurrentHashMap<String, DatagramSocket>()
    private val tcpSessions = ConcurrentHashMap<String, TcpSession>()
    private val recentLog = ConcurrentHashMap<String, Long>()

    private lateinit var rules: FirewallRules
    private lateinit var connLog: ConnectionLog
    private lateinit var trustStore: TrustStore

    private class TcpSession(
        val key: String,
        val clientIp: ByteArray, val clientPort: Int,
        val serverIp: ByteArray, val serverPort: Int,
        val pkg: String, val label: String
    ) {
        var socket: Socket? = null
        @Volatile var connected = false
        @Volatile var closed = false
        var serverSeq: Long = (System.nanoTime() and 0x7FFFFFFF)
        var appNextSeq: Long = 0
        var sentToApp: Long = 0
        var finSent = false
    }

    override fun onCreate() {
        super.onCreate()
        BlocklistStore.init(this)
        rules = FirewallRules(this)
        connLog = ConnectionLog(this)
        trustStore = TrustStore(this)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopFirewall()
            return START_NOT_STICKY
        }
        if (running) return START_STICKY
        startForegroundNotification()
        return try {
            startFirewall()
            START_STICKY
        } catch (e: Exception) {
            logEvent("FIREWALL", "Failed to start: ${e.message}")
            stopSelf()
            START_NOT_STICKY
        }
    }

    private fun startFirewall() {
        val builder = Builder()
            .setSession("RG Guard Firewall")
            .setMtu(1500)
            .addAddress(VPN_ADDRESS, 32)
            .addRoute("0.0.0.0", 0)
            .addDnsServer(DNS_ADDRESS)
            .setBlocking(true)
        try { builder.addDisallowedApplication(packageName) } catch (e: Exception) { /* own traffic */ }
        val fd = builder.establish() ?: throw IllegalStateException("VPN permission not granted")
        tun = fd
        outStream = FileOutputStream(fd.fileDescriptor)
        running = true
        isRunning = true
        logEvent("FIREWALL", "Firewall started (${trustStore.mode().title})")
        thread(name = "rg-guard-vpn-read", isDaemon = true) { readLoop(FileInputStream(fd.fileDescriptor)) }
    }

    private fun stopFirewall() {
        running = false
        isRunning = false
        udpSessions.values.forEach { runCatching { it.close() } }
        udpSessions.clear()
        tcpSessions.values.forEach { s -> s.closed = true; runCatching { s.socket?.close() } }
        tcpSessions.clear()
        runCatching { outStream?.close() }
        runCatching { tun?.close() }
        tun = null; outStream = null
        logEvent("FIREWALL", "Firewall stopped")
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onRevoke() {
        stopFirewall()
        super.onRevoke()
    }

    override fun onDestroy() {
        if (running) stopFirewall()
        super.onDestroy()
    }

    private fun readLoop(input: FileInputStream) {
        val buf = ByteArray(32767)
        while (running) {
            val len = try { input.read(buf) } catch (e: Exception) { break }
            if (len <= 0) continue
            val pkt = PacketCodec.parseIp(buf, len) ?: continue
            try {
                when (pkt.protocol) {
                    PacketCodec.PROTO_UDP -> handleUdp(pkt)
                    PacketCodec.PROTO_TCP -> handleTcp(pkt)
                    else -> Unit // other protocols dropped (not forwarded)
                }
            } catch (e: Exception) {
                // One bad packet must never kill the firewall loop.
            }
        }
    }

    @Synchronized
    private fun writeTun(bytes: ByteArray) {
        if (!running) return
        try { outStream?.write(bytes) } catch (e: Exception) { /* tun closed */ }
    }

    // ---------- owner lookup ----------
    private fun ownerPackage(protocol: Int, srcIp: ByteArray, srcPort: Int, dstIp: ByteArray, dstPort: Int): Pair<String, String> {
        if (Build.VERSION.SDK_INT < 29) return "" to "Unknown app"
        return try {
            val cm = getSystemService(ConnectivityManager::class.java)
            val uid = cm.getConnectionOwnerUid(
                protocol,
                InetSocketAddress(InetAddress.getByAddress(srcIp), srcPort),
                InetSocketAddress(InetAddress.getByAddress(dstIp), dstPort)
            )
            if (uid < 0) return "" to "Unknown app"
            val pkgs = packageManager.getPackagesForUid(uid)
            val pkg = pkgs?.firstOrNull() ?: return "" to "UID $uid"
            val label = try {
                packageManager.getApplicationLabel(packageManager.getApplicationInfo(pkg, 0)).toString()
            } catch (e: Exception) { pkg }
            pkg to label
        } catch (e: Exception) {
            "" to "Unknown app"
        }
    }

    private fun logConnection(label: String, pkg: String, host: String, proto: String, blocked: Boolean, reason: String) {
        if (blocked) blockedCount++ else allowedCount++
        val key = "$pkg|$host|$proto|$blocked"
        val now = System.currentTimeMillis()
        val last = recentLog[key] ?: 0L
        if (now - last < 60_000) return
        recentLog[key] = now
        logPool.execute {
            runCatching { connLog.append(ConnectionEntry(now, label, pkg, host, proto, blocked, reason)) }
        }
    }

    private fun logEvent(type: String, message: String) {
        logPool.execute {
            runCatching { com.aryanrg.rgguard.logs.EventLogStore(this).append(type, message) }
        }
    }

    /** Returns block reason for a domain in the current mode, or null. */
    private fun domainBlockReason(domain: String): String? {
        if (rules.isDomainAllowed(domain)) return null
        val category = ThreatIntel.categorize(domain, rules.customBlockedDomains()) ?: return null
        val mode = trustStore.mode()
        val enforce = when (category) {
            ThreatCategory.CUSTOM -> true // explicit user rule
            ThreatCategory.MALWARE -> mode != ProtectionMode.MONITOR
            ThreatCategory.TRACKER, ThreatCategory.AD -> mode == ProtectionMode.STRICT
        }
        return if (enforce) "${category.name.lowercase()} domain (${mode.title})" else null
    }

    private fun domainCategory(domain: String): ThreatCategory? =
        if (rules.isDomainAllowed(domain)) null
        else ThreatIntel.categorize(domain, rules.customBlockedDomains())

    // ---------- UDP / DNS ----------
    private fun handleUdp(pkt: PacketCodec.IpPacket) {
        val off = pkt.payloadOffset
        if (pkt.payloadLength < 8) return
        val srcPort = PacketCodec.u16(pkt.raw, off)
        val dstPort = PacketCodec.u16(pkt.raw, off + 2)
        val dataOff = off + 8
        val dataLen = pkt.payloadLength - 8
        val (pkg, label) = ownerPackage(PacketCodec.PROTO_UDP, pkt.srcIp, srcPort, pkt.dstIp, dstPort)
        val dstIpStr = PacketCodec.ipToString(pkt.dstIp)

        if (pkg.isNotEmpty() && pkg in rules.blockedApps()) {
            logConnection(label, pkg, dstIpStr, "UDP", true, "internet off for this app (your rule)")
            return
        }

        if (dstPort == 53) {
            val domain = PacketCodec.dnsQueryDomain(pkt.raw, dataOff, dataLen)
            if (domain != null) {
                val category = domainCategory(domain)
                val reason = domainBlockReason(domain)
                if (reason != null) {
                    logConnection(label, pkg, domain, "DNS", true, reason)
                    val resp = PacketCodec.dnsNxDomainResponse(pkt.raw, dataOff, dataLen)
                    writeTun(PacketCodec.buildUdp(pkt.dstIp, pkt.srcIp, 53, srcPort, resp))
                    return
                }
                logConnection(
                    label, pkg, domain, "DNS", false,
                    if (category != null) "listed ${category.name.lowercase()} (monitor only)" else "allowed"
                )
            }
            forwardDns(pkt, srcPort, dataOff, dataLen)
            return
        }

        if (dstIpStr == DNS_ADDRESS) return
        logConnection(label, pkg, "$dstIpStr:$dstPort", "UDP", false, "allowed")
        forwardUdp(pkt, srcPort, dstPort, dataOff, dataLen)
    }

    private fun forwardDns(pkt: PacketCodec.IpPacket, srcPort: Int, dataOff: Int, dataLen: Int) {
        val query = pkt.raw.copyOfRange(dataOff, dataOff + dataLen)
        val clientIp = pkt.srcIp; val serverIp = pkt.dstIp
        ioPool.execute {
            try {
                DatagramSocket().use { socket ->
                    protect(socket)
                    socket.soTimeout = 5000
                    val upstream = InetAddress.getByName(UPSTREAM_DNS)
                    socket.send(DatagramPacket(query, query.size, upstream, 53))
                    val buf = ByteArray(4096)
                    val resp = DatagramPacket(buf, buf.size)
                    socket.receive(resp)
                    writeTun(
                        PacketCodec.buildUdp(
                            serverIp, clientIp, 53, srcPort,
                            buf.copyOf(resp.length)
                        )
                    )
                }
            } catch (e: Exception) { /* DNS timeout: app will retry */ }
        }
    }

    private fun forwardUdp(pkt: PacketCodec.IpPacket, srcPort: Int, dstPort: Int, dataOff: Int, dataLen: Int) {
        val key = "$srcPort|${PacketCodec.ipToString(pkt.dstIp)}|$dstPort"
        val data = pkt.raw.copyOfRange(dataOff, dataOff + dataLen)
        val clientIp = pkt.srcIp; val serverIp = pkt.dstIp
        var socket = udpSessions[key]
        if (socket == null || socket.isClosed) {
            socket = DatagramSocket()
            protect(socket)
            socket.soTimeout = 60_000
            udpSessions[key] = socket
            val sock = socket
            thread(name = "rg-guard-udp", isDaemon = true) {
                val buf = ByteArray(32767)
                try {
                    while (running && !sock.isClosed) {
                        val resp = DatagramPacket(buf, buf.size)
                        sock.receive(resp)
                        writeTun(
                            PacketCodec.buildUdp(
                                serverIp, clientIp, dstPort, srcPort,
                                buf.copyOf(resp.length)
                            )
                        )
                    }
                } catch (e: Exception) {
                    // timeout/close ends the session
                } finally {
                    udpSessions.remove(key)
                    runCatching { sock.close() }
                }
            }
        }
        try {
            socket.send(DatagramPacket(data, data.size, InetAddress.getByAddress(serverIp), dstPort))
        } catch (e: Exception) { /* dropped datagram */ }
    }

    // ---------- TCP ----------
    private fun handleTcp(pkt: PacketCodec.IpPacket) {
        val off = pkt.payloadOffset
        if (pkt.payloadLength < 20) return
        val srcPort = PacketCodec.u16(pkt.raw, off)
        val dstPort = PacketCodec.u16(pkt.raw, off + 2)
        val seq = PacketCodec.u32(pkt.raw, off + 4)
        val headerLen = ((pkt.raw[off + 12].toInt() shr 4) and 0xF) * 4
        if (headerLen < 20 || headerLen > pkt.payloadLength) return
        val flags = pkt.raw[off + 13].toInt() and 0xFF
        val dataOff = off + headerLen
        val dataLen = pkt.payloadLength - headerLen
        val key = "$srcPort|${PacketCodec.ipToString(pkt.dstIp)}|$dstPort"

        if (flags and PacketCodec.TCP_RST != 0) {
            tcpSessions.remove(key)?.let { it.closed = true; runCatching { it.socket?.close() } }
            return
        }

        var session = tcpSessions[key]
        if (session == null) {
            if (flags and PacketCodec.TCP_SYN == 0) {
                // No session (e.g. firewall restarted): reset so app retries cleanly.
                writeTun(
                    PacketCodec.buildTcp(
                        pkt.dstIp, pkt.srcIp, dstPort, srcPort,
                        0, seq + dataLen + 1, PacketCodec.TCP_RST or PacketCodec.TCP_ACK
                    )
                )
                return
            }
            val (pkg, label) = ownerPackage(PacketCodec.PROTO_TCP, pkt.srcIp, srcPort, pkt.dstIp, dstPort)
            val host = "${PacketCodec.ipToString(pkt.dstIp)}:$dstPort"
            if (pkg.isNotEmpty() && pkg in rules.blockedApps()) {
                logConnection(label, pkg, host, "TCP", true, "internet off for this app (your rule)")
                writeTun(
                    PacketCodec.buildTcp(
                        pkt.dstIp, pkt.srcIp, dstPort, srcPort,
                        0, seq + 1, PacketCodec.TCP_RST or PacketCodec.TCP_ACK
                    )
                )
                return
            }
            logConnection(label, pkg, host, "TCP", false, "allowed")
            session = TcpSession(key, pkt.srcIp, srcPort, pkt.dstIp, dstPort, pkg, label)
            session.appNextSeq = seq + 1
            tcpSessions[key] = session
            val s = session
            ioPool.execute {
                try {
                    val socket = Socket()
                    protect(socket)
                    socket.tcpNoDelay = true
                    socket.connect(InetSocketAddress(InetAddress.getByAddress(s.serverIp), s.serverPort), 10_000)
                    s.socket = socket
                    s.connected = true
                    // SYN-ACK
                    writeTun(
                        PacketCodec.buildTcp(
                            s.serverIp, s.clientIp, s.serverPort, s.clientPort,
                            s.serverSeq, s.appNextSeq,
                            PacketCodec.TCP_SYN or PacketCodec.TCP_ACK
                        )
                    )
                    s.sentToApp = 1 // SYN consumes one sequence number
                    thread(name = "rg-guard-tcp-in", isDaemon = true) { tcpReadLoop(s) }
                } catch (e: Exception) {
                    tcpSessions.remove(s.key)
                    writeTun(
                        PacketCodec.buildTcp(
                            s.serverIp, s.clientIp, s.serverPort, s.clientPort,
                            0, s.appNextSeq, PacketCodec.TCP_RST or PacketCodec.TCP_ACK
                        )
                    )
                }
            }
            return
        }

        val s = session
        if (!s.connected) return // app retransmits SYN/data until SYN-ACK
        if (dataLen > 0) {
            if (seq == s.appNextSeq) {
                val data = pkt.raw.copyOfRange(dataOff, dataOff + dataLen)
                s.appNextSeq += dataLen
                ioPool.execute {
                    try {
                        s.socket?.getOutputStream()?.apply { write(data); flush() }
                    } catch (e: Exception) { closeTcp(s, reset = true) }
                }
            }
            // ACK what we have (also covers duplicates / gaps -> retransmit).
            writeTun(
                PacketCodec.buildTcp(
                    s.serverIp, s.clientIp, s.serverPort, s.clientPort,
                    s.serverSeq + s.sentToApp, s.appNextSeq, PacketCodec.TCP_ACK
                )
            )
        }
        if (flags and PacketCodec.TCP_FIN != 0) {
            if (seq + dataLen == s.appNextSeq) s.appNextSeq += 1
            ioPool.execute { runCatching { s.socket?.shutdownOutput() } }
            writeTun(
                PacketCodec.buildTcp(
                    s.serverIp, s.clientIp, s.serverPort, s.clientPort,
                    s.serverSeq + s.sentToApp, s.appNextSeq, PacketCodec.TCP_ACK
                )
            )
        }
    }

    private fun tcpReadLoop(s: TcpSession) {
        val buf = ByteArray(16384)
        try {
            val input = s.socket!!.getInputStream()
            while (running && !s.closed) {
                val n = input.read(buf)
                if (n < 0) break
                if (n == 0) continue
                var offset = 0
                while (offset < n) {
                    val chunk = minOf(1400, n - offset)
                    writeTun(
                        PacketCodec.buildTcp(
                            s.serverIp, s.clientIp, s.serverPort, s.clientPort,
                            s.serverSeq + s.sentToApp, s.appNextSeq,
                            PacketCodec.TCP_PSH or PacketCodec.TCP_ACK,
                            buf.copyOfRange(offset, offset + chunk)
                        )
                    )
                    s.sentToApp += chunk
                    offset += chunk
                }
            }
        } catch (e: Exception) {
            // fall through to FIN
        }
        if (!s.closed && running) {
            s.finSent = true
            writeTun(
                PacketCodec.buildTcp(
                    s.serverIp, s.clientIp, s.serverPort, s.clientPort,
                    s.serverSeq + s.sentToApp, s.appNextSeq,
                    PacketCodec.TCP_FIN or PacketCodec.TCP_ACK
                )
            )
            s.sentToApp += 1
        }
        tcpSessions.remove(s.key)
        runCatching { s.socket?.close() }
    }

    private fun closeTcp(s: TcpSession, reset: Boolean) {
        if (s.closed) return
        s.closed = true
        tcpSessions.remove(s.key)
        if (reset && running) {
            writeTun(
                PacketCodec.buildTcp(
                    s.serverIp, s.clientIp, s.serverPort, s.clientPort,
                    s.serverSeq + s.sentToApp, s.appNextSeq, PacketCodec.TCP_RST or PacketCodec.TCP_ACK
                )
            )
        }
        runCatching { s.socket?.close() }
    }

    private fun startForegroundNotification() {
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_ID, "RG Guard Firewall", NotificationManager.IMPORTANCE_LOW)
        )
        val openIntent = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val stopIntent = PendingIntent.getService(
            this, 1,
            Intent(this, GuardVpnService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("RG Guard Firewall is on")
            .setContentText("Local firewall/DNS protection (${trustStore.mode().title}). Tap to open.")
            .setSmallIcon(android.R.drawable.ic_lock_lock)
            .setContentIntent(openIntent)
            .addAction(android.R.drawable.ic_menu_close_clear_cancel, "Turn off", stopIntent)
            .setOngoing(true)
            .build()
        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(NOTIF_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(NOTIF_ID, notification)
        }
    }

    companion object {
        const val ACTION_STOP = "com.aryanrg.rgguard.STOP_FIREWALL"
        private const val CHANNEL_ID = "rg_guard_firewall"
        private const val NOTIF_ID = 1001
        private const val VPN_ADDRESS = "10.111.0.2"
        private const val DNS_ADDRESS = "10.111.0.1"
        private const val UPSTREAM_DNS = "1.1.1.1"

        @Volatile var isRunning: Boolean = false
            private set
        @Volatile var allowedCount: Long = 0
        @Volatile var blockedCount: Long = 0

        fun start(context: Context) {
            val intent = Intent(context, GuardVpnService::class.java)
            if (Build.VERSION.SDK_INT >= 26) context.startForegroundService(intent)
            else context.startService(intent)
        }

        fun stop(context: Context) {
            context.startService(
                Intent(context, GuardVpnService::class.java).setAction(ACTION_STOP)
            )
        }
    }
}
