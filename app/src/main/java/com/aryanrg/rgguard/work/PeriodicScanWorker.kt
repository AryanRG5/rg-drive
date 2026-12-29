package com.aryanrg.rgguard.work

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.aryanrg.rgguard.MainActivity
import com.aryanrg.rgguard.logs.EventLogStore
import com.aryanrg.rgguard.model.ProtectionMode
import com.aryanrg.rgguard.scanner.AppScanner
import com.aryanrg.rgguard.trust.TrustStore
import java.util.concurrent.TimeUnit

/**
 * Periodic background re-scan (WorkManager, battery-friendly).
 * Compares with the previous snapshot and alerts by mode:
 *  - Monitor Only: log only, no notification.
 *  - Balanced: notify on new high-risk / accessibility / device-admin.
 *  - Strict: notify on any new app or new sensitive capability.
 * Never deletes, blocks or modifies anything.
 */
class PeriodicScanWorker(context: Context, params: WorkerParameters) :
    CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val context = applicationContext
        return try {
            val trustStore = TrustStore(context)
            val mode = trustStore.mode()
            val trusted = trustStore.trustedPackages()
            val apps = AppScanner(context).scan()
            val prefs = context.getSharedPreferences("rg_guard_snapshot", Context.MODE_PRIVATE)
            val previous = prefs.getStringSet(KEY_PACKAGES, null)
            val previousHigh = prefs.getStringSet(KEY_HIGH, emptySet()).orEmpty()
            val currentPackages = apps.map { it.packageName }.toSet()
            val currentHigh = apps.filter { it.score >= 45 }.map { it.packageName }.toSet()

            val log = EventLogStore(context)
            val alerts = mutableListOf<String>()
            if (previous != null) {
                val newApps = apps.filter { it.packageName !in previous && it.packageName !in trusted }
                val newHigh = apps.filter {
                    it.packageName in currentHigh && it.packageName !in previousHigh &&
                        it.packageName !in trusted
                }
                when (mode) {
                    ProtectionMode.MONITOR -> Unit
                    ProtectionMode.BALANCED -> newHigh.forEach {
                        alerts += "${it.label} is now high-risk (score ${it.score})"
                    }
                    ProtectionMode.STRICT -> {
                        newApps.forEach { alerts += "New app installed: ${it.label} (score ${it.score})" }
                        newHigh.filter { a -> newApps.none { it.packageName == a.packageName } }
                            .forEach { alerts += "${it.label} is now high-risk (score ${it.score})" }
                    }
                }
                if (newApps.isNotEmpty()) {
                    log.append("NEW_APP", "Periodic scan: ${newApps.size} new app(s): " +
                        newApps.joinToString { "${it.label} (${it.score})" })
                }
            }
            log.append(
                "PERIODIC_SCAN",
                "Scanned ${apps.size} apps. High-risk: ${currentHigh.size}. Mode: ${mode.title}."
            )
            prefs.edit()
                .putStringSet(KEY_PACKAGES, currentPackages)
                .putStringSet(KEY_HIGH, currentHigh)
                .apply()
            trustStore.setLastScanMillis(System.currentTimeMillis())

            if (alerts.isNotEmpty()) notify(context, alerts)
            Result.success()
        } catch (e: Exception) {
            Result.retry()
        }
    }

    private fun notify(context: Context, alerts: List<String>) {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(
                context, android.Manifest.permission.POST_NOTIFICATIONS
            ) != PackageManager.PERMISSION_GRANTED
        ) return
        val nm = context.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_ID, "RG Guard Alerts", NotificationManager.IMPORTANCE_DEFAULT)
        )
        val intent = PendingIntent.getActivity(
            context, 0, Intent(context, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setContentTitle("RG Guard: ${alerts.size} security alert(s)")
            .setContentText(alerts.first())
            .setStyle(NotificationCompat.BigTextStyle().bigText(alerts.joinToString("\n")))
            .setSmallIcon(android.R.drawable.ic_dialog_alert)
            .setContentIntent(intent)
            .setAutoCancel(true)
            .build()
        nm.notify(NOTIF_ID, notification)
    }

    companion object {
        private const val KEY_PACKAGES = "snapshot_packages"
        private const val KEY_HIGH = "snapshot_high"
        private const val CHANNEL_ID = "rg_guard_alerts"
        private const val NOTIF_ID = 1002
        private const val WORK_NAME = "rg_guard_periodic_scan"

        fun schedule(context: Context, enabled: Boolean) {
          try {
            val wm = WorkManager.getInstance(context)
            if (!enabled) {
                wm.cancelUniqueWork(WORK_NAME)
                return
            }
            val request = PeriodicWorkRequestBuilder<PeriodicScanWorker>(12, TimeUnit.HOURS)
                .setConstraints(
                    Constraints.Builder().setRequiresBatteryNotLow(true).build()
                )
                .build()
            wm.enqueueUniquePeriodicWork(
                WORK_NAME, ExistingPeriodicWorkPolicy.KEEP, request
            )
          } catch (_: Exception) {
            // Scheduling failure must never stop the app opening.
          }
        }

        fun isEnabled(context: Context): Boolean =
            context.getSharedPreferences("rg_guard_prefs", Context.MODE_PRIVATE)
                .getBoolean("periodic_scan", true)

        fun setEnabled(context: Context, enabled: Boolean) {
            context.getSharedPreferences("rg_guard_prefs", Context.MODE_PRIVATE)
                .edit().putBoolean("periodic_scan", enabled).apply()
            schedule(context, enabled)
        }
    }
}
