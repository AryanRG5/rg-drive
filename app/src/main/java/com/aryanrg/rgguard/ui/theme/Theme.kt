package com.aryanrg.rgguard.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

/** RG Guard brand: deep black, dark charcoal, premium red, white type. */
object GuardColors {
    val Background = Color(0xFF050505)
    val Surface = Color(0xFF141414)
    val SurfaceVariant = Color(0xFF1E1E1E)
    val Red = Color(0xFFE10600)
    val RedSoft = Color(0xFFFF4D42)
    val Amber = Color(0xFFFFB300)
    val Green = Color(0xFF2ECC71)
    val TextPrimary = Color(0xFFFFFFFF)
    val TextSecondary = Color(0xFFB3B3B3)
    val Outline = Color(0xFF2A2A2A)
    // v0.5 premium scale
    val BackgroundTop = Color(0xFF120607)
    val SurfaceTop = Color(0xFF1C1C1E)
    val SurfaceBottom = Color(0xFF0D0D0F)
    val RedDeep = Color(0xFF8F0400)
    val RedGlow = Color(0xFFFF2E1F)
    val TextMuted = Color(0xFF8E8E93)
}

private val GuardScheme = darkColorScheme(
    primary = GuardColors.Red,
    onPrimary = Color.White,
    secondary = GuardColors.RedSoft,
    background = GuardColors.Background,
    onBackground = GuardColors.TextPrimary,
    surface = GuardColors.Surface,
    onSurface = GuardColors.TextPrimary,
    surfaceVariant = GuardColors.SurfaceVariant,
    onSurfaceVariant = GuardColors.TextSecondary,
    outline = GuardColors.Outline,
    error = GuardColors.RedSoft
)

@Composable
fun RGGuardTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = GuardScheme, content = content)
}
