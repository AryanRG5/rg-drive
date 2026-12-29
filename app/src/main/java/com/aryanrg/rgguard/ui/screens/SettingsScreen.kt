package com.aryanrg.rgguard.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aryanrg.rgguard.model.ProtectionMode
import com.aryanrg.rgguard.ui.theme.GuardColors

@Composable
fun SettingsScreen(
    mode: ProtectionMode,
    onModeChange: (ProtectionMode) -> Unit,
    trustedCount: Int,
    onClearTrusted: () -> Unit,
    periodicScan: Boolean,
    onPeriodicScanChange: (Boolean) -> Unit
) {
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("Settings", fontSize = 22.sp, fontWeight = FontWeight.ExtraBold, color = GuardColors.TextPrimary)

        GuardCard {
            SectionTitle("Protection mode")
            ProtectionMode.entries.forEach { entry ->
                Row(
                    Modifier.fillMaxWidth().clickable { onModeChange(entry) }.padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    RadioButton(
                        selected = mode == entry,
                        onClick = { onModeChange(entry) },
                        colors = RadioButtonDefaults.colors(selectedColor = GuardColors.Red)
                    )
                    Column {
                        Text(entry.title, color = GuardColors.TextPrimary, fontWeight = FontWeight.SemiBold)
                        Text(entry.description, color = GuardColors.TextSecondary, fontSize = 12.sp)
                    }
                }
            }
            Spacer(Modifier.height(4.dp))
            Text(
                "No mode ever deletes, uninstalls, quarantines or disables an app. " +
                    "You always decide.",
                color = GuardColors.Green, fontSize = 12.sp
            )
        }

        GuardCard {
            SectionTitle("Periodic background scan")
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Re-scan every 12 hours", color = GuardColors.TextPrimary, fontWeight = FontWeight.SemiBold)
                    Text(
                        "Battery-friendly. Monitor Only logs silently; Balanced/Strict notify you. " +
                            "Notification permission may be asked.",
                        color = GuardColors.TextSecondary, fontSize = 12.sp
                    )
                }
                androidx.compose.material3.Switch(
                    checked = periodicScan,
                    onCheckedChange = onPeriodicScanChange
                )
            }
        }

        GuardCard {
            SectionTitle("Trusted apps")
            Text(
                "$trustedCount app(s) trusted — their warnings are ignored. " +
                    "Trusting never modifies the app itself.",
                color = GuardColors.TextSecondary, fontSize = 13.sp
            )
            Spacer(Modifier.height(8.dp))
            OutlinedButton(onClick = onClearTrusted) { Text("Clear all trusted apps") }
        }

        GuardCard {
            SectionTitle("Permissions RG Guard uses")
            Text(
                "• QUERY_ALL_PACKAGES — to list and audit installed apps.\n" +
                    "• VPN service — only when you turn the firewall on; traffic is checked on-phone, then forwarded.\n" +
                    "• Notifications — firewall status + scan alerts (Balanced/Strict).\n" +
                    "• No root, no accessibility, no device-admin, no overlay. No telemetry, no account.",
                color = GuardColors.TextSecondary, fontSize = 13.sp
            )
        }

        GuardCard {
            SectionTitle("Honest limitations")
            Text(
                "The firewall sees IPv4 traffic and plain DNS. Apps using DNS-over-HTTPS or IPv6 " +
                    "can bypass DNS filtering. RG Guard cannot remove malware, revoke permissions, " +
                    "or see inside other apps without root, and no app can detect every spyware " +
                    "technique. Keep Play Protect and Verified Boot on.",
                color = GuardColors.TextSecondary, fontSize = 13.sp
            )
        }

        Text(
            "RG Guard 0.2.0 · by HOM Nexora Technology · Firewall, scanner, privacy, vault",
            color = GuardColors.TextSecondary, fontSize = 11.sp
        )
        Spacer(Modifier.height(8.dp))
    }
}
