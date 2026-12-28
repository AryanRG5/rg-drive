package com.drdisagree.teledrive.core.filter

import com.drdisagree.teledrive.core.files.MimeTypes
import java.io.File

/**
 * RG Drive Smart File Filter: decides, before a file is queued for upload/backup,
 * whether it is a real user file or junk (cache, temp, thumbnails, system markers,
 * app cache, logs, zero-byte files).
 *
 * It only ever *excludes* a file from uploading. It never deletes or modifies the
 * file on the phone.
 *
 * Real files inside app folders are preserved: for example WhatsApp Media images,
 * videos and documents pass, while WhatsApp/GBWhatsApp/Telegram cache folders do not.
 *
 * Type validation uses extension + claimed MIME + magic bytes + size. A file whose
 * contents do not match its claimed type (e.g. a text file renamed to `.pdf`) is
 * either routed as Other Files ([MismatchAction.ROUTE_OTHER]: effective MIME becomes
 * `application/octet-stream` and [Decision.Allow.routingName] gains a `.bin` suffix so
 * extension-based topic routing also lands in Other) or rejected outright
 * ([MismatchAction.REJECT]), per the user's setting.
 */
object SmartFileFilter {

    enum class MismatchAction { ROUTE_OTHER, REJECT }

    enum class Reason(val label: String) {
        CACHE("Cache folder"),
        APP_CACHE("App cache (WhatsApp/Telegram etc.)"),
        TEMP("Temporary / unfinished download"),
        THUMBNAIL("Thumbnail"),
        SYSTEM("System marker file"),
        LOG("Log file"),
        ZERO_BYTE("Zero-byte file"),
        TOO_SMALL("Below minimum size"),
        BLACKLIST("Custom blacklist"),
        TYPE_MISMATCH("Contents do not match file type")
    }

    data class Config(
        val enabled: Boolean = true,
        /** Also apply to files the user picks by hand, not only auto backup. */
        val applyToManualUploads: Boolean = true,
        val excludeCacheDirs: Boolean = true,
        val excludeAppCache: Boolean = true,
        val excludeTempFiles: Boolean = true,
        val excludeThumbnails: Boolean = true,
        val excludeSystemFiles: Boolean = true,
        val excludeLogs: Boolean = true,
        val excludeZeroByte: Boolean = true,
        /** Files smaller than this are excluded; 0 = no minimum. */
        val minFileSizeBytes: Long = 0,
        val validateMagicBytes: Boolean = true,
        val mismatchAction: MismatchAction = MismatchAction.ROUTE_OTHER,
        /**
         * Custom rules, one per entry: `.ext` / `ext` for an extension, a plain file
         * name, a path fragment containing `/`, or a glob with `*`.
         */
        val customBlacklist: Set<String> = emptySet(),
        /** Same syntax as [customBlacklist]; a whitelist match always wins. */
        val customWhitelist: Set<String> = emptySet()
    )

    sealed interface Decision {
        data class Allow(
            val effectiveMime: String,
            /** Name to use only for category/topic routing. */
            val routingName: String,
            val mimeCorrected: Boolean = false,
            val detectedMime: String? = null
        ) : Decision

        data class Exclude(val reason: Reason, val detail: String) : Decision
    }

    /**
     * @param file the local file (its path drives the junk rules, its head bytes the
     *   magic-byte check)
     * @param displayName the name the file will have in the drive (drives the claimed
     *   type); defaults to the local file name
     * @param ownStaging true for files this app itself staged (picked-image copies,
     *   notes, document edits): junk rules are skipped, type validation still runs
     */
    fun evaluate(
        file: File,
        displayName: String = file.name,
        config: Config = Config(),
        ownStaging: Boolean = false
    ): Decision {
        val claimedMime = MimeTypes.fromFileName(displayName)
        if (!config.enabled) return Decision.Allow(claimedMime, displayName)

        val path = file.absolutePath.replace('\\', '/')
        val lowerPath = path.lowercase()
        val segments = lowerPath.split('/').filter { it.isNotEmpty() }
        val name = file.name.lowercase()
        val displayLower = displayName.lowercase()
        val ext = displayLower.substringAfterLast('.', "")
            .takeIf { '.' in displayLower } ?: ""

        val whitelisted = config.customWhitelist.any {
            matchesRule(it, lowerPath, name, ext, segments)
        }
        if (whitelisted) return Decision.Allow(claimedMime, displayName)

        if (!ownStaging) {
            junkReason(file, name, ext, segments, lowerPath, config)?.let { return it }
        }

        if (!config.validateMagicBytes || file.length() == 0L) {
            return Decision.Allow(claimedMime, displayName)
        }
        return validateType(file, displayName, ext, claimedMime, config)
    }

