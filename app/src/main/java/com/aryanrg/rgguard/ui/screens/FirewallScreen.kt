package com.aryanrg.rgguard.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aryanrg.rgguard.model.AppRisk
import com.aryanrg.rgguard.model.ProtectionMode
import com.aryanrg.rgguard.threat.ThreatIntel
import com.aryanrg.rgguard.ui.theme.GuardColors

@Composable
fun FirewallScreen(
    apps: List<AppRisk>,
    running: Boolean,
    mode: ProtectionMode,
    blockedApps: Set<String>,
    blockedDomains: Set<String>,
    allowedDomains: Set<String>,
    allowedCount: Long,
    blockedCount: Long,
    onToggleFirewall: (Boolean) -> Unit,
    onAppBlockedChange: (String, Boolean) -> Unit,
    onAddBlockedDomain: (String) -> Unit,
    onAddAllowedDomain: (String) -> Unit,
    onRemoveDomain: (String) -> Unit
) {
    var domainInput by remember { mutableStateOf("") }
    var query by remember { mutableStateOf("") }
    val userApps = apps.filter {
        !it.isSystemApp &&
            (query.isBlank() || it.label.contains(query, true) || it.packageName.contains(query, true))
    }
    LazyColumn(
        Modifier.fillMaxSize().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Text("Firewall & DNS", fontSize = 22.sp, fontWeight = FontWeight.ExtraBold, color = GuardColors.TextPrimary)
            Text(
                "Firestack engine (RethinkDNS core, MPL-2.0). Traffic stays on this phone and is checked, then forwarded. " +
                    "Only one VPN can run at a time, so this replaces any other VPN while on.",
                color = GuardColors.TextSecondary, fontSize = 12.sp
            )
        }
        item {
            GuardCard {
                SectionTitle(if (running) "Firewall ON" else "Firewall OFF")
                StatRow("Mode", mode.title, GuardColors.RedSoft)
                StatRow("Connections allowed (session)", "$allowedCount", GuardColors.Green)
                StatRow("Connections blocked (session)", "$blockedCount", GuardColors.RedSoft)
                StatRow("Local threat list", "${ThreatIntel.totalListed} domains")
                Text(
                    when (mode) {
                        ProtectionMode.MONITOR ->
                            "Monitor Only: everything is logged, nothing auto-blocked. Only your own rules below are enforced."
                        ProtectionMode.BALANCED ->
                            "Balanced: known malware domains are blocked, plus your rules."
                        ProtectionMode.STRICT ->
                            "Strict: malware, tracker and ad domains are blocked, plus your rules."
                    },
                    color = GuardColors.TextSecondary, fontSize = 12.sp
                )
                Spacer(Modifier.height(10.dp))
                Button(
                    onClick = { onToggleFirewall(!running) },
                    modifier = Modifier.fillMaxWidth().height(50.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (running) GuardColors.SurfaceVariant else GuardColors.Red
                    )
                ) {
                    Text(if (running) "Turn firewall OFF" else "Turn firewall ON", fontWeight = FontWeight.Bold)
                }
            }
        }
        item {
            GuardCard {
                SectionTitle("Domain rules")
                OutlinedTextField(
                    value = domainInput, onValueChange = { domainInput = it },
                    label = { Text("Domain, e.g. tracker.example.com") },
                    singleLine = true, modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = {
                        onAddBlockedDomain(domainInput); domainInput = ""
                    }) { Text("Block domain") }
                    OutlinedButton(onClick = {
                        onAddAllowedDomain(domainInput); domainInput = ""
                    }) { Text("Allow domain") }
                }
                if (blockedDomains.isNotEmpty()) {
                    Spacer(Modifier.height(8.dp))
                    Text("Blocked by you:", color = GuardColors.RedSoft, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    blockedDomains.sorted().forEach { d ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(d, color = GuardColors.TextPrimary, fontSize = 13.sp, modifier = Modifier.weight(1f))
                            OutlinedButton(onClick = { onRemoveDomain(d) }) { Text("Remove") }
                        }
                    }
                }
                if (allowedDomains.isNotEmpty()) {
                    Spacer(Modifier.height(8.dp))
                    Text("Always allowed by you:", color = GuardColors.Green, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                    allowedDomains.sorted().forEach { d ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(d, color = GuardColors.TextPrimary, fontSize = 13.sp, modifier = Modifier.weight(1f))
                            OutlinedButton(onClick = { onRemoveDomain(d) }) { Text("Remove") }
                        }
                    }
                }
            }
        }
        item {
            SectionTitle("Per-app internet (your rule only)")
            OutlinedTextField(
                value = query, onValueChange = { query = it },
                label = { Text("Search apps") }, singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Text(
                "Switch OFF = that app gets no internet while the firewall is on. " +
                    "Nothing is blocked unless you switch it off here.",
                color = GuardColors.TextSecondary, fontSize = 12.sp
            )
        }
        items(userApps, key = { it.packageName }) { app ->
            GuardCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(app.label, color = GuardColors.TextPrimary, fontWeight = FontWeight.SemiBold)
                        Text(app.packageName, color = GuardColors.TextSecondary, fontSize = 11.sp)
                    }
                    Text(
                        if (app.packageName in blockedApps) "Internet OFF" else "Internet ON",
                        color = if (app.packageName in blockedApps) GuardColors.RedSoft else GuardColors.Green,
                        fontSize = 12.sp, fontWeight = FontWeight.Bold
                    )
                    Switch(
                        checked = app.packageName !in blockedApps,
                        onCheckedChange = { on -> onAppBlockedChange(app.packageName, !on) },
                        colors = SwitchDefaults.colors(checkedThumbColor = GuardColors.Green)
                    )
                }
            }
        }
    }
}
