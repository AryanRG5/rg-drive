package com.aryanrg.rgguard.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Accessibility
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aryanrg.rgguard.model.CheckStatus
import com.aryanrg.rgguard.model.ProtectionMode
import com.aryanrg.rgguard.model.ScanResult
import com.aryanrg.rgguard.ui.PulseDot
import com.aryanrg.rgguard.ui.guardEntrance
import com.aryanrg.rgguard.ui.theme.GuardColors
import java.text.DateFormat
import java.util.Date

@Composable
fun DashboardScreen(
    result: ScanResult?,
    scanning: Boolean,
    mode: ProtectionMode,
    scanError: String? = null,
    onRescan: () -> Unit
) {
    Column(
        Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(GuardColors.BackgroundTop, GuardColors.Background)
                )
            )
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Hero header: shield mark + wordmark + mode pill
        Row(
            Modifier.fillMaxWidth().guardEntrance(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                Modifier
                    .size(52.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(
                        Brush.verticalGradient(
                            listOf(GuardColors.RedGlow, GuardColors.RedDeep)
                        )
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    Icons.Filled.Shield, contentDescription = "RG Guard",
                    tint = GuardColors.TextPrimary, modifier = Modifier.size(30.dp)
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    "RG GUARD", fontSize = 24.sp, fontWeight = FontWeight.ExtraBold,
                    color = GuardColors.TextPrimary, letterSpacing = 1.sp
                )
                Text(
                    "Advanced Android security",
                    color = GuardColors.TextSecondary, fontSize = 12.sp
                )
            }
            Row(
                Modifier
                    .clip(RoundedCornerShape(50))
                    .background(GuardColors.Green.copy(alpha = 0.12f))
                    .border(1.dp, GuardColors.Green.copy(alpha = 0.4f), RoundedCornerShape(50))
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                PulseDot()
                Spacer(Modifier.width(6.dp))
                Text(
                    mode.title, color = GuardColors.Green,
                    fontSize = 11.sp, fontWeight = FontWeight.Bold
                )
            }
        }
        Text(
            "Nothing is deleted or blocked without you.",
            color = GuardColors.TextMuted, fontSize = 12.sp,
            modifier = Modifier.guardEntrance(1)
        )

        if (scanError != null) {
            GuardCard {
                SectionTitle("Scan problem")
                Text(scanError, color = GuardColors.Amber, fontSize = 13.sp)
                Spacer(Modifier.height(6.dp))
                Text(
                    "The app stayed open. Tap Run full scan to try again.",
                    color = GuardColors.TextMuted, fontSize = 12.sp
                )
            }
        }

        // Score hero card
        GuardCard {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                if (scanning && result == null) {
                    CircularProgressIndicator(color = GuardColors.Red)
                    Spacer(Modifier.height(12.dp))
                    Text("Scanning installed apps…", color = GuardColors.TextSecondary)
                } else if (result != null) {
                    ScoreRing(result.securityScore)
                    Spacer(Modifier.height(10.dp))
                    Text(
                        when {
                            result.securityScore >= 80 -> "Device posture looks good"
                            result.securityScore >= 55 -> "Review the warnings below"
                            else -> "Attention needed — review high-risk apps"
                        },
                        color = GuardColors.TextPrimary, fontWeight = FontWeight.SemiBold,
                        fontSize = 15.sp
                    )
                    Text(
                        "Last scan: " + DateFormat.getDateTimeInstance()
                            .format(Date(result.scannedAtMillis)),
                        color = GuardColors.TextMuted, fontSize = 12.sp
                    )
                }
            }
        }

        if (result != null) {
            // 2x2 stat grid
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    StatTile(
                        Icons.Filled.Apps, "Apps monitored", "${result.apps.size}",
                        modifier = Modifier.weight(1f)
                    )
                    StatTile(
                        Icons.Filled.WarningAmber, "High-risk apps (45+)",
                        "${result.highRiskCount}",
                        valueColor = if (result.highRiskCount > 0) GuardColors.RedSoft
                        else GuardColors.Green,
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    StatTile(
                        Icons.Filled.Accessibility, "Accessibility services",
                        "${result.accessibilityCount}",
                        valueColor = if (result.accessibilityCount > 0) GuardColors.Amber
                        else GuardColors.Green,
                        modifier = Modifier.weight(1f)
                    )
                    StatTile(
                        Icons.Filled.AdminPanelSettings, "Device administrators",
                        "${result.deviceAdminCount}",
                        valueColor = if (result.deviceAdminCount > 0) GuardColors.Amber
                        else GuardColors.Green,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            GuardCard {
                SectionTitle("Top risk apps")
                val top = result.apps.filter { it.score >= 20 }.take(5)
                if (top.isEmpty()) {
                    Text("No app scored 20 or above.", color = GuardColors.Green)
                } else {
                    top.forEach { app ->
                        Row(
                            Modifier.fillMaxWidth().padding(vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            IconTile(
                                Icons.Filled.WarningAmber,
                                tint = riskColor(app.level), size = 38
                            )
                            Spacer(Modifier.width(10.dp))
                            Column(Modifier.weight(1f)) {
                                Text(
                                    app.label, color = GuardColors.TextPrimary,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    app.packageName, color = GuardColors.TextMuted,
                                    fontSize = 11.sp
                                )
                            }
                            RiskChip(app.score, app.level)
                        }
                    }
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    "A high score means \"review this app\" — it is not proof of malware. " +
                        "Modified apps are never auto-deleted or blocked.",
                    color = GuardColors.TextMuted, fontSize = 12.sp
                )
            }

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
                    Text(check.detail, color = GuardColors.TextMuted, fontSize = 11.sp)
                }
            }
        }

        Button(
            onClick = onRescan,
            enabled = !scanning,
            modifier = Modifier
                .fillMaxWidth()
                .height(54.dp),
            shape = RoundedCornerShape(16.dp),
            colors = ButtonDefaults.buttonColors(containerColor = GuardColors.Red)
        ) {
            Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(19.dp))
            Spacer(Modifier.width(8.dp))
            Text(
                if (scanning) "Scanning…" else "Run full scan",
                fontWeight = FontWeight.Bold, fontSize = 15.sp
            )
        }
        Spacer(Modifier.height(8.dp))
    }
}
