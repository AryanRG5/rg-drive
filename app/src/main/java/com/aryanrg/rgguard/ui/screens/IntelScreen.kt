package com.aryanrg.rgguard.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aryanrg.rgguard.network.LanScanResult
import com.aryanrg.rgguard.scanner.SignatureReport
import com.aryanrg.rgguard.threat.IpReport
import com.aryanrg.rgguard.ui.theme.GuardColors

@Composable
fun IntelScreen(
    wireGuardSummary: String?,
    wireGuardStatus: String?,
    onImportWireGuard: () -> Unit,
    onProbeWireGuard: () -> Unit,
    onClearWireGuard: () -> Unit,
    signatureReport: SignatureReport?,
    signatureStatus: String?,
    onPickSignatureFile: () -> Unit,
    ipReport: IpReport?,
    onCheckIp: (String) -> Unit,
    lanResult: LanScanResult?,
    lanScanning: Boolean,
    onScanLan: () -> Unit
) {
    var ipInput by remember { mutableStateOf("") }
    LazyColumn(
        Modifier.fillMaxSize().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Text("Threat Intelligence", fontSize = 22.sp, fontWeight = FontWeight.ExtraBold, color = GuardColors.TextPrimary)
            Text(
                "All checks run on this phone. No cloud lookup, no telemetry.",
                color = GuardColors.TextSecondary, fontSize = 12.sp
            )
            Spacer(Modifier.height(8.dp))

            SectionTitle("WireGuard")
            GuardCard {
                Text(
                    wireGuardSummary ?: "No WireGuard config imported yet.",
                    color = GuardColors.TextPrimary, fontSize = 13.sp
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    "Android allows one VPN slot, used by the RG Guard firewall. " +
                        "Your config is validated and stored encrypted here; the tunnel " +
                        "cannot run at the same time as the firewall, so RG Guard does not fake it.",
                    color = GuardColors.TextSecondary, fontSize = 12.sp
                )
                wireGuardStatus?.let {
                    Spacer(Modifier.height(6.dp))
                    Text(it, color = GuardColors.Amber, fontSize = 12.sp)
                }
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = onImportWireGuard) { Text("Import .conf") }
                    if (wireGuardSummary != null) {
                        OutlinedButton(onClick = onProbeWireGuard) { Text("Check endpoint") }
                        OutlinedButton(onClick = onClearWireGuard) { Text("Remove") }
                    }
                }
            }
            Spacer(Modifier.height(12.dp))

            SectionTitle("Signature Scan (YARA-like local rules)")
            GuardCard {
                Text(
                    "Pick any file/APK. Local string rules check for spyware, overlay, " +
                        "miner, hooking and dynamic-code indicators. Read-only; nothing is deleted.",
                    color = GuardColors.TextSecondary, fontSize = 12.sp
                )
                signatureStatus?.let {
                    Spacer(Modifier.height(6.dp))
                    Text(it, color = GuardColors.Amber, fontSize = 12.sp)
                }
                signatureReport?.let { report ->
                    Spacer(Modifier.height(6.dp))
                    Text(report.verdict, color = GuardColors.TextPrimary, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    Text(
                        "${report.fileName} · ${report.scannedBytes / 1024} KB scanned · ${report.matches.size} rule(s) matched",
                        color = GuardColors.TextSecondary, fontSize = 12.sp
                    )
                    report.matches.forEach { match ->
                        Spacer(Modifier.height(6.dp))
                        Text(
                            "[${match.severity}/5] ${match.title}",
                            color = if (match.severity >= 4) GuardColors.RedSoft else GuardColors.Amber,
                            fontWeight = FontWeight.SemiBold, fontSize = 13.sp
                        )
                        Text(match.description, color = GuardColors.TextSecondary, fontSize = 12.sp)
                        Text(
                            "Matched: ${match.matchedStrings.joinToString(", ")} @ offset ${match.firstOffset}",
                            color = GuardColors.TextSecondary, fontSize = 11.sp
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
                Button(onClick = onPickSignatureFile) { Text("Pick file to scan") }
            }
            Spacer(Modifier.height(12.dp))

            SectionTitle("IP Reputation (local)")
            GuardCard {
                OutlinedTextField(
                    value = ipInput,
                    onValueChange = { ipInput = it },
                    label = { Text("IP address, e.g. 8.8.8.8") },
                    singleLine = true
                )
                Spacer(Modifier.height(8.dp))
                Button(onClick = { onCheckIp(ipInput) }) { Text("Check IP") }
                ipReport?.let { report ->
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "${report.ip} — ${report.category}",
                        color = GuardColors.TextPrimary, fontWeight = FontWeight.Bold, fontSize = 13.sp
                    )
                    Text("Local risk score: ${report.riskScore}/100", color = GuardColors.TextSecondary, fontSize = 12.sp)
                    report.reasons.forEach { reason ->
                        Text("• $reason", color = GuardColors.TextSecondary, fontSize = 12.sp)
                    }
                }
            }
            Spacer(Modifier.height(12.dp))

            SectionTitle("Local Network Devices")
            GuardCard {
                Text(
                    "Scan your Wi-Fi network for connected devices (ARP table + port probe). " +
                        "Only your own LAN, only when you tap Scan.",
                    color = GuardColors.TextSecondary, fontSize = 12.sp
                )
                Spacer(Modifier.height(8.dp))
                Button(onClick = onScanLan, enabled = !lanScanning) {
                    Text(if (lanScanning) "Scanning…" else "Scan LAN")
                }
                lanResult?.let { result ->
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "This phone: ${result.localIp ?: "—"} · Subnet: ${result.subnet ?: "—"} · Devices: ${result.devices.size}",
                        color = GuardColors.TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold
                    )
                    Text(result.note, color = GuardColors.TextSecondary, fontSize = 11.sp)
                }
            }
        }
        items(lanResult?.devices.orEmpty()) { device ->
            GuardCard {
                Column {
                    Text(
                        device.ip + if (device.isThisDevice) "  (this phone)" else "",
                        color = GuardColors.TextPrimary, fontWeight = FontWeight.SemiBold, fontSize = 14.sp
                    )
                    Text(
                        listOfNotNull(
                            device.hostname,
                            device.mac?.let { "MAC $it" },
                            if (device.openPorts.isNotEmpty()) "Ports ${device.openPorts.joinToString(", ")}" else null
                        ).joinToString(" · ").ifBlank { "No hostname/MAC/ports visible" },
                        color = GuardColors.TextSecondary, fontSize = 12.sp
                    )
                }
            }
        }
    }
}