    private fun junkReason(
        file: File,
        name: String,
        ext: String,
        segments: List<String>,
        lowerPath: String,
        config: Config
    ): Decision.Exclude? {
        if (config.customBlacklist.any { matchesRule(it, lowerPath, name, ext, segments) }) {
            return Decision.Exclude(Reason.BLACKLIST, file.name)
        }
        val size = file.length()
        if (size == 0L && config.excludeZeroByte) {
            return Decision.Exclude(Reason.ZERO_BYTE, file.name)
        }
        if (config.minFileSizeBytes > 0 && size in 1 until config.minFileSizeBytes) {
            return Decision.Exclude(Reason.TOO_SMALL, file.name)
        }
        if (config.excludeSystemFiles && name in SYSTEM_NAMES) {
            return Decision.Exclude(Reason.SYSTEM, file.name)
        }
        if (config.excludeThumbnails && (name in THUMBNAIL_NAMES || name.startsWith(".thumbdata"))) {
            return Decision.Exclude(Reason.THUMBNAIL, file.name)
        }
        if (config.excludeTempFiles && (ext in TEMP_EXTENSIONS || name.endsWith("~"))) {
            return Decision.Exclude(Reason.TEMP, file.name)
        }
        if (config.excludeLogs && ext in LOG_EXTENSIONS) {
            return Decision.Exclude(Reason.LOG, file.name)
        }
        if (config.excludeAppCache && isAppCache(name, segments, lowerPath)) {
            return Decision.Exclude(Reason.APP_CACHE, file.absolutePath)
        }
        // Folder-name rules skip the filesystem root segment, so a file that merely
        // lives under /tmp (or C:\Temp) is not junk by location alone.
        val dirSegments = segments.drop(1)
        if (config.excludeThumbnails && dirSegments.any { it in THUMBNAIL_DIRS }) {
            return Decision.Exclude(Reason.THUMBNAIL, file.absolutePath)
        }
        if (config.excludeTempFiles && dirSegments.any { it in TEMP_DIRS }) {
            return Decision.Exclude(Reason.TEMP, file.absolutePath)
        }
        if (config.excludeCacheDirs && dirSegments.any { it in CACHE_DIRS }) {
            return Decision.Exclude(Reason.CACHE, file.absolutePath)
        }
        if (config.excludeSystemFiles && dirSegments.any { it in SYSTEM_DIRS }) {
            return Decision.Exclude(Reason.SYSTEM, file.absolutePath)
        }
        return null
    }

    /**
     * WhatsApp / GBWhatsApp / Telegram cache areas. Deliberately narrow: only cache,
     * thumbnail, temp, database-crypt and sticker-cache locations inside those apps,
     * never their Media folders (real photos/videos/documents/voice notes live there).
     */
    private fun isAppCache(name: String, segments: List<String>, lowerPath: String): Boolean {
        // Encrypted chat-database backups are useless as drive files anywhere.
        if (name.contains(".crypt") || name.startsWith("msgstore")) return true

        val messagingApp = segments.any {
            it == "whatsapp" || it == "gbwhatsapp" || it == "telegram" ||
                it.startsWith("com.whatsapp") || it.startsWith("com.gbwhatsapp") ||
                it.startsWith("org.telegram") || it == "tdata"
        }
        if (messagingApp) {
            val dirSegments = segments.drop(1)
            if (dirSegments.any { it in CACHE_DIRS || it in THUMBNAIL_DIRS || it in TEMP_DIRS }) {
                return true
            }
            if (dirSegments.any { it == ".shared" || it == "databases" }) {
                return true
            }
            // Telegram's own media cache lives directly under Telegram/ in folders
            // like "Telegram Images" only for saved media; the cache is ".cache".
            if (lowerPath.contains("/telegram/.cache/")) return true
        }

        // Generic Android app cache: Android/data/<package>/cache|code_cache.
        // Android/data/<package>/files is left alone: real downloads live there.
        val dataIndex = segments.indexOf("data")
        if (dataIndex > 0 && segments.getOrNull(dataIndex - 1) == "android") {
            val afterPackage = segments.drop(dataIndex + 2)
            if (afterPackage.any { it == "cache" || it == "code_cache" }) return true
        }
        return false
    }

