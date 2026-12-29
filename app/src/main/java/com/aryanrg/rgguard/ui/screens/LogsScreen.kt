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
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aryanrg.rgguard.model.LogEvent
import com.aryanrg.rgguard.ui.theme.GuardColors
import java.text.DateFormat
import java.util.Date

@Composable
fun LogsScreen(events: List<LogEvent>, onShare: () -> Unit, onClear: () -> Unit) {
    Column(Modifier.fillMaxSize().padding(16.dp)) {
        Text("Security Logs", fontSize = 22.sp, fontWeight = FontWeight.ExtraBold, color = GuardColors.TextPrimary)
        Text(
            "Stored encrypted (AES-256-GCM, Android Keystore) on this phone only. " +
                "RG Guard has no internet permission, so logs cannot be uploaded.",
            color = GuardColors.TextSecondary, fontSize = 12.sp
        )
        Spacer(Modifier.height(10.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedButton(onClick = onShare, modifier = Modifier.weight(1f)) { Text("Share export") }
            OutlinedButton(onClick = onClear, modifier = Modifier.weight(1f)) { Text("Clear logs") }
        }
        Spacer(Modifier.height(10.dp))
        if (events.isEmpty()) {
            Text("No events yet. Run a scan from the Dashboard.", color = GuardColors.TextSecondary)
        }
        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(events.reversed()) { event ->
                GuardCard {
                    Text(
                        event.type, color = GuardColors.RedSoft,
                        fontSize = 11.sp, fontWeight = FontWeight.Bold
                    )
                    Text(event.message, color = GuardColors.TextPrimary, fontSize = 13.sp)
                    Text(
                        DateFormat.getDateTimeInstance().format(Date(event.timeMillis)),
                        color = GuardColors.TextSecondary, fontSize = 11.sp
                    )
                }
            }
        }
    }
}
