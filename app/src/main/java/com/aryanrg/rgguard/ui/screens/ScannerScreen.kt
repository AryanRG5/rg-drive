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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import com.aryanrg.rgguard.scanner.ApkReport
import com.aryanrg.rgguard.ui.theme.GuardColors

@Composable
fun ScannerScreen(
    apps: List<AppRisk>,
    trusted: Set<String>,
    apkReport: ApkReport?,
    apkStatus: String?,
    onPickApk: () -> Unit,
    onTrustChange: (String, Boolean) -> Unit
) {
    var query by remember { mutableStateOf("") }
    var showSystem by remember { mutableStateOf(false) }
    val filtered = apps.filter { app ->
        (showSystem || !app.isSystemApp) &&
            (query.isBlank() || app.label.contains(query, true) ||
                app.packageName.contains(query, true))
    }

    Column(Modifier.fillMaxSize().padding(16.dp)) {
        Text("App Scanner", fontSize = 22.sp, fontWeight = FontWeight.ExtraBold, color = GuardColors.TextPrimary)
        Text(
            "${filtered.size} apps · sorted by risk score · evidence shown, no auto-action",
            color = GuardColors.TextSecondary, fontSize = 12.sp
        )
        Spacer(Modifier.height(10.dp))
        GuardCard {
            SectionTitle("Check an APK file")
            Text(
                "Pick an APK to analyse it before installing. Read-only: RG Guard never installs or deletes it.",
                color = GuardColors.TextSecondary, fontSize = 12.sp
            )
            Spacer(Modifier.height(8.dp))
            OutlinedButton(onClick = onPickApk) { Text("Pick APK file") }
            if (apkStatus != null) {
                Spacer(Modifier.height(6.dp))
                Text(apkStatus, color = GuardColors.Amber, fontSize = 13.sp)
            }
            if (apkReport != null) {
                Spacer(Modifier.height(8.dp))
                Text("${apkReport.label} · ${apkReport.packageName}", color = GuardColors.TextPrimary, fontWeight = FontWeight.Bold)
                StatRow("Version", apkReport.versionName)
                StatRow("Risk score", "${apkReport.score}/100", if (apkReport.score >= 45) GuardColors.RedSoft else GuardColors.Green)
                StatRow("Size", "${apkReport.sizeBytes / 1024} KB")
                StatRow("Already installed", if (apkReport.alreadyInstalled) "Yes (${apkReport.installedVersionName})" else "No")
                if (apkReport.sameSignerAsInstalled != null) {
                    StatRow("Same signer as installed", if (apkReport.sameSignerAsInstalled) "Yes" else "NO — re-signed/modified",
                        if (apkReport.sameSignerAsInstalled) GuardColors.Green else GuardColors.RedSoft)
                }
                Text("SHA-256: ${apkReport.sha256}", color = GuardColors.TextSecondary, fontSize = 10.sp)
                apkReport.reasons.forEach { reason ->
                    Text("• $reason", color = GuardColors.Amber, fontSize = 12.sp)
                }
                Text(
                    "Requests ${apkReport.requestedPermissions.size} permission(s). " +
                        "Score is evidence for your judgement, not a malware verdict.",
                    color = GuardColors.TextSecondary, fontSize = 12.sp
                )
            }
        }
        Spacer(Modifier.height(10.dp))
        OutlinedTextField(
            value = query, onValueChange = { query = it },
            label = { Text("Search apps") }, singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = { showSystem = !showSystem }) {
                Text(
                    if (showSystem) "Hide system apps" else "Show system apps",
                    color = GuardColors.RedSoft
                )
            }
        }
        LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            items(filtered, key = { it.packageName }) { app ->
                AppRiskCard(app, app.packageName in trusted, onTrustChange)
            }
        }
    }
}

@Composable
private fun AppRiskCard(app: AppRisk, isTrusted: Boolean, onTrustChange: (String, Boolean) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    GuardCard {
        Row(
            Modifier.fillMaxWidth().clickable { expanded = !expanded },
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    app.label + if (isTrusted) "  ✓ trusted" else "",
                    color = GuardColors.TextPrimary, fontWeight = FontWeight.SemiBold
                )
                Text(
                    "${app.packageName} · v${app.versionName}" +
                        if (app.isSystemApp) " · system" else "",
                    color = GuardColors.TextSecondary, fontSize = 11.sp
                )
                Text(
                    "Installer: ${app.installer ?: "unknown / sideloaded"}",
                    color = GuardColors.TextSecondary, fontSize = 11.sp
                )
            }
            RiskChip(app.score, app.level)
        }
        if (expanded) {
            Spacer(Modifier.height(8.dp))
            if (app.reasons.isEmpty()) {
                Text("No risk signals found.", color = GuardColors.Green, fontSize = 13.sp)
            } else {
                app.reasons.forEach { reason ->
                    Text("• $reason", color = GuardColors.TextSecondary, fontSize = 13.sp)
                }
            }
            if (app.grantedDangerous.isNotEmpty()) {
                Spacer(Modifier.height(6.dp))
                Text(
                    "Granted: " + app.grantedDangerous.joinToString(", "),
                    color = GuardColors.TextSecondary, fontSize = 11.sp
                )
            }
            Spacer(Modifier.height(8.dp))
            OutlinedButton(onClick = { onTrustChange(app.packageName, !isTrusted) }) {
                Text(if (isTrusted) "Remove trust" else "Trust this app (ignore warning)")
            }
        }
    }
}
