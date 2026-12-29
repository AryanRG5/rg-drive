package com.drdisagree.teledrive.core.transfer

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.drdisagree.teledrive.domain.model.BackupTrigger
import com.drdisagree.teledrive.domain.repository.BackupRepository
import com.drdisagree.teledrive.domain.repository.SettingsRepository
import kotlinx.coroutines.flow.first

class BackupResumeWorker(
    appContext: Context,
    params: WorkerParameters,
    private val transferScheduler: TransferScheduler,
    private val settingsRepository: SettingsRepository,
    private val backupRepository: BackupRepository
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val prefs = settingsRepository.preferences.first()
        // RG Drive: backup timer ki window khulne par sirf purani queued
        // files nahi, naya scan bhi ho taake window ke andar ki nayi files
        // bhi usi waqt backup hon. Scan fail ho to bhi queued kaam chalao.
        if (prefs.autoBackupEnabled) {
            runCatching { backupRepository.startBackup(BackupTrigger.SCHEDULED) }
        }
        transferScheduler.kick(prefs.allowMeteredTransfers)
        return Result.success()
    }

    companion object {
        const val UNIQUE_NAME = "held_backup_resume"
    }
}
