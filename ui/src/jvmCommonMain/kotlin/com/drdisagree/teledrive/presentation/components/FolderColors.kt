package com.drdisagree.teledrive.presentation.components

import androidx.compose.ui.graphics.Color

/** RG Drive: stable per-folder colour derived from the folder name. */
fun folderColor(name: String): Color {
    val palette = listOf(
        Color(0xFF2E7D32), Color(0xFF1565C0), Color(0xFF6A1B9A),
        Color(0xFFEF6C00), Color(0xFFC62828), Color(0xFF00838F),
        Color(0xFFAD1457), Color(0xFF4527A0)
    )
    return palette[(name.hashCode().mod(palette.size))]
}
