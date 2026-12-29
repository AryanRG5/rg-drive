package com.drdisagree.teledrive.presentation.home

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.dp
import com.drdisagree.teledrive.presentation.components.skeleton.SkeletonBlock
import com.drdisagree.teledrive.presentation.components.skeleton.rememberShimmerBrush
import com.drdisagree.teledrive.resources.Res
import com.drdisagree.teledrive.resources.common_loading
import org.jetbrains.compose.resources.stringResource

@Composable
fun HomeSkeleton(
    sections: HomeSections,
    showBackupCard: Boolean,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier
) {
    val brush = rememberShimmerBrush()
    val loading = stringResource(Res.string.common_loading)
    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .clearAndSetSemantics { contentDescription = loading },
        contentPadding = contentPadding,
        verticalArrangement = Arrangement.spacedBy(16.dp),
        userScrollEnabled = false
    ) {
        // Same order as Home: banner, backup, categories, Recent, Quick Access.
        item {
            SkeletonBlock(brush, Modifier.fillMaxWidth().height(STORAGE_CARD_HEIGHT), MaterialTheme.shapes.extraLarge)
        }
        if (showBackupCard) {
            item {
                SkeletonBlock(brush, Modifier.fillMaxWidth().height(BACKUP_CARD_HEIGHT), MaterialTheme.shapes.extraLarge)
            }
        }
        item {
            Column {
                SectionHeaderSkeleton(brush)
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    repeat(3) {
                        SkeletonBlock(brush, Modifier.weight(1f).height(110.dp), MaterialTheme.shapes.large)
                    }
                }
            }
        }
        if (sections.showRecent) {
            item {
                Column {
                    SectionHeaderSkeleton(brush)
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        repeat(RECENT_TILES) { RecentTileSkeleton(brush) }
                    }
                }
            }
        }
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SectionHeaderSkeleton(brush)
                repeat(3) {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        repeat(2) {
                            SkeletonBlock(brush, Modifier.weight(1f).height(64.dp), MaterialTheme.shapes.large)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SectionHeaderSkeleton(brush: Brush) {
    SkeletonBlock(brush, Modifier.width(96.dp).height(18.dp))
}

@Composable
private fun RecentTileSkeleton(brush: Brush) {
    Column(
        modifier = Modifier
            .width(112.dp)
            .clip(MaterialTheme.shapes.large)
            .background(MaterialTheme.colorScheme.surfaceContainerLow)
            .padding(6.dp)
    ) {
        SkeletonBlock(brush, Modifier.size(100.dp), MaterialTheme.shapes.medium)
        Spacer(Modifier.height(6.dp))
        SkeletonBlock(brush, Modifier.fillMaxWidth(0.8f).height(12.dp))
    }
}

private const val RECENT_TILES = 4
private val BACKUP_CARD_HEIGHT = 152.dp
private val STORAGE_CARD_HEIGHT = 200.dp
