package com.aryanrg.rgguard.ui.screens

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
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
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aryanrg.rgguard.model.RiskLevel
import com.aryanrg.rgguard.ui.theme.GuardColors

@Composable
fun GuardCard(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = GuardColors.Surface)
    ) {
        Column(Modifier.padding(16.dp)) { content() }
    }
}

@Composable
fun SectionTitle(text: String) {
    Text(
        text = text.uppercase(),
        color = GuardColors.RedSoft,
        fontSize = 12.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = 1.5.sp
    )
    Spacer(Modifier.height(8.dp))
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
            .background(riskColor(level).copy(alpha = 0.15f), RoundedCornerShape(50))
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

/** Circular security score ring (dashboard hero). */
@Composable
fun ScoreRing(score: Int, modifier: Modifier = Modifier) {
    val color = when {
        score >= 80 -> GuardColors.Green
        score >= 55 -> GuardColors.Amber
        else -> GuardColors.Red
    }
    Box(modifier.size(150.dp), contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(150.dp)) {
            val stroke = 12.dp.toPx()
            drawArc(
                color = GuardColors.SurfaceVariant,
                startAngle = -90f, sweepAngle = 360f, useCenter = false,
                size = Size(size.width - stroke, size.height - stroke),
                topLeft = androidx.compose.ui.geometry.Offset(stroke / 2, stroke / 2),
                style = Stroke(stroke, cap = StrokeCap.Round)
            )
            drawArc(
                color = color,
                startAngle = -90f, sweepAngle = 360f * (score / 100f), useCenter = false,
                size = Size(size.width - stroke, size.height - stroke),
                topLeft = androidx.compose.ui.geometry.Offset(stroke / 2, stroke / 2),
                style = Stroke(stroke, cap = StrokeCap.Round)
            )
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text("$score", fontSize = 40.sp, fontWeight = FontWeight.ExtraBold, color = GuardColors.TextPrimary)
            Text("SECURITY SCORE", fontSize = 9.sp, color = GuardColors.TextSecondary, letterSpacing = 1.sp)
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
