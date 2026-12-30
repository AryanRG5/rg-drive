package com.rg.wallpaperswitcher

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Premium black + gold design system for RG Wallpaper Switcher. UI only, no logic. */
object Premium {
    val Black = Color(0xFF050506)
    val Charcoal = Color(0xFF141519)
    val Charcoal2 = Color(0xFF1D1F26)
    val Gold = Color(0xFFD9B66F)
    val GoldLight = Color(0xFFF2DFA7)
    val GoldDeep = Color(0xFF9A7B3F)
    val White = Color(0xFFF7F5EF)
    val Muted = Color(0xFF9B9CA3)
    val Line = Color(0xFF2B2D36)
    val GoldBrush = Brush.linearGradient(listOf(GoldLight, Gold, GoldDeep))
    val BgBrush = Brush.verticalGradient(listOf(Color(0xFF171410), Black, Color(0xFF0B0C10)))
    val CardBrush = Brush.verticalGradient(listOf(Charcoal2, Charcoal))
}

@Composable
fun PremiumBackground(content: @Composable BoxScope.() -> Unit) {
    Box(Modifier.fillMaxSize().background(Premium.BgBrush), content = content)
}

@Composable
fun PremiumHeader(active: Mode) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier.size(48.dp).clip(RoundedCornerShape(16.dp)).background(Premium.GoldBrush),
            contentAlignment = Alignment.Center
        ) { Text("RG", color = Color(0xFF17130A), fontWeight = FontWeight.Black, fontSize = 17.sp) }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text("RG Wallpaper", color = Premium.White, fontWeight = FontWeight.Bold, fontSize = 21.sp, maxLines = 1)
            Text("Switcher  •  HOM Nexora", color = Premium.Muted, fontSize = 12.sp, maxLines = 1)
        }
        Box(
            Modifier.clip(CircleShape).background(Premium.Charcoal2)
                .border(1.dp, Premium.Gold.copy(alpha = .55f), CircleShape)
                .padding(horizontal = 12.dp, vertical = 7.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(7.dp).clip(CircleShape).background(Premium.Gold))
                Spacer(Modifier.width(7.dp))
                Text(active.title, color = Premium.GoldLight, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
fun SectionLabel(title: String, subtitle: String? = null) {
    Column {
        Text(title, color = Premium.White, fontWeight = FontWeight.Bold, fontSize = 15.sp)
        if (subtitle != null) Text(subtitle, color = Premium.Muted, fontSize = 12.sp)
    }
}

@Composable
fun ModeSwitchCard(mode: Mode, active: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val border by animateColorAsState(if (active) Premium.Gold else Premium.Line, label = "modeBorder")
    val scale by animateFloatAsState(if (active) 1f else .97f, spring(), label = "modeScale")
    Column(
        modifier.scale(scale).clip(RoundedCornerShape(20.dp))
            .background(if (active) Premium.GoldBrush else Premium.CardBrush)
            .border(1.dp, border, RoundedCornerShape(20.dp))
            .clickable(onClick = onClick).padding(vertical = 14.dp, horizontal = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            mode.title, maxLines = 1, softWrap = false, fontSize = 13.sp, fontWeight = FontWeight.Bold,
            color = if (active) Color(0xFF17130A) else Premium.White
        )
        Text(
            if (active) "ACTIVE" else "SWITCH", fontSize = 9.sp, letterSpacing = 1.5.sp,
            color = if (active) Color(0xFF4A3A17) else Premium.Muted
        )
    }
}

@Composable
fun EditModeChip(mode: Mode, selected: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Box(
        modifier.clip(CircleShape)
            .background(if (selected) Premium.Charcoal2 else Color.Transparent)
            .border(1.dp, if (selected) Premium.Gold else Premium.Line, CircleShape)
            .clickable(onClick = onClick).padding(vertical = 9.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            mode.title, maxLines = 1, softWrap = false, fontSize = 12.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
            color = if (selected) Premium.GoldLight else Premium.Muted
        )
    }
}

/** Phone-frame preview of one screen's selected wallpaper. Tap to edit that screen. */
@Composable
fun SurfacePreviewCard(
    surface: WallpaperSurface, file: File?, editing: Boolean,
    modifier: Modifier = Modifier, crop: CropAdjust = CropAdjust(), onClick: () -> Unit
) {
    val border by animateColorAsState(if (editing) Premium.Gold else Premium.Line, label = "surfaceBorder")
    Column(
        modifier.clip(RoundedCornerShape(24.dp)).background(Premium.CardBrush)
            .border(if (editing) 2.dp else 1.dp, border, RoundedCornerShape(24.dp))
            .clickable(onClick = onClick).padding(10.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            Modifier.fillMaxWidth().aspectRatio(9f / 15f).clip(RoundedCornerShape(18.dp))
                .background(Color(0xFF0A0A0C))
        ) {
            if (file != null) WallpaperThumb(file, 270, 450, Modifier.fillMaxSize(), crop)
            else Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Text("No wallpaper", color = Premium.Muted, fontSize = 12.sp)
            }
            Box(
                Modifier.align(Alignment.TopCenter).padding(top = 7.dp)
                    .size(width = 34.dp, height = 5.dp).clip(CircleShape)
                    .background(Color.Black.copy(alpha = .55f))
            )
            if (editing) Box(
                Modifier.align(Alignment.BottomCenter).padding(bottom = 8.dp).clip(CircleShape)
                    .background(Premium.GoldBrush).padding(horizontal = 10.dp, vertical = 4.dp)
            ) { Text("EDITING", color = Color(0xFF17130A), fontSize = 9.sp, fontWeight = FontWeight.Black, letterSpacing = 1.sp) }
        }
        Spacer(Modifier.height(9.dp))
        Text("${surface.title} screen", color = Premium.White, fontWeight = FontWeight.Bold, fontSize = 14.sp)
        Text(if (file != null) "Wallpaper set hai" else "Add karo", color = Premium.Muted, fontSize = 11.sp)
    }
}

@Composable
fun WallpaperTile(file: File, selected: Boolean, onClick: () -> Unit) {
    val border by animateColorAsState(if (selected) Premium.Gold else Premium.Line, label = "tileBorder")
    Box(
        Modifier.clip(RoundedCornerShape(18.dp)).background(Premium.Charcoal)
            .border(if (selected) 2.dp else 1.dp, border, RoundedCornerShape(18.dp))
            .clickable(onClick = onClick).padding(4.dp)
    ) {
        WallpaperThumb(file, 240, 420, Modifier.fillMaxWidth().aspectRatio(240f / 420f).clip(RoundedCornerShape(14.dp)))
        Box(
            Modifier.align(Alignment.BottomCenter).padding(bottom = 7.dp).clip(CircleShape)
                .background(Color.Black.copy(alpha = .72f))
                .border(1.dp, Premium.Gold.copy(alpha = .6f), CircleShape)
                .padding(horizontal = 8.dp, vertical = 3.dp)
        ) { Text("Adjust", color = Premium.GoldLight, fontSize = 9.sp, fontWeight = FontWeight.Black) }
        if (selected) Box(
            Modifier.align(Alignment.TopEnd).padding(6.dp).size(24.dp).clip(CircleShape)
                .background(Premium.GoldBrush), contentAlignment = Alignment.Center
        ) { Text("✓", color = Color(0xFF17130A), fontWeight = FontWeight.Black, fontSize = 14.sp) }
    }
}

@Composable
fun GoldButton(text: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Box(
        modifier.clip(RoundedCornerShape(18.dp)).background(Premium.GoldBrush)
            .clickable(onClick = onClick).padding(vertical = 15.dp),
        contentAlignment = Alignment.Center
    ) { Text(text, color = Color(0xFF17130A), fontWeight = FontWeight.Bold, fontSize = 15.sp) }
}

@Composable
fun GhostButton(text: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Box(
        modifier.clip(RoundedCornerShape(16.dp)).background(Premium.Charcoal)
            .border(1.dp, Premium.Line, RoundedCornerShape(16.dp))
            .clickable(onClick = onClick).padding(vertical = 12.dp),
        contentAlignment = Alignment.Center
    ) { Text(text, color = Premium.GoldLight, fontWeight = FontWeight.SemiBold, fontSize = 13.sp) }
}

@Composable
fun LockedPremium(onUnlock: () -> Unit) {
    PremiumBackground {
        Column(
            Modifier.fillMaxSize().safeDrawingPadding().padding(28.dp),
            verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                Modifier.size(84.dp).clip(RoundedCornerShape(28.dp)).background(Premium.GoldBrush),
                contentAlignment = Alignment.Center
            ) { Text("RG", color = Color(0xFF17130A), fontWeight = FontWeight.Black, fontSize = 30.sp) }
            Spacer(Modifier.height(22.dp))
            Text("RG Wallpaper Switcher", color = Premium.White, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(8.dp))
            Text("App locked hai. Fingerprint ya PIN se unlock karo.", color = Premium.Muted, fontSize = 14.sp)
            Spacer(Modifier.height(26.dp))
            GoldButton("Unlock", Modifier.fillMaxWidth(), onUnlock)
        }
    }
}

@Composable
fun WallpaperThumb(f: File, w: Int, h: Int, modifier: Modifier = Modifier, crop: CropAdjust = CropAdjust()) {
    val bmp by produceState<android.graphics.Bitmap?>(null, f, f.lastModified(), crop) {
        value = withContext(Dispatchers.IO) { runCatching { Wallpapers.decode(f, w, h, crop) }.getOrNull() }
    }
    val b = bmp
    if (b != null) Image(b.asImageBitmap(), "Wallpaper preview", modifier, contentScale = ContentScale.FillBounds)
    else Box(modifier.background(Premium.Charcoal2))
}
