package com.drdisagree.teledrive.presentation.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp

/**
 * H Drive touch + scroll motion, alag file — Apple jaisi naram harkat:
 * - [rgClickable]: dabane par halka scale-down, chhorne par spring wapas,
 *   ripple bhi saath;
 * - [rgScrollReveal]: item screen par aate hi fade + neeche se upar
 *   (scroll down karte hue har section aise hi ubharta hai).
 */

@Composable
fun Modifier.rgClickable(
    role: Role? = Role.Button,
    enabled: Boolean = true,
    onClick: () -> Unit
): Modifier {
    val interactionSource = remember { MutableInteractionSource() }
    return this
        .rgTouchFeedback(interactionSource)
        .clickable(
            interactionSource = interactionSource,
            indication = LocalIndication.current,
            enabled = enabled,
            role = role,
            onClick = onClick
        )
}

/** Press scale feedback kisi bhi interaction source ke saath (rows/tiles). */
@Composable
fun Modifier.rgTouchFeedback(
    interactionSource: MutableInteractionSource,
    pressedScale: Float = 0.97f
): Modifier {
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) pressedScale else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium
        ),
        label = "rg-touch"
    )
    return graphicsLayer {
        scaleX = scale
        scaleY = scale
    }
}

/**
 * Scroll reveal: LazyColumn/LazyRow ka item jab pehli dafa screen par aata
 * hai to fade + rise ke saath aata hai. Dobara compose hone par settled
 * rehta hai taake scroll up/down par jhatka na lage.
 */
@Composable
fun Modifier.rgScrollReveal(): Modifier {
    var shown by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { shown = true }
    val progress by animateFloatAsState(
        targetValue = if (shown) 1f else 0f,
        animationSpec = tween(durationMillis = 420, easing = FastOutSlowInEasing),
        label = "rg-scroll-reveal"
    )
    return graphicsLayer {
        val settled = progress.coerceIn(0f, 1f)
        alpha = settled
        translationY = (1f - settled) * 22.dp.toPx()
        val scale = 0.985f + 0.015f * settled
        scaleX = scale
        scaleY = scale
    }
}

/**
 * H Drive tap animation for every button: dabane par button halka sa
 * chhota (scale 0.94), chhorne par spring ke saath wapas. Pointer sirf
 * dekha jata hai, consume nahi hota, is liye button ka apna click,
 * ripple aur long-press bilkul waisa hi rehta hai. Kisi bhi Material
 * button/chip/row ke modifier me lag jata hai.
 */
@Composable
fun Modifier.rgTapAnimation(pressedScale: Float = 0.94f): Modifier {
    var pressed by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(
        targetValue = if (pressed) pressedScale else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium
        ),
        label = "rg-tap"
    )
    return this
        .graphicsLayer {
            scaleX = scale
            scaleY = scale
        }
        .pointerInput(Unit) {
            awaitPointerEventScope {
                while (true) {
                    val event = awaitPointerEvent(PointerEventPass.Initial)
                    pressed = event.changes.any { it.pressed }
                }
            }
        }
}
