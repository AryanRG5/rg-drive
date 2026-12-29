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
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aryanrg.rgguard.ui.theme.GuardColors
import com.aryanrg.rgguard.vault.VaultEntry
import java.text.DateFormat
import java.util.Date

@Composable
fun VaultScreen(
    entries: List<VaultEntry>,
    status: String?,
    onAdd: () -> Unit,
    onExport: (VaultEntry) -> Unit,
    onDelete: (VaultEntry) -> Unit
) {
    LazyColumn(
        Modifier.fillMaxSize().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Text("Encrypted Vault", fontSize = 22.sp, fontWeight = FontWeight.ExtraBold, color = GuardColors.TextPrimary)
            Text(
                "Files are encrypted with AES-256-GCM (Android Keystore) inside RG Guard. " +
                    "Your original file is never deleted. Export decrypts to a place you choose.",
                color = GuardColors.TextSecondary, fontSize = 12.sp
            )
            Spacer(Modifier.height(10.dp))
            Button(
                onClick = onAdd,
                modifier = Modifier.fillMaxWidth().height(50.dp),
                colors = ButtonDefaults.buttonColors(containerColor = GuardColors.Red)
            ) { Text("Add file to vault", fontWeight = FontWeight.Bold) }
            if (status != null) {
                Spacer(Modifier.height(8.dp))
                Text(status, color = GuardColors.Amber, fontSize = 13.sp)
            }
        }
        if (entries.isEmpty()) {
            item {
                GuardCard {
                    Text("Vault is empty.", color = GuardColors.TextSecondary, fontSize = 13.sp)
                }
            }
        }
        items(entries, key = { it.id }) { entry ->
            GuardCard {
                Text(entry.name, color = GuardColors.TextPrimary, fontWeight = FontWeight.SemiBold)
                Text(
                    "${entry.sizeBytes / 1024} KB · added " +
                        DateFormat.getDateTimeInstance().format(Date(entry.addedMillis)),
                    color = GuardColors.TextSecondary, fontSize = 12.sp
                )
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { onExport(entry) }) { Text("Export") }
                    OutlinedButton(onClick = { onDelete(entry) }) { Text("Delete vault copy") }
                }
            }
        }
    }
}