    private fun matchesRule(
        rule: String,
        lowerPath: String,
        name: String,
        ext: String,
        segments: List<String>
    ): Boolean {
        val r = rule.trim().lowercase().replace('\\', '/')
        if (r.isEmpty()) return false
        return when {
            '*' in r -> globMatches(r, lowerPath) || globMatches(r, name)
            '/' in r -> lowerPath.contains(r.trim('/'))
            r.startsWith(".") && r.count { it == '.' } == 1 -> ext == r.removePrefix(".")
            '.' in r -> name == r
            // A plain word matches an extension, a file name, or a folder name.
            else -> ext == r || name == r || r in segments
        }
    }

    private fun globMatches(glob: String, value: String): Boolean {
        val regex = buildString {
            var i = 0
            while (i < glob.length) {
                when (val c = glob[i]) {
                    '*' -> {
                        if (i + 1 < glob.length && glob[i + 1] == '*') {
                            append(".*"); i++
                        } else {
                            append("[^/]*")
                        }
                    }
                    '?' -> append("[^/]")
                    else -> append(Regex.escape(c.toString()))
                }
                i++
            }
        }
        return Regex(regex).matches(value)
    }

    // ---- Magic-byte type validation ----

    private fun validateType(
        file: File,
        displayName: String,
        ext: String,
        claimedMime: String,
        config: Config
    ): Decision {
        val head = readHead(file) ?: return Decision.Allow(claimedMime, displayName)
        val detected = detectMime(head)
        val claimedFamily = FAMILY_BY_EXTENSION[ext]

        // No recognised claimed type: trust the contents when we can detect them
        // (e.g. a picked image staged without an extension).
        if (claimedFamily == null) {
            return if (detected != null && claimedMime == MimeTypes.GENERIC) {
                Decision.Allow(detected, displayName, mimeCorrected = true, detectedMime = detected)
            } else {
                Decision.Allow(claimedMime, displayName, detectedMime = detected)
            }
        }

        val matches = when {
            detected != null -> detected in claimedFamily
            // Nothing recognised: only a problem when the head is plainly text but a
            // binary format was claimed (the classic renamed-text-file fake), or the
            // claimed format has a mandatory signature that is absent.
            claimedFamily == TEXT_FAMILY -> looksLikeText(head)
            ext in MANDATORY_SIGNATURE_EXTENSIONS -> false
            else -> true
        }
        if (matches) return Decision.Allow(claimedMime, displayName, detectedMime = detected)

        return when (config.mismatchAction) {
            MismatchAction.REJECT -> Decision.Exclude(
                Reason.TYPE_MISMATCH,
                "$displayName claims .$ext but contents look like ${detected ?: "text/unknown"}"
            )
            MismatchAction.ROUTE_OTHER -> Decision.Allow(
                effectiveMime = MimeTypes.GENERIC,
                routingName = "$displayName.bin",
                mimeCorrected = true,
                detectedMime = detected
            )
        }
    }

    private fun readHead(file: File): ByteArray? = runCatching {
        file.inputStream().use { input ->
            val buffer = ByteArray(HEAD_BYTES)
            var read = 0
            while (read < HEAD_BYTES) {
                val n = input.read(buffer, read, HEAD_BYTES - read)
                if (n <= 0) break
                read += n
            }
            buffer.copyOf(read)
        }
    }.getOrNull()?.takeIf { it.isNotEmpty() }

