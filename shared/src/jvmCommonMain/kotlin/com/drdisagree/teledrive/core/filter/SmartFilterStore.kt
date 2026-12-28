package com.drdisagree.teledrive.core.filter

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import com.drdisagree.teledrive.core.files.AppStoragePaths
import java.io.File
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

/**
 * Persists the Smart File Filter configuration and its excluded-file counters in the
 * app DataStore, under its own keys (separate from [com.drdisagree.teledrive.domain.model.UserPreferences]).
 *
 * Counters only ever record that a file was kept out of an upload/backup; the file
 * itself is never deleted or touched.
 */
class SmartFilterStore(
    private val dataStore: DataStore<Preferences>,
    private val storagePaths: AppStoragePaths
) {

    data class ExcludedSummary(
        val total: Long = 0,
        val byReason: Map<SmartFileFilter.Reason, Long> = emptyMap(),
        val lastExcludedAtMs: Long = 0,
        val lastScanExcluded: Long = 0
    )

    val config: Flow<SmartFileFilter.Config> = dataStore.data.map { it.toConfig() }

    val excludedSummary: Flow<ExcludedSummary> = dataStore.data.map { prefs ->
        ExcludedSummary(
            total = prefs[KEY_EXCLUDED_TOTAL] ?: 0,
            byReason = SmartFileFilter.Reason.entries.mapNotNull { reason ->
                (prefs[excludedKey(reason)] ?: 0).takeIf { it > 0 }?.let { reason to it }
            }.toMap(),
            lastExcludedAtMs = prefs[KEY_LAST_EXCLUDED_AT] ?: 0,
            lastScanExcluded = prefs[KEY_LAST_SCAN_EXCLUDED] ?: 0
        )
    }

    suspend fun currentConfig(): SmartFileFilter.Config = dataStore.data.first().toConfig()

    suspend fun updateConfig(transform: (SmartFileFilter.Config) -> SmartFileFilter.Config) {
        dataStore.edit { prefs ->
            val updated = transform(prefs.toConfig())
            prefs[KEY_ENABLED] = updated.enabled
            prefs[KEY_MANUAL] = updated.applyToManualUploads
            prefs[KEY_CACHE_DIRS] = updated.excludeCacheDirs
            prefs[KEY_APP_CACHE] = updated.excludeAppCache
            prefs[KEY_TEMP] = updated.excludeTempFiles
            prefs[KEY_THUMBNAILS] = updated.excludeThumbnails
            prefs[KEY_SYSTEM] = updated.excludeSystemFiles
            prefs[KEY_LOGS] = updated.excludeLogs
            prefs[KEY_ZERO_BYTE] = updated.excludeZeroByte
            prefs[KEY_MIN_SIZE] = updated.minFileSizeBytes
            prefs[KEY_MAGIC] = updated.validateMagicBytes
            prefs[KEY_MISMATCH] = updated.mismatchAction.name
            prefs[KEY_BLACKLIST] = updated.customBlacklist
            prefs[KEY_WHITELIST] = updated.customWhitelist
        }
    }

    /** True for files this app staged itself (notes, picked copies, document edits). */
    fun isOwnStaging(file: File): Boolean {
        val path = runCatching { file.canonicalPath }.getOrDefault(file.absolutePath)
        return listOfNotNull(
            storagePaths.filesDir,
            storagePaths.cacheDir,
            storagePaths.externalCacheDir
        ).any { dir ->
            val root = runCatching { dir.canonicalPath }.getOrDefault(dir.absolutePath)
            path == root || path.startsWith(root + File.separator)
        }
    }

    /**
     * Evaluates one file with the saved configuration. Manual uploads are only
     * filtered when the user left that option on; backup scans always are.
     */
    suspend fun evaluate(
        file: File,
        displayName: String = file.name,
        manual: Boolean
    ): SmartFileFilter.Decision {
        val config = currentConfig()
        if (!config.enabled || (manual && !config.applyToManualUploads)) {
            return SmartFileFilter.Decision.Allow(
                effectiveMime = com.drdisagree.teledrive.core.files.MimeTypes.fromFileName(displayName),
                routingName = displayName
            )
        }
        return SmartFileFilter.evaluate(
            file = file,
            displayName = displayName,
            config = config,
            ownStaging = isOwnStaging(file)
        )
    }

    /** Records excluded files (counts by reason) after a scan or a single upload. */
    suspend fun recordExcluded(
        counts: Map<SmartFileFilter.Reason, Int>,
        scanTotal: Int? = null
    ) {
        val total = counts.values.sum()
        if (total <= 0 && scanTotal == null) return
        dataStore.edit { prefs ->
            if (total > 0) {
                prefs[KEY_EXCLUDED_TOTAL] = (prefs[KEY_EXCLUDED_TOTAL] ?: 0) + total
                counts.forEach { (reason, count) ->
                    if (count > 0) {
                        val key = excludedKey(reason)
                        prefs[key] = (prefs[key] ?: 0) + count
                    }
                }
                prefs[KEY_LAST_EXCLUDED_AT] = System.currentTimeMillis()
            }
            if (scanTotal != null) prefs[KEY_LAST_SCAN_EXCLUDED] = scanTotal.toLong()
        }
    }

    suspend fun recordExcluded(reason: SmartFileFilter.Reason) =
        recordExcluded(mapOf(reason to 1))

    suspend fun resetCounters() {
        dataStore.edit { prefs ->
            prefs.remove(KEY_EXCLUDED_TOTAL)
            prefs.remove(KEY_LAST_EXCLUDED_AT)
            prefs.remove(KEY_LAST_SCAN_EXCLUDED)
            SmartFileFilter.Reason.entries.forEach { prefs.remove(excludedKey(it)) }
        }
    }

    private fun Preferences.toConfig(): SmartFileFilter.Config {
        val defaults = SmartFileFilter.Config()
        return SmartFileFilter.Config(
            enabled = this[KEY_ENABLED] ?: defaults.enabled,
            applyToManualUploads = this[KEY_MANUAL] ?: defaults.applyToManualUploads,
            excludeCacheDirs = this[KEY_CACHE_DIRS] ?: defaults.excludeCacheDirs,
            excludeAppCache = this[KEY_APP_CACHE] ?: defaults.excludeAppCache,
            excludeTempFiles = this[KEY_TEMP] ?: defaults.excludeTempFiles,
            excludeThumbnails = this[KEY_THUMBNAILS] ?: defaults.excludeThumbnails,
            excludeSystemFiles = this[KEY_SYSTEM] ?: defaults.excludeSystemFiles,
            excludeLogs = this[KEY_LOGS] ?: defaults.excludeLogs,
            excludeZeroByte = this[KEY_ZERO_BYTE] ?: defaults.excludeZeroByte,
            minFileSizeBytes = this[KEY_MIN_SIZE] ?: defaults.minFileSizeBytes,
            validateMagicBytes = this[KEY_MAGIC] ?: defaults.validateMagicBytes,
            mismatchAction = this[KEY_MISMATCH]
                ?.let { runCatching { SmartFileFilter.MismatchAction.valueOf(it) }.getOrNull() }
                ?: defaults.mismatchAction,
            customBlacklist = this[KEY_BLACKLIST] ?: defaults.customBlacklist,
            customWhitelist = this[KEY_WHITELIST] ?: defaults.customWhitelist
        )
    }

    private fun excludedKey(reason: SmartFileFilter.Reason) =
        longPreferencesKey("smart_filter_excluded_${reason.name.lowercase()}")

    private companion object {
        val KEY_ENABLED = booleanPreferencesKey("smart_filter_enabled")
        val KEY_MANUAL = booleanPreferencesKey("smart_filter_manual_uploads")
        val KEY_CACHE_DIRS = booleanPreferencesKey("smart_filter_cache_dirs")
        val KEY_APP_CACHE = booleanPreferencesKey("smart_filter_app_cache")
        val KEY_TEMP = booleanPreferencesKey("smart_filter_temp_files")
        val KEY_THUMBNAILS = booleanPreferencesKey("smart_filter_thumbnails")
        val KEY_SYSTEM = booleanPreferencesKey("smart_filter_system_files")
        val KEY_LOGS = booleanPreferencesKey("smart_filter_logs")
        val KEY_ZERO_BYTE = booleanPreferencesKey("smart_filter_zero_byte")
        val KEY_MIN_SIZE = longPreferencesKey("smart_filter_min_size_bytes")
        val KEY_MAGIC = booleanPreferencesKey("smart_filter_magic_bytes")
        val KEY_MISMATCH = stringPreferencesKey("smart_filter_mismatch_action")
        val KEY_BLACKLIST = stringSetPreferencesKey("smart_filter_blacklist")
        val KEY_WHITELIST = stringSetPreferencesKey("smart_filter_whitelist")
        val KEY_EXCLUDED_TOTAL = longPreferencesKey("smart_filter_excluded_total")
        val KEY_LAST_EXCLUDED_AT = longPreferencesKey("smart_filter_last_excluded_at")
        val KEY_LAST_SCAN_EXCLUDED = longPreferencesKey("smart_filter_last_scan_excluded")
    }
}
