package com.aryanrg.rgguard.ui.screens

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aryanrg.rgguard.model.RiskLevel
import com.aryanrg.rgguard.ui.PulseDot
import com.aryanrg.rgguard.ui.guardEntrance
import com.aryanrg.rgguard.ui.theme.GuardColors
import kotlin.math.cos
import kotlin.math.sin

/** Premium glass card: charcoal gradient, red-tinted hairline, soft shadow. */
@Composable
fun GuardCard(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .guardEntrance()
            .shadow(18.dp, RoundedCornerShape(22.dp), clip = false)
            .clip(RoundedCornerShape(22.dp))
            .background(
                Brush.verticalGradient(
                    listOf(GuardColors.SurfaceTop, GuardColors.SurfaceBottom)
                )
            )
            .border(
                1.dp,
                Brush.verticalGradient(
                    listOf(
                        GuardColors.Red.copy(alpha = 0.35f),
                        GuardColors.Outline.copy(alpha = 0.6f)
                    )
                ),
                RoundedCornerShape(22.dp)
            )
    ) {
        Column(Modifier.padding(18.dp)) { content() }
    }
}

@Composable
fun SectionTitle(text: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier
                .size(width = 3.dp, height = 14.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(GuardColors.Red)
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text = text.uppercase(),
            color = GuardColors.TextPrimary,
            fontSize = 12.sp,
            fontWeight = FontWeight.ExtraBold,
            letterSpacing = 1.6.sp
        )
    }
    Spacer(Modifier.height(10.dp))
}

/** Screen header used across tabs: title, subtitle, live dot. */
@Composable
fun ScreenHeader(title: String, subtitle: String, live: Boolean = true) {
    Column(Modifier.guardEntrance()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                title, fontSize = 24.sp, fontWeight = FontWeight.ExtraBold,
                color = GuardColors.TextPrimary, modifier = Modifier.weight(1f)
            )
            if (live) PulseDot()
        }
        Spacer(Modifier.height(4.dp))
        Text(subtitle, color = GuardColors.TextSecondary, fontSize = 12.sp)
    }
}

/** Rounded icon tile with tinted glow background. */
@Composable
fun IconTile(icon: ImageVector, tint: Color = GuardColors.RedSoft, size: Int = 44) {
    Box(
        Modifier
            .size(size.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(tint.copy(alpha = 0.14f))
            .border(1.dp, tint.copy(alpha = 0.35f), RoundedCornerShape(14.dp)),
        contentAlignment = Alignment.Center
    ) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size((size * 0.52f).dp))
    }
}

/** One stat in the dashboard 2x2 grid. */
@Composable
fun StatTile(
    icon: ImageVector,
    label: String,
    value: String,
    valueColor: Color = GuardColors.TextPrimary,
    modifier: Modifier = Modifier
) {
    Box(
        modifier
            .clip(RoundedCornerShape(18.dp))
            .background(
                Brush.verticalGradient(
                    listOf(GuardColors.SurfaceTop, GuardColors.SurfaceBottom)
                )
            )
            .border(1.dp, GuardColors.Outline, RoundedCornerShape(18.dp))
            .padding(14.dp)
    ) {
        Column {
            IconTile(icon, tint = valueColor, size = 36)
            Spacer(Modifier.height(10.dp))
            Text(value, fontSize = 20.sp, fontWeight = FontWeight.ExtraBold, color = valueColor)
            Text(label, fontSize = 11.sp, color = GuardColors.TextSecondary)
        }
    }
}

fun riskColor(level: RiskLevel): Color = when (level) {
    RiskLevel.CRITICAL -> GuardColors.Red
    RiskLevel.HIGH -> GuardColors.RedSoft
    RiskLevel.MEDIUM -> GuardColors.Amber
    RiskLevel.LOW -> GuardColors.Green
}

@Composable
fun RiskChip(score: Int, level: RiskLevel) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(riskColor(level).copy(alpha = 0.15f))
            .border(1.dp, riskColor(level).copy(alpha = 0.45f), RoundedCornerShape(50))
            .padding(horizontal = 10.dp, vertical = 4.dp)
    ) {
        Text(
            text = "$score · ${level.name}",
            color = riskColor(level),
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold
        )
    }
}

/** Animated circular security score ring with tick dial and glow. */
@Composable
fun ScoreRing(score: Int, modifier: Modifier = Modifier) {
    val color = when {
        score >= 80 -> GuardColors.Green
        score >= 55 -> GuardColors.Amber
        else -> GuardColors.RedGlow
    }
    val animated by animateFloatAsState(
        targetValue = score / 100f,
        animationSpec = tween(1100),
        label = "scoreRing"
    )
    Box(modifier.size(176.dp), contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(176.dp)) {
            val stroke = 13.dp.toPx()
            val inset = stroke / 2 + 6.dp.toPx()
            val arcSize = Size(size.width - inset * 2, size.height - inset * 2)
            // tick dial
            val centre = Offset(size.width / 2, size.height / 2)
            val tickRadius = size.width / 2 - 2.dp.toPx()
            for (i in 0 until 60) {
                val angle = Math.toRadians((i * 6 - 90).toDouble())
                val long = i % 5 == 0
                val inner = tickRadius - if (long) 7.dp.toPx() else 4.dp.toPx()
                drawLine(
                    color = GuardColors.Outline,
                    start = Offset(
                        centre.x + inner * cos(angle).toFloat(),
                        centre.y + inner * sin(angle).toFloat()
                    ),
                    end = Offset(
                        centre.x + tickRadius * cos(angle).toFloat(),
                        centre.y + tickRadius * sin(angle).toFloat()
                    ),
                    strokeWidth = 1.4.dp.toPx(),
                    cap = StrokeCap.Round
                )
            }
            // track
            drawArc(
                color = GuardColors.SurfaceVariant,
                startAngle = -90f, sweepAngle = 360f, useCenter = false,
                size = arcSize, topLeft = Offset(inset, inset),
                style = Stroke(stroke, cap = StrokeCap.Round)
            )
            // glow pass
            drawArc(
                color = color.copy(alpha = 0.22f),
                startAngle = -90f, sweepAngle = 360f * animated, useCenter = false,
                size = arcSize, topLeft = Offset(inset, inset),
                style = Stroke(stroke * 1.9f, cap = StrokeCap.Round)
            )
            // value arc
            drawArc(
                color = color,
                startAngle = -90f, sweepAngle = 360f * animated, useCenter = false,
                size = arcSize, topLeft = Offset(inset, inset),
                style = Stroke(stroke, cap = StrokeCap.Round)
            )
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                "${(animated * 100).toInt()}",
                fontSize = 46.sp, fontWeight = FontWeight.ExtraBold,
                color = GuardColors.TextPrimary
            )
            Text(
                "SECURITY SCORE", fontSize = 9.sp,
                color = GuardColors.TextSecondary, letterSpacing = 1.4.sp
            )
        }
    }
}

@Composable
fun StatRow(label: String, value: String, valueColor: Color = GuardColors.TextPrimary) {
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
        Text(label, color = GuardColors.TextSecondary, fontSize = 14.sp, modifier = Modifier.weight(1f))
        Spacer(Modifier.width(8.dp))
        Text(value, color = valueColor, fontSize = 14.sp, fontWeight = FontWeight.Bold)
    }
}
