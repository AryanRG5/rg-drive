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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.drdisagree.teledrive.presentation.common.Formatters
import com.drdisagree.teledrive.presentation.theme.ChartPalette
import com.drdisagree.teledrive.presentation.theme.harmonizedWithPrimary
import com.drdisagree.teledrive.resources.Res
import com.drdisagree.teledrive.resources.collection_favorites_subtitle
import com.drdisagree.teledrive.resources.collection_favorites_title
import com.drdisagree.teledrive.resources.collection_offline_on_device
import com.drdisagree.teledrive.resources.collection_offline_subtitle
import com.drdisagree.teledrive.resources.files_search
import com.drdisagree.teledrive.resources.home_active_transfers
import com.drdisagree.teledrive.resources.home_section_recent
import com.drdisagree.teledrive.resources.nav_settings
import com.drdisagree.teledrive.resources.rg_dashboard_downloads
import com.drdisagree.teledrive.resources.rg_dashboard_queue_empty
import com.drdisagree.teledrive.resources.rg_dashboard_queued_uploads
import com.drdisagree.teledrive.resources.rg_dashboard_recent_empty
import com.drdisagree.teledrive.resources.rg_dashboard_search_subtitle
import com.drdisagree.teledrive.resources.rg_dashboard_settings_subtitle
import com.drdisagree.teledrive.resources.rg_dashboard_upload_queue
import org.jetbrains.compose.resources.stringResource

/**
 * Quick-access sections: Downloads / Recent / Favorites / Upload Queue /
 * Search / Settings. Every tile opens an existing screen or section (wired
 * in RgDashboard / HomeScreen) and its subtitle shows real state:
 * offline bytes on this device, the newest recent file, queued/active
 * transfers. Nothing is a dead placeholder.
 */
@Composable
internal fun RgQuickSections(
    state: HomeUiState,
    onOpenDownloads: () -> Unit,
    onOpenRecent: () -> Unit,
    onOpenFavorites: () -> Unit,
    onOpenUploadQueue: () -> Unit,
    onOpenSearch: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
    val items = listOf(
        QuickItem(
            icon = Icons.Filled.CloudDownload,
            color = ChartPalette.Blue.harmonizedWithPrimary(),
            title = stringResource(Res.string.rg_dashboard_downloads),
            subtitle = if (state.offlineBytes > 0) {
                stringResource(
                    Res.string.collection_offline_on_device,
                    Formatters.bytes(state.offlineBytes)
                )
            } else {
                stringResource(Res.string.collection_offline_subtitle)
            },
            onClick = onOpenDownloads
        ),
        QuickItem(
            icon = Icons.Filled.History,
            color = ChartPalette.Violet.harmonizedWithPrimary(),
            title = stringResource(Res.string.home_section_recent),
            subtitle = state.recentFiles.firstOrNull()?.name
                ?: stringResource(Res.string.rg_dashboard_recent_empty),
            onClick = onOpenRecent
        ),
        QuickItem(
            icon = Icons.Filled.Star,
            color = ChartPalette.Amber.harmonizedWithPrimary(),
            title = stringResource(Res.string.collection_favorites_title),
            subtitle = stringResource(Res.string.collection_favorites_subtitle),
            onClick = onOpenFavorites
        ),
        QuickItem(
            icon = Icons.Filled.CloudUpload,
            color = ChartPalette.Teal.harmonizedWithPrimary(),
            title = stringResource(Res.string.rg_dashboard_upload_queue),
            subtitle = when {
                state.activeTransferCount > 0 -> stringResource(
                    Res.string.home_active_transfers,
                    state.activeTransferCount
                )

                state.pendingCount > 0 -> stringResource(
                    Res.string.rg_dashboard_queued_uploads,
                    state.pendingCount
                )

                else -> stringResource(Res.string.rg_dashboard_queue_empty)
            },
            onClick = onOpenUploadQueue
        ),
        QuickItem(
            icon = Icons.Filled.Search,
            color = ChartPalette.Rose.harmonizedWithPrimary(),
            title = stringResource(Res.string.files_search),
            subtitle = stringResource(Res.string.rg_dashboard_search_subtitle),
            onClick = onOpenSearch
        ),
        QuickItem(
            icon = Icons.Filled.Settings,
            color = ChartPalette.Slate.harmonizedWithPrimary(),
            title = stringResource(Res.string.nav_settings),
            subtitle = stringResource(Res.string.rg_dashboard_settings_subtitle),
            onClick = onOpenSettings
        )
    )

    BoxWithConstraints(modifier = modifier.fillMaxWidth()) {
        val columns = if (maxWidth >= 720.dp) 3 else 2
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            items.withIndex().chunked(columns).forEach { rowItems ->
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    rowItems.forEach { (index, item) ->
                        RgQuickTile(
                            item = item,
                            entranceDelayMillis = RgDashboardMotion.QUICK_TILE_BASE_DELAY +
                                index * RgDashboardMotion.TILE_STAGGER,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    repeat(columns - rowItems.size) {
                        Spacer(Modifier.weight(1f))
                    }
                }
            }
        }
    }
}

private data class QuickItem(
    val icon: ImageVector,
    val color: Color,
    val title: String,
    val subtitle: String,
    val onClick: () -> Unit
)

@Composable
private fun RgQuickTile(
    item: QuickItem,
    entranceDelayMillis: Int,
    modifier: Modifier = Modifier
) {
    val shape = RoundedCornerShape(18.dp)
    val entrance = rememberRgEntranceProgress(entranceDelayMillis)
    val interactionSource = rememberRgInteractionSource()
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .rgEntrance(entrance)
            .rgPressFeedback(interactionSource)
            .clip(shape)
            .background(MaterialTheme.colorScheme.surfaceContainerLow)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, shape)
            .clickable(
                interactionSource = interactionSource,
                indication = LocalIndication.current,
                role = Role.Button,
                onClick = item.onClick
            )
            .padding(horizontal = 14.dp, vertical = 14.dp)
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .size(42.dp)
                .clip(CircleShape)
                .background(item.color.copy(alpha = 0.16f))
        ) {
            Icon(
                imageVector = item.icon,
                contentDescription = null,
                tint = item.color,
                modifier = Modifier.size(22.dp)
            )
        }
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = item.title,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = item.subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Icon(
            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(20.dp)
        )
    }
}
