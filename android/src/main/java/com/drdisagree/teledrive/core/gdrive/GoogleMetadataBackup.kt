package com.drdisagree.teledrive.core.gdrive

import android.content.Context
import androidx.room.execSQL
import androidx.room.immediateTransaction
import androidx.room.useWriterConnection
import com.drdisagree.teledrive.core.filter.SmartFileFilter
import com.drdisagree.teledrive.core.filter.SmartFilterStore
import com.drdisagree.teledrive.data.local.database.TeleDriveDatabase
import com.drdisagree.teledrive.domain.model.AppLanguage
import com.drdisagree.teledrive.domain.model.FileSortField
import com.drdisagree.teledrive.domain.model.SortDirection
import com.drdisagree.teledrive.domain.model.ViewMode
import com.drdisagree.teledrive.domain.model.UserPreferences
import com.drdisagree.teledrive.domain.repository.SettingsRepository
import java.io.File
import java.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put

/**
 * RG Drive cloud metadata backup to the user's Google Drive, reusing the existing
 * [GDriveAuth] sign-in (the user's own OAuth credential, entered in the Google Drive
 * tab) and [GDriveApi].
 *
 * The backup is a single JSON file, `rg-drive-metadata.json`, inside a visible
 * `RG Drive` folder in Drive. The hidden appDataFolder is NOT used: the existing
 * OAuth scope is `drive` only, and appData needs the separate `drive.appdata` scope,
 * which would force every user to sign in again. If that is ever wanted, add the
 * scope in [GDriveAuth.SCOPE], ask the user to sign in again, and switch the folder
 * lookup here to `appDataFolder`.
 *
 * Contents: database records for drives/groups (storage_channels, incl. backup
 * folders), folders, files (incl. favorites, chat/message IDs and recent-file
 * metadata), exclusions and backup records; app settings (theme, backup schedule,
 * etc.) and the Smart File Filter configuration. Topic IDs are not stored in the
 * database (topics are resolved by name at upload time), so there are none to back
 * up. Secrets are never included: no Telegram credentials, no Google tokens, no app
 * PIN hash, no encryption keys, no proxy credentials.
 *
 * Restore merges by primary key (INSERT OR REPLACE); it does not delete local rows
 * that are absent from the backup.
 */
