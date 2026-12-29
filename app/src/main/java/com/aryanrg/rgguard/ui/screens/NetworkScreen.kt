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
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aryanrg.rgguard.firewall.ConnectionEntry
import com.aryanrg.rgguard.ui.theme.GuardColors
import java.text.DateFormat
import java.util.Date

@Composable
fun NetworkScreen(
    entries: List<ConnectionEntry>,
    firewallRunning: Boolean,
    onRefresh: () -> Unit,
    onClear: () -> Unit
) {
    val reversed = entries.asReversed()
    LazyColumn(
        Modifier.fillMaxSize().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Text("Network Monitor", fontSize = 22.sp, fontWeight = FontWeight.ExtraBold, color = GuardColors.TextPrimary)
            Text(
                if (firewallRunning) "Live connection log from the local firewall (newest first, repeats collapsed)."
                else "Firewall is OFF. Turn it on in the Firewall tab to log connections.",
                color = GuardColors.TextSecondary, fontSize = 12.sp
            )
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = onRefresh) { Text("Refresh") }
                OutlinedButton(onClick = onClear) { Text("Clear log") }
            }
            Spacer(Modifier.height(4.dp))
            StatRow("Logged connections", "${entries.size}")
            StatRow("Blocked", "${entries.count { it.blocked }}", GuardColors.RedSoft)
            StatRow("Allowed", "${entries.count { !it.blocked }}", GuardColors.Green)
        }
        if (reversed.isEmpty()) {
            item {
                GuardCard {
                    Text(
                        "No connections logged yet.",
                        color = GuardColors.TextSecondary, fontSize = 13.sp
                    )
                }
            }
        }
        items(reversed) { entry ->
            GuardCard {
                Row {
                    Column(Modifier.weight(1f)) {
                        Text(entry.host, color = GuardColors.TextPrimary, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                        Text(
                            "${entry.appLabel} · ${entry.protocol} · ${entry.reason}",
                            color = GuardColors.TextSecondary, fontSize = 12.sp
                        )
                        Text(
                            DateFormat.getDateTimeInstance().format(Date(entry.timeMillis)),
                            color = GuardColors.TextSecondary, fontSize = 11.sp
                        )
                    }
                    Text(
                        if (entry.blocked) "BLOCKED" else "ALLOWED",
                        color = if (entry.blocked) GuardColors.RedSoft else GuardColors.Green,
                        fontSize = 11.sp, fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}
