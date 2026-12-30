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
    private val TARGET = stringPreferencesKey("target")
    private fun sel(m: Mode) = stringPreferencesKey("sel_${m.name}")

    fun data(c: Context): Flow<Preferences> = c.applicationContext.store.data
        .catch { if (it is IOException) emit(emptyPreferences()) else throw it }

    fun mode(p: Preferences) = Mode.entries.find { it.name == p[MODE] } ?: Mode.FAMILY
    fun target(p: Preferences) = Target.entries.find { it.name == p[TARGET] } ?: Target.BOTH
    fun selected(p: Preferences, files: List<File>, m: Mode) =
        files.find { it.name == p[sel(m)] } ?: files.firstOrNull()

    suspend fun select(c: Context, m: Mode, f: File) = save(c, sel(m), f.name)
    suspend fun setTarget(c: Context, t: Target) = save(c, TARGET, t.name)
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
                        val file = checkNotNull(selected(p, Wallpapers.list(c, m), m)) { "${m.title} mein pehle wallpaper add karo" }
                        Wallpapers.apply(c, file, target(p).flags)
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
