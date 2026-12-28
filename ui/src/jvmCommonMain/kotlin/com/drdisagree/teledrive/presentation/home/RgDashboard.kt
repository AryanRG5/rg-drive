package com.drdisagree.teledrive.presentation.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.drdisagree.teledrive.domain.model.FileCategory
import com.drdisagree.teledrive.presentation.collection.CollectionType
import com.drdisagree.teledrive.presentation.gallery.GalleryTab
import com.drdisagree.teledrive.resources.Res
import com.drdisagree.teledrive.resources.rg_dashboard_categories
import com.drdisagree.teledrive.resources.rg_dashboard_quick_access
import org.jetbrains.compose.resources.stringResource

/**
 * RG Drive dashboard: premium storage banner, category grid and quick-access
 * sections. Each part lives in its own file (RgStorageBanner.kt,
 * RgCategoryGrid.kt, RgQuickSections.kt) so they can be worked on and built
 * independently; this file only composes them and maps taps onto the screens
 * that already exist.
 *
 * All numbers come from [HomeUiState], which is fed by the Room aggregates
 * (HomeAggregates / observeUsageByCategoryIn) — nothing here is hardcoded.
 */
@Composable
internal fun RgDashboard(
    state: HomeUiState,
    onOpenChannels: () -> Unit,
    onOpenGallery: (GalleryTab) -> Unit,
    onOpenCategorySearch: (FileCategory) -> Unit,
    onOpenCollection: (CollectionType) -> Unit,
    onOpenTransfers: () -> Unit,
    onOpenSearch: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenRecent: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(20.dp)
    ) {
        RgStorageBanner(state = state, onChangeGroup = onOpenChannels)

        Column {
            RgDashboardSectionHeader(
                stringResource(Res.string.rg_dashboard_categories),
                RgDashboardMotion.CATEGORIES_HEADER_DELAY
            )
            Spacer(Modifier.height(10.dp))
            RgCategoryGrid(
                slices = state.storage,
                onOpenCategory = { category ->
                    // Photos/Videos/Audio/Documents have a dedicated Gallery tab;
                    // Archives and Other Files open Search pre-filtered by the
                    // same FileCategory (Route.Search(category)).
                    when (category) {
                        FileCategory.IMAGE -> onOpenGallery(GalleryTab.PHOTOS)
                        FileCategory.VIDEO -> onOpenGallery(GalleryTab.VIDEOS)
                        FileCategory.AUDIO -> onOpenGallery(GalleryTab.MUSIC)
                        FileCategory.DOCUMENT -> onOpenGallery(GalleryTab.DOCUMENTS)
                        FileCategory.ARCHIVE,
                        FileCategory.OTHER -> onOpenCategorySearch(category)
                    }
                }
            )
        }

        Column {
            RgDashboardSectionHeader(
                stringResource(Res.string.rg_dashboard_quick_access),
                RgDashboardMotion.QUICK_HEADER_DELAY
            )
            Spacer(Modifier.height(10.dp))
            RgQuickSections(
                state = state,
                onOpenDownloads = { onOpenCollection(CollectionType.AVAILABLE_OFFLINE) },
                onOpenRecent = onOpenRecent,
                onOpenFavorites = { onOpenCollection(CollectionType.FAVORITES) },
                onOpenUploadQueue = onOpenTransfers,
                onOpenSearch = onOpenSearch,
                onOpenSettings = onOpenSettings
            )
        }
    }
}

@Composable
internal fun RgDashboardSectionHeader(title: String, entranceDelayMillis: Int = 0) {
    val entrance = rememberRgEntranceProgress(entranceDelayMillis)
    Text(
        text = title,
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.onSurface,
        modifier = Modifier
            .padding(start = 4.dp)
            .rgEntrance(entrance, rise = 10.dp)
            .semantics { heading() }
    )
}
