package com.drdisagree.teledrive.core.telegram

/**
 * RG Drive file categorisation.
 *
 * There are exactly six category topics in the one forum supergroup. Telegram's
 * built-in General topic is not a category and user files are never routed to it.
 * APK/EXE, web/source/data files and anything unknown go to [OTHER_FILES].
 */
object RgFileRouting {
    const val PHOTOS = "Photos"
    const val VIDEOS = "Videos"
    const val AUDIO = "Audio"
    const val DOCUMENTS = "Documents"
    const val ARCHIVES = "Archives"
    const val OTHER_FILES = "Other Files"

    /** The complete, ordered topic list created in a new RG Drive forum group. */
    val TOPICS: List<String> = listOf(
        PHOTOS,
        VIDEOS,
        AUDIO,
        DOCUMENTS,
        ARCHIVES,
        OTHER_FILES
    )

    fun emojiFor(category: String): String = when (canonicalTopicName(category)) {
        PHOTOS -> "🖼️"
        VIDEOS -> "🎬"
        AUDIO -> "🎵"
        DOCUMENTS -> "📄"
        ARCHIVES -> "🗜️"
        else -> "📂"
    }

    /**
     * Returns the exact category topic for a user file.
     *
     * A recognised extension wins over a generic/conflicting MIME type (for
     * example `.docx` is a document even though it is a ZIP container, and
     * `.apk` is Other Files even though it is also a ZIP container). Ambiguous
     * media containers (`.ogg`, `.webm`, `.mp4`) use a specific audio/video
     * MIME type when one is present.
     */
    fun nameFor(fileName: String, mimeType: String): String {
        val ext = extensionOf(fileName)
        val mime = mimeType.substringBefore(';').trim().lowercase()

        if (ext in ambiguousMediaExtensions) {
            when {
                mime.startsWith("video/") -> return VIDEOS
                mime.startsWith("audio/") -> return AUDIO
            }
        }
        // MPEG-TS and TypeScript share .ts; only a video MIME type makes it a video.
        if (ext == "ts" && mime.startsWith("video/")) return VIDEOS

        return when {
            ext in otherExtensions -> OTHER_FILES
            ext in archiveExtensions -> ARCHIVES
            ext in documentExtensions -> DOCUMENTS
            ext in photoExtensions -> PHOTOS
            ext in videoExtensions -> VIDEOS
            ext in audioExtensions -> AUDIO
            mime in otherMimeTypes || mime.startsWith("text/html") ||
                mime.startsWith("text/css") || mime.contains("javascript") ||
                mime.contains("ecmascript") -> OTHER_FILES
            mime in archiveMimeTypes -> ARCHIVES
            mime in documentMimeTypes || mime.startsWith("text/") -> DOCUMENTS
            mime.startsWith("image/") -> PHOTOS
            mime.startsWith("video/") -> VIDEOS
            mime.startsWith("audio/") -> AUDIO
            else -> OTHER_FILES
        }
    }

    /**
     * Maps a stored/requested topic name to one of the six current topics.
     * Legacy category names from the old eight-topic layout are folded into
     * Other Files so an old caller can never recreate those topics.
     */
    fun canonicalTopicName(name: String?): String? {
        val normalized = normalizeTopicName(name ?: return null)
        return TOPICS.firstOrNull { normalizeTopicName(it) == normalized }
            ?: when (normalized) {
                "others", "other", "apk/exe", "apk", "exe", "web files", "web" -> OTHER_FILES
                else -> null
            }
    }

    fun isCategoryTopic(name: String?): Boolean =
        name != null && TOPICS.any { normalizeTopicName(it) == normalizeTopicName(name) }

    /** Trimmed, case-insensitive comparison key used for duplicate detection. */
    fun normalizeTopicName(name: String): String =
        name.trim().replace(Regex("\\s+"), " ").lowercase()

    private fun extensionOf(fileName: String): String {
        val cleanName = fileName.substringBefore('?').substringBefore('#')
            .substringAfterLast('/').substringAfterLast('\\').trim()
        if (!cleanName.contains('.')) return ""
        return cleanName.substringAfterLast('.').trim().lowercase()
    }

    private val ambiguousMediaExtensions = setOf("ogg", "ogv", "webm", "mp4", "m4v", "mkv", "mov")

    private val photoExtensions = setOf(
        "jpg", "jpeg", "png", "webp", "gif", "heic", "heif", "bmp", "svg",
        "tif", "tiff", "avif", "ico", "jfif", "pjpeg", "pjp", "apng",
        "cr2", "cr3", "nef", "arw", "dng", "orf", "rw2", "pef", "srw"
    )

    private val videoExtensions = setOf(
        "mp4", "mkv", "mov", "avi", "webm", "3gp", "3gpp", "m4v", "mpg",
        "mpeg", "mpe", "wmv", "flv", "f4v", "m2ts", "mts", "ogv", "vob",
        "asf", "rm", "rmvb", "divx", "mxf"
    )

    private val audioExtensions = setOf(
        "mp3", "wav", "wave", "ogg", "oga", "opus", "m4a", "flac", "aac",
        "wma", "aiff", "aif", "amr", "awb", "mid", "midi", "caf", "ra",
        "ape", "alac", "dsf", "dff", "mka"
    )

