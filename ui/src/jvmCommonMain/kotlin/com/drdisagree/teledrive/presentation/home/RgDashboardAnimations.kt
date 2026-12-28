package com.drdisagree.teledrive.presentation.home

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * RG Drive dashboard motion, kept in its own file so the section files
 * (RgStorageBanner.kt, RgCategoryGrid.kt, RgQuickSections.kt) stay focused
 * on layout and data. The animated circular storage ring lives in
 * RgStorageRing.kt.
 *
 * Two primitives:
 * - entrance: fade + rise + slight scale, staggered by delay per tile;
 * - press feedback: spring scale-down while a tile is pressed (the ripple
 *   indication stays on top of it).
 *
 * Entrance plays once: the "started" flag is saveable, so scrolling the
 * dashboard off screen and back (or restoring after process death) shows the
 * tiles settled instead of replaying the stagger.
 */

/** Stagger timings (ms) so every section dances to the same beat. */
internal object RgDashboardMotion {
    const val BANNER_DELAY = 0
    const val CATEGORIES_HEADER_DELAY = 90
    const val CATEGORY_TILE_BASE_DELAY = 130
    const val QUICK_HEADER_DELAY = 380
    const val QUICK_TILE_BASE_DELAY = 420
    const val TILE_STAGGER = 55
    const val ENTRANCE_DURATION = 480
}

/**
 * 0f -> 1f entrance progress, starting after [delayMillis] on first
 * composition. Later compositions (scroll back, restore) return 1f at once.
 */
@Composable
internal fun rememberRgEntranceProgress(
    delayMillis: Int,
    durationMillis: Int = RgDashboardMotion.ENTRANCE_DURATION
): Float {
    var started by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(Unit) { started = true }
    val progress by animateFloatAsState(
        targetValue = if (started) 1f else 0f,
        animationSpec = tween(
            durationMillis = durationMillis,
            delayMillis = delayMillis,
            easing = FastOutSlowInEasing
        ),
        label = "rg-entrance"
    )
    return progress
}

/** Applies an entrance [progress] as fade + rise + gentle scale-up. */
internal fun Modifier.rgEntrance(progress: Float, rise: Dp = 18.dp): Modifier =
    graphicsLayer {
        val settled = progress.coerceIn(0f, 1f)
        alpha = settled
        translationY = (1f - settled) * rise.toPx()
        val scale = 0.97f + 0.03f * settled
        scaleX = scale
        scaleY = scale
    }

@Composable
internal fun rememberRgInteractionSource(): MutableInteractionSource =
    remember { MutableInteractionSource() }

/**
 * Press feedback: scales down to [pressedScale] while pressed and springs
 * back with a soft bounce on release. Pair with
 * `clickable(interactionSource = source, indication = LocalIndication.current)`
 * so the ripple still shows.
 */
@Composable
internal fun Modifier.rgPressFeedback(
    interactionSource: MutableInteractionSource,
    pressedScale: Float = 0.96f
): Modifier {
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) pressedScale else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium
        ),
        label = "rg-press"
    )
    return graphicsLayer {
        scaleX = scale
        scaleY = scale
    }
}
