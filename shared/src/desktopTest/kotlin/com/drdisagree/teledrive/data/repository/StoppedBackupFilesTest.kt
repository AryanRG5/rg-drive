package com.drdisagree.teledrive.data.repository

import com.drdisagree.teledrive.core.transfer.StoppedBackupFiles
import com.drdisagree.teledrive.data.local.entity.FileEntity
import com.drdisagree.teledrive.data.local.entity.TransferEntity
import com.drdisagree.teledrive.domain.model.BackupState
import com.drdisagree.teledrive.domain.model.ExclusionType
import com.drdisagree.teledrive.domain.model.FileCategory
import com.drdisagree.teledrive.domain.model.TransferState
import com.drdisagree.teledrive.domain.model.TransferType
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class StoppedBackupFilesTest {

    private val harness = SyncHarness()
    private val database = harness.database
    private val stopped = StoppedBackupFiles(database.exclusionDao(), database.fileDao())

    @After
    fun tearDown() = harness.close()

    @Test
    fun `a stopped backup file is remembered so scans skip it`() = runBlocking {
        database.fileDao().upsert(file("f1", "/storage/emulated/0/DCIM/a.jpg"))
        database.transferDao().upsert(transfer("t1", "f1", TransferType.BACKUP))

        stopped.rememberStopped(database.transferDao().byId("t1")!!)

        val exclusions = database.exclusionDao().enabled(TEST_CHAT)
        assertEquals(1, exclusions.size)
        assertEquals(ExclusionType.FILE_PATH, exclusions.single().type)
        assertEquals("/storage/emulated/0/DCIM/a.jpg", exclusions.single().value)
    }

    @Test
    fun `stopping the same file again does not duplicate it`() = runBlocking {
        database.fileDao().upsert(file("f1", "/storage/emulated/0/DCIM/a.jpg"))
        database.transferDao().upsert(transfer("t1", "f1", TransferType.BACKUP))

        stopped.rememberStopped(database.transferDao().byId("t1")!!)
        stopped.rememberStopped(database.transferDao().byId("t1")!!)

        assertEquals(1, database.exclusionDao().enabled(TEST_CHAT).size)
    }

    @Test
    fun `downloads and finished transfers are not remembered`() = runBlocking {
        database.fileDao().upsert(file("f1", "/storage/emulated/0/DCIM/a.jpg"))
        database.transferDao().upsert(transfer("t1", "f1", TransferType.DOWNLOAD))
        database.transferDao().upsert(
            transfer("t2", "f1", TransferType.BACKUP, TransferState.COMPLETED)
        )

        stopped.rememberStopped(database.transferDao().cancellable() +
            listOf(database.transferDao().byId("t2")!!))

        assertTrue(database.exclusionDao().enabled(TEST_CHAT).isEmpty())
    }

    @Test
    fun `sdcard and emulated paths are the same stopped file`() = runBlocking {
        database.fileDao().upsert(file("f1", "/sdcard/DCIM/a.jpg"))
        database.transferDao().upsert(transfer("t1", "f1", TransferType.BACKUP))

        stopped.rememberStopped(database.transferDao().byId("t1")!!)

        assertEquals(
            "/storage/emulated/0/DCIM/a.jpg",
            database.exclusionDao().enabled(TEST_CHAT).single().value
        )
        assertEquals(
            StoppedBackupFiles.normalizePath("/storage/emulated/0/DCIM/a.jpg"),
            StoppedBackupFiles.normalizePath("/sdcard/DCIM/a.jpg")
        )
    }

    private fun file(id: String, path: String) = FileEntity(
        id = id,
        folderId = null,
        name = "$id.jpg",
        sizeBytes = 10,
        mimeType = "image/jpeg",
        category = FileCategory.IMAGE,
        localPath = path,
        contentHash = null,
        chatId = TEST_CHAT,
        messageId = null,
        remoteFileId = null,
        remoteUniqueId = null,
        backupState = BackupState.QUEUED,
        createdAt = 1,
        modifiedAt = 1,
        addedAt = 1
    )

    private fun transfer(
        id: String,
        fileId: String,
        type: TransferType,
        state: TransferState = TransferState.QUEUED
    ) = TransferEntity(
        id = id,
        type = type,
        fileId = fileId,
        displayName = "$fileId.jpg",
        localPath = null,
        chatId = TEST_CHAT,
        messageId = null,
        remoteFileId = null,
        sizeBytes = 10,
        state = state,
        priority = 0,
        backupSessionId = "session",
        createdAt = 1,
        updatedAt = 1
    )
}
