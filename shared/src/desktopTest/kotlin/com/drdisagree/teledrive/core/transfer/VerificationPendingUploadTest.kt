package com.drdisagree.teledrive.core.transfer

import com.drdisagree.teledrive.core.crypto.StreamCrypto
import com.drdisagree.teledrive.core.crypto.WrappedKeyRepository
import com.drdisagree.teledrive.core.dispatchers.DispatcherProvider
import com.drdisagree.teledrive.core.files.AppStoragePaths
import com.drdisagree.teledrive.core.files.FileImporter
import com.drdisagree.teledrive.core.media.MediaPart
import com.drdisagree.teledrive.core.media.ThumbnailStore
import com.drdisagree.teledrive.core.telegram.RemoteDocument
import com.drdisagree.teledrive.core.telegram.TelegramClient
import com.drdisagree.teledrive.core.telegram.TelegramFileInfo
import com.drdisagree.teledrive.core.telegram.TelegramLimits
import com.drdisagree.teledrive.core.telegram.TelegramUploadEvent
import com.drdisagree.teledrive.data.local.entity.FileEntity
import com.drdisagree.teledrive.data.local.entity.FilePartEntity
import com.drdisagree.teledrive.data.local.entity.TransferEntity
import com.drdisagree.teledrive.data.remote.telegram.ManifestCodec
import com.drdisagree.teledrive.data.repository.ActiveChannel
import com.drdisagree.teledrive.data.repository.FakeSettings
import com.drdisagree.teledrive.data.repository.FolderPathResolver
import com.drdisagree.teledrive.data.repository.SyncHarness
import com.drdisagree.teledrive.domain.model.BackupState
import com.drdisagree.teledrive.domain.model.FileCategory
import com.drdisagree.teledrive.domain.model.TransferStage
import com.drdisagree.teledrive.domain.model.TransferState
import com.drdisagree.teledrive.domain.model.TransferType
import com.drdisagree.teledrive.domain.model.UserPreferences
import com.drdisagree.teledrive.testing.unused
import java.io.File
import java.nio.file.Files
import kotlin.random.Random
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * A finished upload whose copy cannot be read back (weak network)
 * must keep that copy and only verify again — never delete it and
 * upload the whole file from zero. Only a provably damaged copy is
 * deleted and re-uploaded.
 */
class VerificationPendingUploadTest {

    private val harness = SyncHarness()
    private val database = harness.database
    private val workDir: File = Files.createTempDirectory("verify-pending").toFile()
    private val original = Random(42).nextBytes(700 * 1024 + 13)
    private val source = File(workDir, "video.mp4").apply {
        writeBytes(original)
        setLastModified(System.currentTimeMillis() - 60_000)
    }
    private val key = ByteArray(32) { it.toByte() }

    /** Bytes Telegram holds, by message id. */
    private val stored = mutableMapOf<Long, ByteArray>()
    private val deleted = mutableListOf<Long>()
    private var uploads = 0
    private var nextMessageId = 10L
    /** False simulates a network too weak to read the copy back. */
    private var arrives = true
    private var corruptNextUpload = false

    @After
    fun tearDown() {
        harness.close()
        workDir.deleteRecursively()
    }

    @Test
    fun `unverified copy is kept and only verified again, never re-uploaded`() = runBlocking {
        record()
        queue(TransferType.BACKUP)
        arrives = false

        val first = executor().execute(byId())
        assertTrue(first.toString(), (first as TransferOutcome.Failed).verificationPending)
        assertEquals(1, uploads)
        assertTrue(deleted.isEmpty())
        // The pending record survives on the transfer row (restart-safe).
        val pending = byId()
        assertEquals(TransferStage.VERIFYING, pending.stage)
        assertEquals(10L, pending.messageId)
        assertEquals(pending.sizeBytes, pending.transferredBytes)
        assertEquals(PendingVerification.MESSAGE, pending.errorMessage)
        assertNull(database.fileDao().byId("f1")!!.messageId)

        // Still weak network, a fresh executor (app restart): verify
        // again only, the file is not uploaded a second time.
        val second = executor().execute(byId())
        assertTrue(second.toString(), (second as TransferOutcome.Failed).verificationPending)
        assertEquals(1, uploads)
        assertTrue(deleted.isEmpty())

        // Network back: the same copy verifies and is adopted.
        arrives = true
        assertEquals(TransferOutcome.Completed, executor().execute(byId()))
        assertEquals(1, uploads)
        assertTrue(deleted.isEmpty())
        val row = database.fileDao().byId("f1")!!
        assertEquals(10L, row.messageId)
        assertEquals(BackupState.BACKED_UP, row.backupState)
        assertEquals(TransferState.COMPLETED, byId().state)
        assertNull(byId().stage)
    }

    @Test
    fun `damaged copy is deleted and the retry uploads again`() = runBlocking {
        record()
        queue(TransferType.BACKUP)
        corruptNextUpload = true

        val first = executor().execute(byId())
        assertTrue(first.toString(), (first as TransferOutcome.Failed).damaged)
        assertEquals(listOf(10L), deleted)
        assertNull(byId().messageId)
        assertNull(byId().stage)

        corruptNextUpload = false
        assertEquals(TransferOutcome.Completed, executor().execute(byId()))
        assertEquals(2, uploads)
        assertEquals(BackupState.BACKED_UP, database.fileDao().byId("f1")!!.backupState)
    }

