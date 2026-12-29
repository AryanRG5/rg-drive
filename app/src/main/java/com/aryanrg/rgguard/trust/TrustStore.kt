package com.aryanrg.rgguard.trust

import android.content.Context
import com.aryanrg.rgguard.model.ProtectionMode

/**
 * User decisions: trusted apps (warnings ignored for them) and the
 * protection mode. Stored in app-private preferences. Trusting an app
 * never changes the app itself — it only silences RG Guard's warning.
 */
class TrustStore(context: Context) {
    private val prefs = context.getSharedPreferences("rg_guard_prefs", Context.MODE_PRIVATE)

    fun trustedPackages(): Set<String> =
        prefs.getStringSet(KEY_TRUSTED, emptySet())?.toSet().orEmpty()

    fun setTrusted(packageName: String, trusted: Boolean) {
        val current = trustedPackages().toMutableSet()
        if (trusted) current += packageName else current -= packageName
        prefs.edit().putStringSet(KEY_TRUSTED, current).apply()
    }

    fun clearTrusted() = prefs.edit().remove(KEY_TRUSTED).apply()

    fun mode(): ProtectionMode = try {
        ProtectionMode.valueOf(prefs.getString(KEY_MODE, ProtectionMode.MONITOR.name)!!)
    } catch (e: Exception) {
        ProtectionMode.MONITOR
    }

    fun setMode(mode: ProtectionMode) =
        prefs.edit().putString(KEY_MODE, mode.name).apply()

    fun lastScanMillis(): Long = prefs.getLong(KEY_LAST_SCAN, 0L)

    fun setLastScanMillis(value: Long) =
        prefs.edit().putLong(KEY_LAST_SCAN, value).apply()

    companion object {
        private const val KEY_TRUSTED = "trusted_packages"
        private const val KEY_MODE = "protection_mode"
        private const val KEY_LAST_SCAN = "last_scan_millis"
    }
}
