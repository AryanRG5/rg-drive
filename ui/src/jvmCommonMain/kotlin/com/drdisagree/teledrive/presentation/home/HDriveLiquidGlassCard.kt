package com.drdisagree.teledrive.presentation.home

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Liquid-glass bento card, in its own file: translucent white/mint gradient,
 * bright hairline border, large radius and a soft wide shadow — the Apple
 * bento surface used by the Home banner and tiles.
 */
@Composable
internal fun HDriveLiquidGlassCard(
    modifier: Modifier = Modifier,
    radius: Dp = HDriveBento.CardRadius,
    elevation: Dp = HDriveBento.CardElevation,
    content: @Composable () -> Unit
) {
    val colors = hDriveBentoColors()
    val shape = RoundedCornerShape(radius)
    Box(
        modifier = modifier
            .shadow(
                elevation = elevation,
                shape = shape,
                ambientColor = HDriveBento.DeepTeal.copy(alpha = 0.18f),
                spotColor = HDriveBento.DeepTeal.copy(alpha = 0.22f)
            )
            .clip(shape)
            .background(
                Brush.linearGradient(
                    listOf(colors.card, colors.glass, colors.cardSoft)
                )
            )
            .border(1.dp, colors.glassBorder, shape)
    ) {
        content()
    }
}

/** Modifier form for tiles/rows that already manage their own layout. */
@Composable
internal fun Modifier.hDriveBentoSurface(
    radius: Dp = HDriveBento.TileRadius,
    elevation: Dp = HDriveBento.TileElevation
): Modifier {
    val colors = hDriveBentoColors()
    val shape = RoundedCornerShape(radius)
    return this
        .shadow(
            elevation = elevation,
            shape = shape,
            ambientColor = HDriveBento.DeepTeal.copy(alpha = 0.14f),
            spotColor = HDriveBento.DeepTeal.copy(alpha = 0.18f)
        )
        .clip(shape)
        .background(
            Brush.linearGradient(listOf(colors.card, colors.cardSoft.copy(alpha = 0.55f)))
        )
        .border(1.dp, colors.glassBorder, shape)
}
