package com.drdisagree.teledrive.data.repository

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

class ClearNotBackedUpTest {

    private val harness = SyncHarness()
    private val database = harness.database

    @After
    fun tearDown() = harness.close()

    @Test
    fun `clear removes failed and cancelled uploads but keeps the rest`() = runBlocking {
        database.fileDao().upsert(file("f1"))
        database.fileDao().upsert(file("f2"))
        database.transferDao().upsert(transfer("t1", "f1", TransferType.BACKUP, TransferState.FAILED))
        database.transferDao().upsert(transfer("t2", "f2", TransferType.BACKUP, TransferState.CANCELLED))
        database.transferDao().upsert(transfer("t3", "f2", TransferType.DOWNLOAD, TransferState.FAILED))
        database.transferDao().upsert(transfer("t4", "f2", TransferType.BACKUP, TransferState.COMPLETED))
        database.transferDao().upsert(transfer("t5", "f2", TransferType.BACKUP, TransferState.QUEUED))

        assertEquals(2, database.transferDao().notBackedUp().size)
        database.fileDao().deleteNotBackedUpBackupEntries()
        database.transferDao().clearNotBackedUp()

        assertNull(database.transferDao().byId("t1"))
        assertNull(database.transferDao().byId("t2"))
        assertNotNull(database.transferDao().byId("t3"))
        assertNotNull(database.transferDao().byId("t4"))
        assertNotNull(database.transferDao().byId("t5"))
        // f1 only had the failed backup: its local-only row goes with the list.
        // f2 still has live transfers, so its row stays.
        assertNull(database.fileDao().byId("f1"))
        assertNotNull(database.fileDao().byId("f2"))
    }

    @Test
    fun `clear removes local only rows with no transfer but keeps live and backed up`() = runBlocking {
        // The Home "5 not backed up" case: local-only NONE row, no transfer.
        database.fileDao().upsert(file("local").copy(backupState = BackupState.NONE))
        database.fileDao().upsert(file("live").copy(backupState = BackupState.NONE))
        database.transferDao().upsert(transfer("tl", "live", TransferType.BACKUP, TransferState.QUEUED))
        database.fileDao().upsert(
            file("done").copy(backupState = BackupState.BACKED_UP, messageId = 42)
        )

        assertEquals(listOf("local"), database.fileDao().notBackedUpLocalFiles().map { it.id })
        database.fileDao().deleteNotBackedUpLocalFiles()

        assertNull(database.fileDao().byId("local"))
        assertNotNull(database.fileDao().byId("live"))
        assertNotNull(database.fileDao().byId("done"))
    }

    @Test
    fun `clear removes stuck uploading queued and pathless rows but keeps paused`() = runBlocking {
        // The "1 file not backed up since yesterday" states: counted on
        // Home, but the old Clear query could never touch them.
        database.fileDao().upsert(file("stuck").copy(backupState = BackupState.UPLOADING))
        database.fileDao().upsert(file("queued").copy(backupState = BackupState.QUEUED))
        database.fileDao().upsert(
            file("pathless").copy(backupState = BackupState.NONE, localPath = null, chatId = null)
        )
        database.fileDao().upsert(file("paused").copy(backupState = BackupState.QUEUED))
        database.transferDao().upsert(
            transfer("tp", "paused", TransferType.BACKUP, TransferState.PAUSED)
        )

        assertEquals(
            setOf("stuck", "queued", "pathless"),
            database.fileDao().notBackedUpLocalFiles().map { it.id }.toSet()
        )
        database.fileDao().deleteNotBackedUpLocalFiles()

        assertNull(database.fileDao().byId("stuck"))
        assertNull(database.fileDao().byId("queued"))
        assertNull(database.fileDao().byId("pathless"))
        assertNotNull(database.fileDao().byId("paused"))
    }

    private fun file(id: String) = FileEntity(
        id = id, folderId = null, name = "$id.mp4", sizeBytes = 10,
        mimeType = "video/mp4", category = FileCategory.VIDEO,
        localPath = "/storage/emulated/0/DCIM/$id.mp4", contentHash = null,
        chatId = TEST_CHAT, messageId = null, remoteFileId = null,
        remoteUniqueId = null, backupState = BackupState.FAILED,
        createdAt = 1, modifiedAt = 1, addedAt = 1
    )

    private fun transfer(
        id: String, fileId: String, type: TransferType, state: TransferState
    ) = TransferEntity(
        id = id, type = type, fileId = fileId, displayName = "$fileId.mp4",
        localPath = null, chatId = TEST_CHAT, messageId = null,
        remoteFileId = null, sizeBytes = 10, state = state, priority = 0,
        backupSessionId = "session", createdAt = 1, updatedAt = 1
    )
}
