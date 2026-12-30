package com.rg.wallpaperswitcher

import android.content.Context
import androidx.datastore.preferences.SharedPreferencesMigration
import androidx.datastore.preferences.core.*
import androidx.datastore.preferences.preferencesDataStore
import java.io.File
import java.io.IOException
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

// Purani SharedPreferences ("rg") khud DataStore mein migrate hoti hain.
private val Context.store by preferencesDataStore(
    "rg_modes", produceMigrations = { listOf(SharedPreferencesMigration(it, "rg")) }
)

object ModeManager {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val lock = Mutex()
    private val MODE = stringPreferencesKey("mode")
    // v2.0: ek selection per mode. v2.1: Home aur Lock ki alag selection per mode.
    private fun selLegacy(m: Mode) = stringPreferencesKey("sel_${m.name}")
    private fun sel(m: Mode, s: WallpaperSurface) = stringPreferencesKey("sel_${m.name}_${s.name}")

    fun data(c: Context): Flow<Preferences> = c.applicationContext.store.data
        .catch { if (it is IOException) emit(emptyPreferences()) else throw it }

    fun mode(p: Preferences) = Mode.entries.find { it.name == p[MODE] } ?: Mode.FAMILY

    /** Selected picture for one surface; falls back to the v2.0 selection, then the first file. */
    fun selected(p: Preferences, files: List<File>, m: Mode, s: WallpaperSurface): File? =
        files.find { it.name == p[sel(m, s)] }
            ?: files.find { it.name == p[selLegacy(m)] }
            ?: files.firstOrNull()

    suspend fun select(c: Context, m: Mode, s: WallpaperSurface, f: File) = save(c, sel(m, s), f.name)
    private suspend fun save(c: Context, key: Preferences.Key<String>, value: String) {
        try { c.applicationContext.store.edit { it[key] = value } } catch (e: IOException) { /* purani value rahegi */ }
    }

    /** Ek waqt mein ek hi switch. Agla mode lock ke andar decide hota hai. */
    fun switch(context: Context, pick: (Mode) -> Mode, done: (Mode, String?) -> Unit) {
        val c = context.applicationContext
        scope.launch {
            lock.withLock {
                var m = Mode.FAMILY
                val error = try {
                    val p = data(c).first()
                    m = pick(mode(p))
                    withContext(Dispatchers.IO) {
                        // Dono files pehle check karo, taake aadha switch na ho.
                        val home = checkNotNull(selected(p, Wallpapers.list(c, m, WallpaperSurface.HOME), m, WallpaperSurface.HOME)) {
                            "${m.title} Home wallpaper pehle add karo"
                        }
                        val lockFile = checkNotNull(selected(p, Wallpapers.list(c, m, WallpaperSurface.LOCK), m, WallpaperSurface.LOCK)) {
                            "${m.title} Lock wallpaper pehle add karo"
                        }
                        Wallpapers.apply(c, home, lockFile, CropStore.get(c, m, WallpaperSurface.HOME, home), CropStore.get(c, m, WallpaperSurface.LOCK, lockFile))
                    }
                    c.store.edit { it[MODE] = m.name }
                    null
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    e.message ?: "Wallpaper switch fail hua"
                } catch (e: OutOfMemoryError) {
                    "Image bohat bari hai"
                }
                done(m, error)
            }
        }
    }
}
