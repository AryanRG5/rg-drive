package com.drdisagree.teledrive.presentation.home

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
 * H Drive home sections, each in its own file (RgStorageBanner.kt,
 * RgCategoryGrid.kt, RgQuickSections.kt). HomeScreen composes them in the
 * fixed order: banner, backup progress, categories, Recent, Quick Access.
 * All numbers come from [HomeUiState]; nothing here is hardcoded.
 */
@Composable
internal fun RgHomeBannerSection(state: HomeUiState, onOpenChannels: () -> Unit) {
    RgStorageBanner(state = state, onChangeGroup = onOpenChannels)
}

@Composable
internal fun RgHomeCategoriesSection(
    state: HomeUiState,
    onOpenGallery: (GalleryTab) -> Unit,
    onOpenCategorySearch: (FileCategory) -> Unit
) {
    Column {
        RgDashboardSectionHeader(
            stringResource(Res.string.rg_dashboard_categories),
            RgDashboardMotion.CATEGORIES_HEADER_DELAY
        )
        Spacer(Modifier.height(10.dp))
        RgCategoryGrid(
            slices = state.storage,
            onOpenCategory = { category ->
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
}

@Composable
internal fun RgHomeQuickSection(
    state: HomeUiState,
    onOpenCollection: (CollectionType) -> Unit,
    onOpenTransfers: () -> Unit,
    onOpenGoogleDrive: () -> Unit,
    onOpenTrash: () -> Unit
) {
    Column {
        RgDashboardSectionHeader(
            stringResource(Res.string.rg_dashboard_quick_access),
            RgDashboardMotion.QUICK_HEADER_DELAY
        )
        Spacer(Modifier.height(10.dp))
        RgQuickSections(
            state = state,
            // Downloads is the offline collection (merged: no separate
            // Offline entry). Upload queue opens Transfers, which contains
            // the transfer history.
            onOpenDownloads = { onOpenCollection(CollectionType.AVAILABLE_OFFLINE) },
            onOpenFavorites = { onOpenCollection(CollectionType.FAVORITES) },
            onOpenUploadQueue = onOpenTransfers,
            onOpenGoogleDrive = onOpenGoogleDrive,
            onOpenTrash = onOpenTrash
        )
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
