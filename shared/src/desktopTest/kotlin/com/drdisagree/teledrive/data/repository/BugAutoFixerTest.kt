package com.drdisagree.teledrive.data.repository

import com.drdisagree.teledrive.core.transfer.BugAutoFixer
import com.drdisagree.teledrive.data.local.entity.BackupRecordEntity
import com.drdisagree.teledrive.data.local.entity.FileEntity
import com.drdisagree.teledrive.data.local.entity.TransferEntity
import com.drdisagree.teledrive.domain.model.BackupState
import com.drdisagree.teledrive.domain.model.FileCategory
import com.drdisagree.teledrive.domain.model.TransferState
import com.drdisagree.teledrive.domain.model.TransferType
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class BugAutoFixerTest {

    private val harness = SyncHarness()
    private val database = harness.database
    private val fixer = BugAutoFixer(
        database.fileDao(), database.transferDao(), database.backupDao()
    )

    @After
    fun tearDown() = harness.close()

    @Test
    fun `fixer repairs stuck states and removes phantoms but keeps real files`() = runBlocking {
        database.fileDao().upsert(file("stuck").copy(backupState = BackupState.UPLOADING))
        database.fileDao().upsert(
            file("phantom").copy(backupState = BackupState.NONE, localPath = null)
        )
        database.fileDao().upsert(
            file("done").copy(backupState = BackupState.FAILED, messageId = 42)
        )
        database.fileDao().upsert(file("live").copy(backupState = BackupState.UPLOADING))
        database.transferDao().upsert(transfer("tl", "live", TransferState.RUNNING))
        database.backupDao().upsertRecord(
            BackupRecordEntity(
                id = "r1", sourcePath = "/storage/emulated/0/DCIM/stuck.mp4",
                fileId = "stuck", sizeBytes = 10, modifiedAt = 1,
                contentHash = null, backedUpAt = 1, chatId = TEST_CHAT
            )
        )

        val report = fixer.run()

        assertEquals(BackupState.NONE, database.fileDao().byId("stuck")?.backupState)
        assertNull(database.fileDao().byId("phantom"))
        assertEquals(BackupState.BACKED_UP, database.fileDao().byId("done")?.backupState)
        assertNotNull(database.fileDao().byId("live"))
        assertEquals(1, report.phantomRowsRemoved)
        assertEquals(1, report.orphanRecordsRemoved)
    }

    private fun file(id: String) = FileEntity(
        id = id, folderId = null, name = "$id.mp4", sizeBytes = 10,
        mimeType = "video/mp4", category = FileCategory.VIDEO,
        localPath = "/storage/emulated/0/DCIM/$id.mp4", contentHash = null,
        chatId = TEST_CHAT, messageId = null, remoteFileId = null,
        remoteUniqueId = null, backupState = BackupState.NONE,
        createdAt = 1, modifiedAt = 1, addedAt = 1
    )

    private fun transfer(id: String, fileId: String, state: TransferState) = TransferEntity(
        id = id, type = TransferType.BACKUP, fileId = fileId,
        displayName = "$fileId.mp4", localPath = null, chatId = TEST_CHAT,
        messageId = null, remoteFileId = null, sizeBytes = 10, state = state,
        priority = 0, backupSessionId = "session", createdAt = 1, updatedAt = 1
    )
}