    @Test
    fun `encrypted unverified copy is kept and verified again without re-upload`() =
        runBlocking {
            record()
            queue(TransferType.UPLOAD)
            arrives = false

            val first = executor(encrypt = true).execute(byId())
            assertTrue(first.toString(), (first as TransferOutcome.Failed).verificationPending)
            assertEquals(1, uploads)
            assertTrue(deleted.isEmpty())

            arrives = true
            assertEquals(TransferOutcome.Completed, executor(encrypt = true).execute(byId()))
            assertEquals(1, uploads)
            assertTrue(database.fileDao().byId("f1")!!.isEncrypted)
            assertEquals(BackupState.BACKED_UP, database.fileDao().byId("f1")!!.backupState)
        }

    @Test
    fun `split parts unverified are kept and only verified again`() = runBlocking {
        // Two recorded parts already on Telegram, verification owed.
        val partBytes = listOf(
            original.copyOfRange(0, 300_000),
            original.copyOfRange(300_000, original.size)
        )
        record()
        partBytes.forEachIndexed { index, bytes ->
            stored[20L + index] = bytes
            database.filePartDao().upsert(
                FilePartEntity(
                    fileId = "f1",
                    partIndex = index,
                    chatId = 1,
                    messageId = 20L + index,
                    remoteFileId = "r${20 + index}",
                    remoteUniqueId = "u${20 + index}",
                    plainOffset = if (index == 0) 0 else 300_000,
                    plainSize = bytes.size.toLong(),
                    storedSize = bytes.size.toLong(),
                    uploadedAt = 1
                )
            )
        }
        queue(TransferType.BACKUP, stage = TransferStage.VERIFYING)
        arrives = false

        val first = executor().execute(byId())
        assertTrue(first.toString(), (first as TransferOutcome.Failed).verificationPending)
        assertEquals(0, uploads)
        assertTrue(deleted.isEmpty())
        assertEquals(2, database.filePartDao().partsOf("f1").size)

        arrives = true
        assertEquals(TransferOutcome.Completed, executor().execute(byId()))
        assertEquals(0, uploads)
        assertTrue(deleted.isEmpty())
        assertEquals(BackupState.BACKED_UP, database.fileDao().byId("f1")!!.backupState)
    }

    @Test
    fun `app start resumes a failed verification instead of uploading again`() = runBlocking {
        record()
        queue(TransferType.BACKUP, stage = TransferStage.VERIFYING)
        database.transferDao().setFailed(
            "t1", TransferState.FAILED, PendingVerification.MESSAGE, 2
        )

        val fixer = BugAutoFixer(
            database.fileDao(), database.transferDao(), database.backupDao()
        )
        val report = fixer.recoverAndRepair()

        assertEquals(1, report.verificationResumed)
        val resumed = byId()
        assertEquals(TransferState.QUEUED, resumed.state)
        assertEquals(TransferStage.VERIFYING, resumed.stage)
        assertNull(resumed.errorMessage)
    }

    private suspend fun byId() = database.transferDao().byId("t1")!!

    private suspend fun record() {
        database.fileDao().upsert(
            FileEntity(
                id = "f1",
                folderId = null,
                name = "video.mp4",
                sizeBytes = source.length(),
                mimeType = "video/mp4",
                category = FileCategory.VIDEO,
                localPath = source.absolutePath,
                contentHash = null,
                chatId = 1,
                messageId = null,
                remoteFileId = null,
                remoteUniqueId = null,
                backupState = BackupState.QUEUED,
                createdAt = 1,
                modifiedAt = source.lastModified(),
                addedAt = 1
            )
        )
    }

    private suspend fun queue(type: TransferType, stage: TransferStage? = null) {
        database.transferDao().upsert(
            TransferEntity(
                id = "t1",
                type = type,
                fileId = "f1",
                displayName = "video.mp4",
                localPath = null,
                chatId = 1,
                messageId = null,
                remoteFileId = null,
                sizeBytes = source.length(),
                transferredBytes = if (stage != null) source.length() else 0,
                state = TransferState.RUNNING,
                stage = stage,
                createdAt = 1,
                updatedAt = 1
            )
        )
    }

