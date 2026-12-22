package com.drdisagree.teledrive.presentation.components

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Article
import androidx.compose.material.icons.automirrored.outlined.InsertDriveFile
import androidx.compose.material.icons.automirrored.outlined.MenuBook
import androidx.compose.material.icons.outlined.Android
import androidx.compose.material.icons.outlined.Archive
import androidx.compose.material.icons.outlined.AudioFile
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.PictureAsPdf
import androidx.compose.material.icons.outlined.Slideshow
import androidx.compose.material.icons.outlined.TableChart
import androidx.compose.material.icons.outlined.VideoFile
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import com.drdisagree.teledrive.core.files.MimeTypes
import com.drdisagree.teledrive.domain.model.FileCategory
import com.drdisagree.teledrive.presentation.preview.document.DocumentFormat

fun iconFor(category: FileCategory): ImageVector = when (category) {
    FileCategory.IMAGE -> Icons.Outlined.Image
    FileCategory.VIDEO -> Icons.Outlined.VideoFile
    FileCategory.AUDIO -> Icons.Outlined.AudioFile
    FileCategory.DOCUMENT -> Icons.Outlined.Description
    FileCategory.ARCHIVE -> Icons.Outlined.Archive
    FileCategory.OTHER -> Icons.AutoMirrored.Outlined.InsertDriveFile
}

fun iconFor(
    fileName: String,
    mimeType: String = MimeTypes.fromFileName(fileName),
    category: FileCategory = FileCategory.fromMimeType(mimeType)
): ImageVector {
    val extension = fileName.substringAfterLast('.', "").lowercase()
    return when {
        MimeTypes.isPdf(mimeType) || extension == "pdf" -> Icons.Outlined.PictureAsPdf
        MimeTypes.isApk(mimeType, fileName) -> Icons.Outlined.Android
        else -> when (DocumentFormat.of(fileName)) {
            DocumentFormat.XLSX, DocumentFormat.ODS, DocumentFormat.CSV, DocumentFormat.TSV ->
                Icons.Outlined.TableChart
            DocumentFormat.PPTX, DocumentFormat.ODP -> Icons.Outlined.Slideshow
            DocumentFormat.EPUB -> Icons.AutoMirrored.Outlined.MenuBook
            DocumentFormat.DOCX, DocumentFormat.ODT, DocumentFormat.RTF -> Icons.Outlined.Description
            null -> when {
                extension in codeExtensions -> Icons.Outlined.Code
                MimeTypes.isText(mimeType) || MimeTypes.isTextName(fileName) ->
                    Icons.AutoMirrored.Outlined.Article
                else -> iconFor(category)
            }
        }
    }
}

private val codeExtensions = setOf(
    "json", "jsonc", "xml", "yaml", "yml", "toml", "ini", "html", "htm", "css", "scss", "less",
    "js", "mjs", "cjs", "jsx", "tsx", "dart", "py", "java", "kt", "kts", "swift", "c", "h", "cpp",
    "hpp", "cc", "cs", "go", "rs", "rb", "php", "sh", "bash", "zsh", "fish", "bat", "cmd", "ps1",
    "sql", "gradle", "lua", "r", "pl", "scala", "groovy", "vue", "svelte", "proto", "graphql", "gql"
)

/** RG Drive: file type rang — docs neela, sheets hara, slides narangi, PDF laal. */
fun colorFor(fileName: String, mimeType: String = MimeTypes.fromFileName(fileName)): Color {
    val extension = fileName.substringAfterLast('.', "").lowercase()
    return when {
        MimeTypes.isPdf(mimeType) || extension == "pdf" -> Color(0xFFD93025)
        extension in setOf("xls", "xlsx", "csv", "ods", "tsv") -> Color(0xFF188038)
        extension in setOf("ppt", "pptx", "odp") -> Color(0xFFF29900)
        extension in setOf("doc", "docx", "odt", "rtf", "txt", "md") -> Color(0xFF1A73E8)
        extension in setOf("zip", "rar", "7z", "tar", "gz") -> Color(0xFF5F6368)
        extension == "apk" -> Color(0xFF3DDC84)
        mimeType.startsWith("image/") -> Color(0xFF1A73E8)
        mimeType.startsWith("video/") -> Color(0xFFD93025)
        mimeType.startsWith("audio/") -> Color(0xFF9334E6)
        else -> Color(0xFF5F6368)
    }
}
