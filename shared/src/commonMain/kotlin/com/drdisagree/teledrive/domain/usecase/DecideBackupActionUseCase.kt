package com.drdisagree.teledrive.domain.usecase

import com.drdisagree.teledrive.domain.model.BackupDecision
import com.drdisagree.teledrive.domain.model.Exclusion

/** Checks size and mtime first, and the content hash only when the mtime alone changed. */
class DecideBackupActionUseCase(
    private val evaluateExclusions: EvaluateExclusionsUseCase
) {

    operator fun invoke(
        candidate: ExclusionCandidate,
        modifiedAt: Long,
        existingRecord: ExistingBackupRecord?,
        exclusions: List<Exclusion>,
        maxFileSizeBytes: Long,
        contentHashProvider: () -> String?,
        /**
         * RG Drive Smart File Filter already judged this file (configurable junk rules
         * replace the fixed main-type/cache rules below, so real files with other
         * extensions are no longer dropped).
         */
        smartFiltered: Boolean = false
    ): BackupDecision {
        // RG Drive: auto-backup only main file types; never cache/temp/system files.
        // Manual uploads do not pass through here, so user-chosen files are unaffected.
        if (!smartFiltered &&
            (!isMainFileType(candidate.absolutePath) || isCacheOrTemp(candidate))
        ) {
            return BackupDecision.SKIP_EXCLUDED
        }
        if (evaluateExclusions(candidate, exclusions)) return BackupDecision.SKIP_EXCLUDED
        if (maxFileSizeBytes in 1..<candidate.sizeBytes) return BackupDecision.SKIP_TOO_LARGE

        if (existingRecord != null) {
            val sameSizeAndTime = existingRecord.sizeBytes == candidate.sizeBytes &&
                    existingRecord.modifiedAt == modifiedAt
            if (sameSizeAndTime) return BackupDecision.SKIP_UNCHANGED

            if (existingRecord.sizeBytes == candidate.sizeBytes &&
                existingRecord.contentHash != null
            ) {
                val currentHash = contentHashProvider()
                if (currentHash != null && currentHash == existingRecord.contentHash) {
                    return BackupDecision.SKIP_UNCHANGED
                }
            }
        }
        return BackupDecision.BACKUP
    }

    private fun isMainFileType(path: String): Boolean {
        val ext = path.substringAfterLast('.', "").lowercase()
        return ext in MAIN_EXTENSIONS
    }

    private fun isCacheOrTemp(candidate: ExclusionCandidate): Boolean {
        if (candidate.sizeBytes <= 0L) return true
        val path = candidate.absolutePath.lowercase().replace('\\', '/')
        val name = path.substringAfterLast('/')
        if (name.endsWith(".tmp") || name.endsWith(".temp") || name.endsWith(".part") ||
            name.endsWith(".crdownload") || name.startsWith(".thumb")
        ) return true
        val segments = path.split('/')
        return segments.any {
            it == "cache" || it == ".cache" || it == ".thumbnails" ||
                it == "thumbnails" || it == "tmp" || it == "temp" || it == ".trash"
        } || path.contains("/android/data/") && path.contains("/cache")
    }

    companion object {
        private val MAIN_EXTENSIONS = setOf(
            // archives / installers
            "zip", "rar", "7z", "tar", "gz", "apk", "exe", "msi", "dmg", "iso",
            // photos
            "jpg", "jpeg", "png", "webp", "gif", "heic", "heif", "bmp", "svg",
            // videos
            "mp4", "mkv", "mov", "avi", "webm", "3gp", "m4v",
            // audio
            "mp3", "wav", "ogg", "m4a", "flac", "aac",
            // documents / sheets / slides / web
            "pdf", "doc", "docx", "txt", "rtf", "odt", "md",
            "xls", "xlsx", "csv", "ods", "ppt", "pptx", "odp",
            "html", "htm",
            // web / dev files and fonts (never .crypt*, .db/.sqlite, .nomedia, .thumbdata)
            "css", "js", "json", "xml", "php", "ts", "tsx", "jsx",
            "py", "java", "kt", "kts", "c", "cpp", "h", "cs", "go", "rs",
            "rb", "swift", "sh", "yml", "yaml", "toml", "sql",
            "woff", "woff2", "ttf", "otf", "eot"
        )
    }
}
