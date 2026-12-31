package com.drdisagree.teledrive.presentation.home

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.drdisagree.teledrive.resources.Res
import com.drdisagree.teledrive.resources.home_resume_sync
import com.drdisagree.teledrive.resources.home_stop_sync
import com.drdisagree.teledrive.resources.home_sync_on
import com.drdisagree.teledrive.resources.home_sync_running
import com.drdisagree.teledrive.resources.home_sync_stopped
import com.drdisagree.teledrive.resources.home_sync_title
import org.jetbrains.compose.resources.stringResource
import com.drdisagree.teledrive.presentation.components.rgTapAnimation

/**
 * H Drive: sync has its own card and its own stop/resume control, separate
 * from backup pause/cancel and from stopping one backup file.
 */
@Composable
internal fun HDriveSyncControlCard(
    syncStopped: Boolean,
    syncRunning: Boolean,
    onSetSyncStopped: (Boolean) -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = hDriveBentoColors().card),
        shape = MaterialTheme.shapes.extraLarge
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp)
        ) {
            Icon(
                imageVector = Icons.Filled.CloudSync,
                contentDescription = null,
                tint = hDriveBentoColors().onCard
            )
            Spacer(Modifier.width(16.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(Res.string.home_sync_title),
                    style = MaterialTheme.typography.titleMedium,
                    color = hDriveBentoColors().onCard
                )
                Text(
                    text = stringResource(
                        when {
                            syncStopped -> Res.string.home_sync_stopped
                            syncRunning -> Res.string.home_sync_running
                            else -> Res.string.home_sync_on
                        }
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = hDriveBentoColors().onCard.copy(alpha = 0.8f)
                )
            }
            Button(
modifier = Modifier.rgTapAnimation(),
                onClick = { onSetSyncStopped(!syncStopped) },
                shapes = ButtonDefaults.shapes(),
                colors = ButtonDefaults.buttonColors(
                    containerColor = hDriveBentoColors().onCard,
                    contentColor = MaterialTheme.colorScheme.primaryContainer
                )
            ) {
                Text(
                    stringResource(
                        if (syncStopped) Res.string.home_resume_sync
                        else Res.string.home_stop_sync
                    )
                )
            }
        }
    }
}
