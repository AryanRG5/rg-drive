package com.rg.wallpaperswitcher

import android.app.KeyguardManager
import android.app.StatusBarManager
import android.hardware.biometrics.BiometricManager.Authenticators
import android.hardware.biometrics.BiometricPrompt
import android.os.CancellationSignal
import android.os.SystemClock
import android.view.WindowManager
import androidx.lifecycle.lifecycleScope
import android.content.ComponentName
import android.graphics.drawable.Icon
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts.PickMultipleVisualMedia
import androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainActivity : ComponentActivity() {
    // Process level: wallpaper badalne par Activity recreate ho to dobara lock na ho.
    private companion object {
        var unlocked by mutableStateOf(false)
        var tab by mutableStateOf(Mode.FAMILY)
        var surface by mutableStateOf(WallpaperSurface.HOME)
        var pickStarted = 0L
        var pickMode = Mode.FAMILY
        var pickSurface = WallpaperSurface.HOME
        var picking = false
    }

    private var tick by mutableIntStateOf(0)
    private var ask = true
    private var authenticating = false

    private val picker = registerForActivityResult(PickMultipleVisualMedia()) { uris ->
        // Gallery se wapas aane par dobara unlock nahi mangta, chahe dair lagi ho:
        // v2.1 mein 60 sec se zyada lagne par app lock ho jata tha aur nayi
        // pictures lock screen ke peeche chhup jati thin.
        picking = false
        unlocked = true
        val into = pickMode
        val intoSurface = pickSurface
        if (uris.isEmpty()) { toast("Koi wallpaper select nahi hua"); return@registerForActivityResult }
        lifecycleScope.launch {
            val result = withContext(Dispatchers.IO) {
                Wallpapers.import(applicationContext, into, intoSurface, uris)
            }
            tick++
            when {
                result.added.isEmpty() -> toast("Wallpaper add nahi hua, dusri picture try karo")
                else -> {
                    // Nayi picture khud select ho jaye; mode active hai to foran lag bhi jaye.
                    val newest = result.added.last()
                    ModeManager.select(this@MainActivity, into, intoSurface, newest)
                    tick++
                    val current = ModeManager.mode(ModeManager.data(this@MainActivity).first())
                    if (into == current) apply(into)
                    toast(
                        "${result.added.size} wallpaper add ho gaya" +
                            if (result.failed > 0) ", ${result.failed} add nahi hua" else ""
                    )
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        // PIN laga ho to PIN pad dikhta hai; fingerprint button se bhi khul sakta hai.
        if (!unlocked && ask && !PinLock.isSet(this)) { ask = false; authenticate() }
    }

    override fun onStop() {
        super.onStop()
        if (!isChangingConfigurations && !picking) {
            unlocked = false
            if (!authenticating) ask = true
        }
    }

    private fun authenticate() {
        if (authenticating) return
        if (!getSystemService(KeyguardManager::class.java).isDeviceSecure) {
            toast("Pehle phone par screen lock set karo")
            return
        }
        authenticating = true
        BiometricPrompt.Builder(this)
            .setTitle("RG Wallpaper Switcher unlock karo")
            .setAllowedAuthenticators(Authenticators.BIOMETRIC_WEAK or Authenticators.DEVICE_CREDENTIAL)
            .build()
            .authenticate(CancellationSignal(), mainExecutor, object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    authenticating = false
                    unlocked = true
                }
                override fun onAuthenticationError(code: Int, message: CharSequence) {
                    authenticating = false
                }
            })
    }

    @Composable
    private fun Locked() {
        if (PinLock.isSet(this)) {
            Column(
                Modifier.fillMaxSize().safeDrawingPadding().padding(28.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = androidx.compose.ui.Alignment.CenterHorizontally
            ) {
                PinPad("PIN code", "Unlock karne ke liye PIN likho") { entered ->
                    if (PinLock.verify(this@MainActivity, entered)) unlocked = true
                    else toast("PIN ghalat hai")
                }
                Spacer(Modifier.height(10.dp))
                GhostButton("Fingerprint se unlock karo", Modifier.fillMaxWidth()) { authenticate() }
            }
        } else LockedPremium(::authenticate)
    }

    // Quick Panel band hone par bhi UI refresh ho.
    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) tick++
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Auto cache clear: purani cache har start par saaf, wallpapers mehfooz.
        lifecycleScope.launch(Dispatchers.IO) { CacheCleaner.clear(applicationContext) }
        // Recent apps aur screenshots mein private pictures na dikhen.
        window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        setContent {
            MaterialTheme(colorScheme = darkColorScheme(
                primary = Premium.Gold, onPrimary = Color(0xFF17130A),
                background = Premium.Black, surface = Premium.Charcoal, onSurface = Premium.White
            )) { PremiumBackground { if (unlocked) Home() else Locked() } }
        }
    }

    private fun toast(s: String) = Toast.makeText(this, s, Toast.LENGTH_SHORT).show()

    private fun apply(m: Mode) = ModeManager.switch(this, { m }) { _, error -> toast(error ?: "${m.title} mode on") }

    @Composable
    private fun Home() {
        var preview by remember { mutableStateOf<File?>(null) }
        val prefs = remember { ModeManager.data(this) }.collectAsState(null).value ?: return
        val current = ModeManager.mode(prefs)
        val files = remember(tick, tab, surface) { Wallpapers.list(this, tab, surface) }
        val chosen = ModeManager.selected(prefs, files, tab, surface)
        val homeChosen = remember(tick, tab) { Wallpapers.list(this, tab, WallpaperSurface.HOME) }
            .let { ModeManager.selected(prefs, it, tab, WallpaperSurface.HOME) }
        val lockChosen = remember(tick, tab) { Wallpapers.list(this, tab, WallpaperSurface.LOCK) }
            .let { ModeManager.selected(prefs, it, tab, WallpaperSurface.LOCK) }
        Column(
            Modifier.fillMaxSize().safeDrawingPadding().padding(horizontal = 18.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            PremiumHeader(current)
            SectionLabel("Switch mode", "Tap karte hi Home + Lock dono badal jayenge")
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Mode.entries.forEach { m ->
                    ModeSwitchCard(m, active = m == current, Modifier.weight(1f)) { tab = m; apply(m) }
                }
            }
            SectionLabel("${tab.title} wallpapers", "Home aur Lock ki picture alag alag set karo")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Mode.entries.forEach { m ->
                    EditModeChip(m, selected = m == tab, Modifier.weight(1f)) { tab = m }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                SurfacePreviewCard(WallpaperSurface.HOME, homeChosen, editing = surface == WallpaperSurface.HOME, Modifier.weight(1f)) {
                    surface = WallpaperSurface.HOME
                }
                SurfacePreviewCard(WallpaperSurface.LOCK, lockChosen, editing = surface == WallpaperSurface.LOCK, Modifier.weight(1f)) {
                    surface = WallpaperSurface.LOCK
                }
            }
            GoldButton("${tab.title} ${surface.title} wallpapers add karo", Modifier.fillMaxWidth()) {
                pickStarted = SystemClock.elapsedRealtime()
                pickMode = tab
                pickSurface = surface
                picking = true
                picker.launch(PickVisualMediaRequest(PickVisualMedia.ImageOnly))
            }
            PinSettingsSection { toast(it) }
            if (Build.VERSION.SDK_INT >= 33) Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                GhostButton("Add PRIVATE tile", Modifier.weight(1f)) { addTile(PrivateTileService::class.java, "PRIVATE") }
                GhostButton("Add PUBLIC tile", Modifier.weight(1f)) { addTile(PublicTileService::class.java, "PUBLIC") }
            }
            if (files.isEmpty()) Text(
                "${tab.title} ${surface.title} ka abhi koi wallpaper nahi. Upar wale button se add karo.",
                color = Premium.Muted, fontSize = 13.sp
            )
            LazyVerticalGrid(
                GridCells.Fixed(3), Modifier.weight(1f),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                contentPadding = PaddingValues(bottom = 8.dp)
            ) {
                items(files, key = { it.name }) { f ->
                    WallpaperTile(f, selected = f == chosen) { preview = f }
                }
            }
        }

        preview?.let { f ->
            var crop by remember(f, tab, surface) {
                mutableStateOf(CropStore.get(this@MainActivity, tab, surface, f))
            }
            AlertDialog(
                onDismissRequest = { preview = null },
                text = {
                    Column {
                        WallpaperThumb(
                            f, 540, 960,
                            Modifier.fillMaxWidth().aspectRatio(540f / 960f), crop
                        )
                        Spacer(Modifier.height(10.dp))
                        Text("Adjustment / Crop — HD", color = Premium.White, fontWeight = androidx.compose.ui.text.font.FontWeight.Bold, fontSize = 14.sp)
                        Text("Zoom", color = Premium.Muted, fontSize = 12.sp)
                        Slider(crop.zoom, { crop = crop.copy(zoom = it) }, valueRange = 1f..3f)
                        Text("Left / Right", color = Premium.Muted, fontSize = 12.sp)
                        Slider(crop.offsetX, { crop = crop.copy(offsetX = it) }, valueRange = -1f..1f)
                        Text("Up / Down", color = Premium.Muted, fontSize = 12.sp)
                        Slider(crop.offsetY, { crop = crop.copy(offsetY = it) }, valueRange = -1f..1f)
                        TextButton(onClick = { crop = CropAdjust() }) { Text("Reset adjustment") }
                    }
                },
                confirmButton = {
                    Button(onClick = {
                        val m = tab
                        val sf = surface
                        val adj = crop
                        CropStore.save(this@MainActivity, m, sf, f, adj)
                        lifecycleScope.launch {
                            ModeManager.select(this@MainActivity, m, sf, f)
                            tick++
                            // "Lagao" dabate hi hamesha apply ho, mode active ho ya na ho.
                            apply(m)
                        }
                        preview = null
                    }) { Text("${surface.title} par lagao") }
                },
                dismissButton = { TextButton(onClick = { f.delete(); preview = null; tick++ }) { Text("Delete") } }
            )
        }
    }

    private fun addTile(service: Class<*>, label: String) {
        if (Build.VERSION.SDK_INT < 33) return
        getSystemService(StatusBarManager::class.java).requestAddTileService(
            ComponentName(this, service), label,
            Icon.createWithResource(this, R.drawable.ic_tile), mainExecutor
        ) {}
    }
}
