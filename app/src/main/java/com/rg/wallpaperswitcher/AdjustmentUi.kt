package com.rg.wallpaperswitcher

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTransformGestures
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.io.File
import kotlin.math.min
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Adjustment screen, v2.5: the frame has the PHONE's aspect ratio (v2.4 used
 * 9:14, so the set position never matched the real wallpaper), the picture is
 * moved by finger drag + pinch zoom, and the preview draws the exact crop
 * rectangle (CropMath) that apply will use. The preview bitmap is decoded once
 * — v2.4 re-decoded on every slider move, so the tool felt dead.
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

    // Real screen pixels: the exact target the wallpaper will be applied at.
    val config = LocalConfiguration.current
    val density = LocalDensity.current.density
    val targetW = min(config.screenWidthDp, config.screenHeightDp).let { (it * density).toInt() }
    val targetH = maxOf(config.screenWidthDp, config.screenHeightDp).let { (it * density).toInt() }

    val bmp by produceState<android.graphics.Bitmap?>(null, file, refresh) {
        value = withContext(Dispatchers.IO) {
            runCatching { Wallpapers.decodePreview(file) }.getOrNull()
        }
    }
    val srcW = bmp?.width ?: 0
    val srcH = bmp?.height ?: 0
    val res = remember(file, refresh) { HdEnhancer.resolution(file) }
    val maxZoom = if (srcW > 0) CropMath.maxZoom(srcW, srcH, targetW, targetH) else 1f
    // A saved zoom from v2.4 may exceed the no-upscale cap; pull it back once.
    LaunchedEffect(maxZoom) { if (crop.zoom > maxZoom) crop = crop.copy(zoom = maxZoom) }
    val cropRect = if (srcW > 0) CropMath.rect(srcW, srcH, targetW, targetH, crop) else null
    val cropNow by rememberUpdatedState(crop)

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

        Text(
            "👆 Picture ko ungli se drag karo, do ungliyon se pinch karke zoom karo. " +
                "Jo position yahan dikhegi, wallpaper par bilkul wahi lagegi.",
            color = Premium.GoldLight, fontSize = 13.sp, fontWeight = FontWeight.Bold
        )

        // Phone-aspect frame with drag + pinch. Canvas draws the exact crop rect.
        Box(
            Modifier.fillMaxWidth(0.84f).align(Alignment.CenterHorizontally)
                .aspectRatio(targetW.toFloat() / targetH)
                .clip(RoundedCornerShape(26.dp))
                .background(Color(0xFF0A0A0C))
                .border(1.dp, Premium.Gold.copy(alpha = .5f), RoundedCornerShape(26.dp))
                .pointerInput(file, srcW, srcH, targetW, targetH) {
                    if (srcW <= 0) return@pointerInput
                    detectTransformGestures { _, pan, zoomChange, _ ->
                        crop = CropMath.gesture(
                            cropNow, pan.x, pan.y, size.width.toFloat(), size.height.toFloat(),
                            zoomChange, srcW, srcH, targetW, targetH
                        )
                    }
                }
        ) {
            val b = bmp
            if (b != null && cropRect != null) {
                Canvas(Modifier.fillMaxSize()) {
                    drawImage(
                        image = b.asImageBitmap(),
                        srcOffset = IntOffset(cropRect.left, cropRect.top),
                        srcSize = IntSize(cropRect.width, cropRect.height),
                        dstOffset = IntOffset.Zero,
                        dstSize = IntSize(size.width.toInt(), size.height.toInt()),
                        filterQuality = FilterQuality.High
                    )
                }
            } else Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = Premium.Gold)
            }
            Box(
                Modifier.align(Alignment.TopCenter).padding(top = 9.dp)
                    .size(width = 40.dp, height = 5.dp).clip(CircleShape)
                    .background(Color.Black.copy(alpha = .55f))
            )
            if (cropRect != null) Box(
                Modifier.align(Alignment.BottomCenter).padding(bottom = 10.dp).clip(CircleShape)
                    .background(Color.Black.copy(alpha = .72f))
                    .border(1.dp, Premium.Gold.copy(alpha = .6f), CircleShape)
                    .padding(horizontal = 12.dp, vertical = 5.dp)
            ) {
                val fullQuality = cropRect.width >= targetW && cropRect.height >= targetH
                Text(
                    "Crop ${cropRect.width}×${cropRect.height}" +
                        if (fullQuality) "  •  Full quality" else "  •  Picture choti hai, thora soft lagega",
                    color = Premium.GoldLight, fontSize = 11.sp, fontWeight = FontWeight.Bold
                )
            }
        }

        if (res != null) Text(
            "Picture resolution: ${res.first} × ${res.second}  •  Screen: $targetW × $targetH",
            color = Premium.Muted, fontSize = 12.sp, modifier = Modifier.align(Alignment.CenterHorizontally)
        )

        // Clear at native resolution only. Upscaling burst the pixels (v2.4).
        Box(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(Premium.GoldBrush)
                .clickable(enabled = !enhancing) {
                    enhancing = true
                    scope.launch {
                        val r = withContext(Dispatchers.IO) { HdEnhancer.enhance(file) }
                        enhancing = false
                        if (r != null) {
                            refresh++
                            onEnhanced("Picture clear ho gayi, original resolution ${r.newWidth}×${r.newHeight} par")
                        } else onEnhanced("Clear nahi hua, dusri picture try karo")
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
                Text("Clear ho raha hai…", color = Color(0xFF17130A), fontWeight = FontWeight.Bold, fontSize = 15.sp)
            } else Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text("✨ Picture clear karo", color = Color(0xFF17130A), fontWeight = FontWeight.Black, fontSize = 17.sp)
                Text(
                    "Original resolution par hi clear karega — upscale karne se pixels phat jate hain, is liye wo band kar diya hai",
                    color = Color(0xFF4A3A17), fontSize = 12.sp
                )
            }
        }

        SectionLabel("Fine adjustment", "Drag/pinch ke ilawa sliders se bhi position set kar sakte ho")
        AdjustSlider(
            "Zoom", crop.zoom, 1f..maxOf(1.01f, maxZoom), "%.2fx".format(crop.zoom),
            enabled = maxZoom > 1f
        ) { crop = crop.copy(zoom = it.coerceAtMost(maxZoom)) }
        if (maxZoom <= 1f) Text(
            "Is picture me zoom ki gunjaish nahi: zoom karne se crop screen se chota ho jayega aur pixels phat jayenge.",
            color = Premium.Muted, fontSize = 12.sp
        )
        val moveX = srcW > 0 && CropMath.canMoveX(srcW, srcH, targetW, targetH, crop)
        val moveY = srcW > 0 && CropMath.canMoveY(srcW, srcH, targetW, targetH, crop)
        AdjustSlider("Left / Right", crop.offsetX, -1f..1f, "%+.0f%%".format(crop.offsetX * 100), enabled = moveX) {
            crop = crop.copy(offsetX = it)
        }
        AdjustSlider("Up / Down", crop.offsetY, -1f..1f, "%+.0f%%".format(crop.offsetY * 100), enabled = moveY) {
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
    valueText: String, enabled: Boolean = true, onChange: (Float) -> Unit
) {
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Premium.CardBrush)
            .border(1.dp, Premium.Line, RoundedCornerShape(18.dp))
            .padding(horizontal = 16.dp, vertical = 10.dp)
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(
                label, fontWeight = FontWeight.Bold, fontSize = 14.sp,
                color = if (enabled) Premium.White else Premium.Muted
            )
            Text(valueText, color = Premium.GoldLight, fontWeight = FontWeight.Bold, fontSize = 14.sp)
        }
        Slider(
            value.coerceIn(range.start, range.endInclusive), onChange, valueRange = range,
            enabled = enabled,
            colors = SliderDefaults.colors(
                thumbColor = Premium.Gold, activeTrackColor = Premium.Gold,
                inactiveTrackColor = Premium.Line,
                disabledThumbColor = Premium.Muted, disabledActiveTrackColor = Premium.Line,
                disabledInactiveTrackColor = Premium.Line
            )
        )
    }
}
