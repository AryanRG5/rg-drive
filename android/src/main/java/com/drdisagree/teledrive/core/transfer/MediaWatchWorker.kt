package com.drdisagree.teledrive.core.transfer

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.drdisagree.teledrive.core.common.AppError
import com.drdisagree.teledrive.core.common.AppResult
import com.drdisagree.teledrive.core.common.SafeLog
import com.drdisagree.teledrive.core.telegram.TelegramAuthState
import com.drdisagree.teledrive.domain.model.BackupTrigger
import com.drdisagree.teledrive.domain.repository.BackupRepository
import com.drdisagree.teledrive.domain.repository.SettingsRepository
import com.drdisagree.teledrive.domain.repository.TelegramAuthRepository
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.TimeUnit
import kotlin.time.Duration.Companion.milliseconds

/**
 * Only scans; the trigger belongs to MediaTriggerService, so a run can never cancel the work that
 * woke it.
 */
class MediaWatchWorker(
    appContext: Context,
    params: WorkerParameters,
    private val backupRepository: BackupRepository,
    private val telegramAuthRepository: TelegramAuthRepository,
    private val settingsRepository: SettingsRepository,
    private val mediaTriggerScheduler: MediaTriggerScheduler
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val prefs = settingsRepository.preferences.first()
        SafeLog.d(
            TAG,
            "Media change seen: auto=${prefs.autoBackupEnabled} " +
                    "instant=${prefs.instantBackupEnabled} wifiOnly=${prefs.backupWifiOnly}"
        )
        if (!prefs.autoBackupEnabled || !prefs.instantBackupEnabled) {
            // The trigger service re-arms before prefs are read; stop the
            // loop here so a disabled instant backup stays disabled.
            mediaTriggerScheduler.cancel()
            return Result.success()
        }
        // Trigger jobs do not survive a reboot and the system can drop a
        // replaced one, so every scan re-arms the fast path.
        mediaTriggerScheduler.schedule()

        val started = telegramAuthRepository.startFromStoredCredentials()
        if (started is AppResult.Failure || started.getOrNull() != true) {
            // Dropping the scan here lost the new file until the next
            // trigger or app open; retry with backoff instead.
            SafeLog.d(TAG, "Telegram start failed, retrying later")
            return Result.retry()
        }

        val ready = withTimeoutOrNull(AUTH_TIMEOUT_MS.milliseconds) {
            telegramAuthRepository.authState.first { it == TelegramAuthState.Ready }
        } != null
        if (!ready) {
            SafeLog.d(TAG, "Telegram not ready yet, retrying later")
            return Result.retry()
        }

        val result = backupRepository.startBackup(BackupTrigger.AUTOMATIC)
        if (result is AppResult.Failure &&
            result.error is AppError.BackupAlreadyRunning
        ) {
            // A video downloaded during a long backup must not wait for
            // the next trigger: scan again shortly after this session.
            WorkManager.getInstance(applicationContext).enqueueUniqueWork(
                FOLLOW_UP_NAME,
                ExistingWorkPolicy.REPLACE,
                OneTimeWorkRequestBuilder<MediaWatchWorker>()
                    .setInitialDelay(FOLLOW_UP_DELAY_MINUTES, TimeUnit.MINUTES)
                    .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
                    .build()
            )
            SafeLog.d(TAG, "Backup already running, follow-up scan scheduled")
        }
        SafeLog.d(TAG, "Instant backup scan finished")

        return Result.success()
    }

    companion object {
        private const val TAG = "MediaWatchWorker"
        private const val AUTH_TIMEOUT_MS = 45_000L
        const val UNIQUE_NAME = "media_watch"
        const val FOLLOW_UP_NAME = "media_watch_followup"
        const val FOLLOW_UP_DELAY_MINUTES = 2L
    }
}
