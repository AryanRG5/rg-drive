package com.drdisagree.teledrive.core.transfer

import com.drdisagree.teledrive.core.common.SafeLog
import com.drdisagree.teledrive.data.local.dao.BackupDao
import com.drdisagree.teledrive.data.local.dao.FileDao
import com.drdisagree.teledrive.data.local.dao.TransferDao

/**
 * H Drive Auto Bug Fixer.
 *
 * Runs on app start (through recoverOrphanedTransfers) and before a
 * Clear, and repairs the stuck database states that used to need a
 * new build each time:
 *
 * - a file row stuck in QUEUED/UPLOADING with no live transfer
 *   (app killed mid-upload) goes back to NONE so it can be seen,
 *   retried or cleared instead of counting forever;
 * - a row that already has a Telegram message is BACKED_UP again;
 * - phantom rows (no Telegram copy, no phone path, no live
 *   transfer) are removed — they hold no bytes anywhere;
 * - backup records pointing at files that no longer have a
 *   Telegram copy are removed so the next scan judges the file
 *   fresh instead of trusting a stale record;
 * - transfers left RUNNING by a killed process are requeued;
 * - transfers that only owe a verification of a copy already on
 *   Telegram are requeued on app start, so a weak network at upload
 *   time never turns into a whole new upload.
 *
 * It never deletes a file on the phone and never deletes a copy on
 * Telegram. Those stay under the user's control.
 */
class BugAutoFixer(
    private val fileDao: FileDao,
    private val transferDao: TransferDao,
    private val backupDao: BackupDao? = null
) {

    data class Report(
        val backedUpStatesRepaired: Int,
        val staleQueuedReset: Int,
        val staleFailedReset: Int,
        val phantomRowsRemoved: Int,
        val orphanRecordsRemoved: Int,
        val cancelledEntriesRemoved: Int,
        val verificationResumed: Int = 0
    ) {
        val totalFixed: Int
            get() = backedUpStatesRepaired + staleQueuedReset +
                staleFailedReset + phantomRowsRemoved +
                orphanRecordsRemoved + cancelledEntriesRemoved +
                verificationResumed
    }

    suspend fun run(): Report {
        val report = Report(
            backedUpStatesRepaired = fileDao.repairBackedUpStates(),
            staleQueuedReset = fileDao.clearStaleQueuedStates(),
            staleFailedReset = fileDao.clearStaleFailedStates(),
            phantomRowsRemoved = fileDao.deletePhantomLocalRows(),
            orphanRecordsRemoved = backupDao?.deleteOrphanedRecords() ?: 0,
            cancelledEntriesRemoved = fileDao.deleteCancelledBackupEntries()
        )
        if (report.totalFixed > 0) {
            SafeLog.d(TAG, "Auto Bug Fixer repaired ${report.totalFixed} rows: $report")
        }
        return report
    }

    /**
     * App start: requeue transfers a killed process left RUNNING,
     * resume transfers that only owe a verification, then repair
     * states. Resuming never uploads a file again — the retry
     * verifies the copy already on Telegram.
     */
    suspend fun recoverAndRepair(): Report {
        transferDao.requeueRunning()
        val resumed = transferDao.resumeVerificationPending(System.currentTimeMillis())
        val report = run()
        if (resumed > 0) {
            SafeLog.d(TAG, "Resumed verification for $resumed transfer(s)")
        }
        return report.copy(verificationResumed = resumed)
    }

    private companion object {
        const val TAG = "BugAutoFixer"
    }
}
