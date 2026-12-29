package com.aryanrg.rgguard.firewall

import android.net.ConnectivityManager
import android.net.VpnService
import android.os.Build
import android.os.Process
import com.celzero.firestack.backend.Backend
import com.celzero.firestack.backend.DNSOpts
import com.celzero.firestack.backend.DNSSummary
import com.celzero.firestack.backend.DomainOpts
import com.celzero.firestack.backend.LogConsumer
import com.celzero.firestack.backend.ServerSummary
import com.celzero.firestack.backend.Tab
import com.celzero.firestack.intra.Bridge
import com.celzero.firestack.intra.Console
import com.celzero.firestack.intra.FlowSummary
import com.celzero.firestack.intra.Mark
import com.celzero.firestack.intra.PreMark
import com.aryanrg.rgguard.model.ProtectionMode
import com.aryanrg.rgguard.threat.ThreatCategory
import com.aryanrg.rgguard.threat.ThreatIntel
import com.aryanrg.rgguard.trust.TrustStore
import java.net.InetSocketAddress

/**
 * Adapter between RG Guard rules and the Firestack engine
 * (celzero/firestack, MPL-2.0 — the RethinkDNS userspace TCP/UDP
 * firewall/DNS/WireGuard engine, built from pinned source in CI).
 *
 * Firestack calls [flow] before every connection and [onQuery] before
 * every DNS query; RG Guard answers with its own rules:
 *  - Monitor Only (default): log only, except explicit user rules.
 *  - Balanced: also block known malware domains.
 *  - Strict: also block tracker/ad domains incl. the 85k blocklist.
 * Nothing here deletes, disables or modifies any app, and a modified
 * app is never blocked merely for being modified.
 */