    private fun looksLikeText(head: ByteArray): Boolean {
        val sample = head.take(512)
        if (sample.any { it == 0.toByte() }) return false
        val printable = sample.count {
            val v = it.toInt() and 0xFF
            v in 9..13 || v in 32..126 || v >= 128
        }
        return printable >= sample.size * 95 / 100
    }

    /** Detected MIME from magic bytes, or null when no known signature matches. */
    fun detectMime(head: ByteArray): String? {
        fun startsWith(vararg bytes: Int): Boolean =
            head.size >= bytes.size && bytes.indices.all { (head[it].toInt() and 0xFF) == bytes[it] }

        fun asciiAt(offset: Int, text: String): Boolean =
            head.size >= offset + text.length &&
                text.indices.all { head[offset + it] == text[it].code.toByte() }

        return when {
            asciiAt(0, "%PDF-") -> "application/pdf"
            startsWith(0xFF, 0xD8, 0xFF) -> "image/jpeg"
            startsWith(0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A) -> "image/png"
            asciiAt(0, "GIF87a") || asciiAt(0, "GIF89a") -> "image/gif"
            asciiAt(0, "RIFF") && asciiAt(8, "WEBP") -> "image/webp"
            asciiAt(0, "RIFF") && asciiAt(8, "WAVE") -> "audio/wav"
            asciiAt(0, "RIFF") && asciiAt(8, "AVI ") -> "video/x-msvideo"
            startsWith(0x42, 0x4D) -> "image/bmp"
            startsWith(0x49, 0x49, 0x2A, 0x00) || startsWith(0x4D, 0x4D, 0x00, 0x2A) ->
                "image/tiff"
            asciiAt(4, "ftyp") -> {
                val brand = if (head.size >= 12) {
                    String(head, 8, 4, Charsets.US_ASCII).lowercase()
                } else {
                    ""
                }
                when {
                    brand.startsWith("heic") || brand.startsWith("heix") ||
                        brand.startsWith("mif") || brand.startsWith("heim") -> "image/heic"
                    brand.startsWith("m4a") || brand.startsWith("m4b") -> "audio/mp4"
                    brand.startsWith("qt") -> "video/quicktime"
                    else -> "video/mp4"
                }
            }
            startsWith(0x1A, 0x45, 0xDF, 0xA3) -> "video/x-matroska"
            asciiAt(0, "ID3") || startsWith(0xFF, 0xFB) || startsWith(0xFF, 0xF3) ||
                startsWith(0xFF, 0xF2) -> "audio/mpeg"
            asciiAt(0, "fLaC") -> "audio/flac"
            asciiAt(0, "OggS") -> "audio/ogg"
            asciiAt(0, "#!AMR") -> "audio/amr"
            startsWith(0x50, 0x4B, 0x03, 0x04) || startsWith(0x50, 0x4B, 0x05, 0x06) ||
                startsWith(0x50, 0x4B, 0x07, 0x08) -> "application/zip"
            asciiAt(0, "Rar!") -> "application/vnd.rar"
            startsWith(0x37, 0x7A, 0xBC, 0xAF, 0x27, 0x1C) -> "application/x-7z-compressed"
            startsWith(0x1F, 0x8B) -> "application/gzip"
            asciiAt(0, "SQLite format 3") -> "application/vnd.sqlite3"
            startsWith(0x7F, 0x45, 0x4C, 0x46) -> "application/x-executable"
            startsWith(0xD0, 0xCF, 0x11, 0xE0) -> "application/msword"
            else -> null
        }
    }

    private const val HEAD_BYTES = 1024

