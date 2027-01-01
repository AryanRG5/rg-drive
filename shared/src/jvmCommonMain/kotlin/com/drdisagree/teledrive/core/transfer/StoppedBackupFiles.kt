package com.drdisagree.teledrive.core.transfer

import com.drdisagree.teledrive.data.local.dao.ExclusionDao
import com.drdisagree.teledrive.data.local.dao.FileDao
import com.drdisagree.teledrive.data.local.entity.ExclusionEntity
import com.drdisagree.teledrive.data.local.entity.FileEntity
import com.drdisagree.teledrive.data.local.entity.TransferEntity
import com.drdisagree.teledrive.domain.model.ExclusionType
import com.drdisagree.teledrive.domain.model.TransferState
import com.drdisagree.teledrive.domain.model.TransferType
import java.util.UUID

/**
 * H Drive: a backup file the user stopped stays stopped.
 *
 * Cancelling a backup transfer used to delete its file record, so the next
 * auto-backup scan saw the file on disk as new and queued it again without
 * permission. Remembering the stopped file as a FILE_PATH exclusion (the
 * existing exclusions table, no database migration) makes every later scan
 * skip it. Removing or disabling that exclusion in Settings > Exclusions is
 * the user's permission to back the file up again.
 *
 * Only backup transfers are remembered. Folder pause/remove and trash are
 * separate controls with their own permission switch, so they never call
 * this.
 */
class StoppedBackupFiles(
    private val exclusionDao: ExclusionDao,
    private val fileDao: FileDao
) {

    suspend fun rememberStopped(transfer: TransferEntity) =
        rememberStopped(listOf(transfer))

    suspend fun rememberStopped(
        transfers: List<TransferEntity>,
        includeFailed: Boolean = false
    ) {
        val stopped = transfers.filter {
            it.type == TransferType.BACKUP &&
                    (!it.state.isTerminal ||
                            (includeFailed && it.state in setOf(
                                TransferState.FAILED,
                                TransferState.CANCELLED
                            )))
        }
        if (stopped.isEmpty()) return

        val now = System.currentTimeMillis()
        val seen = mutableSetOf<Pair<Long?, String>>()
        val exclusions = mutableListOf<ExclusionEntity>()
        for (transfer in stopped) {
            val fileId = transfer.fileId ?: continue
            val file = fileDao.byId(fileId) ?: continue
            // Already backed up: a later change is a new backup decision, and
            // the backup record already governs it.
            if (file.messageId != null) continue
            val path = file.localPath ?: continue
            val key = transfer.chatId to normalizePath(path).lowercase()
            if (!seen.add(key)) continue
            exclusions += ExclusionEntity(
                id = UUID.randomUUID().toString(),
                chatId = transfer.chatId,
                type = ExclusionType.FILE_PATH,
                value = normalizePath(path),
                enabled = true,
                createdAt = now
            )
        }
        // Unique (chatId, type, value) index + REPLACE: stopping the same file
        // again re-enables its exclusion instead of duplicating it.
        exclusions.chunked(BATCH).forEach { exclusionDao.upsertAll(it) }
    }

    /**
     * H Drive: local-only not-backed-up rows cleared from the front stay
     * cleared. Without this the next scan would see the file on disk as new
     * and back it up again without permission.
     */
    suspend fun rememberStoppedFiles(files: List<FileEntity>) {
        val now = System.currentTimeMillis()
        val seen = mutableSetOf<Pair<Long?, String>>()
        val exclusions = mutableListOf<ExclusionEntity>()
        for (file in files) {
            if (file.messageId != null) continue
            val path = file.localPath ?: continue
            val key = file.chatId to normalizePath(path).lowercase()
            if (!seen.add(key)) continue
            exclusions += ExclusionEntity(
                id = UUID.randomUUID().toString(),
                chatId = file.chatId,
                type = ExclusionType.FILE_PATH,
                value = normalizePath(path),
                enabled = true,
                createdAt = now
            )
        }
        exclusions.chunked(BATCH).forEach { exclusionDao.upsertAll(it) }
    }

    companion object {
        private const val BATCH = 500

        /**
         * One canonical form for a phone path, so /sdcard/DCIM/a.mp4
         * and /storage/emulated/0/DCIM/a.mp4 are the same stopped
         * file in the store and in every scan comparison.
         */
        fun normalizePath(path: String): String {
            var normalized = path.replace('\\', '/')
            normalized = normalized.replace(Regex("/+"), "/")
            for (prefix in listOf("/sdcard/", "/storage/self/primary/")) {
                if (normalized.startsWith(prefix, ignoreCase = true)) {
                    normalized = "/storage/emulated/0/" +
                        normalized.substring(prefix.length)
                    break
                }
            }
            return normalized
        }
    }
}
