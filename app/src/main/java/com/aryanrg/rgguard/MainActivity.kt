package com.aryanrg.rgguard

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.net.VpnService
import android.os.Build
import android.os.Bundle
import android.provider.OpenableColumns
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Article
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Radar
import androidx.compose.material.icons.filled.PrivacyTip
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.sp
import com.aryanrg.rgguard.device.DeviceSecurity
import com.aryanrg.rgguard.firewall.ConnectionEntry
import com.aryanrg.rgguard.firewall.ConnectionLog
import com.aryanrg.rgguard.firewall.FirewallRules
import com.aryanrg.rgguard.firewall.GuardVpnService
import com.aryanrg.rgguard.logs.EventLogStore
import com.aryanrg.rgguard.model.LogEvent
import com.aryanrg.rgguard.model.ProtectionMode
import com.aryanrg.rgguard.model.ScanResult
import com.aryanrg.rgguard.privacy.PrivacyAudit
import com.aryanrg.rgguard.scanner.ApkAnalyzer
import com.aryanrg.rgguard.scanner.ApkReport
import com.aryanrg.rgguard.scanner.AppScanner
import com.aryanrg.rgguard.trust.TrustStore
import com.aryanrg.rgguard.ui.screens.DashboardScreen
import com.aryanrg.rgguard.network.LanDiscovery
import com.aryanrg.rgguard.network.LanScanResult
import com.aryanrg.rgguard.scanner.SignatureReport
import com.aryanrg.rgguard.scanner.SignatureScanner
import com.aryanrg.rgguard.threat.IpReport
import com.aryanrg.rgguard.threat.IpReputation
import com.aryanrg.rgguard.ui.screens.FirewallScreen
import com.aryanrg.rgguard.ui.screens.IntelScreen
import com.aryanrg.rgguard.wireguard.WireGuardStore
import com.aryanrg.rgguard.ui.screens.LogsScreen
import com.aryanrg.rgguard.ui.screens.NetworkScreen
import com.aryanrg.rgguard.ui.screens.PrivacyScreen
import com.aryanrg.rgguard.ui.screens.ScannerScreen
import com.aryanrg.rgguard.ui.screens.SettingsScreen
import com.aryanrg.rgguard.ui.screens.VaultScreen
import com.aryanrg.rgguard.ui.theme.GuardColors
import com.aryanrg.rgguard.ui.theme.RGGuardTheme
import com.aryanrg.rgguard.vault.VaultEntry
import com.aryanrg.rgguard.vault.VaultStore
import com.aryanrg.rgguard.work.PeriodicScanWorker
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.DateFormat
import java.util.Date

private data class Tab(val title: String, val icon: ImageVector)

private val tabs = listOf(
    Tab("Home", Icons.Filled.Dashboard),
    Tab("Firewall", Icons.Filled.Shield),
    Tab("Scanner", Icons.Filled.Search),
    Tab("Privacy", Icons.Filled.PrivacyTip),
    Tab("Network", Icons.Filled.Wifi),
    Tab("Vault", Icons.Filled.Lock),
    Tab("Intel", Icons.Filled.Radar),
    Tab("Logs", Icons.Filled.Article),
    Tab("Settings", Icons.Filled.Settings)
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Crash guard first: record any future crash instead of guessing.
        com.aryanrg.rgguard.crash.CrashGuard.install(this)
        // 85k-domain blocklist loads off the main thread (was blocking
        // startup); firewall checks simply see it a moment later.
        Thread {
            runCatching { com.aryanrg.rgguard.threat.BlocklistStore.init(this) }
        }.start()
        // WorkManager scheduling must never stop the app opening.
        runCatching {
            PeriodicScanWorker.schedule(this, PeriodicScanWorker.isEnabled(this))
        }
        setContent {
            RGGuardTheme { GuardApp() }
        }
    }
}

