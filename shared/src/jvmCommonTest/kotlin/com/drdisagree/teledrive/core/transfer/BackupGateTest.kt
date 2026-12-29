package com.drdisagree.teledrive.core.transfer

import com.drdisagree.teledrive.core.network.NetworkStatus
import com.drdisagree.teledrive.domain.model.BackupHold
import com.drdisagree.teledrive.domain.model.UserPreferences
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class BackupGateTest {

    @Test
    fun `charging only holds backups until the charger is plugged in`() {
        val prefs = UserPreferences(backupChargingOnly = true)

        assertEquals(BackupHold.CHARGER, BackupGate.hold(prefs, NetworkStatus.UNMETERED, charging = false, nowMinutes = 12 * 60))
        assertNull(BackupGate.hold(prefs, NetworkStatus.UNMETERED, charging = true, nowMinutes = 12 * 60))
    }

    @Test
    fun `wifi only holds backups on mobile data`() {
        val prefs = UserPreferences(backupWifiOnly = true)

        assertEquals(BackupHold.WIFI, BackupGate.hold(prefs, NetworkStatus.METERED, charging = true, nowMinutes = 12 * 60))
        assertNull(BackupGate.hold(prefs, NetworkStatus.UNMETERED, charging = true, nowMinutes = 12 * 60))
    }

    @Test
    fun `the charger is reported first when both conditions are unmet`() {
        val prefs = UserPreferences(backupChargingOnly = true, backupWifiOnly = true)

        assertEquals(BackupHold.CHARGER, BackupGate.hold(prefs, NetworkStatus.METERED, charging = false, nowMinutes = 12 * 60))
    }

    @Test
    fun `nothing is held when neither setting is on`() {
        assertNull(BackupGate.hold(UserPreferences(), NetworkStatus.METERED, charging = false, nowMinutes = 12 * 60))
    }

    @Test
    fun `backup timer holds backups outside the window and lets them run inside`() {
        // Default window: 3:00 AM to 7:00 AM.
        val prefs = UserPreferences(backupScheduleEnabled = true)

        assertEquals(
            BackupHold.TIME_WINDOW,
            BackupGate.hold(prefs, NetworkStatus.UNMETERED, charging = true, nowMinutes = 12 * 60)
        )
        assertEquals(
            BackupHold.TIME_WINDOW,
            BackupGate.hold(prefs, NetworkStatus.UNMETERED, charging = true, nowMinutes = 7 * 60)
        )
        assertNull(BackupGate.hold(prefs, NetworkStatus.UNMETERED, charging = true, nowMinutes = 3 * 60))
        assertNull(BackupGate.hold(prefs, NetworkStatus.UNMETERED, charging = true, nowMinutes = 5 * 60 + 30))
    }

    @Test
    fun `backup timer window can wrap past midnight`() {
        val prefs = UserPreferences(
            backupScheduleEnabled = true,
            backupWindowStartMinutes = 23 * 60,
            backupWindowEndMinutes = 2 * 60
        )

        assertNull(BackupGate.hold(prefs, NetworkStatus.UNMETERED, charging = true, nowMinutes = 23 * 60 + 30))
        assertNull(BackupGate.hold(prefs, NetworkStatus.UNMETERED, charging = true, nowMinutes = 60))
        assertEquals(
            BackupHold.TIME_WINDOW,
            BackupGate.hold(prefs, NetworkStatus.UNMETERED, charging = true, nowMinutes = 12 * 60)
        )
    }

    @Test
    fun `backup timer off or equal start and end never holds`() {
        assertNull(
            BackupGate.hold(
                UserPreferences(backupScheduleEnabled = false),
                NetworkStatus.UNMETERED, charging = true, nowMinutes = 12 * 60
            )
        )
        assertNull(
            BackupGate.hold(
                UserPreferences(
                    backupScheduleEnabled = true,
                    backupWindowStartMinutes = 3 * 60,
                    backupWindowEndMinutes = 3 * 60
                ),
                NetworkStatus.UNMETERED, charging = true, nowMinutes = 12 * 60
            )
        )
    }

    @Test
    fun `minutes until the window opens drives the resume delay`() {
        val prefs = UserPreferences(backupScheduleEnabled = true)

        assertEquals(0, BackupGate.minutesUntilWindowStart(prefs, 5 * 60))
        assertEquals(15 * 60, BackupGate.minutesUntilWindowStart(prefs, 12 * 60))
        assertEquals(60, BackupGate.minutesUntilWindowStart(prefs, 2 * 60))
        assertEquals(
            0,
            BackupGate.minutesUntilWindowStart(UserPreferences(backupScheduleEnabled = false), 12 * 60)
        )
    }

    @Test
    fun `overnight window resume delay wraps past midnight`() {
        val prefs = UserPreferences(
            backupScheduleEnabled = true,
            backupWindowStartMinutes = 23 * 60,
            backupWindowEndMinutes = 2 * 60
        )
        assertEquals(11 * 60, BackupGate.minutesUntilWindowStart(prefs, 12 * 60))
        assertEquals(0, BackupGate.minutesUntilWindowStart(prefs, 23 * 60 + 30))
        assertEquals(0, BackupGate.minutesUntilWindowStart(prefs, 60))
        assertEquals(60, BackupGate.minutesUntilWindowStart(prefs, 22 * 60))
    }
}