    private val SYSTEM_NAMES = setOf(
        ".nomedia", ".ds_store", "thumbs.db", "desktop.ini", ".directory",
        ".trash", "ehthumbs.db", ".spotlight-v100", ".fseventsd"
    )
    private val THUMBNAIL_NAMES = setOf("thumbs.db", "ehthumbs.db", ".thumbdata")
    private val TEMP_EXTENSIONS = setOf(
        "tmp", "temp", "part", "crdownload", "download", "partial", "cache",
        "opdownload", "filepart", "!ut", "bc!", "aria2"
    )
    private val LOG_EXTENSIONS = setOf("log", "logs", "trace", "dump", "crash")
    private val CACHE_DIRS = setOf("cache", ".cache", "code_cache", "app_cache", ".cach")
    private val THUMBNAIL_DIRS = setOf(".thumbnails", "thumbnails", "thumb", ".thumb")
    private val TEMP_DIRS = setOf("tmp", "temp", ".tmp", ".temp")
    private val SYSTEM_DIRS = setOf(".trash", ".git", "__macosx", "system volume information")

    private val TEXT_FAMILY = setOf("text/plain")
    private val ZIP_FAMILY = setOf("application/zip")
    private val FTYP_VIDEO = setOf("video/mp4", "video/quicktime", "audio/mp4")

    /** Claimed extension -> detected MIMEs that are consistent with it. */
    private val FAMILY_BY_EXTENSION: Map<String, Set<String>> = buildMap {
        put("pdf", setOf("application/pdf"))
        put("jpg", setOf("image/jpeg")); put("jpeg", setOf("image/jpeg"))
        put("jfif", setOf("image/jpeg"))
        put("png", setOf("image/png"))
        put("gif", setOf("image/gif"))
        put("webp", setOf("image/webp"))
        put("bmp", setOf("image/bmp"))
        put("tif", setOf("image/tiff")); put("tiff", setOf("image/tiff"))
        put("heic", setOf("image/heic")); put("heif", setOf("image/heic"))
        put("mp4", FTYP_VIDEO); put("m4v", FTYP_VIDEO); put("mov", FTYP_VIDEO)
        put("3gp", FTYP_VIDEO); put("3gpp", FTYP_VIDEO)
        put("m4a", setOf("audio/mp4", "video/mp4")); put("m4b", setOf("audio/mp4", "video/mp4"))
        put("mkv", setOf("video/x-matroska")); put("mka", setOf("video/x-matroska"))
        put("webm", setOf("video/x-matroska"))
        put("avi", setOf("video/x-msvideo"))
        put("mp3", setOf("audio/mpeg"))
        put("flac", setOf("audio/flac"))
        put("ogg", setOf("audio/ogg")); put("oga", setOf("audio/ogg"))
        put("opus", setOf("audio/ogg"))
        put("wav", setOf("audio/wav")); put("wave", setOf("audio/wav"))
        put("amr", setOf("audio/amr"))
        listOf(
            "zip", "apk", "aab", "jar", "war", "ear", "docx", "xlsx", "pptx",
            "odt", "ods", "odp", "epub", "cbz", "xapk", "apks"
        ).forEach { put(it, ZIP_FAMILY) }
        put("rar", setOf("application/vnd.rar")); put("cbr", setOf("application/vnd.rar"))
        put("7z", setOf("application/x-7z-compressed"))
        put("gz", setOf("application/gzip")); put("tgz", setOf("application/gzip"))
        put("doc", setOf("application/msword"))
        put("xls", setOf("application/msword"))
        put("ppt", setOf("application/msword"))
        put("db", setOf("application/vnd.sqlite3"))
        put("sqlite", setOf("application/vnd.sqlite3"))
        put("sqlite3", setOf("application/vnd.sqlite3"))
        listOf(
            "txt", "text", "md", "markdown", "csv", "tsv", "json", "xml", "html",
            "htm", "css", "js", "log", "ini", "cfg", "conf", "yml", "yaml", "toml",
            "srt", "vtt", "svg", "rtf"
        ).forEach { put(it, TEXT_FAMILY) }
    }

    /**
     * Extensions whose format must start with a known signature; absence of that
     * signature means the file is not what its name claims.
     */
    private val MANDATORY_SIGNATURE_EXTENSIONS = setOf(
        "pdf", "jpg", "jpeg", "png", "gif", "webp", "bmp", "heic", "heif",
        "zip", "apk", "docx", "xlsx", "pptx", "rar", "7z", "gz", "flac", "mp3"
    )
}