@Composable
private fun GuardApp() {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val trustStore = remember { TrustStore(context) }
    val logStore = remember { EventLogStore(context) }
    val rules = remember { FirewallRules(context) }
    val connLog = remember { ConnectionLog(context) }
    val vault = remember { VaultStore(context) }
    val wireGuard = remember { WireGuardStore(context) }

    var tab by remember { mutableIntStateOf(0) }
    var result by remember { mutableStateOf<ScanResult?>(null) }
    var scanning by remember { mutableStateOf(false) }
    var scanError by remember { mutableStateOf<String?>(null) }
    var trusted by remember { mutableStateOf(runCatching { trustStore.trustedPackages() }.getOrDefault(emptySet())) }
    var mode by remember { mutableStateOf(runCatching { trustStore.mode() }.getOrDefault(ProtectionMode.MONITOR)) }
    var events by remember { mutableStateOf<List<LogEvent>>(emptyList()) }
    var connections by remember { mutableStateOf<List<ConnectionEntry>>(emptyList()) }
    var firewallRunning by remember { mutableStateOf(GuardVpnService.isRunning) }
    var allowedCount by remember { mutableLongStateOf(GuardVpnService.allowedCount) }
    var blockedCount by remember { mutableLongStateOf(GuardVpnService.blockedCount) }
    var blockedApps by remember { mutableStateOf(runCatching { rules.blockedApps() }.getOrDefault(emptySet())) }
    var blockedDomains by remember { mutableStateOf(runCatching { rules.customBlockedDomains() }.getOrDefault(emptySet())) }
    var allowedDomains by remember { mutableStateOf(runCatching { rules.customAllowedDomains() }.getOrDefault(emptySet())) }
    var apkReport by remember { mutableStateOf<ApkReport?>(null) }
    var apkStatus by remember { mutableStateOf<String?>(null) }
    var vaultEntries by remember { mutableStateOf<List<VaultEntry>>(emptyList()) }
    var vaultStatus by remember { mutableStateOf<String?>(null) }
    var pendingExport by remember { mutableStateOf<VaultEntry?>(null) }
    var wgSummary by remember { mutableStateOf(runCatching { wireGuard.summary() }.getOrNull()) }
    var wgStatus by remember { mutableStateOf<String?>(null) }
    var sigReport by remember { mutableStateOf<SignatureReport?>(null) }
    var sigStatus by remember { mutableStateOf<String?>(null) }
    var ipReport by remember { mutableStateOf<IpReport?>(null) }
    var lanResult by remember { mutableStateOf<LanScanResult?>(null) }
    var lanScanning by remember { mutableStateOf(false) }
    var periodicScan by remember { mutableStateOf(runCatching { PeriodicScanWorker.isEnabled(context) }.getOrDefault(true)) }

    fun refreshEvents() {
        scope.launch(Dispatchers.IO) {
            val loaded = runCatching { logStore.readAll() }.getOrDefault(emptyList())
            withContext(Dispatchers.Main) { events = loaded }
        }
    }

    fun refreshConnections() {
        scope.launch(Dispatchers.IO) {
            val loaded = runCatching { connLog.readAll() }.getOrDefault(emptyList())
            withContext(Dispatchers.Main) { connections = loaded }
        }
    }

    fun refreshVault() {
        scope.launch(Dispatchers.IO) {
            val loaded = runCatching { vault.entries() }.getOrDefault(emptyList())
            withContext(Dispatchers.Main) { vaultEntries = loaded }
        }
    }

    fun runScan() {
        if (scanning) return
        scanning = true
        scanError = null
        scope.launch(Dispatchers.IO) {
          try {
            val apps = AppScanner(context).scan()
            val scan = ScanResult(
                apps = apps,
                privacyGroups = PrivacyAudit.audit(apps),
                deviceChecks = DeviceSecurity(context).checks(),
                scannedAtMillis = System.currentTimeMillis()
            )
            trustStore.setLastScanMillis(scan.scannedAtMillis)
            logStore.append(
                "SCAN",
                "Scanned ${apps.size} apps. High-risk: ${scan.highRiskCount}. " +
                    "Accessibility enabled: ${scan.accessibilityCount}. " +
                    "Device admins: ${scan.deviceAdminCount}. Score: ${scan.securityScore}/100."
            )
            apps.filter { it.score >= 70 && it.packageName !in trusted }.take(10).forEach { app ->
                logStore.append("HIGH_RISK", "${app.label} (${app.packageName}) scored ${app.score}: " +
                    app.reasons.joinToString("; "))
            }
            val loadedEvents = runCatching { logStore.readAll() }.getOrDefault(emptyList())
            withContext(Dispatchers.Main) {
                result = scan
                events = loadedEvents
            }
          } catch (e: Exception) {
            // A scan failure must never close the app (v0.4 crash):
            // show the reason on the dashboard instead.
            withContext(Dispatchers.Main) {
                scanError = "Scan could not finish: ${e.javaClass.simpleName}: ${e.message}"
            }
          } finally {
            withContext(Dispatchers.Main) { scanning = false }
          }
        }
    }

    val notificationPermission = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { /* alerts simply stay off if denied */ }

    fun askNotifications() {
        if (Build.VERSION.SDK_INT >= 33) {
            notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    val vpnConsent = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { res ->
        if (res.resultCode == Activity.RESULT_OK) {
            GuardVpnService.start(context)
        }
    }

    fun toggleFirewall(on: Boolean) {
        if (on) {
            askNotifications()
            val prepare = VpnService.prepare(context)
            if (prepare != null) vpnConsent.launch(prepare)
            else GuardVpnService.start(context)
        } else {
            GuardVpnService.stop(context)
        }
    }

    val apkPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            apkStatus = "Analysing APK…"
            scope.launch(Dispatchers.IO) {
                try {
                    val report = ApkAnalyzer.analyze(context, uri)
                    logStore.append(
                        "APK_CHECK",
                        "${report.label} (${report.packageName}) v${report.versionName} " +
                            "score ${report.score} sha256 ${report.sha256.take(16)}…"
                    )
                    withContext(Dispatchers.Main) {
                        apkReport = report
                        apkStatus = null
                    }
                    refreshEvents()
                } catch (e: Exception) {
                    withContext(Dispatchers.Main) {
                        apkStatus = "Could not analyse: ${e.message}"
                    }
                }
            }
        }
    }

    fun displayName(uri: android.net.Uri): String {
        var name = "file"
        context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
            val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (idx >= 0 && cursor.moveToFirst()) name = cursor.getString(idx) ?: name
        }
        return name
    }

    val vaultPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            vaultStatus = "Encrypting into vault…"
            scope.launch(Dispatchers.IO) {
                try {
                    val entry = vault.add(uri, displayName(uri))
                    logStore.append("VAULT", "Added ${entry.name} to encrypted vault")
                    withContext(Dispatchers.Main) { vaultStatus = "Added ${entry.name} to vault." }
                    refreshVault(); refreshEvents()
                } catch (e: Exception) {
                    withContext(Dispatchers.Main) { vaultStatus = "Vault add failed: ${e.message}" }
                }
            }
        }
    }

    val vaultExport = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("*/*")
    ) { uri ->
        val entry = pendingExport
        if (uri != null && entry != null) {
            scope.launch(Dispatchers.IO) {
                try {
                    vault.export(entry, uri)
                    logStore.append("VAULT", "Exported ${entry.name} from vault")
                    withContext(Dispatchers.Main) { vaultStatus = "Exported ${entry.name}." }
                    refreshEvents()
                } catch (e: Exception) {
                    withContext(Dispatchers.Main) { vaultStatus = "Export failed: ${e.message}" }
                }
            }
        }
        pendingExport = null
    }

    val wgPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            wgStatus = "Importing WireGuard config…"
            scope.launch(Dispatchers.IO) {
                try {
                    val text = context.contentResolver.openInputStream(uri)?.bufferedReader()?.readText()
                        ?: throw IllegalArgumentException("Could not open the selected file")
                    val config = wireGuard.save(displayName(uri), text)
                    logStore.append("WIREGUARD", "Imported config ${config.name}, endpoint ${config.endpoint}")
                    withContext(Dispatchers.Main) {
                        wgSummary = wireGuard.summary()
                        wgStatus = "Config imported and stored encrypted."
                    }
                    refreshEvents()
                } catch (e: Exception) {
                    withContext(Dispatchers.Main) { wgStatus = "Import failed: ${e.message}" }
                }
            }
        }
    }

    val sigPicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            sigStatus = "Scanning signatures…"
            scope.launch(Dispatchers.IO) {
                try {
                    val report = SignatureScanner.scanUri(context, uri, displayName(uri))
                    logStore.append("SIGNATURE", "${report.fileName}: ${report.matches.size} rule(s) matched. ${report.verdict}")
                    withContext(Dispatchers.Main) {
                        sigReport = report
                        sigStatus = null
                    }
                    refreshEvents()
                } catch (e: Exception) {
                    withContext(Dispatchers.Main) { sigStatus = "Scan failed: ${e.message}" }
                }
            }
        }
    }

    LaunchedEffect(Unit) {
        refreshEvents()
        refreshConnections()
        refreshVault()
        runScan()
        while (true) {
            firewallRunning = GuardVpnService.isRunning
            allowedCount = GuardVpnService.allowedCount
            blockedCount = GuardVpnService.blockedCount
            delay(2000)
        }
    }

    Scaffold(
        containerColor = GuardColors.Background,
        bottomBar = {
            NavigationBar(containerColor = GuardColors.Background) {
                tabs.forEachIndexed { index, item ->
                    NavigationBarItem(
                        selected = tab == index,
                        onClick = {
                            tab = index
                            if (index == 4) refreshConnections()
                            if (index == 5) refreshVault()
                        },
                        icon = { Icon(item.icon, contentDescription = item.title) },
                        label = { Text(item.title, fontSize = 9.sp) },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = GuardColors.TextPrimary,
                            selectedTextColor = GuardColors.RedSoft,
                            unselectedIconColor = GuardColors.TextSecondary,
                            unselectedTextColor = GuardColors.TextSecondary,
                            indicatorColor = GuardColors.Red
                        )
                    )
                }
            }
        }
    ) { padding ->
        Box(Modifier.padding(padding)) {
            when (tab) {
                0 -> DashboardScreen(result, scanning, mode, scanError, onRescan = { runScan() })
                1 -> FirewallScreen(
                    apps = result?.apps.orEmpty(),
                    running = firewallRunning,
                    mode = mode,
                    blockedApps = blockedApps,
                    blockedDomains = blockedDomains,
                    allowedDomains = allowedDomains,
                    allowedCount = allowedCount,
                    blockedCount = blockedCount,
                    onToggleFirewall = { toggleFirewall(it) },
                    onAppBlockedChange = { pkg, blocked ->
                        rules.setAppBlocked(pkg, blocked)
                        blockedApps = rules.blockedApps()
                    },
                    onAddBlockedDomain = { d ->
                        rules.addBlockedDomain(d)
                        blockedDomains = rules.customBlockedDomains()
                        allowedDomains = rules.customAllowedDomains()
                    },
                    onAddAllowedDomain = { d ->
                        rules.addAllowedDomain(d)
                        blockedDomains = rules.customBlockedDomains()
                        allowedDomains = rules.customAllowedDomains()
                    },
                    onRemoveDomain = { d ->
                        rules.removeDomain(d)
                        blockedDomains = rules.customBlockedDomains()
                        allowedDomains = rules.customAllowedDomains()
                    }
                )
                2 -> ScannerScreen(
                    apps = result?.apps.orEmpty(),
                    trusted = trusted,
                    apkReport = apkReport,
                    apkStatus = apkStatus,
                    onPickApk = {
                        apkPicker.launch(arrayOf("application/vnd.android.package-archive", "*/*"))
                    }
                ) { pkg, trust ->
                    trustStore.setTrusted(pkg, trust)
                    trusted = trustStore.trustedPackages()
                    scope.launch(Dispatchers.IO) {
                        logStore.append(
                            if (trust) "TRUST" else "UNTRUST",
                            "$pkg ${if (trust) "trusted by user (warning ignored)" else "trust removed"}"
                        )
                        refreshEvents()
                    }
                }
                3 -> PrivacyScreen(result?.privacyGroups.orEmpty())
                4 -> NetworkScreen(
                    entries = connections,
                    firewallRunning = firewallRunning,
                    onRefresh = { refreshConnections() },
                    onClear = {
                        scope.launch(Dispatchers.IO) {
                            connLog.clear()
                            refreshConnections()
                        }
                    }
                )
                5 -> VaultScreen(
                    entries = vaultEntries,
                    status = vaultStatus,
                    onAdd = { vaultPicker.launch(arrayOf("*/*")) },
                    onExport = { entry ->
                        pendingExport = entry
                        vaultExport.launch(entry.name)
                    },
                    onDelete = { entry ->
                        scope.launch(Dispatchers.IO) {
                            vault.delete(entry)
                            logStore.append("VAULT", "Deleted vault copy of ${entry.name} (user action)")
                            refreshVault(); refreshEvents()
                        }
                    }
                )
                6 -> IntelScreen(
                    wireGuardSummary = wgSummary,
                    wireGuardStatus = wgStatus,
                    onImportWireGuard = { wgPicker.launch(arrayOf("*/*")) },
                    onProbeWireGuard = {
                        wgStatus = "Checking endpoint…"
                        scope.launch(Dispatchers.IO) {
                            val result = wireGuard.probeEndpoint()
                            withContext(Dispatchers.Main) { wgStatus = result }
                        }
                    },
                    onClearWireGuard = {
                        wireGuard.clear()
                        wgSummary = null
                        wgStatus = "WireGuard config removed."
                    },
                    signatureReport = sigReport,
                    signatureStatus = sigStatus,
                    onPickSignatureFile = { sigPicker.launch(arrayOf("*/*")) },
                    ipReport = ipReport,
                    onCheckIp = { ip -> ipReport = IpReputation.check(ip) },
                    lanResult = lanResult,
                    lanScanning = lanScanning,
                    onScanLan = {
                        if (!lanScanning) {
                            lanScanning = true
                            scope.launch(Dispatchers.IO) {
                                val result = LanDiscovery.scan()
                                logStore.append("LAN", "LAN scan ${result.subnet}: ${result.devices.size} device(s) found")
                                withContext(Dispatchers.Main) {
                                    lanResult = result
                                    lanScanning = false
                                }
                                refreshEvents()
                            }
                        }
                    }
                )
                7 -> LogsScreen(
                    events = events,
                    onShare = {
                        val text = events.joinToString("\n") { event ->
                            "${DateFormat.getDateTimeInstance().format(Date(event.timeMillis))} " +
                                "[${event.type}] ${event.message}"
                        }
                        val intent = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_SUBJECT, "RG Guard security log")
                            putExtra(Intent.EXTRA_TEXT, text.ifBlank { "No events." })
                        }
                        context.startActivity(Intent.createChooser(intent, "Share RG Guard log"))
                    },
                    onClear = {
                        scope.launch(Dispatchers.IO) {
                            logStore.clear()
                            logStore.append("LOG", "Log cleared by user")
                            refreshEvents()
                        }
                    }
                )
                else -> SettingsScreen(
                    mode = mode,
                    onModeChange = { newMode ->
                        mode = newMode
                        trustStore.setMode(newMode)
                        scope.launch(Dispatchers.IO) {
                            logStore.append("MODE", "Protection mode set to ${newMode.title}")
                            refreshEvents()
                        }
                    },
                    trustedCount = trusted.size,
                    onClearTrusted = {
                        trustStore.clearTrusted()
                        trusted = emptySet()
                    },
                    periodicScan = periodicScan,
                    onPeriodicScanChange = { enabled ->
                        periodicScan = enabled
                        if (enabled) askNotifications()
                        PeriodicScanWorker.setEnabled(context, enabled)
                    }
                )
            }
        }
    }
}
