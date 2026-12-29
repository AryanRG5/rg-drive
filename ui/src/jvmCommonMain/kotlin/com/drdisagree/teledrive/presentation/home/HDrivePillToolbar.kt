package com.drdisagree.teledrive.presentation.home

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.unit.dp
import com.drdisagree.teledrive.presentation.components.rgScrollReveal

/**
 * Pill toolbar, in its own file: the Home app-bar actions sit inside one
 * floating liquid-glass pill instead of loose icons. Actions themselves are
 * unchanged (lock / search / settings keep their existing handlers).
 */
@Composable
internal fun HDrivePillToolbar(
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    val colors = hDriveBentoColors()
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .rgScrollReveal()
            .shadow(
                elevation = 8.dp,
                shape = CircleShape,
                ambientColor = HDriveBento.DeepTeal.copy(alpha = 0.16f),
                spotColor = HDriveBento.DeepTeal.copy(alpha = 0.20f)
            )
            .clip(CircleShape)
            .background(Brush.linearGradient(listOf(colors.card, colors.glass)))
            .border(1.dp, colors.glassBorder, CircleShape)
            .padding(horizontal = 4.dp, vertical = 2.dp)
    ) {
        content()
    }
}
