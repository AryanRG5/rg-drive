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
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainActivity : ComponentActivity() {
    // Process level: wallpaper badalne par Activity recreate ho to dobara lock na ho.
    private companion object {
        var unlocked by mutableStateOf(false)
        var tab by mutableStateOf(Mode.FAMILY)
        var pickStarted = 0L
    }

    private var tick by mutableIntStateOf(0)
    private var ask = true
    private var authenticating = false

    private val picker = registerForActivityResult(PickMultipleVisualMedia()) { uris ->
        // Gallery se 60 sec ke andar wapas aaye to dobara unlock nahi mangta.
        if (SystemClock.elapsedRealtime() - pickStarted < 60_000) unlocked = true
        val into = tab
        lifecycleScope.launch {
            val failed = withContext(Dispatchers.IO) { Wallpapers.import(applicationContext, into, uris) }
            if (failed > 0) toast("$failed image add nahi hui")
            tick++
        }
    }

    override fun onResume() {
        super.onResume()
        if (!unlocked && ask) { ask = false; authenticate() }
    }

    override fun onStop() {
        super.onStop()
        if (!isChangingConfigurations) {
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
        Column(Modifier.safeDrawingPadding().padding(24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("App locked hai", style = MaterialTheme.typography.headlineSmall)
            Button(onClick = ::authenticate) { Text("Unlock") }
        }
    }

    // Quick Panel band hone par bhi UI refresh ho.
    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) tick++
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Recent apps aur screenshots mein private pictures na dikhen.
        window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        setContent {
            MaterialTheme(colorScheme = darkColorScheme(
                primary = Color(0xFFD9B66F), onPrimary = Color(0xFF17130A),
                background = Color.Black, surface = Color(0xFF15161A)
            )) { Surface(Modifier.fillMaxSize(), color = Color.Black) { if (unlocked) Home() else Locked() } }
        }
    }

    private fun toast(s: String) = Toast.makeText(this, s, Toast.LENGTH_SHORT).show()

    private fun apply(m: Mode) = ModeManager.switch(this, { m }) { _, error -> toast(error ?: "${m.title} mode on") }

    @Composable
    private fun Home() {
        var preview by remember { mutableStateOf<File?>(null) }
        val prefs = remember { ModeManager.data(this) }.collectAsState(null).value ?: return
        val current = ModeManager.mode(prefs)
        val target = ModeManager.target(prefs)
        val files = remember(tick, tab) { Wallpapers.list(this, tab) }
        val chosen = ModeManager.selected(prefs, files, tab)
        Column(Modifier.safeDrawingPadding().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("RG Wallpaper Switcher", style = MaterialTheme.typography.headlineSmall)
            Text("Active: ${current.title} mode", color = MaterialTheme.colorScheme.primary)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Mode.entries.forEach { m ->
                    Button(onClick = { tab = m; apply(m) }, Modifier.weight(1f).height(64.dp), contentPadding = PaddingValues(4.dp)) { Text(m.title, maxLines = 1, softWrap = false, fontSize = 12.sp) }
                }
            }
            Text("Kahan lagana hai")
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Target.entries.forEach { t ->
                    FilterChip(selected = t == target, onClick = { lifecycleScope.launch { ModeManager.setTarget(this@MainActivity, t) } }, label = { Text(t.title) })
                }
            }
            if (Build.VERSION.SDK_INT >= 33) Row {
                TextButton(onClick = { addTile(PrivateTileService::class.java, "PRIVATE") }) { Text("Add PRIVATE tile") }
                TextButton(onClick = { addTile(PublicTileService::class.java, "PUBLIC") }) { Text("Add PUBLIC tile") }
            }
            TabRow(selectedTabIndex = tab.ordinal) {
                Mode.entries.forEach { m -> Tab(selected = m == tab, onClick = { tab = m }, text = { Text(m.title) }) }
            }
            OutlinedButton(onClick = {
                pickStarted = SystemClock.elapsedRealtime()
                picker.launch(PickVisualMediaRequest(PickVisualMedia.ImageOnly))
            }, Modifier.fillMaxWidth()) {
                Text("${tab.title} wallpapers add karo")
            }
            if (files.isEmpty()) Text("Abhi koi wallpaper nahi. Upar wale button se add karo.")
            LazyVerticalGrid(GridCells.Fixed(3), Modifier.weight(1f),
                horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(files, key = { it.name }) { f ->
                    Column(Modifier.clickable { preview = f }) {
                        Thumb(f, 240, 420)
                        if (f == chosen) Text("Selected", color = MaterialTheme.colorScheme.primary)
                    }
                }
            }
        }

        preview?.let { f ->
            AlertDialog(
                onDismissRequest = { preview = null },
                text = { Thumb(f, 540, 960) },
                confirmButton = {
                    Button(onClick = {
                        val m = tab
                        lifecycleScope.launch {
                            ModeManager.select(this@MainActivity, m, f)
                            if (m == current) apply(m)
                        }
                        preview = null
                    }) { Text("Select") }
                },
                dismissButton = { TextButton(onClick = { f.delete(); preview = null; tick++ }) { Text("Delete") } }
            )
        }
    }

    @Composable
    private fun Thumb(f: File, w: Int, h: Int) {
        val bmp by produceState<android.graphics.Bitmap?>(null, f) {
            value = withContext(Dispatchers.IO) { runCatching { Wallpapers.decode(f, w, h) }.getOrNull() }
        }
        val m = Modifier.fillMaxWidth().aspectRatio(w.toFloat() / h)
        bmp?.let { Image(it.asImageBitmap(), "Wallpaper preview", m) } ?: Box(m)
    }

    private fun addTile(service: Class<*>, label: String) {
        if (Build.VERSION.SDK_INT < 33) return
        getSystemService(StatusBarManager::class.java).requestAddTileService(
            ComponentName(this, service), label,
            Icon.createWithResource(this, R.drawable.ic_tile), mainExecutor
        ) {}
    }
}
