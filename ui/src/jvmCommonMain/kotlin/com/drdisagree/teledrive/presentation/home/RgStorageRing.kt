package com.drdisagree.teledrive.presentation.home

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.drdisagree.teledrive.domain.model.FileCategory
import com.drdisagree.teledrive.domain.model.StorageSlice
import com.drdisagree.teledrive.presentation.common.Formatters
import com.drdisagree.teledrive.presentation.components.chartColor
import com.drdisagree.teledrive.resources.Res
import com.drdisagree.teledrive.resources.rg_dashboard_uploaded
import org.jetbrains.compose.resources.stringResource

/**
 * Animated circular storage indicator for the dashboard banner, in its own
 * file (motion primitives live in RgDashboardAnimations.kt).
 *
 * One arc per category — its share of the indexed bytes, in the same colour
 * as the category grid — drawn sequentially clockwise: each segment starts
 * sweeping when the animation reaches its slice of the circle, so the ring
 * visibly fills category by category. The centre counts up to the real
 * uploaded total ([uploadedBytes], HomeUiState.remoteBytes). With no files
 * yet only the track ring is drawn and the centre honestly reads 0 B.
 */
@Composable
internal fun RgStorageRing(
    slices: List<StorageSlice>,
    uploadedBytes: Long,
    modifier: Modifier = Modifier
) {
    val progress by animateFloatAsState(
        targetValue = 1f,
        animationSpec = tween(
            durationMillis = RING_DURATION_MS,
            delayMillis = RING_DELAY_MS,
            easing = FastOutSlowInEasing
        ),
        label = "rg-storage-ring"
    )
    // Same order as FileCategory.entries, so colours match the category grid.
    val categoryColors = listOf(
        FileCategory.IMAGE.chartColor(),
        FileCategory.VIDEO.chartColor(),
        FileCategory.AUDIO.chartColor(),
        FileCategory.DOCUMENT.chartColor(),
        FileCategory.ARCHIVE.chartColor(),
        FileCategory.OTHER.chartColor()
    )
    val ordered = remember(slices) {
        FileCategory.entries.mapNotNull { category ->
            slices.firstOrNull { it.category == category && it.totalBytes > 0 }
        }
    }
    val totalBytes = remember(ordered) { ordered.sumOf { it.totalBytes } }
    val trackColor = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.15f)
    val onBanner = MaterialTheme.colorScheme.onPrimaryContainer
    val uploadedLabel = stringResource(Res.string.rg_dashboard_uploaded)
    val description = "${Formatters.bytes(uploadedBytes)} $uploadedLabel"

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier.semantics { contentDescription = description }
    ) {
        Canvas(modifier = Modifier.size(128.dp)) {
            val stroke = 14.dp.toPx()
            val inset = stroke / 2f
            val arcSize = Size(size.width - stroke, size.height - stroke)
            val topLeft = Offset(inset, inset)
            drawArc(
                color = trackColor,
                startAngle = -90f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = stroke, cap = StrokeCap.Round)
            )
            if (totalBytes > 0) {
                var cumulative = 0f
                ordered.forEach { slice ->
                    val fraction = slice.totalBytes.toFloat() / totalBytes.toFloat()
                    // This segment's own slice of the timeline: it only starts
                    // sweeping once the animation reaches it, so segments fill
                    // one after another around the ring.
                    val localProgress = if (fraction > 0f) {
                        ((progress - cumulative) / fraction).coerceIn(0f, 1f)
                    } else {
                        0f
                    }
                    val sweep = fraction * 360f * localProgress
                    // Small gap between segments so categories stay distinct.
                    val drawn = if (ordered.size > 1) {
                        (sweep - SEGMENT_GAP_DEGREES).coerceAtLeast(0f)
                    } else {
                        sweep
                    }
                    if (drawn > 0f) {
                        drawArc(
                            color = categoryColors[slice.category.ordinal],
                            startAngle = -90f + cumulative * 360f,
                            sweepAngle = drawn,
                            useCenter = false,
                            topLeft = topLeft,
                            size = arcSize,
                            style = Stroke(width = stroke, cap = StrokeCap.Round)
                        )
                    }
                    cumulative += fraction
                }
            }
        }
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(horizontal = 22.dp)
        ) {
            Text(
                text = Formatters.bytes((uploadedBytes * progress).toLong()),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = onBanner,
                maxLines = 1
            )
            Text(
                text = uploadedLabel,
                style = MaterialTheme.typography.labelSmall,
                color = onBanner.copy(alpha = 0.75f),
                maxLines = 2
            )
        }
    }
}

private const val RING_DURATION_MS = 1_150
private const val RING_DELAY_MS = 150
private const val SEGMENT_GAP_DEGREES = 3f
