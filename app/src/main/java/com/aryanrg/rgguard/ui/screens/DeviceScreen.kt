package com.aryanrg.rgguard.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aryanrg.rgguard.model.CheckStatus
import com.aryanrg.rgguard.model.DeviceCheck
import com.aryanrg.rgguard.ui.theme.GuardColors

@Composable
fun DeviceScreen(checks: List<DeviceCheck>) {
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("Device Security", fontSize = 22.sp, fontWeight = FontWeight.ExtraBold, color = GuardColors.TextPrimary)
        Text(
            "Posture checks from public Android APIs. Detection is not prevention: " +
                "keep Verified Boot and Play Protect on.",
            color = GuardColors.TextSecondary, fontSize = 12.sp
        )
        checks.forEach { check ->
            GuardCard {
                Row {
                    Text(
                        when (check.status) {
                            CheckStatus.PASS -> "✓ "
                            CheckStatus.WARN -> "⚠ "
                            CheckStatus.INFO -> "ℹ "
                        },
                        color = when (check.status) {
                            CheckStatus.PASS -> GuardColors.Green
                            CheckStatus.WARN -> GuardColors.Amber
                            CheckStatus.INFO -> GuardColors.TextSecondary
                        },
                        fontWeight = FontWeight.Bold
                    )
                    Column {
                        Text(check.title, color = GuardColors.TextPrimary, fontWeight = FontWeight.SemiBold)
                        Spacer(Modifier.height(2.dp))
                        Text(check.detail, color = GuardColors.TextSecondary, fontSize = 13.sp)
                    }
                }
            }
        }
        Spacer(Modifier.height(8.dp))
    }
}
