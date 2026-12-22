package com.drdisagree.teledrive.core.transfer

import com.drdisagree.teledrive.core.network.NetworkStatus
import com.drdisagree.teledrive.domain.model.BackupHold
import com.drdisagree.teledrive.domain.model.UserPreferences

/** Applies to backup transfers only; uploads and downloads the user starts are never held. */
object BackupGate {

    /**
     * [nowMinutes] is the local time as minutes since midnight (0..1439), supplied by the
     * caller so this stays platform-free.
     */
    fun hold(
        prefs: UserPreferences,
        network: NetworkStatus,
        charging: Boolean,
        nowMinutes: Int
    ): BackupHold? = when {
        prefs.backupScheduleEnabled && !isWithinWindow(prefs, nowMinutes) ->
            BackupHold.TIME_WINDOW
        prefs.backupChargingOnly && !charging -> BackupHold.CHARGER
        prefs.backupWifiOnly && network != NetworkStatus.UNMETERED -> BackupHold.WIFI
        else -> null
    }

    /**
     * Window is [start, end). A start after the end wraps past midnight (e.g. 11 PM to 2 AM).
     * Start equal to end means the whole day, so a mistaken setting never locks backup out.
     */
    fun isWithinWindow(prefs: UserPreferences, nowMinutes: Int): Boolean {
        val start = prefs.backupWindowStartMinutes.coerceIn(0, MINUTES_PER_DAY - 1)
        val end = prefs.backupWindowEndMinutes.coerceIn(0, MINUTES_PER_DAY - 1)
        val now = nowMinutes.coerceIn(0, MINUTES_PER_DAY - 1)
        return when {
            start == end -> true
            start < end -> now in start until end
            else -> now >= start || now < end
        }
    }

    /** Minutes from [nowMinutes] until the window next opens; 0 when already inside. */
    fun minutesUntilWindowStart(prefs: UserPreferences, nowMinutes: Int): Int {
        if (!prefs.backupScheduleEnabled || isWithinWindow(prefs, nowMinutes)) return 0
        val start = prefs.backupWindowStartMinutes.coerceIn(0, MINUTES_PER_DAY - 1)
        val now = nowMinutes.coerceIn(0, MINUTES_PER_DAY - 1)
        return (start - now + MINUTES_PER_DAY) % MINUTES_PER_DAY
    }

    private const val MINUTES_PER_DAY = 24 * 60
}
