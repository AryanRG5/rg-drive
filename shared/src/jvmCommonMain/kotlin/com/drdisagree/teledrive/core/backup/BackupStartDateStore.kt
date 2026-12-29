package com.drdisagree.teledrive.core.backup

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

/**
 * RG Drive Backup Start Date/Time ki setting aur skipped counter, app
 * DataStore me apni alag keys ke saath (SmartFilterStore wala pattern).
 *
 * [State.startAtMs] 0 ho ya [State.enabled] false ho to feature off hai aur
 * koi file date ki wajah se skip nahi hoti.
 */
class BackupStartDateStore(
    private val dataStore: DataStore<Preferences>
) {

    data class State(
        val enabled: Boolean = false,
        val startAtMs: Long = 0L,
        val skippedTotal: Long = 0L,
        val lastScanSkipped: Long = 0L,
        val lastSkippedAtMs: Long = 0L
    ) {
        /** Scan me istemal hone wali hadd; 0 = feature off. */
        val effectiveStartAtMs: Long
            get() = if (enabled) startAtMs else 0L
    }

    val state: Flow<State> = dataStore.data.map { it.toState() }

    suspend fun currentState(): State = dataStore.data.first().toState()

    suspend fun setEnabled(enabled: Boolean) {
        dataStore.edit { it[KEY_ENABLED] = enabled }
    }

    /** Date/time chunne par feature khud on ho jata hai. */
    suspend fun setStartAt(startAtMs: Long) {
        dataStore.edit {
            it[KEY_START_AT] = startAtMs
            it[KEY_ENABLED] = startAtMs > 0L
        }
    }

    suspend fun clear() {
        dataStore.edit {
            it[KEY_ENABLED] = false
            it.remove(KEY_START_AT)
        }
    }

    /** Ek backup scan ke baad date ki wajah se skip hui files gin kar save karo. */
    suspend fun recordScanSkipped(count: Int) {
        dataStore.edit { prefs ->
            prefs[KEY_LAST_SCAN_SKIPPED] = count.toLong()
            if (count > 0) {
                prefs[KEY_SKIPPED_TOTAL] = (prefs[KEY_SKIPPED_TOTAL] ?: 0L) + count
                prefs[KEY_LAST_SKIPPED_AT] = System.currentTimeMillis()
            }
        }
    }

    suspend fun resetCounters() {
        dataStore.edit {
            it.remove(KEY_SKIPPED_TOTAL)
            it.remove(KEY_LAST_SCAN_SKIPPED)
            it.remove(KEY_LAST_SKIPPED_AT)
        }
    }

    private fun Preferences.toState(): State = State(
        enabled = this[KEY_ENABLED] ?: false,
        startAtMs = this[KEY_START_AT] ?: 0L,
        skippedTotal = this[KEY_SKIPPED_TOTAL] ?: 0L,
        lastScanSkipped = this[KEY_LAST_SCAN_SKIPPED] ?: 0L,
        lastSkippedAtMs = this[KEY_LAST_SKIPPED_AT] ?: 0L
    )

    private companion object {
        val KEY_ENABLED = booleanPreferencesKey("backup_start_date_enabled")
        val KEY_START_AT = longPreferencesKey("backup_start_date_at_ms")
        val KEY_SKIPPED_TOTAL = longPreferencesKey("backup_start_date_skipped_total")
        val KEY_LAST_SCAN_SKIPPED = longPreferencesKey("backup_start_date_last_scan_skipped")
        val KEY_LAST_SKIPPED_AT = longPreferencesKey("backup_start_date_last_skipped_at")
    }
}
