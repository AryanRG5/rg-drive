package com.drdisagree.teledrive.core.telegram

/** RG Drive: har category ek Telegram topic hai; file type se category banti hai. */
object DriveCategories {
    val ALL = listOf(
        "Photos", "Videos", "Documents", "Audio",
        "APK/EXE", "Archives", "Web Files", "Others"
    )

    fun emojiFor(category: String): String = when (category) {
        "Photos" -> "🖼️"
        "Videos" -> "🎬"
        "Documents" -> "📄"
        "Audio" -> "🎵"
        "APK/EXE" -> "📱"
        "Archives" -> "🗜️"
        "Web Files" -> "🌐"
        else -> "📂"
    }

    fun nameFor(fileName: String, mimeType: String): String {
        val ext = fileName.substringAfterLast('.', "").lowercase()
        val mime = mimeType.lowercase()
        return when {
            mime.startsWith("image/") || ext in setOf("jpg", "jpeg", "png", "webp", "gif", "heic", "heif", "bmp", "svg") -> "Photos"
            mime.startsWith("video/") || ext in setOf("mp4", "mkv", "mov", "avi", "webm", "3gp", "m4v") -> "Videos"
            mime.startsWith("audio/") || ext in setOf("mp3", "wav", "ogg", "opus", "m4a", "flac", "aac") -> "Audio"
            ext in setOf("apk", "exe", "msi", "dmg", "deb", "rpm", "appimage") -> "APK/EXE"
            ext in setOf("zip", "rar", "7z", "tar", "gz", "xz", "bz2", "iso") -> "Archives"
            ext in setOf(
                "html", "htm", "css", "js", "mjs", "ts", "tsx", "jsx", "json", "xml",
                "php", "py", "java", "kt", "kts", "md", "woff", "woff2", "ttf", "otf"
            ) -> "Web Files"
            mime.startsWith("text/") || mime == "application/pdf" || ext in setOf(
                "pdf", "doc", "docx", "xls", "xlsx", "csv", "ppt", "pptx", "txt", "rtf", "odt", "ods", "odp"
            ) -> "Documents"
            else -> "Others"
        }
    }
}
