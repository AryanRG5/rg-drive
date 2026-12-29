package com.aryanrg.rgguard.ui.screens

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
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aryanrg.rgguard.model.CheckStatus
import com.aryanrg.rgguard.model.ProtectionMode
import com.aryanrg.rgguard.model.ScanResult
import com.aryanrg.rgguard.ui.theme.GuardColors
import java.text.DateFormat
import java.util.Date

@Composable
fun DashboardScreen(
    result: ScanResult?,
    scanning: Boolean,
    mode: ProtectionMode,
    onRescan: () -> Unit
) {
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("RG GUARD", fontSize = 26.sp, fontWeight = FontWeight.ExtraBold, color = GuardColors.TextPrimary)
        Text(
            "Advanced Android security · Monitor only · Nothing is deleted or blocked without you",
            color = GuardColors.TextSecondary, fontSize = 13.sp
        )

        GuardCard {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                if (scanning && result == null) {
                    CircularProgressIndicator(color = GuardColors.Red)
                    Spacer(Modifier.height(12.dp))
                    Text("Scanning installed apps…", color = GuardColors.TextSecondary)
                } else if (result != null) {
                    ScoreRing(result.securityScore)
                    Spacer(Modifier.height(8.dp))
                    Text(
                        when {
                            result.securityScore >= 80 -> "Device posture looks good"
                            result.securityScore >= 55 -> "Review the warnings below"
                            else -> "Attention needed — review high-risk apps"
                        },
                        color = GuardColors.TextPrimary, fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        "Last scan: " + DateFormat.getDateTimeInstance().format(Date(result.scannedAtMillis)),
                        color = GuardColors.TextSecondary, fontSize = 12.sp
                    )
                }
            }
        }

        if (result != null) {
            GuardCard {
                SectionTitle("Protection status")
                StatRow("Mode", mode.title, GuardColors.RedSoft)
                StatRow("Apps monitored", "${result.apps.size}")
                StatRow(
                    "High-risk apps (score 45+)", "${result.highRiskCount}",
                    if (result.highRiskCount > 0) GuardColors.RedSoft else GuardColors.Green
                )
                StatRow(
                    "Accessibility services enabled", "${result.accessibilityCount}",
                    if (result.accessibilityCount > 0) GuardColors.Amber else GuardColors.Green
                )
                StatRow(
                    "Device administrators", "${result.deviceAdminCount}",
                    if (result.deviceAdminCount > 0) GuardColors.Amber else GuardColors.Green
                )
                StatRow(
                    "Device warnings",
                    "${result.deviceChecks.count { it.status == CheckStatus.WARN }}",
                    if (result.deviceChecks.any { it.status == CheckStatus.WARN }) GuardColors.Amber
                    else GuardColors.Green
                )
            }

            GuardCard {
                SectionTitle("Top risk apps")
                val top = result.apps.filter { it.score >= 20 }.take(5)
                if (top.isEmpty()) {
                    Text("No app scored 20 or above.", color = GuardColors.Green)
                } else {
                    top.forEach { app ->
                        Row(
                            Modifier.fillMaxWidth().padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(app.label, color = GuardColors.TextPrimary, fontWeight = FontWeight.SemiBold)
                                Text(app.packageName, color = GuardColors.TextSecondary, fontSize = 11.sp)
                            }
                            RiskChip(app.score, app.level)
                        }
                    }
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    "A high score means \"review this app\" — it is not proof of malware. " +
                        "Modified apps are never auto-deleted or blocked.",
                    color = GuardColors.TextSecondary, fontSize = 12.sp
                )
            }
        }

        if (result != null) {
            GuardCard {
                SectionTitle("Device security")
                result.deviceChecks.forEach { check ->
                    StatRow(
                        check.title,
                        check.status.name,
                        when (check.status) {
                            CheckStatus.PASS -> GuardColors.Green
                            CheckStatus.WARN -> GuardColors.Amber
                            CheckStatus.INFO -> GuardColors.TextSecondary
                        }
                    )
                    Text(check.detail, color = GuardColors.TextSecondary, fontSize = 11.sp)
                }
            }
        }

        Button(
            onClick = onRescan,
            enabled = !scanning,
            modifier = Modifier.fillMaxWidth().height(52.dp),
            colors = ButtonDefaults.buttonColors(containerColor = GuardColors.Red)
        ) {
            Text(if (scanning) "Scanning…" else "Run full scan", fontWeight = FontWeight.Bold)
        }
        Spacer(Modifier.height(8.dp))
    }
}
