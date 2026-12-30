package com.rg.wallpaperswitcher

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Numeric PIN pad: dots for entered digits, 1-9, delete, 0, done. */
@Composable
fun PinPad(
    title: String,
    subtitle: String,
    maxLength: Int = 6,
    onComplete: (String) -> Unit
) {
    var pin by remember(title) { mutableStateOf("") }
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(title, color = Premium.White, fontWeight = FontWeight.Bold, fontSize = 18.sp)
        Spacer(Modifier.height(6.dp))
        Text(subtitle, color = Premium.Muted, fontSize = 13.sp)
        Spacer(Modifier.height(18.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            repeat(maxLength) { i ->
                Box(
                    Modifier.size(14.dp).clip(CircleShape)
                        .background(if (i < pin.length) Premium.Gold else Color.Transparent)
                        .border(1.dp, Premium.Gold.copy(alpha = .6f), CircleShape)
                )
            }
        }
        Spacer(Modifier.height(22.dp))
        val rows = listOf(listOf("1", "2", "3"), listOf("4", "5", "6"), listOf("7", "8", "9"), listOf("⌫", "0", "✓"))
        rows.forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                row.forEach { key ->
                    Box(
                        Modifier.size(68.dp).clip(CircleShape).background(Premium.Charcoal2)
                            .border(1.dp, Premium.Line, CircleShape)
                            .clickable {
                                when (key) {
                                    "⌫" -> pin = pin.dropLast(1)
                                    "✓" -> if (pin.length >= 4) { val p = pin; pin = ""; onComplete(p) }
                                    else -> if (pin.length < maxLength) {
                                        pin += key
                                        if (pin.length == maxLength) { val p = pin; pin = ""; onComplete(p) }
                                    }
                                }
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            key, fontSize = 22.sp, fontWeight = FontWeight.Bold,
                            color = if (key == "✓") Premium.GoldLight else Premium.White
                        )
                    }
                }
            }
            Spacer(Modifier.height(14.dp))
        }
    }
}

/** Set / change / remove the app PIN. Changing or removing asks for the current PIN first. */
@Composable
fun PinSettingsSection(onMessage: (String) -> Unit) {
    val context = LocalContext.current
    var refresh by remember { mutableIntStateOf(0) }
    val pinSet = remember(refresh) { PinLock.isSet(context) }
    var dialog by remember { mutableStateOf<String?>(null) } // set | verify-change | verify-remove | new
    var firstEntry by remember { mutableStateOf<String?>(null) }

    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Premium.CardBrush)
            .border(1.dp, Premium.Line, RoundedCornerShape(20.dp)).padding(16.dp)
    ) {
        Text("PIN code lock", color = Premium.White, fontWeight = FontWeight.Bold, fontSize = 15.sp)
        Text(
            if (pinSet) "PIN laga hua hai. Fingerprint ke ilawa PIN se bhi unlock hoga."
            else "4-6 digit ka PIN lagao, fingerprint ke ilawa PIN se bhi unlock hoga.",
            color = Premium.Muted, fontSize = 12.sp
        )
        Spacer(Modifier.height(12.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            GoldButton(if (pinSet) "PIN change karo" else "PIN lagao", Modifier.weight(1f)) {
                firstEntry = null
                dialog = if (pinSet) "verify-change" else "new"
            }
            if (pinSet) GhostButton("PIN hatao", Modifier.weight(1f)) { dialog = "verify-remove" }
        }
    }

    when (dialog) {
        "verify-change", "verify-remove" -> AlertDialog(
            onDismissRequest = { dialog = null },
            text = {
                PinPad("Current PIN", "Pehle current PIN likho") { entered ->
                    if (PinLock.verify(context, entered)) {
                        if (dialog == "verify-remove") {
                            PinLock.remove(context); refresh++; dialog = null
                            onMessage("PIN hata diya")
                        } else { firstEntry = null; dialog = "new" }
                    } else onMessage("PIN ghalat hai")
                }
            },
            confirmButton = {},
            dismissButton = { TextButton(onClick = { dialog = null }) { Text("Cancel") } }
        )
        "new" -> AlertDialog(
            onDismissRequest = { dialog = null; firstEntry = null },
            text = {
                if (firstEntry == null) {
                    PinPad("Naya PIN", "4-6 digit ka PIN likho, phir ✓ dabao") { entered ->
                        firstEntry = entered
                    }
                } else {
                    PinPad("PIN dobara likho", "Confirm karne ke liye wahi PIN phir likho") { entered ->
                        if (entered == firstEntry && PinLock.set(context, entered)) {
                            refresh++; dialog = null; firstEntry = null
                            onMessage("PIN lag gaya")
                        } else {
                            firstEntry = null
                            onMessage("PIN match nahi hua, dobara try karo")
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = { TextButton(onClick = { dialog = null; firstEntry = null }) { Text("Cancel") } }
        )
    }
}
