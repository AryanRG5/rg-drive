package com.drdisagree.teledrive.presentation.home

import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.drdisagree.teledrive.core.telegram.TelegramConnectionState
import com.drdisagree.teledrive.resources.Res
import com.drdisagree.teledrive.resources.app_name
import com.drdisagree.teledrive.resources.file_count
import com.drdisagree.teledrive.resources.home_status_connected
import com.drdisagree.teledrive.resources.home_status_connecting
import com.drdisagree.teledrive.resources.home_status_offline
import com.drdisagree.teledrive.resources.home_status_syncing
import com.drdisagree.teledrive.resources.home_waiting_count
import com.drdisagree.teledrive.resources.hom_nexora_logo
import com.drdisagree.teledrive.resources.rg_dashboard_backed_up
import com.drdisagree.teledrive.resources.rg_dashboard_change
import com.drdisagree.teledrive.resources.rg_dashboard_group
import com.drdisagree.teledrive.resources.rg_dashboard_no_group
import com.drdisagree.teledrive.resources.rg_dashboard_no_limit
import com.drdisagree.teledrive.resources.rg_dashboard_tagline
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

/**
 * Premium RG Drive storage banner.
 *
 * Data is real, from [HomeUiState]:
 * - the centre of the ring is [HomeUiState.remoteBytes] — SUM(sizeBytes) of
 *   files that actually have a Telegram messageId (HomeAggregates), i.e. what
 *   is really uploaded, shown in GB/MB as appropriate;
 * - the ring segments are the per-category share of indexed storage
 *   ([HomeUiState.storage], observeUsageByCategoryIn), in the same colours
 *   as the category grid below;
 * - Telegram has no storage quota, so no fake "available" figure is shown —
 *   the banner says "no storage limit" instead.
 *
 * The bottom row shows the selected Telegram group
 * ([HomeUiState.activeChannel]), the live connection status, and a Change
 * action that opens the existing drives/channels screen.
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun RgStorageBanner(
    state: HomeUiState,
    onChangeGroup: () -> Unit,
    modifier: Modifier = Modifier
) {
    val onBanner = MaterialTheme.colorScheme.onPrimaryContainer
    val entrance = rememberRgEntranceProgress(RgDashboardMotion.BANNER_DELAY)
    Card(
        modifier = modifier.fillMaxWidth().rgEntrance(entrance),
        shape = MaterialTheme.shapes.extraLarge,
        colors = CardDefaults.cardColors(containerColor = Color.Transparent)
    ) {
        Box(
            modifier = Modifier.background(
                Brush.linearGradient(
                    listOf(
                        MaterialTheme.colorScheme.primaryContainer,
                        MaterialTheme.colorScheme.secondaryContainer,
                        MaterialTheme.colorScheme.tertiaryContainer
                    )
                )
            )
        ) {
            // Soft decorative circles, kept inside the card by its clip.
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .offset(x = 56.dp, y = (-64).dp)
                    .size(180.dp)
                    .clip(CircleShape)
                    .background(onBanner.copy(alpha = 0.07f))
            )
            Box(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .offset(x = (-48).dp, y = 72.dp)
                    .size(150.dp)
                    .clip(CircleShape)
                    .background(onBanner.copy(alpha = 0.05f))
            )

            Column(modifier = Modifier.padding(20.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    // HOM Nexora brand logo (tight-cropped drawable), in a
                    // rounded black tile so it sits cleanly on the gradient
                    // in both themes.
                    Image(
                        painter = painterResource(Res.drawable.hom_nexora_logo),
                        contentDescription = null,
                        modifier = Modifier
                            .size(54.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .border(
                                1.dp,
                                onBanner.copy(alpha = 0.18f),
                                RoundedCornerShape(14.dp)
                            )
                    )
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(Res.string.app_name),
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            color = onBanner,
                            maxLines = 1
                        )
                        Text(
                            text = stringResource(Res.string.rg_dashboard_tagline),
                            style = MaterialTheme.typography.bodySmall,
                            color = onBanner.copy(alpha = 0.75f),
                            maxLines = 1
                        )
                    }
                    ConnectionPill(state = state)
                }

                Spacer(Modifier.height(18.dp))

                Row(verticalAlignment = Alignment.CenterVertically) {
                    RgStorageRing(
                        slices = state.storage,
                        uploadedBytes = state.remoteBytes,
                        modifier = Modifier.size(128.dp)
                    )
                    Spacer(Modifier.width(18.dp))
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        BannerStat(
                            icon = Icons.Filled.Storage,
                            text = stringResource(Res.string.rg_dashboard_no_limit)
                        )
                        BannerStat(
                            icon = Icons.Filled.Folder,
                            text = pluralStringResource(
                                Res.plurals.file_count,
                                state.totalFiles,
                                state.totalFiles
                            )
                        )
                        BannerStat(
                            icon = Icons.Filled.CloudDone,
                            text = stringResource(
                                Res.string.rg_dashboard_backed_up,
                                state.backedUpCount,
                                state.totalFiles
                            )
                        )
                        if (state.pendingCount > 0) {
                            BannerStat(
                                icon = Icons.Filled.CloudUpload,
                                text = stringResource(
                                    Res.string.home_waiting_count,
                                    state.pendingCount
                                )
                            )
                        }
                    }
                }

                Spacer(Modifier.height(18.dp))
                HorizontalDivider(color = onBanner.copy(alpha = 0.15f))
                Spacer(Modifier.height(14.dp))

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(42.dp)
                            .clip(CircleShape)
                            .background(onBanner.copy(alpha = 0.12f))
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Group,
                            contentDescription = null,
                            tint = onBanner,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = stringResource(Res.string.rg_dashboard_group),
                            style = MaterialTheme.typography.labelSmall,
                            color = onBanner.copy(alpha = 0.7f),
                            maxLines = 1
                        )
                        Text(
                            text = state.activeChannel?.displayName
                                ?: stringResource(Res.string.rg_dashboard_no_group),
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = onBanner,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    FilledTonalButton(
                        onClick = onChangeGroup,
                        shapes = ButtonDefaults.shapes(),
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = onBanner.copy(alpha = 0.14f),
                            contentColor = onBanner
                        )
                    ) {
                        Icon(
                            imageVector = Icons.Filled.SwapHoriz,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(Res.string.rg_dashboard_change))
                    }
                }
            }
        }
    }
}

@Composable
private fun ConnectionPill(state: HomeUiState) {
    val onBanner = MaterialTheme.colorScheme.onPrimaryContainer
    val (dotColor, labelRes) = when {
        state.offline -> MaterialTheme.colorScheme.error to Res.string.home_status_offline
        state.connection == TelegramConnectionState.READY ->
            Color(0xFF22C55E) to Res.string.home_status_connected

        state.connection == TelegramConnectionState.UPDATING ->
            Color(0xFFF4A62A) to Res.string.home_status_syncing

        else -> Color(0xFFF4A62A) to Res.string.home_status_connecting
    }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .clip(CircleShape)
            .background(onBanner.copy(alpha = 0.12f))
            .padding(horizontal = 10.dp, vertical = 6.dp)
    ) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(dotColor)
        )
        Spacer(Modifier.width(6.dp))
        Text(
            text = stringResource(labelRes),
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            color = onBanner,
            maxLines = 1
        )
    }
}

@Composable
private fun BannerStat(icon: ImageVector, text: String) {
    val onBanner = MaterialTheme.colorScheme.onPrimaryContainer
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = onBanner.copy(alpha = 0.8f),
            modifier = Modifier.size(18.dp)
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium,
            color = onBanner,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
