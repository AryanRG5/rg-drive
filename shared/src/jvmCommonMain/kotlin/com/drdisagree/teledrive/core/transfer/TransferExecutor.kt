package com.drdisagree.teledrive.core.transfer

import com.drdisagree.teledrive.core.crypto.KeyRing
import com.drdisagree.teledrive.core.common.SafeLog
import com.drdisagree.teledrive.core.crypto.CryptoKeys
import com.drdisagree.teledrive.core.crypto.KeyUnavailableException
import com.drdisagree.teledrive.core.crypto.StreamCrypto
import com.drdisagree.teledrive.core.crypto.WrappedKeyRepository
import com.drdisagree.teledrive.core.files.AppStoragePaths
import com.drdisagree.teledrive.core.files.DownloadWriter
import com.drdisagree.teledrive.core.files.FileImporter
import com.drdisagree.teledrive.core.files.Hashing
import com.drdisagree.teledrive.core.files.LocalCopyDeleter
import com.drdisagree.teledrive.core.filter.SmartFileFilter
import com.drdisagree.teledrive.core.filter.SmartFilterStore
import com.drdisagree.teledrive.core.files.PartialDownload
import com.drdisagree.teledrive.core.media.ThumbnailStore
import com.drdisagree.teledrive.core.telegram.RgFileRouting
import com.drdisagree.teledrive.core.telegram.TelegramClient
import com.drdisagree.teledrive.core.telegram.TelegramDownloadEvent
import com.drdisagree.teledrive.core.telegram.TelegramException
import com.drdisagree.teledrive.core.telegram.RemoteDocument
import com.drdisagree.teledrive.core.telegram.TelegramLimits
import com.drdisagree.teledrive.core.telegram.TelegramUploadEvent
import com.drdisagree.teledrive.data.local.dao.BackupDao
import com.drdisagree.teledrive.data.local.dao.FileDao
import com.drdisagree.teledrive.data.local.dao.FilePartDao
import com.drdisagree.teledrive.data.local.dao.TransferDao
import com.drdisagree.teledrive.data.local.entity.BackupRecordEntity
import com.drdisagree.teledrive.data.local.entity.FileEntity
import com.drdisagree.teledrive.data.local.entity.FilePartEntity
import com.drdisagree.teledrive.data.local.entity.TransferEntity
import com.drdisagree.teledrive.data.remote.telegram.ManifestCodec
import com.drdisagree.teledrive.data.remote.telegram.RemoteFileManifest
import com.drdisagree.teledrive.data.repository.FileBase
import com.drdisagree.teledrive.data.repository.FolderPathResolver
import com.drdisagree.teledrive.domain.model.BackupState
import com.drdisagree.teledrive.domain.model.TransferStage
import com.drdisagree.teledrive.domain.model.TransferState
import com.drdisagree.teledrive.domain.model.TransferType
import com.drdisagree.teledrive.domain.repository.SettingsRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import java.util.UUID
import kotlin.time.Duration.Companion.milliseconds

/**
 * Pause and cancel are cooperative: the row is checked on each progress event and TDLib is stopped
 * by aborting collection.
 */
