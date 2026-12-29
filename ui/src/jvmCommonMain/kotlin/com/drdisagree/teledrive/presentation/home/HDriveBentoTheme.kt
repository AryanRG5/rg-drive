package com.drdisagree.teledrive.presentation.home

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.dp

/**
 * H Drive Apple-bento palette, in its own file.
 * Light: pale mint page, white cards, deep teal-green accent.
 * Dark: deep teal-charcoal page, lifted dark cards, mint accent.
 * Dark is detected from the active colour scheme luminance so the user's
 * Light/Dark/System choice is respected without new settings.
 */
internal object HDriveBento {
    val MintBackground = Color(0xFFE8F5EE)
    val MintWash = Color(0xFFD9EFE2)
    val DeepTeal = Color(0xFF0B4F3A)
    val Teal = Color(0xFF0E7A5F)
    val TealSoft = Color(0xFFDFF2E8)
    val Ink = Color(0xFF10231B)
    val InkSoft = Color(0xFF5B7268)
    val DarkBackground = Color(0xFF0A1F18)
    val DarkCard = Color(0xFF143128)
    val DarkCardSoft = Color(0xFF1B4033)
    val MintAccent = Color(0xFF7FE3B8)
    val CardRadius = 28.dp
    val TileRadius = 24.dp
    val CardElevation = 10.dp
    val TileElevation = 6.dp
}

internal data class HDriveBentoColors(
    val background: Color,
    val card: Color,
    val cardSoft: Color,
    val accent: Color,
    val accentSoft: Color,
    val onCard: Color,
    val onCardSoft: Color,
    val glass: Color,
    val glassBorder: Color,
    val dark: Boolean
)

@Composable
@ReadOnlyComposable
internal fun hDriveBentoColors(): HDriveBentoColors {
    val dark = MaterialTheme.colorScheme.background.luminance() < 0.35f
    return if (dark) {
        HDriveBentoColors(
            background = HDriveBento.DarkBackground,
            card = HDriveBento.DarkCard,
            cardSoft = HDriveBento.DarkCardSoft,
            accent = HDriveBento.MintAccent,
            accentSoft = HDriveBento.DarkCardSoft,
            onCard = Color(0xFFEAF7F0),
            onCardSoft = Color(0xFFA9C8B9),
            glass = Color.White.copy(alpha = 0.10f),
            glassBorder = Color.White.copy(alpha = 0.22f),
            dark = true
        )
    } else {
        HDriveBentoColors(
            background = HDriveBento.MintBackground,
            card = Color.White,
            cardSoft = HDriveBento.MintWash,
            accent = HDriveBento.DeepTeal,
            accentSoft = HDriveBento.TealSoft,
            onCard = HDriveBento.Ink,
            onCardSoft = HDriveBento.InkSoft,
            glass = Color.White.copy(alpha = 0.62f),
            glassBorder = Color.White.copy(alpha = 0.85f),
            dark = false
        )
    }
}