class FirestackBridge(
    private val service: VpnService,
    private val rules: FirewallRules,
    private val trustStore: TrustStore,
    private val onConnection: (label: String, pkg: String, host: String, proto: String, blocked: Boolean, reason: String) -> Unit,
    private val onEngineLog: (String) -> Unit
) : Bridge, Console {

    // ---------- decision helpers ----------
    private fun categoryBlocked(cat: ThreatCategory?): Boolean = when (cat) {
        null -> false
        ThreatCategory.CUSTOM -> true // user's own rule, every mode
        ThreatCategory.MALWARE -> trustStore.mode() != ProtectionMode.MONITOR
        ThreatCategory.TRACKER, ThreatCategory.AD ->
            trustStore.mode() == ProtectionMode.STRICT
    }

    private fun domainDecision(domain: String): Pair<Boolean, String> {
        if (domain.isBlank() || rules.isDomainAllowed(domain)) return false to "allowed by you"
        val cat = ThreatIntel.categorize(domain, rules.customBlockedDomains())
        return if (categoryBlocked(cat)) true to "blocked: ${cat!!.name.lowercase()} domain"
        else false to if (cat == null) "allowed" else "monitored: ${cat.name.lowercase()} domain"
    }

    private fun packageForUid(uid: Int): Pair<String, String> {
        if (uid < 0) return "" to "Unknown app"
        return try {
            val pkg = service.packageManager.getPackagesForUid(uid)?.firstOrNull()
                ?: return "" to "UID $uid"
            val label = try {
                service.packageManager.getApplicationLabel(
                    service.packageManager.getApplicationInfo(pkg, 0)
                ).toString()
            } catch (e: Exception) { pkg }
            pkg to label
        } catch (e: Exception) { "" to "UID $uid" }
    }

    /** Resolve owner uid via Android when firestack could not. */
    private fun ownerUid(protocol: Int, src: String, dst: String): Int {
        if (Build.VERSION.SDK_INT < 29) return -1
        return try {
            val s = parseAddrPort(src) ?: return -1
            val d = parseAddrPort(dst) ?: return -1
            service.getSystemService(ConnectivityManager::class.java)
                .getConnectionOwnerUid(protocol, s, d)
        } catch (e: Exception) { -1 }
    }

    private fun parseAddrPort(s: String): InetSocketAddress? {
        // Go netip AddrPort string: "1.2.3.4:443" or "[fd66::1]:443"
        val i = s.lastIndexOf(':')
        if (i <= 0) return null
        val host = s.substring(0, i).removeSurrounding("[", "]")
        val port = s.substring(i + 1).toIntOrNull() ?: return null
        return InetSocketAddress(host, port)
    }

    // ---------- FlowListener ----------
    override fun preflow(protocol: Int, uid: Int, cid: String, src: String, dst: String): PreMark {
        val resolved = if (uid >= 0) uid else ownerUid(protocol, src, dst)
        return PreMark().apply {
            setUID(resolved.toString())
            setIsUidSelf(resolved == Process.myUid())
        }
    }

    override fun flow(
        protocol: Int, uid: Int, cid: String, src: String, dst: String,
        origdsts: String, domains: String, probableDomains: String,
        blocklists: String, dstIsAlg: Boolean
    ): Mark {
        val resolvedUid = if (uid >= 0) uid else ownerUid(protocol, src, dst)
        val (pkg, label) = packageForUid(resolvedUid)
        val domain = domains.split(',').firstOrNull { it.isNotBlank() }
            ?: probableDomains.split(',').firstOrNull { it.isNotBlank() } ?: ""
        val proto = when (protocol) { 6 -> "TCP"; 17 -> "UDP"; 1 -> "ICMP"; else -> "IP$protocol" }
        val host = domain.ifBlank { dst }

        val (blocked, reason) = when {
            pkg.isNotBlank() && pkg in rules.blockedApps() ->
                true to "blocked: internet off for this app (your rule)"
            domain.isNotBlank() -> domainDecision(domain)
            else -> false to "allowed"
        }
        onConnection(label, pkg, host, proto, blocked, reason)
        return Mark().apply {
            setPIDCSV(if (blocked) Backend.Block else Backend.Exit)
            setCID(cid)
            setUID(resolvedUid.toString())
        }
    }

    override fun inflow(protocol: Int, uid: Int, cid: String, src: String, dst: String): Mark =
        Mark().apply { setPIDCSV(Backend.Exit); setCID(cid); setUID(uid.toString()) }

    override fun flowing(m: Mark?) { /* final mark already logged in flow() */ }

    override fun postflow(summary: FlowSummary?) {
        // Connection already logged at flow() time with the decision.
    }

    // ---------- DNSListener ----------
    override fun onPrequery(who: String, fid: String, uid: String, domain: String, qtyp: Long): DomainOpts? = null

    override fun onQuery(who: String, fid: String, uid: String, domain: String, qtyp: Long): DNSOpts {
        val (blocked, reason) = domainDecision(domain)
        val (pkg, label) = packageForUid(uid.toIntOrNull() ?: -1)
        if (blocked || ThreatIntel.categorize(domain, rules.customBlockedDomains()) != null) {
            onConnection(label, pkg, domain, "DNS", blocked, reason)
        }
        return DNSOpts().apply {
            setUID(uid)
            if (blocked) setTIDCSV(Backend.BlockAll)
            else if (rules.isDomainAllowed(domain)) setNOBLOCK(true)
        }
    }

    override fun onUpstreamAnswer(
        who: String, fid: String, smm: DNSSummary?, forPref: DNSOpts?, unmodifiedipcsv: String
    ): DNSOpts? = null

    override fun onResponse(summary: DNSSummary?) { /* logged in onQuery */ }
    override fun onDNSAdded(id: String) { onEngineLog("DNS transport added: $id") }
    override fun onDNSRemoved(id: String) { onEngineLog("DNS transport removed: $id") }
    override fun onDNSStopped() { onEngineLog("DNS transports stopped") }

    // ---------- ServerListener / ProxyListener ----------
    override fun svcRoute(sid: String, pid: String, cid: String, network: String, sipport: String, dipport: String): Tab =
        Tab().apply { setCID(cid); setBlock(false) }

    override fun onSvcComplete(summary: ServerSummary?) {}
    override fun onProxyAdded(id: String, handle: String) { onEngineLog("Proxy added: $id") }
    override fun onProxyRemoved(id: String, handle: String) {}
    override fun onProxyUpdated(id: String, handle: String) {}
    override fun onProxyStopped(id: String, handle: String) {}
    override fun onProxiesStopped() {}

    // ---------- Controller (socket protect/bind) ----------
    override fun protect(who: String, fd: Long) {
        // Exempt firestack's own sockets from the TUN so they cannot loop.
        runCatching { service.protect(fd.toInt()) }
    }

    override fun bind4(who: String, addrport: String, fd: Long) {
        runCatching { service.protect(fd.toInt()) }
    }

    override fun bind6(who: String, addrport: String, fd: Long) {
        runCatching { service.protect(fd.toInt()) }
    }

    // ---------- Console ----------
    override fun log(level: Int, msg: String) {
        if (level <= 4) onEngineLog(msg.take(300)) // warn/error only, no spam
    }

    override fun logFD(readAfterDup: Long): Boolean = false // use log() callback
    override fun logMemFD(fd1: Long, fd2: Long, size: Long, slotsize: Long): LogConsumer? = null
}