class TransferExecutor(
    private val messages: TransferErrorMessages,
    private val storagePaths: AppStoragePaths,
    private val telegramClient: TelegramClient,
    private val transferDao: TransferDao,
    private val fileDao: FileDao,
    private val backupDao: BackupDao,
    private val manifestCodec: ManifestCodec,
    private val folderPathResolver: FolderPathResolver,
    private val thumbnailStore: ThumbnailStore,
    private val streamCrypto: StreamCrypto,
    private val wrappedKeyRepository: WrappedKeyRepository,
    private val downloadWriter: DownloadWriter,
    private val fileImporter: FileImporter,
    private val settingsRepository: SettingsRepository,
    private val filePartDao: FilePartDao,
    private val partUploader: PartUploader,
    private val partDownloader: PartDownloader,
    private val apkIconUploader: ApkIconUploader,
    private val localCopyDeleter: LocalCopyDeleter,
    private val uploadVerifier: UploadVerifier,
    /** H Drive Smart File Filter; null only in tests that build this by hand. */
    private val smartFilterStore: SmartFilterStore? = null
) {

    /**
     * A dead connection stops emitting without an error, which would leave the row RUNNING forever.
     */
    private fun <T> Flow<T>.failWhenIdle(message: String): Flow<T> = channelFlow {
        val relay = Channel<T>(Channel.BUFFERED)
        launch {
            try {
                collect { relay.send(it) }
                relay.close()
            } catch (e: Throwable) {
                relay.close(e)
            }
        }
        while (true) {
            val received =
                withTimeoutOrNull(STALL_TIMEOUT_MS.milliseconds) { relay.receiveCatching() }
                    ?: throw TelegramException(STALL_CODE, message)
            received.exceptionOrNull()?.let { throw it }
            if (received.isClosed) break
            send(received.getOrThrow())
        }
    }

    suspend fun execute(transfer: TransferEntity): TransferOutcome = try {
        when (transfer.type) {
            TransferType.UPLOAD, TransferType.BACKUP -> executeUpload(transfer)
            TransferType.DOWNLOAD, TransferType.RESTORE -> executeDownload(transfer)
        }
    } catch (_: KeyUnavailableException) {
        TransferOutcome.Failed(messages.keyMissing)
    } catch (e: CancellationException) {
        throw e
    } catch (e: Throwable) {
        SafeLog.w(TAG, "Transfer ${transfer.id} failed unexpectedly", e)
        TransferOutcome.Failed(e.message?.takeIf { it.isNotBlank() } ?: messages.unexpected)
    }

    private suspend fun executeUpload(transfer: TransferEntity): TransferOutcome {
        val fileId = transfer.fileId
            ?: return TransferOutcome.Failed(messages.noFileReference)
        val entity = fileDao.byId(fileId)
            ?: return TransferOutcome.Failed(messages.fileRecordMissing)
        val localPath = entity.localPath
            ?: return TransferOutcome.Failed(messages.noLocalCopy)
        val sourceFile = File(localPath)
        if (!sourceFile.exists()) return TransferOutcome.Failed(messages.localFileGone)

        // H Drive: never upload a file that is still being written (camera or
        // screen recording, a download finishing). A mid-write snapshot lands
        // as a corrupt video and the retry adds a second copy beside it.
        // Wait for two identical snapshots a full settle window apart.
        // A download on weak Wi-Fi can pause longer than a few seconds;
        // one short check used to accept the partial file as final.
        var settleAttempts = 0
        while (UploadIntegrityGuard.stillBeingWritten(sourceFile) && settleAttempts < 3) {
            val beforeSettle = UploadIntegrityGuard.snapshot(sourceFile)
            delay(UploadIntegrityGuard.SETTLE_MS.milliseconds)
            settleAttempts++
            if (!UploadIntegrityGuard.changedDuringUpload(beforeSettle, sourceFile)) break
            if (settleAttempts >= 3) {
                return TransferOutcome.Failed(
                    "File is still being written; backup will retry when it is finished.",
                    retryAfterSeconds = 30
                )
            }
        }
        val sourceSnapshot = UploadIntegrityGuard.snapshot(sourceFile)

        // H Drive Smart File Filter, final type check: junk was already judged at
        // import/enqueue/backup-scan, so here only magic-byte validation runs. A fake
        // type (e.g. text renamed to .pdf) routes to Other Files via routingName, or
        // fails here when the user chose "reject" for mismatches.
        var uploadMime = entity.mimeType
        var routingName = entity.name
        smartFilterStore?.let { store ->
            val config = store.currentConfig()
            val appliesHere = transfer.type != TransferType.UPLOAD ||
                    config.applyToManualUploads
            if (config.enabled && config.validateMagicBytes && appliesHere) {
                val typeOnly = config.copy(
                    excludeCacheDirs = false,
                    excludeAppCache = false,
                    excludeTempFiles = false,
                    excludeThumbnails = false,
                    excludeSystemFiles = false,
                    excludeLogs = false,
                    excludeZeroByte = false,
                    minFileSizeBytes = 0,
                    customBlacklist = emptySet()
                )
                when (
                    val verdict = SmartFileFilter.evaluate(
                        file = sourceFile,
                        displayName = entity.name,
                        config = typeOnly,
                        ownStaging = store.isOwnStaging(sourceFile)
                    )
                ) {
                    is SmartFileFilter.Decision.Exclude -> {
                        store.recordExcluded(verdict.reason)
                        fileDao.setBackupStateIfLocalOnly(entity.id, BackupState.FAILED)
                        return TransferOutcome.Failed(
                            "Smart File Filter: ${verdict.detail}"
                        )
                    }
                    is SmartFileFilter.Decision.Allow -> {
                        uploadMime = verdict.effectiveMime
                        routingName = verdict.routingName
                    }
                }
            }
        }

        val prefs = settingsRepository.preferences.first()
        val chatId = transfer.chatId
            ?: entity.chatId
            ?: telegramClient.ensureStorageChat(prefs.storageChatId).also { resolved ->
                if (resolved != prefs.storageChatId) {
                    settingsRepository.update { it.copy(storageChatId = resolved) }
                }
            }

        try {
            telegramClient.validateUploadDrive(chatId)
        } catch (e: TelegramException) {
            fileDao.setBackupStateIfLocalOnly(entity.id, BackupState.FAILED)
            return TransferOutcome.Failed(e.message, e.retryAfterSeconds)
        }
        val encrypt = prefs.encryptFiles && prefs.keyBackupCreated
        val uploadSize = sourceFile.length()
        val sizeChanged = entity.sizeBytes != uploadSize
        // Hash every file up front, large split videos included: with
        // no hash the identical-content duplicate guard cannot run.
        val contentHash = when {
            sizeChanged -> Hashing.sha256(sourceFile)
            else -> entity.contentHash ?: Hashing.sha256(sourceFile)
        }
        val contentChanged = sizeChanged ||
            (contentHash != null && entity.contentHash != null &&
                contentHash != entity.contentHash) ||
            // No old hash to compare: recorded split parts cannot be
            // trusted to belong to this content.
            (entity.messageId != null && entity.contentHash == null &&
                filePartDao.countOf(entity.id) > 0)
        if (sizeChanged || (contentHash != null && contentHash != entity.contentHash)) {
            fileDao.upsert(entity.copy(sizeBytes = uploadSize, contentHash = contentHash))
        }
        // Retry after Telegram accepted the file but the confirmation
        // never arrived, or after the copy could not be verified: the
        // pending message id was saved on the transfer row, so verify
        // and adopt that copy instead of uploading a second one.
        // A VERIFYING stage means the upload itself finished and only
        // the verification is owed — then the file is never uploaded
        // again, whatever the network does. Without that stage the
        // pending id is only the Started placeholder, so a copy that
        // cannot be read back may never have landed and the upload
        // below still runs.
        val verificationOwed = transfer.stage == TransferStage.VERIFYING
        if (entity.messageId == null && transfer.messageId != null &&
            transfer.chatId == chatId && !contentChanged &&
            filePartDao.countOf(entity.id) == 0
        ) {
            val pendingMessageId = transfer.messageId
            val storedSize = if (encrypt) {
                streamCrypto.storedSize(uploadSize)
            } else {
                uploadSize
            }
            val pending = runCatching {
                telegramClient.getDocument(chatId, pendingMessageId)
            }.getOrNull()
            val check = when {
                pending == null -> UploadCheck.UNVERIFIED
                pending.sizeBytes != storedSize -> UploadCheck.DAMAGED
                else -> uploadVerifier.verify(
                    sourceFile,
                    listOf(
                        UploadedPiece(
                            pending.chatId, pending.messageId, 0, uploadSize, storedSize
                        )
                    ),
                    encrypted = encrypt
                )
            }
            when (PendingVerification.actionFor(check)) {
                PendingVerification.Action.ADOPT -> {
                    // pending is non-null here: only a read-back copy verifies.
                    val document = pending!!
                    fileDao.setRemoteMapping(
                        id = entity.id, chatId = document.chatId,
                        messageId = document.messageId,
                        remoteFileId = document.remoteFileId,
                        remoteUniqueId = document.uniqueFileId,
                        state = BackupState.BACKED_UP, encrypted = encrypt,
                        iconFileId = null
                    )
                    if (transfer.type == TransferType.BACKUP) {
                        backupDao.upsertRecord(
                            BackupRecordEntity(
                                id = UUID.randomUUID().toString(),
                                sourcePath = localPath, fileId = entity.id,
                                sizeBytes = uploadSize,
                                modifiedAt = sourceFile.lastModified(),
                                contentHash = contentHash,
                                backedUpAt = System.currentTimeMillis(),
                                chatId = document.chatId
                            )
                        )
                    }
                    releaseLocalCopy(transfer.type, entity, localPath, contentHash)
                    transferDao.setCompleted(transfer.id, System.currentTimeMillis())
                    SafeLog.d(TAG, "Adopted the copy Telegram already had; no duplicate upload")
                    return TransferOutcome.Completed
                }

                PendingVerification.Action.KEEP_AND_REVERIFY -> {
                    // A copy Telegram already holds (pending != null)
                    // is kept and only re-verified, stage or not;
                    // uploading again would land a duplicate beside it.
                    if (verificationOwed || pending != null) {
                        // Keep the copy on Telegram and the pending
                        // record on the row; only verify again later.
                        transferDao.setVerificationPending(
                            transfer.id, chatId, pendingMessageId,
                            PendingVerification.MESSAGE, System.currentTimeMillis()
                        )
                        SafeLog.d(TAG, "Verification pending; keeping the Telegram copy")
                        return PendingVerification.failedOutcome()
                    }
                }

                PendingVerification.Action.DELETE_AND_REUPLOAD -> {
                    if (verificationOwed) {
                        // The copy is provably corrupt: remove it, then
                        // the retry uploads the file once, cleanly.
                        deleteRemoteWithRetry(chatId, listOf(pendingMessageId))
                        transferDao.clearPendingMessage(transfer.id)
                        return TransferOutcome.Failed(
                            messages.uploadDamaged, damaged = true
                        )
                    }
                    // A Started placeholder with the wrong size never
                    // landed properly; drop it and upload below.
                    deleteRemoteWithRetry(chatId, listOf(pendingMessageId))
                    transferDao.clearPendingMessage(transfer.id)
                }
            }
        }
        // H Drive duplicate guard: an unchanged file that is already backed
        // up completes without uploading a second copy (a retry after
        // Telegram already accepted it used to upload the video again).
        if (entity.messageId != null && entity.chatId == chatId && !sizeChanged &&
            contentHash != null && contentHash == entity.contentHash &&
            filePartDao.countOf(entity.id) == 0
        ) {
            fileDao.setBackupState(entity.id, BackupState.BACKED_UP)
            if (transfer.type == TransferType.BACKUP) {
                backupDao.upsertRecord(
                    BackupRecordEntity(
                        id = UUID.randomUUID().toString(),
                        sourcePath = localPath,
                        fileId = entity.id,
                        sizeBytes = uploadSize,
                        modifiedAt = sourceFile.lastModified(),
                        contentHash = contentHash,
                        backedUpAt = System.currentTimeMillis(),
                        chatId = chatId
                    )
                )
            }
            transferDao.setCompleted(transfer.id, System.currentTimeMillis())
            return TransferOutcome.Completed
        }
        // Same content already in the drive (same video at a second path):
        // adopt it for backup instead of uploading a duplicate copy.
        if (transfer.type == TransferType.BACKUP && entity.messageId == null &&
            contentHash != null && filePartDao.countOf(entity.id) == 0
        ) {
            val identical = fileDao.liveMatchesBySize(uploadSize, chatId)
                .firstOrNull { it.id != entity.id && it.contentHash == contentHash }
            if (identical != null) {
                backupDao.upsertRecord(
                    BackupRecordEntity(
                        id = UUID.randomUUID().toString(),
                        sourcePath = localPath,
                        fileId = identical.id,
                        sizeBytes = uploadSize,
                        modifiedAt = sourceFile.lastModified(),
                        contentHash = contentHash,
                        backedUpAt = System.currentTimeMillis(),
                        chatId = chatId
                    )
                )
                fileDao.deleteByIds(listOf(entity.id))
                transferDao.setCompleted(transfer.id, System.currentTimeMillis())
                SafeLog.d(TAG, "Identical content already in drive; duplicate upload skipped")
                return TransferOutcome.Completed
            }
        }

        // A changed file replaces its old Telegram copy for backup too,
        // not only manual uploads; otherwise every edit leaves a second
        // copy behind. The old copy is deleted only after the new one
        // verifies, so a failed upload never loses the backed-up file.
        // The same holds for a copy still awaiting verification when
        // the file changed under it: it holds the old content, so the
        // new upload supersedes it instead of adopting it.
        val supersededPendingId = transfer.messageId?.takeIf {
            contentChanged && entity.messageId == null &&
                transfer.stage == TransferStage.VERIFYING &&
                transfer.chatId == chatId
        }
        if (supersededPendingId != null) {
            transferDao.clearPendingMessage(transfer.id)
        }
        val supersededMessageId = entity.messageId
            ?.takeIf { entity.chatId == chatId }
            ?: supersededPendingId
        if (contentChanged && filePartDao.countOf(entity.id) > 0) {
            // Recorded parts belong to the old content; resuming them
            // would join old and new bytes into a corrupt video.
            partUploader.discardParts(entity.id)
            transferDao.setStage(transfer.id, null, System.currentTimeMillis())
        }

        // H Drive: never upload a generated JPG thumbnail for videos; it showed up
        // as a separate JPG upload before the video itself.
        val isVideo = uploadMime.startsWith("video/")
        val rawIconPath = if (isVideo) null
            else thumbnailStore.uploadThumbnailFile(entity.id)?.absolutePath
        val iconFileId = apkIconUploader.uploadIconIfApk(entity, chatId, encrypt)
        val previewPath = if (encrypt || isVideo) null else rawIconPath

        val manifest = RemoteFileManifest(
            fileId = entity.id,
            name = entity.name,
            folderPath = sourceFile.parentFile?.absolutePath
                ?.removePrefix("/storage/emulated/0/")
                ?.removePrefix("/sdcard/")
                ?: folderPathResolver.pathOf(entity.folderId),
            folderId = entity.folderId,
            mimeType = uploadMime,
            sizeBytes = uploadSize,
            contentHash = contentHash,
            hidden = entity.isHidden,
            archived = entity.isArchived,
            encrypted = encrypt,
            createdAt = entity.createdAt,
            modifiedAt = entity.modifiedAt,
            width = entity.width,
            height = entity.height,
            durationMs = entity.durationMs,
            iconFileId = iconFileId
        )
        val caption = manifestCodec.encode(manifest, encrypt, chatId)

        fileDao.setBackupState(entity.id, BackupState.UPLOADING)

        if (splitsIntoParts(entity, sourceFile, encrypt)) {
            return uploadInParts(
                transfer = transfer,
                entity = entity,
                sourceFile = sourceFile,
                localPath = localPath,
                chatId = chatId,
                manifest = manifest,
                encrypt = encrypt,
                contentHash = contentHash,
                supersededMessageId = supersededMessageId,
                previewPath = previewPath,
                sourceSnapshot = sourceSnapshot
            )
        }

        var stagingFile: File? = null
        val (uploadPath, uploadName) = if (encrypt) {
            val staging = File(stagingDir(), "${entity.id}.tde")
            val key = KeyRing.bodyKeyFor(chatId) { wrappedKeyRepository.getOrCreate(CryptoKeys.CONTENT) }
            sourceFile.inputStream().use { input ->
                staging.outputStream().buffered().use { output ->
                    streamCrypto.encryptStream(key, input, output)
                }
            }
            stagingFile = staging
            staging.absolutePath to "${entity.id}.tde"
        } else {
            // Upload a staging copy, never the live file: a video still
            // downloading cannot change under TDLib mid-upload. The copy
            // must hash to the content hash taken before it was made.
            val staging = File(stagingDir(), "${entity.id}.upload")
            if (stagingDir().usableSpace in 1..uploadSize) {
                return TransferOutcome.Failed(
                    "Not enough free space to prepare this file safely; " +
                        "backup will retry when space is available.",
                    retryAfterSeconds = 300
                )
            }
            sourceFile.inputStream().use { input ->
                staging.outputStream().buffered().use { output -> input.copyTo(output) }
            }
            stagingFile = staging
            if (staging.length() != uploadSize ||
                (contentHash != null && Hashing.sha256(staging) != contentHash) ||
                UploadIntegrityGuard.changedDuringUpload(sourceSnapshot, sourceFile)
            ) {
                staging.delete()
                return TransferOutcome.Failed(
                    "File is still being written; backup will retry when it is finished.",
                    retryAfterSeconds = 30
                )
            }
            staging.absolutePath to entity.name
        }

        val startedAt = System.currentTimeMillis()
        val ticker = ProgressTicker().apply { start(0, startedAt) }

        return try {
            var outcome: TransferOutcome =
                TransferOutcome.Failed(messages.uploadEnded)
            telegramClient.uploadDocument(
                chatId = chatId,
                localPath = uploadPath,
                fileName = uploadName,
                mimeType = if (encrypt) "application/octet-stream" else uploadMime,
                caption = caption,
                thumbnailPath = previewPath,
                topicName = RgFileRouting.nameFor(routingName, uploadMime)
            ).failWhenIdle(messages.uploadStalled).collect { event ->
                currentCoroutineContext().ensureActive()
                when (event) {
                    is TelegramUploadEvent.Started -> {
                        transferDao.setPendingMessage(
                            transfer.id, chatId, event.temporaryMessageId
                        )
                    }
                    is TelegramUploadEvent.Progress -> {
                        val now = System.currentTimeMillis()
                        ticker.tick(event.transferredBytes, now)?.let { speed ->
                            transferDao.updateProgress(
                                transfer.id, event.transferredBytes, speed, now
                            )
                        }
                        checkControl(transfer.id)
                    }

                    is TelegramUploadEvent.Completed -> {
                        val document = event.document
                        // H Drive: every upload is verified, plain ones too.
                        // The queue shows "Verifying" from here, at 100%.
                        transferDao.setStage(
                            transfer.id, TransferStage.VERIFYING,
                            System.currentTimeMillis()
                        )
                        val check = when {
                            UploadIntegrityGuard.changedDuringUpload(
                                sourceSnapshot, sourceFile
                            ) -> UploadCheck.DAMAGED
                            encrypt -> verifySealed(document, sourceFile, uploadSize)
                            else -> uploadVerifier.verify(
                                sourceFile,
                                listOf(
                                    UploadedPiece(
                                        document.chatId, document.messageId,
                                        0, uploadSize, uploadSize
                                    )
                                ),
                                encrypted = false
                            )
                        }
                        when (PendingVerification.actionFor(check)) {
                            PendingVerification.Action.DELETE_AND_REUPLOAD -> {
                                // Provably corrupt (source changed, size
                                // or bytes differ): remove the copy and
                                // let the retry send the final file once.
                                deleteRemoteWithRetry(
                                    document.chatId, listOf(document.messageId)
                                )
                                transferDao.clearPendingMessage(transfer.id)
                                outcome = TransferOutcome.Failed(
                                    messages.uploadDamaged, damaged = true
                                )
                                return@collect
                            }

                            PendingVerification.Action.KEEP_AND_REVERIFY -> {
                                // The copy is on Telegram but could not
                                // be read back (weak network): keep it,
                                // record it as pending verification and
                                // never upload the file again — the
                                // retry only verifies this copy.
                                transferDao.setVerificationPending(
                                    transfer.id, document.chatId,
                                    document.messageId,
                                    PendingVerification.MESSAGE,
                                    System.currentTimeMillis()
                                )
                                outcome = PendingVerification.failedOutcome()
                                return@collect
                            }

                            PendingVerification.Action.ADOPT -> Unit
                        }
                        fileDao.setRemoteMapping(
                            id = entity.id,
                            chatId = document.chatId,
                            messageId = document.messageId,
                            remoteFileId = document.remoteFileId,
                            remoteUniqueId = document.uniqueFileId,
                            state = BackupState.BACKED_UP,
                            encrypted = encrypt,
                            iconFileId = iconFileId
                        )
                        fileDao.setRemoteBase(entity.id, FileBase.of(manifest).toText())
                        if (transfer.type == TransferType.BACKUP) {
                            backupDao.upsertRecord(
                                BackupRecordEntity(
                                    id = UUID.randomUUID().toString(),
                                    sourcePath = localPath,
                                    fileId = entity.id,
                                    sizeBytes = uploadSize,
                                    modifiedAt = sourceFile.lastModified(),
                                    contentHash = contentHash,
                                    backedUpAt = System.currentTimeMillis(),
                                    chatId = document.chatId
                                )
                            )
                        }
                        supersededMessageId
                            ?.takeIf { it != document.messageId }
                            ?.let { stale -> deleteRemoteWithRetry(chatId, listOf(stale)) }
                        if (check == UploadCheck.VERIFIED) {
                            releaseLocalCopy(transfer.type, entity, localPath, contentHash)
                        }
                        transferDao.setCompleted(transfer.id, System.currentTimeMillis())
                        outcome = TransferOutcome.Completed
                    }
                }
            }
            outcome
        } catch (e: TransferControlException) {
            fileDao.setBackupStateIfLocalOnly(
                entity.id,
                if (e.paused) BackupState.QUEUED else BackupState.NONE
            )
            if (e.paused) TransferOutcome.Paused else TransferOutcome.Canceled
        } catch (e: TelegramException) {
            fileDao.setBackupStateIfLocalOnly(entity.id, BackupState.FAILED)
            TransferOutcome.Failed(e.message, e.retryAfterSeconds)
        } finally {
            stagingFile?.delete()
        }
    }

    /**
     * A file already split stays split; the limit is checked against the sealed size, which grows
     * by a frame header per megabyte.
     */
    private suspend fun splitsIntoParts(
        entity: FileEntity,
        source: File,
        encrypt: Boolean
    ): Boolean {
        if (filePartDao.countOf(entity.id) > 0) return true
        val limit = runCatching { telegramClient.getLimits() }
            .getOrDefault(TelegramLimits.REGULAR)
            .maxFileBytes
        val plainSize = source.length()
        val uploadSize = if (encrypt) streamCrypto.storedSize(plainSize) else plainSize
        return FileParts.splits(uploadSize, limit)
    }

    private suspend fun uploadInParts(
        transfer: TransferEntity,
        entity: FileEntity,
        sourceFile: File,
        localPath: String,
        chatId: Long,
        manifest: RemoteFileManifest,
        encrypt: Boolean,
        contentHash: String?,
        supersededMessageId: Long?,
        previewPath: String?,
        sourceSnapshot: UploadIntegrityGuard.Snapshot
    ): TransferOutcome {
        val ticker = ProgressTicker().apply { start(0, System.currentTimeMillis()) }
        var outcome: TransferOutcome =
            TransferOutcome.Failed(messages.uploadEnded)

        return try {
            partUploader.upload(entity, sourceFile, chatId, manifest, encrypt, previewPath)
                .collect { event ->
                    currentCoroutineContext().ensureActive()
                    when (event) {
                        is PartUploadEvent.Progress -> {
                            val now = System.currentTimeMillis()
                            ticker.tick(event.transferredBytes, now)?.let { speed ->
                                transferDao.updateProgress(
                                    transfer.id, event.transferredBytes, speed, now
                                )
                            }
                            checkControl(transfer.id)
                        }

                        is PartUploadEvent.Sealing -> {
                            transferDao.setStage(
                                transfer.id,
                                TransferStage.SEALING,
                                System.currentTimeMillis()
                            )
                            checkControl(transfer.id)
                        }

                        is PartUploadEvent.PartDone -> {
                            transferDao.setStage(transfer.id, null, System.currentTimeMillis())
                            checkControl(transfer.id)
                        }

                        is PartUploadEvent.Completed -> {
                            // All parts are on Telegram; the queue shows
                            // "Verifying" at 100% from here.
                            transferDao.setStage(
                                transfer.id, TransferStage.VERIFYING,
                                System.currentTimeMillis()
                            )
                            val check = if (
                                UploadIntegrityGuard.changedDuringUpload(
                                    sourceSnapshot, sourceFile
                                )
                            ) {
                                UploadCheck.DAMAGED
                            } else piecesOf(event.parts)
                                ?.let { uploadVerifier.verify(sourceFile, it, encrypt) }
                                ?: UploadCheck.UNVERIFIED
                            when (PendingVerification.actionFor(check)) {
                                PendingVerification.Action.DELETE_AND_REUPLOAD -> {
                                    // Provably corrupt: drop the parts,
                                    // the retry uploads them again.
                                    partUploader.discardParts(entity.id)
                                    transferDao.setStage(
                                        transfer.id, null,
                                        System.currentTimeMillis()
                                    )
                                    outcome = TransferOutcome.Failed(
                                        messages.uploadDamaged,
                                        damaged = true
                                    )
                                    return@collect
                                }

                                PendingVerification.Action.KEEP_AND_REVERIFY -> {
                                    // Parts could not be read back (weak
                                    // network): keep every recorded part,
                                    // never upload them again — the retry
                                    // skips recorded parts and only
                                    // verifies the copies already there.
                                    transferDao.setVerificationPendingStage(
                                        transfer.id,
                                        PendingVerification.MESSAGE,
                                        System.currentTimeMillis()
                                    )
                                    outcome = PendingVerification.failedOutcome()
                                    return@collect
                                }

                                PendingVerification.Action.ADOPT -> Unit
                            }
                            val first = event.parts.firstOrNull()
                                ?: error("Upload finished with no parts")
                            event.contentHash
                                ?.takeIf { it != entity.contentHash }
                                ?.let { fileDao.setContentHash(entity.id, it) }
                            fileDao.setPartCount(entity.id, event.parts.size)
                            fileDao.setRemoteMapping(
                                id = entity.id,
                                chatId = first.chatId,
                                messageId = first.messageId,
                                remoteFileId = first.remoteFileId,
                                remoteUniqueId = first.remoteUniqueId,
                                state = BackupState.BACKED_UP,
                                encrypted = encrypt,
                                iconFileId = manifest.iconFileId
                            )
                            fileDao.setRemoteBase(entity.id, FileBase.of(manifest).toText())
                            if (transfer.type == TransferType.BACKUP) {
                                backupDao.upsertRecord(
                                    BackupRecordEntity(
                                        id = UUID.randomUUID().toString(),
                                        sourcePath = localPath,
                                        fileId = entity.id,
                                        sizeBytes = manifest.sizeBytes,
                                        modifiedAt = sourceFile.lastModified(),
                                        contentHash = contentHash,
                                        backedUpAt = System.currentTimeMillis(),
                                        chatId = first.chatId
                                    )
                                )
                            }
                            supersededMessageId
                                ?.takeIf { it != first.messageId }
                                ?.let { stale -> deleteRemoteWithRetry(chatId, listOf(stale)) }
                            if (check == UploadCheck.VERIFIED) {
                                releaseLocalCopy(transfer.type, entity, localPath, contentHash)
                            }
                            transferDao.setCompleted(transfer.id, System.currentTimeMillis())
                            outcome = TransferOutcome.Completed
                        }
                    }
                }
            outcome
        } catch (e: TransferControlException) {
            fileDao.setBackupStateIfLocalOnly(
                entity.id,
                if (e.paused) BackupState.QUEUED else BackupState.NONE
            )
            if (!e.paused && fileDao.byId(entity.id)?.messageId == null) {
                partUploader.discardParts(entity.id)
            }
            if (e.paused) TransferOutcome.Paused else TransferOutcome.Canceled
        } catch (e: TelegramException) {
            fileDao.setBackupStateIfLocalOnly(entity.id, BackupState.FAILED)
            TransferOutcome.Failed(e.message, e.retryAfterSeconds)
        }
    }

    private suspend fun executeDownload(transfer: TransferEntity): TransferOutcome {
        val fileId = transfer.fileId
            ?: return TransferOutcome.Failed(messages.noFileReference)
        val entity = fileDao.byId(fileId)
            ?: return TransferOutcome.Failed(messages.fileRecordMissing)

        if (transfer.localPath == null) {
            reuseExistingCopy(transfer, entity)?.let { return it }
        }

        if (filePartDao.countOf(entity.id) > 1) return downloadInParts(transfer, entity)

        val remoteFileId = entity.remoteFileId
            ?: return TransferOutcome.Failed(messages.noRemoteCopy)

        val startedAt = System.currentTimeMillis()
        val ticker = ProgressTicker().apply { start(0, startedAt) }

        return try {
            var outcome: TransferOutcome =
                TransferOutcome.Failed(messages.downloadEnded)
            telegramClient.downloadDocument(remoteFileId)
                .failWhenIdle(messages.downloadStalled)
                .collect { event ->
                    currentCoroutineContext().ensureActive()
                    when (event) {
                        is TelegramDownloadEvent.Progress -> {
                            val now = System.currentTimeMillis()
                            ticker.tick(event.transferredBytes, now)?.let { speed ->
                                transferDao.updateProgress(
                                    transfer.id, event.transferredBytes, speed, now
                                )
                            }
                            checkControl(transfer.id)
                        }

                        is TelegramDownloadEvent.Completed -> {
                            outcome = finalizeDownload(transfer, entity.id, event.localPath)
                            if (outcome == TransferOutcome.Completed) {
                                runCatching { telegramClient.deleteLocalCopy(remoteFileId) }
                            }
                        }
                    }
                }
            outcome
        } catch (e: TransferControlException) {
            if (e.paused) TransferOutcome.Paused else TransferOutcome.Canceled
        } catch (e: TelegramException) {
            TransferOutcome.Failed(e.message, e.retryAfterSeconds)
        }
    }

    private suspend fun downloadInParts(
        transfer: TransferEntity,
        entity: FileEntity
    ): TransferOutcome {
        val folderPath = downloadFolderOf(entity)
        val target = downloadWriter.openPartial(
            fileName = entity.name,
            mimeType = entity.mimeType,
            folderPath = folderPath,
            token = transfer.localPath
        ) ?: return TransferOutcome.Failed(messages.saveFailed)
        transferDao.setLocalPath(transfer.id, target.token)

        val needed = entity.sizeBytes - target.length()
        val free = downloadWriter.freeBytes(folderPath)
        if (free != null && free < needed + SPACE_MARGIN_BYTES) {
            return TransferOutcome.Failed(messages.destinationFull(needed))
        }
        val cacheNeeded = FileParts.PART_SIZE + SPACE_MARGIN_BYTES
        if (storagePaths.filesDir.usableSpace in 1 until cacheNeeded) {
            return TransferOutcome.Failed(messages.cacheFull(cacheNeeded))
        }

        val ticker = ProgressTicker().apply { start(0, System.currentTimeMillis()) }
        var outcome: TransferOutcome =
            TransferOutcome.Failed(messages.downloadEnded)

        return try {
            partDownloader.download(entity.id, entity.isEncrypted, target)
                .failWhenIdle(messages.downloadStalled)
                .collect { event ->
                    currentCoroutineContext().ensureActive()
                    when (event) {
                        is PartDownloadEvent.Progress -> {
                            val now = System.currentTimeMillis()
                            transferDao.setStage(transfer.id, null, now)
                            ticker.tick(event.transferredBytes, now)?.let { speed ->
                                transferDao.updateProgress(
                                    transfer.id, event.transferredBytes, speed, now
                                )
                            }
                            checkControl(transfer.id)
                        }

                        is PartDownloadEvent.Joining -> {
                            transferDao.setStage(
                                transfer.id,
                                TransferStage.JOINING,
                                System.currentTimeMillis()
                            )
                            checkControl(transfer.id)
                        }

                        is PartDownloadEvent.Completed -> {
                            outcome = finishParts(transfer, entity, target)
                        }
                    }
                }
            outcome
        } catch (e: TransferControlException) {
            if (!e.paused) {
                target.discard()
                transferDao.setLocalPath(transfer.id, null)
            }
            if (e.paused) TransferOutcome.Paused else TransferOutcome.Canceled
        } catch (e: TelegramException) {
            TransferOutcome.Failed(e.message, e.retryAfterSeconds)
        }
    }

    private suspend fun downloadFolderOf(entity: FileEntity): String? =
        if (settingsRepository.preferences.first().keepFolderStructure) {
            folderPathResolver.pathOf(entity.folderId)
        } else {
            null
        }

    private suspend fun reuseExistingCopy(
        transfer: TransferEntity,
        entity: FileEntity
    ): TransferOutcome? {
        val contentHash = entity.contentHash ?: return null
        val folderPath = downloadFolderOf(entity)
        val existing = withContext(Dispatchers.IO) {
            downloadWriter.findCopy(entity.name, folderPath, entity.sizeBytes, contentHash)
        } ?: return null
        fileDao.setLocalPath(entity.id, existing)
        transferDao.setCompleted(transfer.id, System.currentTimeMillis())
        return TransferOutcome.Completed
    }

    private suspend fun finishParts(
        transfer: TransferEntity,
        entity: FileEntity,
        target: PartialDownload
    ): TransferOutcome {
        transferDao.setStage(transfer.id, TransferStage.VERIFYING, System.currentTimeMillis())
        val intact = withContext(Dispatchers.IO) {
            target.length() == entity.sizeBytes && (
                    entity.contentHash == null ||
                            Hashing.sha256(target.read()) == entity.contentHash
                    )
        }
        transferDao.setStage(transfer.id, null, System.currentTimeMillis())
        if (!intact) {
            target.discard()
            transferDao.setLocalPath(transfer.id, null)
            return TransferOutcome.Failed(messages.verifyFailed)
        }
        val savedPath = target.finish() ?: return TransferOutcome.Failed(messages.saveFailed)
        transferDao.setLocalPath(transfer.id, null)
        fileDao.setLocalPath(entity.id, savedPath)
        transferDao.setCompleted(transfer.id, System.currentTimeMillis())
        return TransferOutcome.Completed
    }

    private suspend fun finalizeDownload(
        transfer: TransferEntity,
        fileId: String,
        tdlibPath: String,
        alreadyPlain: Boolean = false
    ): TransferOutcome {
        val entity = fileDao.byId(fileId)
            ?: return TransferOutcome.Failed(messages.fileRecordMissing)
        val source = File(tdlibPath)
        if (!source.exists()) return TransferOutcome.Failed(messages.downloadedMissing)

        val key = if (entity.isEncrypted && !alreadyPlain) {
            (wrappedKeyRepository.get(CryptoKeys.CONTENT) ?: com.drdisagree.teledrive.core.crypto.KeyRing.primary())
                ?: return TransferOutcome.Failed(messages.keyMissing)
        } else {
            null
        }

        val folderPath = downloadFolderOf(entity)
        val savedPath = downloadWriter.write(
            fileName = entity.name,
            mimeType = entity.mimeType,
            folderPath = folderPath
        ) { output ->
            source.inputStream().buffered().use { input ->
                if (key != null) {
                    streamCrypto.decryptStream(key, input, output)
                } else {
                    input.copyTo(output)
                }
            }
        } ?: return TransferOutcome.Failed(
            if (entity.isEncrypted) {
                messages.decryptionFailed
            } else {
                messages.saveFailed
            }
        )

        fileDao.setLocalPath(fileId, savedPath)
        transferDao.setCompleted(transfer.id, System.currentTimeMillis())
        return TransferOutcome.Completed
    }

    /**
     * The user's own file only goes when the setting asks, it is not kept offline, and it still
     * hashes to what was uploaded.
     */
    private suspend fun releaseLocalCopy(
        type: TransferType,
        entity: FileEntity,
        localPath: String,
        contentHash: String?
    ) {
        if (fileImporter.isStaged(localPath)) {
            File(localPath).delete()
            fileDao.setLocalPath(entity.id, null)
            return
        }
        if (type != TransferType.BACKUP) return
        if (!settingsRepository.preferences.first().deleteAfterUpload) return
        if (fileDao.isKeptOffline(entity.id)) return

        val source = File(localPath)
        if (!source.isFile || source.length() != entity.sizeBytes) return
        if (source.length() <= EAGER_HASH_LIMIT &&
            (contentHash == null || Hashing.sha256(source) != contentHash)
        ) {
            return
        }
        val cleanup = localCopyDeleter.delete(listOf(localPath))
        if (cleanup.deletedCount > 0) fileDao.setLocalPath(entity.id, null)
    }

    /**
     * Verify a sealed copy from its expected stored size alone, so a
     * verification retry after the staging file is gone checks the
     * same copy instead of giving up as UNVERIFIED forever.
     */
    private suspend fun verifySealed(
        document: RemoteDocument,
        source: File,
        plainSize: Long
    ): UploadCheck {
        val storedSize = streamCrypto.storedSize(plainSize)
        val piece = UploadedPiece(document.chatId, document.messageId, 0, plainSize, storedSize)
        return uploadVerifier.verify(source, listOf(piece), encrypted = true)
    }

    private fun piecesOf(parts: List<FilePartEntity>): List<UploadedPiece>? = parts.map { part ->
        UploadedPiece(
            chatId = part.chatId ?: return null,
            messageId = part.messageId ?: return null,
            plainOffset = part.plainOffset,
            plainSize = part.plainSize,
            storedSize = part.storedSize
        )
    }

    /** Delete a remote copy, retrying instead of silently leaving a duplicate. */
    private suspend fun deleteRemoteWithRetry(chatId: Long, messageIds: List<Long>) {
        repeat(3) { attempt ->
            val deleted = runCatching {
                telegramClient.deleteMessages(chatId, messageIds)
            }.onFailure {
                SafeLog.w(TAG, "Could not delete remote copy (attempt ${attempt + 1})", it)
            }.isSuccess
            if (deleted) return
            if (attempt < 2) delay((attempt + 1) * 2_000L)
        }
        SafeLog.w(TAG, "Remote copy could not be deleted after retries: $messageIds")
    }

    private suspend fun checkControl(transferId: String) {
        when (transferDao.byId(transferId)?.state) {
            TransferState.PAUSED -> throw TransferControlException(paused = true)
            TransferState.CANCELLED -> throw TransferControlException(paused = false)
            else -> Unit
        }
    }

    private fun stagingDir(): File =
        File(storagePaths.cacheDir, "staging").apply { mkdirs() }

    companion object {
        private const val TAG = "TransferExecutor"
        private const val EAGER_HASH_LIMIT = 512L * 1024 * 1024
        private const val SPACE_MARGIN_BYTES = 256L * 1024 * 1024
        private const val STALL_TIMEOUT_MS = 180_000L
        private const val STALL_CODE = 408
    }
}
