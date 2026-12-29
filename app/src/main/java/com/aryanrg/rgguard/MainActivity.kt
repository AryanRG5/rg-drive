package com.aryanrg.rgguard

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Article
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.PrivacyTip
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Shield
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import com.aryanrg.rgguard.device.DeviceSecurity
import com.aryanrg.rgguard.logs.EventLogStore
import com.aryanrg.rgguard.model.LogEvent
import com.aryanrg.rgguard.model.ProtectionMode
import com.aryanrg.rgguard.model.ScanResult
import com.aryanrg.rgguard.privacy.PrivacyAudit
import com.aryanrg.rgguard.scanner.AppScanner
import com.aryanrg.rgguard.trust.TrustStore
import com.aryanrg.rgguard.ui.screens.DashboardScreen
import com.aryanrg.rgguard.ui.screens.DeviceScreen
import com.aryanrg.rgguard.ui.screens.LogsScreen
import com.aryanrg.rgguard.ui.screens.PrivacyScreen
import com.aryanrg.rgguard.ui.screens.ScannerScreen
import com.aryanrg.rgguard.ui.screens.SettingsScreen
import com.aryanrg.rgguard.ui.theme.GuardColors
import com.aryanrg.rgguard.ui.theme.RGGuardTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.DateFormat
import java.util.Date

private data class Tab(val title: String, val icon: ImageVector)

private val tabs = listOf(
    Tab("Dashboard", Icons.Filled.Dashboard),
    Tab("Scanner", Icons.Filled.Search),
    Tab("Privacy", Icons.Filled.PrivacyTip),
    Tab("Device", Icons.Filled.Shield),
    Tab("Logs", Icons.Filled.Article),
    Tab("Settings", Icons.Filled.Settings)
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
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

    var tab by remember { mutableIntStateOf(0) }
    var result by remember { mutableStateOf<ScanResult?>(null) }
    var scanning by remember { mutableStateOf(false) }
    var trusted by remember { mutableStateOf(trustStore.trustedPackages()) }
    var mode by remember { mutableStateOf(trustStore.mode()) }
    var events by remember { mutableStateOf<List<LogEvent>>(emptyList()) }

    fun refreshEvents() {
        scope.launch(Dispatchers.IO) {
            val loaded = logStore.readAll()
            withContext(Dispatchers.Main) { events = loaded }
        }
    }

    fun runScan() {
        if (scanning) return
        scanning = true
        scope.launch(Dispatchers.IO) {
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
            // Alert-worthy evidence is logged in every mode; Monitor Only
            // simply does not interrupt the user with notifications.
            apps.filter { it.score >= 70 && it.packageName !in trusted }.take(10).forEach { app ->
                logStore.append("HIGH_RISK", "${app.label} (${app.packageName}) scored ${app.score}: " +
                    app.reasons.joinToString("; "))
            }
            val loadedEvents = logStore.readAll()
            withContext(Dispatchers.Main) {
                result = scan
                events = loadedEvents
                scanning = false
            }
        }
    }

    LaunchedEffect(Unit) {
        refreshEvents()
        runScan()
    }

    Scaffold(
        containerColor = GuardColors.Background,
        bottomBar = {
            NavigationBar(containerColor = GuardColors.Surface) {
                tabs.forEachIndexed { index, item ->
                    NavigationBarItem(
                        selected = tab == index,
                        onClick = { tab = index },
                        icon = { Icon(item.icon, contentDescription = item.title) },
                        label = { Text(item.title) },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = GuardColors.RedSoft,
                            selectedTextColor = GuardColors.RedSoft,
                            unselectedIconColor = GuardColors.TextSecondary,
                            unselectedTextColor = GuardColors.TextSecondary,
                            indicatorColor = GuardColors.SurfaceVariant
                        )
                    )
                }
            }
        }
    ) { padding ->
        androidx.compose.foundation.layout.Box(Modifier.padding(padding)) {
            when (tab) {
                0 -> DashboardScreen(result, scanning, mode, onRescan = { runScan() })
                1 -> ScannerScreen(result?.apps.orEmpty(), trusted) { pkg, trust ->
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
                2 -> PrivacyScreen(result?.privacyGroups.orEmpty())
                3 -> DeviceScreen(result?.deviceChecks.orEmpty())
                4 -> LogsScreen(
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
                    }
                )
            }
        }
    }
}
