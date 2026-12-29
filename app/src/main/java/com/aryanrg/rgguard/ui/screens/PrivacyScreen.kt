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
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aryanrg.rgguard.model.PrivacyGroup
import com.aryanrg.rgguard.ui.theme.GuardColors

@Composable
fun PrivacyScreen(groups: List<PrivacyGroup>) {
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text("Privacy Audit", fontSize = 22.sp, fontWeight = FontWeight.ExtraBold, color = GuardColors.TextPrimary)
        Text(
            "Which apps currently hold sensitive permissions. " +
                "Revoke anything you do not recognise in Settings > Apps > Permissions.",
            color = GuardColors.TextSecondary, fontSize = 12.sp
        )
        groups.forEach { group ->
            GuardCard {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(group.title, color = GuardColors.TextPrimary, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                        Text(group.description, color = GuardColors.TextSecondary, fontSize = 12.sp)
                    }
                    Text(
                        "${group.apps.size}",
                        color = if (group.apps.isEmpty()) GuardColors.Green else GuardColors.Amber,
                        fontSize = 20.sp, fontWeight = FontWeight.ExtraBold
                    )
                }
                if (group.apps.isNotEmpty()) {
                    Spacer(Modifier.height(8.dp))
                    group.apps.take(12).forEach { app ->
                        Row(Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
                            Text(
                                app.label, color = GuardColors.TextSecondary, fontSize = 13.sp,
                                modifier = Modifier.weight(1f)
                            )
                            Text("${app.score}", color = riskColor(app.level), fontSize = 13.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                    if (group.apps.size > 12) {
                        Text("+ ${group.apps.size - 12} more in Scanner", color = GuardColors.TextSecondary, fontSize = 11.sp)
                    }
                }
            }
        }
        Spacer(Modifier.height(8.dp))
    }
}
