package com.drdisagree.teledrive.core.common

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.work.BackoffPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import com.drdisagree.teledrive.core.transfer.MediaTriggerScheduler
import com.drdisagree.teledrive.core.transfer.MediaWatchWorker
import java.util.concurrent.TimeUnit
import org.koin.core.context.GlobalContext

/**
 * Starts the process early for pending transfer recovery, and re-arms
 * instant backup: JobScheduler content-trigger jobs cannot be persisted,
 * so they die on every reboot and new downloads were only picked up
 * after opening the app. The worker itself checks the user's settings
 * and cancels the trigger again if instant backup is off.
 */
class BootCompletedReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED) return
        runCatching {
            GlobalContext.get().get<MediaTriggerScheduler>().schedule()
        }.onFailure { SafeLog.w(TAG, "Could not re-arm media trigger on boot", it) }
        runCatching {
            WorkManager.getInstance(context.applicationContext).enqueueUniqueWork(
                MediaWatchWorker.UNIQUE_NAME,
                ExistingWorkPolicy.REPLACE,
                OneTimeWorkRequestBuilder<MediaWatchWorker>()
                    .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
                    .build()
            )
        }.onFailure { SafeLog.w(TAG, "Could not enqueue boot backup scan", it) }
    }

    private companion object {
        const val TAG = "BootCompletedReceiver"
    }
}