    private fun executor(encrypt: Boolean = false): TransferExecutor {
        val settings = FakeSettings(
            UserPreferences(
                storageChatId = 1,
                encryptFiles = encrypt,
                keyBackupCreated = encrypt
            )
        )
        val keys = object : WrappedKeyRepository {
            override fun getOrCreate(name: String, sizeBytes: Int) = key
            override fun wasRecreated(name: String) = false
            override fun get(name: String) = key
            override fun exists(name: String) = true
            override fun store(name: String, key: ByteArray) = Unit
        }
        val codec = ManifestCodec(StreamCrypto(), keys)
        val telegram = object : TelegramClient by unused() {
            override suspend fun getLimits() = TelegramLimits.REGULAR

            override suspend fun validateUploadDrive(chatId: Long) = Unit

            override fun uploadDocument(
                chatId: Long,
                localPath: String,
                fileName: String,
                mimeType: String,
                caption: String,
                thumbnailPath: String?,
                topicName: String?,
                internalGeneral: Boolean
            ): Flow<TelegramUploadEvent> {
                uploads++
                val bytes = File(localPath).readBytes()
                if (corruptNextUpload) {
                    bytes[bytes.size / 2] = (bytes[bytes.size / 2] + 1).toByte()
                }
                val messageId = nextMessageId++
                stored[messageId] = bytes
                return flowOf(
                    TelegramUploadEvent.Started(messageId),
                    TelegramUploadEvent.Completed(document(chatId, messageId, fileName, mimeType))
                )
            }

            override suspend fun getDocument(chatId: Long, messageId: Long): RemoteDocument? =
                stored[messageId]?.let { document(chatId, messageId, "video.mp4", "video/mp4") }

            override suspend fun resolveFile(remoteFileId: String) =
                info(remoteFileId.removePrefix("r").toInt())

            override suspend fun getFileInfo(fileId: Int) = info(fileId)

            override suspend fun requestFileRange(fileId: Int, offset: Long, limit: Long) = Unit

            override suspend fun readFilePart(
                fileId: Int,
                offset: Long,
                count: Long
            ): ByteArray {
                val bytes = stored.getValue(fileId.toLong())
                return bytes.copyOfRange(
                    offset.toInt(),
                    minOf(bytes.size.toLong(), offset + count).toInt()
                )
            }

            override fun fileUpdates(fileId: Int): Flow<TelegramFileInfo> = emptyFlow()

            override suspend fun cancelFileDownload(fileId: Int) = Unit

            override suspend fun deleteLocalCopy(remoteFileId: String) = Unit

            override suspend fun deleteMessages(chatId: Long, messageIds: List<Long>) {
                deleted += messageIds
                messageIds.forEach { stored.remove(it) }
            }
        }
        val thumbnails = object : ThumbnailStore {
            override suspend fun thumbnailBytes(fileId: String): ByteArray? = null
            override suspend fun uploadThumbnailFile(fileId: String): File? = null
            override suspend fun storeFromDecrypted(fileId: String, plain: File) = Unit
            override suspend fun storeFromStream(
                fileId: String,
                parts: List<MediaPart>,
                encrypted: Boolean
            ) = Unit
        }
        val importer = object : FileImporter by unused() {
            override fun isStaged(path: String) = false
        }
        val paths = object : AppStoragePaths by unused() {
            override val filesDir: File = workDir
            override val cacheDir: File = workDir
        }
        val dispatchers = object : DispatcherProvider {
            override val main = Dispatchers.Unconfined
            override val io = Dispatchers.IO
            override val default = Dispatchers.Default
        }
        val icons = ApkIconUploader(unused(), unused(), StreamCrypto(), unused(), unused())
        return TransferExecutor(
            messages = namedErrorMessages(),
            storagePaths = paths,
            telegramClient = telegram,
            transferDao = database.transferDao(),
            fileDao = database.fileDao(),
            backupDao = database.backupDao(),
            manifestCodec = codec,
            folderPathResolver = FolderPathResolver(
                database.folderDao(),
                ActiveChannel(settings),
                database.folderTombstoneDao()
            ),
            thumbnailStore = thumbnails,
            streamCrypto = StreamCrypto(),
            wrappedKeyRepository = keys,
            downloadWriter = unused(),
            fileImporter = importer,
            settingsRepository = settings,
            filePartDao = database.filePartDao(),
            partUploader = PartUploader(
                paths, telegram, database.filePartDao(), codec, StreamCrypto(), keys,
                thumbnails, dispatchers, icons
            ),
            partDownloader = PartDownloader(
                telegram, database.filePartDao(), StreamCrypto(), keys, dispatchers
            ),
            apkIconUploader = icons,
            localCopyDeleter = unused(),
            uploadVerifier = UploadVerifier(
                telegram, StreamCrypto(), keys, fetchTimeout = 300.milliseconds
            )
        )
    }

    private fun document(
        chatId: Long,
        messageId: Long,
        fileName: String,
        mimeType: String
    ) = RemoteDocument(
        chatId = chatId,
        messageId = messageId,
        remoteFileId = "r$messageId",
        uniqueFileId = "u$messageId",
        fileName = fileName,
        mimeType = mimeType,
        sizeBytes = stored.getValue(messageId).size.toLong(),
        caption = "",
        dateSeconds = 1
    )

    private fun info(fileId: Int): TelegramFileInfo {
        val size = stored[fileId.toLong()]?.size?.toLong() ?: 0
        return TelegramFileInfo(
            fileId = fileId,
            sizeBytes = size,
            localPath = null,
            isDownloadingCompleted = false,
            isDownloadingActive = arrives,
            downloadOffset = 0,
            downloadedPrefixSize = if (arrives) size else 0
        )
    }
}
