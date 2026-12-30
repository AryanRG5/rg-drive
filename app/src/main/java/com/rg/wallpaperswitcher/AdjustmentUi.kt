package com.rg.wallpaperswitcher

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Full-screen Adjustment screen — v2.3 buried this in a small dialog and the
 * user could not find it. Now tapping any picture opens THIS screen:
 * big preview, current resolution, a big HD Enhance button, and the
 * Zoom / Left-Right / Up-Down adjustment sliders, all visible at once.
 */
@Composable
fun AdjustmentScreen(
    mode: Mode,
    surface: WallpaperSurface,
    file: File,
    initialCrop: CropAdjust,
    onBack: () -> Unit,
    onApply: (CropAdjust) -> Unit,
    onDelete: () -> Unit,
    onEnhanced: (String) -> Unit
) {
    var crop by remember(file) { mutableStateOf(initialCrop) }
    var enhancing by remember(file) { mutableStateOf(false) }
    var refresh by remember(file) { mutableIntStateOf(0) }
    val scope = rememberCoroutineScope()
    val res = remember(file, refresh) { HdEnhancer.resolution(file) }
    val target = res?.let { HdEnhancer.targetSize(it.first, it.second) }

    Column(
        Modifier.fillMaxSize().background(Premium.BgBrush).safeDrawingPadding()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 18.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.clip(CircleShape).background(Premium.Charcoal2)
                    .border(1.dp, Premium.Line, CircleShape)
                    .clickable(onClick = onBack).padding(horizontal = 14.dp, vertical = 9.dp)
            ) { Text("← Back", color = Premium.GoldLight, fontWeight = FontWeight.Bold, fontSize = 13.sp) }
            Spacer(Modifier.width(12.dp))
            Column {
                Text("Adjustment / Crop", color = Premium.White, fontWeight = FontWeight.Bold, fontSize = 20.sp)
                Text("${mode.title} • ${surface.title} screen", color = Premium.Muted, fontSize = 12.sp)
            }
        }

        Box(
            Modifier.fillMaxWidth().aspectRatio(9f / 14f).clip(RoundedCornerShape(26.dp))
                .background(Color(0xFF0A0A0C))
                .border(1.dp, Premium.Gold.copy(alpha = .5f), RoundedCornerShape(26.dp))
        ) {
            key(refresh) {
                WallpaperThumb(file, 540, 840, Modifier.fillMaxSize(), crop)
            }
            Box(
                Modifier.align(Alignment.TopCenter).padding(top = 9.dp)
                    .size(width = 40.dp, height = 5.dp).clip(CircleShape)
                    .background(Color.Black.copy(alpha = .55f))
            )
            if (res != null) Box(
                Modifier.align(Alignment.BottomCenter).padding(bottom = 10.dp).clip(CircleShape)
                    .background(Color.Black.copy(alpha = .72f))
                    .border(1.dp, Premium.Gold.copy(alpha = .6f), CircleShape)
                    .padding(horizontal = 12.dp, vertical = 5.dp)
            ) {
                Text(
                    "Resolution: ${res.first} × ${res.second}" +
                        if (maxOf(res.first, res.second) >= 2560) "  •  HD" else "",
                    color = Premium.GoldLight, fontSize = 12.sp, fontWeight = FontWeight.Bold
                )
            }
        }

        // HD Enhance — the big, impossible-to-miss button.
        Box(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Premium.GoldBrush)
                .clickable(enabled = !enhancing) {
                    enhancing = true
                    scope.launch {
                        val r = withContext(Dispatchers.IO) { HdEnhancer.enhance(file) }
                        enhancing = false
                        if (r != null) {
                            refresh++
                            onEnhanced("HD ho gaya: ${r.oldWidth}×${r.oldHeight} → ${r.newWidth}×${r.newHeight} Full High Resolution")
                        } else onEnhanced("HD enhance nahi hua, dusri picture try karo")
                    }
                }
                .padding(vertical = 16.dp, horizontal = 14.dp),
            contentAlignment = Alignment.Center
        ) {
            if (enhancing) Row(verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(
                    Modifier.size(20.dp), color = Color(0xFF17130A), strokeWidth = 2.5.dp
                )
                Spacer(Modifier.width(10.dp))
                Text("HD convert ho raha hai…", color = Color(0xFF17130A), fontWeight = FontWeight.Bold, fontSize = 15.sp)
            } else Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text("✨ HD Enhance karo", color = Color(0xFF17130A), fontWeight = FontWeight.Black, fontSize = 17.sp)
                Text(
                    if (res != null && target != null)
                        "Image clear karke Full High Resolution me convert karega: ${res.first}×${res.second} → ${target.first}×${target.second}"
                    else "Image clear karke Full High Resolution me convert karega",
                    color = Color(0xFF4A3A17), fontSize = 12.sp
                )
            }
        }

        SectionLabel("Adjustment", "Sliders ghumao, upar preview me foran dikhega")
        AdjustSlider("Zoom", crop.zoom, 1f..3f, "%.2fx".format(crop.zoom)) { crop = crop.copy(zoom = it) }
        AdjustSlider("Left / Right", crop.offsetX, -1f..1f, "%+.0f%%".format(crop.offsetX * 100)) {
            crop = crop.copy(offsetX = it)
        }
        AdjustSlider("Up / Down", crop.offsetY, -1f..1f, "%+.0f%%".format(crop.offsetY * 100)) {
            crop = crop.copy(offsetY = it)
        }
        GhostButton("Reset adjustment", Modifier.fillMaxWidth()) { crop = CropAdjust() }

        GoldButton("${surface.title} screen par lagao", Modifier.fillMaxWidth()) { onApply(crop) }
        GhostButton("Ye wallpaper delete karo", Modifier.fillMaxWidth(), onDelete)
        Spacer(Modifier.height(6.dp))
    }
}

@Composable
private fun AdjustSlider(
    label: String, value: Float, range: ClosedFloatingPointRange<Float>,
    valueText: String, onChange: (Float) -> Unit
) {
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Premium.CardBrush)
            .border(1.dp, Premium.Line, RoundedCornerShape(18.dp))
            .padding(horizontal = 16.dp, vertical = 10.dp)
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, color = Premium.White, fontWeight = FontWeight.Bold, fontSize = 14.sp)
            Text(valueText, color = Premium.GoldLight, fontWeight = FontWeight.Bold, fontSize = 14.sp)
        }
        Slider(
            value, onChange, valueRange = range,
            colors = SliderDefaults.colors(
                thumbColor = Premium.Gold, activeTrackColor = Premium.Gold,
                inactiveTrackColor = Premium.Line
            )
        )
    }
}
