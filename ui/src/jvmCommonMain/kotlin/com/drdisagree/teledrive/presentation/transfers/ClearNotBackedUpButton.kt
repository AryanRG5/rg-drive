package com.drdisagree.teledrive.presentation.transfers

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.drdisagree.teledrive.resources.Res
import com.drdisagree.teledrive.resources.transfers_clear_not_backed_up
import org.jetbrains.compose.resources.stringResource
import com.drdisagree.teledrive.presentation.components.rgTapAnimation

/**
 * H Drive: one visible tap clears the not-backed-up (failed/cancelled) list
 * so the front is clean. It only removes list entries — files on the phone
 * are never deleted and stopped files stay stopped.
 */
@Composable
fun ClearNotBackedUpButton(onClick: () -> Unit, modifier: Modifier = Modifier) {
    OutlinedButton(onClick = onClick, modifier = modifier.fillMaxWidth().rgTapAnimation()) {
        Text(stringResource(Res.string.transfers_clear_not_backed_up))
    }
}