class GoogleMetadataBackup(
    private val context: Context,
    private val auth: GDriveAuth,
    private val api: GDriveApi,
    private val database: TeleDriveDatabase,
    private val settingsRepository: SettingsRepository,
    private val smartFilterStore: SmartFilterStore
) {

    sealed interface State {
        data object Idle : State
        data class Working(val phase: String, val fraction: Float? = null) : State
        data class Done(val message: String, val atMs: Long) : State
        data class Failed(val message: String) : State
    }

    data class Summary(
        val files: Int,
        val folders: Int,
        val drives: Int,
        val bytes: Long,
        val atMs: Long
    )

    private val json = Json { ignoreUnknownKeys = true }
    private val stateFile = File(context.filesDir, "gdrive/metadata-state.txt")
    private val _state = MutableStateFlow<State>(State.Idle)
    val state: StateFlow<State> = _state.asStateFlow()

    val lastBackupAtMs: Long get() = readStateValue("backup")
    val lastRestoreAtMs: Long get() = readStateValue("restore")

    suspend fun backup(): Result<Summary> = runOperation("Backing up metadata") {
        checkSignedIn()
        _state.value = State.Working("Collecting database records and settings")
        val payload = buildPayload()
        val bytes = json.encodeToString(JsonObject.serializer(), payload).toByteArray()
        val temp = File(context.cacheDir, FILE_NAME).apply {
            parentFile?.mkdirs()
            writeBytes(bytes)
        }
        try {
            _state.value = State.Working("Finding RG Drive folder in Google Drive")
            val folder = findOrCreateFolder()
            val existing = api.list(folder.id).firstOrNull { it.name == FILE_NAME && !it.isFolder }
            _state.value = State.Working("Uploading metadata to Google Drive", 0f)
            api.upload(
                file = temp,
                name = FILE_NAME,
                parentId = folder.id,
                replaceId = existing?.id,
                mime = "application/json",
                onProgress = { sent, total ->
                    _state.value = State.Working(
                        "Uploading metadata to Google Drive",
                        if (total > 0) sent.toFloat() / total else null
                    )
                }
            )
        } finally {
            temp.delete()
        }
        val counts = payload["counts"]?.jsonObject
        Summary(
            files = counts?.get("files")?.jsonPrimitive?.contentOrNull?.toIntOrNull() ?: 0,
            folders = counts?.get("folders")?.jsonPrimitive?.contentOrNull?.toIntOrNull() ?: 0,
            drives = counts?.get("storage_channels")?.jsonPrimitive?.contentOrNull
                ?.toIntOrNull() ?: 0,
            bytes = bytes.size.toLong(),
            atMs = System.currentTimeMillis()
        ).also { writeStateValue("backup", it.atMs) }
    }

    suspend fun restore(): Result<Summary> = runOperation("Restoring metadata") {
        checkSignedIn()
        _state.value = State.Working("Finding metadata backup in Google Drive")
        val folder = findFolder() ?: throw GDriveException(
            404,
            "No \"$FOLDER_NAME\" folder found in Google Drive. Back up first, " +
                    "or check you signed in with the same Google account."
        )
        val item = api.list(folder.id).firstOrNull { it.name == FILE_NAME && !it.isFolder }
            ?: throw GDriveException(
                404,
                "No $FILE_NAME found in the \"$FOLDER_NAME\" folder in Google Drive."
            )
        val temp = File(context.cacheDir, "rg-drive-metadata-restore.json")
        try {
            _state.value = State.Working("Downloading metadata from Google Drive")
            api.download(item.id, temp)
            _state.value = State.Working("Applying records and settings")
            val payload = json.parseToJsonElement(temp.readText()).jsonObject
            applyPayload(payload)
            val counts = payload["counts"]?.jsonObject
            Summary(
                files = counts?.get("files")?.jsonPrimitive?.contentOrNull?.toIntOrNull() ?: 0,
                folders = counts?.get("folders")?.jsonPrimitive?.contentOrNull
                    ?.toIntOrNull() ?: 0,
                drives = counts?.get("storage_channels")?.jsonPrimitive?.contentOrNull
                    ?.toIntOrNull() ?: 0,
                bytes = temp.length(),
                atMs = System.currentTimeMillis()
            ).also { writeStateValue("restore", it.atMs) }
        } finally {
            temp.delete()
        }
    }

    private suspend fun runOperation(
        label: String,
        block: suspend () -> Summary
    ): Result<Summary> = withContext(Dispatchers.IO) {
        if (_state.value is State.Working) {
            return@withContext Result.failure(
                IllegalStateException("Another metadata backup/restore is already running.")
            )
        }
        _state.value = State.Working(label)
        runCatching { block() }
            .onSuccess { summary ->
                _state.value = State.Done(
                    "$label finished: ${summary.files} files, ${summary.folders} folders, " +
                            "${summary.drives} drives (${summary.bytes} bytes).",
                    summary.atMs
                )
            }
            .onFailure { error ->
                _state.value = State.Failed(
                    error.message?.takeIf { it.isNotBlank() }
                        ?: "$label failed. Check the connection and Google sign-in, then retry."
                )
            }
    }

    fun dismissState() {
        if (_state.value !is State.Working) _state.value = State.Idle
    }

    private fun checkSignedIn() {
        val account = auth.account.value
        if (!account.hasCredential) {
            throw GDriveException(
                401,
                "Google credential is not set up yet. Open the Google Drive tab, " +
                        "enter your OAuth Client ID and secret, then sign in."
            )
        }
        if (!account.signedIn) {
            throw GDriveException(
                401,
                "Not signed in to Google. Sign in above, then retry."
            )
        }
    }

    private fun findFolder(): GDriveItem? =
        api.search(FOLDER_NAME).firstOrNull { it.isFolder && it.name == FOLDER_NAME }

    private fun findOrCreateFolder(): GDriveItem =
        findFolder() ?: api.createFolder("root", FOLDER_NAME)

    // ---- Payload ----

    private suspend fun buildPayload(): JsonObject {
        val tables = dumpTables()
        val prefs = settingsRepository.preferences.first()
        val filter = smartFilterStore.currentConfig()
        return buildJsonObject {
            put("format", FORMAT)
            put("version", FORMAT_VERSION)
            put("createdAtMs", System.currentTimeMillis())
            put("googleAccount", auth.account.value.email ?: "")
            put("counts", buildJsonObject {
                tables.forEach { (table, rows) -> put(table, rows.size) }
            })
            put("tables", buildJsonObject {
                tables.forEach { (table, rows) -> put(table, rows) }
            })
            put("settings", settingsToJson(prefs))
            put("smartFilter", filterToJson(filter))
        }
    }

    private suspend fun applyPayload(payload: JsonObject) {
        require(payload["format"]?.jsonPrimitive?.contentOrNull == FORMAT) {
            "This file is not an RG Drive metadata backup."
        }
        val version = payload["version"]?.jsonPrimitive?.longOrNull ?: 0
        require(version in 1..FORMAT_VERSION) {
            "Metadata backup version $version is not supported by this app version."
        }
        payload["tables"]?.jsonObject?.let { restoreTables(it) }
        payload["settings"]?.jsonObject?.let { settings ->
            settingsRepository.update { current -> settingsFromJson(settings, current) }
        }
        payload["smartFilter"]?.jsonObject?.let { filter ->
            smartFilterStore.updateConfig { current -> filterFromJson(filter, current) }
        }
    }

    private suspend fun dumpTables(): Map<String, JsonArray> {
        val result = linkedMapOf<String, JsonArray>()
        database.useWriterConnection { connection ->
            for (table in TABLES) {
                val rows = connection.usePrepared("SELECT * FROM `$table`") { statement ->
                    buildJsonArray {
                        while (statement.step()) {
                            add(buildJsonObject {
                                for (i in 0 until statement.getColumnCount()) {
                                    val column = statement.getColumnName(i)
                                    when {
                                        statement.isNull(i) -> put(column, JsonNull)
                                        statement.getColumnType(i) == SQLITE_INTEGER ->
                                            put(column, statement.getLong(i))
                                        statement.getColumnType(i) == SQLITE_FLOAT ->
                                            put(column, statement.getDouble(i))
                                        statement.getColumnType(i) == SQLITE_BLOB ->
                                            put(
                                                column,
                                                BLOB_PREFIX + Base64.getEncoder()
                                                    .encodeToString(statement.getBlob(i))
                                            )
                                        else -> put(column, statement.getText(i))
                                    }
                                }
                            })
                        }
                    }
                }
                result[table] = rows
            }
        }
        return result
    }

    private suspend fun restoreTables(tables: JsonObject) {
        database.useWriterConnection { connection ->
            connection.immediateTransaction {
                execSQL("PRAGMA defer_foreign_keys = TRUE")
                for (table in TABLES) {
                    val rows = tables[table]?.jsonArray ?: continue
                    if (rows.isEmpty()) continue
                    val columns = usePrepared("PRAGMA table_info(`$table`)") { statement ->
                        buildSet {
                            while (statement.step()) add(statement.getText(1))
                        }
                    }
                    for (rowElement in rows) {
                        val row = rowElement.jsonObject
                        val present = row.keys.filter { it in columns }
                        if (present.isEmpty()) continue
                        val sql = "INSERT OR REPLACE INTO `$table` (" +
                            present.joinToString(",") { "`$it`" } + ") VALUES (" +
                            present.joinToString(",") { "?" } + ")"
                        usePrepared(sql) { statement ->
                            present.forEachIndexed { index, column ->
                                bindValue(statement, index + 1, row[column])
                            }
                            statement.step()
                        }
                    }
                }
            }
        }
    }

    private fun bindValue(
        statement: androidx.sqlite.SQLiteStatement,
        index: Int,
        value: JsonElement?
    ) {
        when {
            value == null || value is JsonNull -> statement.bindNull(index)
            value is JsonPrimitive && value.isString -> {
                val text = value.content
                if (text.startsWith(BLOB_PREFIX)) {
                    statement.bindBlob(
                        index,
                        Base64.getDecoder().decode(text.removePrefix(BLOB_PREFIX))
                    )
                } else {
                    statement.bindText(index, text)
                }
            }
            value is JsonPrimitive && value.booleanOrNull != null ->
                statement.bindLong(index, if (value.booleanOrNull == true) 1 else 0)
            value is JsonPrimitive && value.longOrNull != null ->
                statement.bindLong(index, value.longOrNull!!)
            value is JsonPrimitive && value.doubleOrNull != null ->
                statement.bindDouble(index, value.doubleOrNull!!)
            else -> statement.bindText(index, value.toString())
        }
    }

    // ---- Settings snapshot (no secrets, no keys, no PIN) ----

    private fun settingsToJson(p: UserPreferences): JsonObject = buildJsonObject {
        p.storageChatId?.let { put("storageChatId", it) }
        put("autoBackupEnabled", p.autoBackupEnabled)
        put("instantBackupEnabled", p.instantBackupEnabled)
        put("backupWifiOnly", p.backupWifiOnly)
        put("keepFolderStructure", p.keepFolderStructure)
        put("backupChargingOnly", p.backupChargingOnly)
        put("backupIntervalHours", p.backupIntervalHours)
        put("backupScheduleEnabled", p.backupScheduleEnabled)
        put("backupWindowStartMinutes", p.backupWindowStartMinutes)
        put("backupWindowEndMinutes", p.backupWindowEndMinutes)
        put("backupMaxFileSizeMb", p.backupMaxFileSizeMb)
        put("maxCacheSizeMb", p.maxCacheSizeMb)
        put("trashAutoClearDays", p.trashAutoClearDays)
        put("appLockEnabled", p.appLockEnabled)
        put("blockScreenCapture", p.blockScreenCapture)
        put("autoLockTimeoutMinutes", p.autoLockTimeoutMinutes)
        put("deleteAfterUpload", p.deleteAfterUpload)
        put("theme", p.theme.name)
        put("language", p.language.code)
        put("viewMode", p.viewMode.name)
        put("gridSize", p.gridSize)
        put("galleryGridSize", p.galleryGridSize)
        put("galleryVideoViewMode", p.galleryVideoViewMode.name)
        put("diskTelegramActive", p.diskTelegramActive)
        put("diskDriveActive", p.diskDriveActive)
        put("extraActiveChats", buildJsonArray { p.extraActiveChats.forEach { add(JsonPrimitive(it)) } })
        put("albumGridSize", p.albumGridSize)
        put("showRecentFiles", p.showRecentFiles)
        put("linkPreviews", p.linkPreviews)
        put("textPreviewScale", p.textPreviewScale.toDouble())
        put("sortField", p.sortField.name)
        put("sortDirection", p.sortDirection.name)
        put("gallerySortField", p.gallerySortField.name)
        put("gallerySortDirection", p.gallerySortDirection.name)
        put("backgroundPlayback", p.backgroundPlayback)
        put("streamBeforeDownload", p.streamBeforeDownload)
        put("preferredAudioLanguage", p.preferredAudioLanguage)
        put("preferredSubtitleLanguage", p.preferredSubtitleLanguage)
        put("backupNotifications", p.backupNotifications)
        put("failureNotifications", p.failureNotifications)
        put("transferConcurrency", p.transferConcurrency)
        put("transferRetryCount", p.transferRetryCount)
        put("allowMeteredTransfers", p.allowMeteredTransfers)
        put("offlineRefreshOnMetered", p.offlineRefreshOnMetered)
        put("updateCheckEnabled", p.updateCheckEnabled)
        put("autoDownloadUpdates", p.autoDownloadUpdates)
        p.downloadDirectory?.let { put("downloadDirectory", it) }
    }

    private fun settingsFromJson(s: JsonObject, current: UserPreferences): UserPreferences {
        fun bool(key: String, fallback: Boolean) =
            s[key]?.jsonPrimitive?.booleanOrNull ?: fallback
        fun int(key: String, fallback: Int) =
            s[key]?.jsonPrimitive?.longOrNull?.toInt() ?: fallback
        fun text(key: String, fallback: String) =
            s[key]?.jsonPrimitive?.contentOrNull ?: fallback
        fun <T : Enum<T>> enum(key: String, fallback: T, values: Array<T>): T =
            s[key]?.jsonPrimitive?.contentOrNull
                ?.let { name -> values.firstOrNull { it.name == name } } ?: fallback

        return current.copy(
            storageChatId = s["storageChatId"]?.jsonPrimitive?.longOrNull
                ?: current.storageChatId,
            autoBackupEnabled = bool("autoBackupEnabled", current.autoBackupEnabled),
            instantBackupEnabled = bool("instantBackupEnabled", current.instantBackupEnabled),
            backupWifiOnly = bool("backupWifiOnly", current.backupWifiOnly),
            keepFolderStructure = bool("keepFolderStructure", current.keepFolderStructure),
            backupChargingOnly = bool("backupChargingOnly", current.backupChargingOnly),
            backupIntervalHours = int("backupIntervalHours", current.backupIntervalHours),
            backupScheduleEnabled = bool("backupScheduleEnabled", current.backupScheduleEnabled),
            backupWindowStartMinutes = int(
                "backupWindowStartMinutes", current.backupWindowStartMinutes
            ),
            backupWindowEndMinutes = int(
                "backupWindowEndMinutes", current.backupWindowEndMinutes
            ),
            backupMaxFileSizeMb = int("backupMaxFileSizeMb", current.backupMaxFileSizeMb),
            maxCacheSizeMb = int("maxCacheSizeMb", current.maxCacheSizeMb),
            trashAutoClearDays = int("trashAutoClearDays", current.trashAutoClearDays),
            appLockEnabled = bool("appLockEnabled", current.appLockEnabled),
            blockScreenCapture = bool("blockScreenCapture", current.blockScreenCapture),
            autoLockTimeoutMinutes = int(
                "autoLockTimeoutMinutes", current.autoLockTimeoutMinutes
            ),
            deleteAfterUpload = bool("deleteAfterUpload", current.deleteAfterUpload),
            theme = enum("theme", current.theme, com.drdisagree.teledrive.domain.model.AppTheme.entries.toTypedArray()),
            language = AppLanguage.fromCode(text("language", current.language.code)),
            viewMode = enum("viewMode", current.viewMode, ViewMode.entries.toTypedArray()),
            gridSize = int("gridSize", current.gridSize),
            galleryGridSize = int("galleryGridSize", current.galleryGridSize),
            galleryVideoViewMode = enum("galleryVideoViewMode", current.galleryVideoViewMode, ViewMode.entries.toTypedArray()),
            diskTelegramActive = bool("diskTelegramActive", current.diskTelegramActive),
            diskDriveActive = bool("diskDriveActive", current.diskDriveActive),
            extraActiveChats = s["extraActiveChats"]?.jsonArray
                ?.mapNotNull { it.jsonPrimitive.longOrNull }?.toSet()
                ?: current.extraActiveChats,
            albumGridSize = int("albumGridSize", current.albumGridSize),
            showRecentFiles = bool("showRecentFiles", current.showRecentFiles),
            linkPreviews = bool("linkPreviews", current.linkPreviews),
            textPreviewScale = s["textPreviewScale"]?.jsonPrimitive?.doubleOrNull
                ?.toFloat() ?: current.textPreviewScale,
            sortField = enum("sortField", current.sortField, FileSortField.entries.toTypedArray()),
            sortDirection = enum("sortDirection", current.sortDirection, SortDirection.entries.toTypedArray()),
            gallerySortField = enum("gallerySortField", current.gallerySortField, FileSortField.entries.toTypedArray()),
            gallerySortDirection = enum("gallerySortDirection", current.gallerySortDirection, SortDirection.entries.toTypedArray()),
            backgroundPlayback = bool("backgroundPlayback", current.backgroundPlayback),
            streamBeforeDownload = bool("streamBeforeDownload", current.streamBeforeDownload),
            preferredAudioLanguage = text(
                "preferredAudioLanguage", current.preferredAudioLanguage
            ),
            preferredSubtitleLanguage = text(
                "preferredSubtitleLanguage", current.preferredSubtitleLanguage
            ),
            backupNotifications = bool("backupNotifications", current.backupNotifications),
            failureNotifications = bool("failureNotifications", current.failureNotifications),
            transferConcurrency = int("transferConcurrency", current.transferConcurrency),
            transferRetryCount = int("transferRetryCount", current.transferRetryCount),
            allowMeteredTransfers = bool(
                "allowMeteredTransfers", current.allowMeteredTransfers
            ),
            offlineRefreshOnMetered = bool(
                "offlineRefreshOnMetered", current.offlineRefreshOnMetered
            ),
            updateCheckEnabled = bool("updateCheckEnabled", current.updateCheckEnabled),
            autoDownloadUpdates = bool("autoDownloadUpdates", current.autoDownloadUpdates),
            downloadDirectory = s["downloadDirectory"]?.jsonPrimitive?.contentOrNull
                ?: current.downloadDirectory
        )
    }

    private fun filterToJson(c: SmartFileFilter.Config): JsonObject = buildJsonObject {
        put("enabled", c.enabled)
        put("applyToManualUploads", c.applyToManualUploads)
        put("excludeCacheDirs", c.excludeCacheDirs)
        put("excludeAppCache", c.excludeAppCache)
        put("excludeTempFiles", c.excludeTempFiles)
        put("excludeThumbnails", c.excludeThumbnails)
        put("excludeSystemFiles", c.excludeSystemFiles)
        put("excludeLogs", c.excludeLogs)
        put("excludeZeroByte", c.excludeZeroByte)
        put("minFileSizeBytes", c.minFileSizeBytes)
        put("validateMagicBytes", c.validateMagicBytes)
        put("mismatchAction", c.mismatchAction.name)
        put("customBlacklist", buildJsonArray { c.customBlacklist.forEach { add(JsonPrimitive(it)) } })
        put("customWhitelist", buildJsonArray { c.customWhitelist.forEach { add(JsonPrimitive(it)) } })
    }

    private fun filterFromJson(
        s: JsonObject,
        current: SmartFileFilter.Config
    ): SmartFileFilter.Config {
        fun bool(key: String, fallback: Boolean) =
            s[key]?.jsonPrimitive?.booleanOrNull ?: fallback
        fun strings(key: String, fallback: Set<String>) =
            s[key]?.jsonArray?.mapNotNull { it.jsonPrimitive.contentOrNull }?.toSet()
                ?: fallback
        return current.copy(
            enabled = bool("enabled", current.enabled),
            applyToManualUploads = bool("applyToManualUploads", current.applyToManualUploads),
            excludeCacheDirs = bool("excludeCacheDirs", current.excludeCacheDirs),
            excludeAppCache = bool("excludeAppCache", current.excludeAppCache),
            excludeTempFiles = bool("excludeTempFiles", current.excludeTempFiles),
            excludeThumbnails = bool("excludeThumbnails", current.excludeThumbnails),
            excludeSystemFiles = bool("excludeSystemFiles", current.excludeSystemFiles),
            excludeLogs = bool("excludeLogs", current.excludeLogs),
            excludeZeroByte = bool("excludeZeroByte", current.excludeZeroByte),
            minFileSizeBytes = s["minFileSizeBytes"]?.jsonPrimitive?.longOrNull
                ?: current.minFileSizeBytes,
            validateMagicBytes = bool("validateMagicBytes", current.validateMagicBytes),
            mismatchAction = s["mismatchAction"]?.jsonPrimitive?.contentOrNull
                ?.let {
                    runCatching { SmartFileFilter.MismatchAction.valueOf(it) }.getOrNull()
                } ?: current.mismatchAction,
            customBlacklist = strings("customBlacklist", current.customBlacklist),
            customWhitelist = strings("customWhitelist", current.customWhitelist)
        )
    }

    // ---- Last backup/restore timestamps (local only) ----

    private fun readStateValue(key: String): Long = runCatching {
        stateFile.readLines()
            .firstOrNull { it.startsWith("$key=") }
            ?.substringAfter('=')?.toLongOrNull() ?: 0
    }.getOrDefault(0)

    private fun writeStateValue(key: String, value: Long) {
        runCatching {
            stateFile.parentFile?.mkdirs()
            val lines = if (stateFile.exists()) {
                stateFile.readLines().filterNot { it.startsWith("$key=") }
            } else {
                emptyList()
            }
            stateFile.writeText((lines + "$key=$value").joinToString("\n"))
        }
    }

    companion object {
        const val FOLDER_NAME = "RG Drive"
        const val FILE_NAME = "rg-drive-metadata.json"
        private const val FORMAT = "rg-drive-metadata"
        private const val FORMAT_VERSION = 1
        private const val BLOB_PREFIX = "blob64:"
        private const val SQLITE_INTEGER = 1
        private const val SQLITE_FLOAT = 2
        private const val SQLITE_BLOB = 4

        /** Allowlisted tables, in restore order (parents before files). */
        private val TABLES = listOf(
            "storage_channels",
            "folders",
            "files",
            "exclusions",
            "backup_records"
        )
    }
}
