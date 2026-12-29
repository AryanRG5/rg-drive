package com.aryanrg.rgguard.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.aryanrg.rgguard.ui.theme.GuardColors
import kotlinx.coroutines.delay

/** Entrance: fade + rise, staggered by [index] so sections cascade in. */
@Composable
fun Modifier.guardEntrance(index: Int = 0): Modifier {
    val progress = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        delay((index * 70).toLong().coerceAtMost(420L))
        progress.animateTo(1f, tween(520, easing = FastOutSlowInEasing))
    }
    return this
        .alpha(progress.value)
        .scale(0.97f + 0.03f * progress.value)
}

/** Springy press feedback for tappable cards/buttons (Apple-like). */
@Composable
fun Modifier.guardPress(onClick: () -> Unit): Modifier {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale = remember { Animatable(1f) }
    LaunchedEffect(pressed) {
        scale.animateTo(
            if (pressed) 0.965f else 1f,
            spring(dampingRatio = 0.55f, stiffness = 420f)
        )
    }
    return this
        .scale(scale.value)
        .clickable(interactionSource = interaction, indication = null) { onClick() }
}

/** Pulsing live-status dot (firewall/monitor indicator). */
@Composable
fun PulseDot(color: Color = GuardColors.Green, modifier: Modifier = Modifier) {
    val transition = rememberInfiniteTransition(label = "pulse")
    val scale by transition.animateFloat(
        initialValue = 0.75f,
        targetValue = 1.25f,
        animationSpec = infiniteRepeatable(tween(900), RepeatMode.Reverse),
        label = "pulseScale"
    )
    val alpha by transition.animateFloat(
        initialValue = 0.45f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(900), RepeatMode.Reverse),
        label = "pulseAlpha"
    )
    Box(
        modifier
            .size(10.dp)
            .scale(scale)
            .alpha(alpha)
            .background(color, CircleShape)
    )
}