    private val documentExtensions = setOf(
        "pdf", "doc", "docx", "docm", "dot", "dotx", "xls", "xlsx", "xlsm",
        "xlsb", "xlt", "xltx", "csv", "tsv", "ppt", "pptx", "pptm", "pps",
        "ppsx", "pot", "potx", "txt", "text", "rtf", "odt", "ods", "odp",
        "odg", "ott", "ots", "otp", "md", "markdown", "epub", "mobi",
        "azw", "azw3", "tex", "pages", "numbers", "key", "wpd", "log"
    )

    private val archiveExtensions = setOf(
        "zip", "rar", "7z", "tar", "tgz", "gz", "gzip", "bz2", "bzip2",
        "xz", "zst", "zstd", "lz4", "lzma", "cab", "iso", "img", "jar",
        "war", "ear", "sar", "cbz", "cbr", "cb7", "sit", "sitx", "ace",
        "arj", "lzh", "zoo", "arc", "pak", "z"
    )

    /** Installers/executables, web/source/data/font files and app packages. */
    private val otherExtensions = setOf(
        // APK / executable / installer
        "apk", "aab", "apks", "xapk", "ipa", "exe", "msi", "msix", "appx",
        "dmg", "pkg", "deb", "rpm", "appimage", "snap", "flatpak", "bin",
        "run", "sh", "bash", "zsh", "bat", "cmd", "com", "scr", "dll",
        "so", "dylib", "sys", "drv", "ocx", "cpl", "gadget", "vbs", "vbe",
        "js", "jse", "wsf", "wsh", "ps1", "psm1", "reg", "inf", "dex",
        "class", "o", "obj", "lib", "a", "pyc", "pyo", "wasm",
        // Web / source / data / config
        "html", "htm", "xhtml", "shtml", "css", "scss", "sass", "less",
        "mjs", "cjs", "ts", "tsx", "jsx", "vue", "svelte", "php", "asp",
        "aspx", "jsp", "jspx", "erb", "ejs", "hbs", "json", "json5",
        "jsonc", "xml", "xsd", "xsl", "xslt", "yaml", "yml", "toml", "ini",
        "cfg", "conf", "config", "properties", "env", "sql", "db", "sqlite",
        "sqlite3", "mdb", "accdb", "py", "java", "kt", "kts", "gradle",
        "c", "h", "cpp", "cc", "cxx", "hpp", "cs", "go", "rs", "rb", "pl",
        "swift", "m", "mm", "scala", "clj", "hs", "lua", "r", "dart",
        "lock", "map", "pem", "crt", "cer", "der", "key", "keystore",
        // Fonts
        "woff", "woff2", "ttf", "otf", "eot", "fon",
        // Encrypted / split payloads whose original type is not in the name.
        // Callers that know the original file pass its category explicitly.
        "tde", "part"
    )

    private val documentMimeTypes = setOf(
        "application/pdf",
        "application/msword",
        "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
        "application/vnd.openxmlformats-officedocument.wordprocessingml.template",
        "application/vnd.ms-excel",
        "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
        "application/vnd.openxmlformats-officedocument.spreadsheetml.template",
        "application/vnd.ms-powerpoint",
        "application/vnd.openxmlformats-officedocument.presentationml.presentation",
        "application/vnd.openxmlformats-officedocument.presentationml.slideshow",
        "application/vnd.openxmlformats-officedocument.presentationml.template",
        "application/vnd.oasis.opendocument.text",
        "application/vnd.oasis.opendocument.spreadsheet",
        "application/vnd.oasis.opendocument.presentation",
        "application/vnd.oasis.opendocument.graphics",
        "application/rtf",
        "application/epub+zip",
        "application/x-mobipocket-ebook",
        "application/vnd.amazon.ebook",
        "text/plain",
        "text/csv",
        "text/tab-separated-values",
        "text/markdown",
        "text/rtf"
    )

    private val archiveMimeTypes = setOf(
        "application/zip",
        "application/x-zip-compressed",
        "application/vnd.rar",
        "application/x-rar-compressed",
        "application/x-7z-compressed",
        "application/x-tar",
        "application/gzip",
        "application/x-gzip",
        "application/x-bzip2",
        "application/x-xz",
        "application/zstd",
        "application/x-lz4",
        "application/vnd.ms-cab-compressed",
        "application/x-iso9660-image",
        "application/java-archive",
        "application/vnd.comicbook+zip",
        "application/vnd.comicbook-rar"
    )

    private val otherMimeTypes = setOf(
        "application/vnd.android.package-archive",
        "application/x-msdownload",
        "application/x-msi",
        "application/x-apple-diskimage",
        "application/x-debian-package",
        "application/x-rpm",
        "application/x-executable",
        "application/x-mach-binary",
        "application/x-sh",
        "application/x-shellscript",
        "application/octet-stream",
        "application/json",
        "application/xml",
        "text/xml",
        "application/xhtml+xml",
        "font/woff",
        "font/woff2",
        "font/ttf",
        "font/otf",
        "application/font-woff",
        "application/font-woff2",
        "application/x-font-ttf",
        "application/x-font-otf"
    )
}
