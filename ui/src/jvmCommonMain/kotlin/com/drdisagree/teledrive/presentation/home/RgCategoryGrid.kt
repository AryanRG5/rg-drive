package com.drdisagree.teledrive.presentation.home

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Photo
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.drdisagree.teledrive.domain.model.FileCategory
import com.drdisagree.teledrive.domain.model.StorageSlice
import com.drdisagree.teledrive.presentation.common.Formatters
import com.drdisagree.teledrive.presentation.components.chartColor
import com.drdisagree.teledrive.presentation.components.label
import com.drdisagree.teledrive.resources.Res
import com.drdisagree.teledrive.resources.file_count
import com.drdisagree.teledrive.resources.rg_category_other_files
import kotlin.math.roundToInt
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/**
 * Category grid: exactly Photos / Videos / Audio / Documents / Archives /
 * Other Files, always all six (empty ones show 0 files · 0 B).
 *
 * Count and size per tile are the real Room aggregates in [slices]
 * (observeUsageByCategoryIn over the shown drives). Colours reuse
 * [FileCategory.chartColor], so tiles match the banner ring and the existing
 * storage chart in both themes.
 *
 * Naming note: "Other Files" is a UI label only. It maps to
 * [FileCategory.OTHER]; Telegram topic naming (DriveCategories /
 * RgFileRouting, owned by the topics work) is not touched here.
 */
@Composable
internal fun RgCategoryGrid(
    slices: List<StorageSlice>,
    onOpenCategory: (FileCategory) -> Unit,
    modifier: Modifier = Modifier
) {
    val byCategory = slices.associateBy { it.category }
    val totalBytes = slices.sumOf { it.totalBytes }
    BoxWithConstraints(modifier = modifier.fillMaxWidth()) {
        val columns = if (maxWidth >= 720.dp) 6 else 3
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            FileCategory.entries.chunked(columns).forEach { rowCategories ->
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    rowCategories.forEach { category ->
                        val slice = byCategory[category]
                        RgCategoryTile(
                            category = category,
                            entranceDelayMillis = RgDashboardMotion.CATEGORY_TILE_BASE_DELAY +
                                category.ordinal * RgDashboardMotion.TILE_STAGGER,
                            fileCount = slice?.fileCount ?: 0,
                            totalBytes = slice?.totalBytes ?: 0L,
                            sharePercent = if (totalBytes > 0 && slice != null) {
                                (slice.totalBytes * 100f / totalBytes).roundToInt()
                            } else {
                                0
                            },
                            onClick = { onOpenCategory(category) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                    repeat(columns - rowCategories.size) {
                        Spacer(Modifier.weight(1f))
                    }
                }
            }
        }
    }
}

@Composable
private fun RgCategoryTile(
    category: FileCategory,
    entranceDelayMillis: Int,
    fileCount: Int,
    totalBytes: Long,
    sharePercent: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val color = category.chartColor()
    val shape = RoundedCornerShape(18.dp)
    val entrance = rememberRgEntranceProgress(entranceDelayMillis)
    val interactionSource = rememberRgInteractionSource()
    // "Other Files" in the UI; FileCategory.OTHER and topic names unchanged.
    val title = if (category == FileCategory.OTHER) {
        stringResource(Res.string.rg_category_other_files)
    } else {
        category.label()
    }
    Column(
        modifier = modifier
            .rgEntrance(entrance)
            .rgPressFeedback(interactionSource)
            .clip(shape)
            .background(color.copy(alpha = 0.10f))
            .border(1.dp, color.copy(alpha = 0.30f), shape)
            .clickable(
                interactionSource = interactionSource,
                indication = LocalIndication.current,
                role = Role.Button,
                onClick = onClick
            )
            .padding(14.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth()
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(color.copy(alpha = 0.18f))
            ) {
                Icon(
                    imageVector = category.icon(),
                    contentDescription = null,
                    tint = color,
                    modifier = Modifier.size(22.dp)
                )
            }
            Spacer(Modifier.weight(1f))
            if (sharePercent > 0) {
                Text(
                    text = "$sharePercent%",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = color,
                    maxLines = 1
                )
            }
        }
        Spacer(Modifier.height(12.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(Modifier.height(2.dp))
        Text(
            text = pluralStringResource(Res.plurals.file_count, fileCount, fileCount),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1
        )
        Text(
            text = Formatters.bytes(totalBytes),
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.SemiBold,
            color = color,
            maxLines = 1
        )
    }
}

private fun FileCategory.icon(): ImageVector = when (this) {
    FileCategory.IMAGE -> Icons.Filled.Photo
    FileCategory.VIDEO -> Icons.Filled.Movie
    FileCategory.AUDIO -> Icons.Filled.MusicNote
    FileCategory.DOCUMENT -> Icons.Filled.Description
    FileCategory.ARCHIVE -> Icons.Filled.Archive
    FileCategory.OTHER -> Icons.Filled.Folder
}
