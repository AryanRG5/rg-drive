package com.aryanrg.rgguard.firewall

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.VpnService
import android.os.Build
import android.os.ParcelFileDescriptor
import androidx.core.app.NotificationCompat
import com.celzero.firestack.intra.Intra
import com.celzero.firestack.intra.Tunnel
import com.aryanrg.rgguard.MainActivity
import com.aryanrg.rgguard.threat.BlocklistStore
import com.aryanrg.rgguard.trust.TrustStore
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import kotlin.concurrent.thread

/**
 * RG Guard firewall service. The traffic engine is Firestack
 * (celzero/firestack, MPL-2.0 — RethinkDNS's userspace TCP/UDP
 * firewall/DNS/WireGuard engine), built from pinned source in CI
 * (Go + NDK + gomobile) and integrated via [FirestackBridge].
 *
 * Traffic stays on the phone: TUN -> firestack netstack -> RG Guard
 * rule decision per flow/DNS query -> direct dial (protected socket).
 * Only one Android VPN can run at a time, so enabling this replaces
 * any other VPN app while it is on. Monitor Only is the default;
 * apps are never deleted, disabled or modified.
 */
class GuardVpnService : VpnService() {

    private var tun: ParcelFileDescriptor? = null
    private var tunnel: Tunnel? = null
    @Volatile private var running = false
    private val logPool = Executors.newSingleThreadExecutor()
    private val recentLog = ConcurrentHashMap<String, Long>()

    private lateinit var rules: FirewallRules
    private lateinit var connLog: ConnectionLog
    private lateinit var trustStore: TrustStore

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
        // Firestack connect can block briefly; never on the main thread.
        thread(name = "rg-guard-firestack-start", isDaemon = true) {
            try {
                startFirewall()
            } catch (e: Exception) {
                logEvent("FIREWALL", "Failed to start: ${e.message}")
                stopSelf()
            }
        }
        return START_STICKY
    }

    private fun startFirewall() {
        val builder = Builder()
            .setSession("RG Guard Firewall")
            .setMtu(TUN_MTU)
            .addAddress(VPN_ADDRESS_V4, 24)
            .addAddress(VPN_ADDRESS_V6, 120)
            .addRoute("0.0.0.0", 0)
            .addRoute("::", 0)
            .addDnsServer(FAKE_DNS_V4)
            .addDnsServer(FAKE_DNS_V6)
            .setBlocking(true)
        // RG Guard's own traffic (incl. firestack dials) bypasses the TUN;
        // protect() in the bridge is the second line against loops.
        try { builder.addDisallowedApplication(packageName) } catch (e: Exception) { /* own traffic */ }
        val fd = builder.establish() ?: throw IllegalStateException("VPN permission not granted")
        tun = fd

        val bridge = FirestackBridge(
            service = this,
            rules = rules,
            trustStore = trustStore,
            onConnection = { label, pkg, host, proto, blocked, reason ->
                logConnection(label, pkg, host, proto, blocked, reason)
            },
            onEngineLog = { msg -> logEvent("FIRESTACK", msg) }
        )
        runCatching { Intra.setupConsole(bridge) } // once per process
        runCatching { Intra.logLevel(4, 4, 1) } // warn+
        engineBuild = runCatching { Intra.build(false) }.getOrDefault("")

        val dtr = Intra.newBuiltinDefaultDNS()
        tunnel = Intra.connect(
            fd.fd.toLong(), TUN_MTU.toLong(), TUN_MTU.toLong(),
            "$VPN_ADDRESS_V4/24,$VPN_ADDRESS_V6/120",
            "$FAKE_DNS_V4,$FAKE_DNS_V6",
            dtr, bridge
        )
        running = true
        isRunning = true
        logEvent("FIREWALL", "Firewall started (${trustStore.mode().title}, firestack $engineBuild)")
    }

    private fun stopFirewall() {
        val wasRunning = running
        running = false
        isRunning = false
        runCatching { tunnel?.disconnect() }
        tunnel = null
        runCatching { tun?.close() }
        tun = null
        if (wasRunning) logEvent("FIREWALL", "Firewall stopped")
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
            .setContentText("Firestack firewall/DNS protection (${trustStore.mode().title}). Tap to open.")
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
        private const val TUN_MTU = 1500
        // Firestack Connect2 defaults (dual-stack TUN + fake DNS).
        private const val VPN_ADDRESS_V4 = "10.111.222.1"
        private const val VPN_ADDRESS_V6 = "fd66:f83a:c650::1"
        private const val FAKE_DNS_V4 = "10.111.222.3"
        private const val FAKE_DNS_V6 = "fd66:f83a:c650::3"

        @Volatile var isRunning: Boolean = false
            private set
        @Volatile var allowedCount: Long = 0
        @Volatile var blockedCount: Long = 0
        @Volatile var engineBuild: String = ""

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
