package com.drdisagree.teledrive.presentation.gdrive

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.drdisagree.teledrive.core.gdrive.GDriveAuth
import com.drdisagree.teledrive.core.gdrive.GoogleMetadataBackup
import com.drdisagree.teledrive.presentation.settings.SettingsClickRow
import com.drdisagree.teledrive.presentation.settings.SettingsGroup
import java.text.DateFormat
import java.util.Date
import kotlinx.coroutines.launch
import org.koin.compose.koinInject

/**
 * RG Drive Settings > Backup > Google metadata backup: sign-in state (reusing the
 * existing Google Drive account), backup/restore with progress, error and retry.
 *
 * The backup file lives in a visible "RG Drive" folder in Google Drive (see
 * [GoogleMetadataBackup] for why appDataFolder is not used with the current scope).
 * If no OAuth credential is set up yet, this section says so plainly instead of
 * pretending a backup happened.
 */
@Composable
fun GoogleMetadataBackupSection() {
    val auth = koinInject<GDriveAuth>()
    val backup = koinInject<GoogleMetadataBackup>()
    val account by auth.account.collectAsStateWithLifecycle()
    val state by backup.state.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    var signingIn by remember { mutableStateOf(false) }
    var signInError by remember { mutableStateOf<String?>(null) }
    var confirmRestore by remember { mutableStateOf(false) }
    var lastAction by remember { mutableStateOf<(() -> Unit)?>(null) }

    val working = state is GoogleMetadataBackup.State.Working || signingIn

    fun runBackup() {
        lastAction = { runBackup() }
        scope.launch { backup.backup() }
    }

    fun runRestore() {
        lastAction = { runRestore() }
        scope.launch { backup.restore() }
    }

    SettingsGroup("Google metadata backup") {
        add {
            SettingsClickRow(
                title = "Google account",
                subtitle = when {
                    !account.hasCredential ->
                        "Not set up. Open the Google Drive tab and enter your OAuth " +
                                "Client ID and secret first."
                    !account.signedIn -> "Credential saved, not signed in yet."
                    else -> account.email ?: "Signed in"
                },
                onClick = {}
            )
        }
        if (account.hasCredential && !account.signedIn) {
            add {
                SettingsClickRow(
                    title = if (signingIn) "Signing in…" else "Sign in with Google",
                    subtitle = "Opens Google sign-in in the browser",
                    enabled = !working,
                    onClick = {
                        signingIn = true
                        signInError = null
                        scope.launch {
                            signInError = auth.signIn()
                            signingIn = false
                        }
                    }
                )
            }
        }
        add {
            SettingsClickRow(
                title = "Back up metadata to Google Drive",
                subtitle = "File/folder records, drives, favorites, settings and backup " +
                        "schedule to ${GoogleMetadataBackup.FOLDER_NAME}/" +
                        GoogleMetadataBackup.FILE_NAME +
                        lastTimeText(" Last backup: ", backup.lastBackupAtMs),
                enabled = !working,
                onClick = { runBackup() }
            )
        }
        add {
            SettingsClickRow(
                title = "Restore metadata from Google Drive",
                subtitle = "Merges the backup into this phone (nothing local is deleted)." +
                        lastTimeText(" Last restore: ", backup.lastRestoreAtMs),
                enabled = !working,
                onClick = { confirmRestore = true }
            )
        }
    }

    signInError?.let { error ->
        StatusCard(text = "Google sign-in failed: $error", isError = true) {
            TextButton(onClick = { signInError = null }) { Text("Dismiss") }
        }
    }

    when (val current = state) {
        is GoogleMetadataBackup.State.Working -> {
            Surface(
                shape = MaterialTheme.shapes.extraLarge,
                color = MaterialTheme.colorScheme.surfaceVariant,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp)
            ) {
                Column(Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(Modifier.size(20.dp))
                        Spacer(Modifier.size(12.dp))
                        Text(current.phase, style = MaterialTheme.typography.bodyMedium)
                    }
                    current.fraction?.let { fraction ->
                        Spacer(Modifier.height(12.dp))
                        LinearProgressIndicator(
                            progress = { fraction.coerceIn(0f, 1f) },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }
        }
        is GoogleMetadataBackup.State.Done -> {
            StatusCard(text = current.message, isError = false) {
                TextButton(onClick = { backup.dismissState() }) { Text("OK") }
            }
        }
        is GoogleMetadataBackup.State.Failed -> {
            StatusCard(text = current.message, isError = true) {
                Row {
                    lastAction?.let { retry ->
                        Button(onClick = { backup.dismissState(); retry() }) {
                            Text("Retry")
                        }
                        Spacer(Modifier.size(8.dp))
                    }
                    OutlinedButton(onClick = { backup.dismissState() }) {
                        Text("Dismiss")
                    }
                }
            }
        }
        GoogleMetadataBackup.State.Idle -> Unit
    }

    if (confirmRestore) {
        AlertDialog(
            onDismissRequest = { confirmRestore = false },
            title = { Text("Restore metadata?") },
            text = {
                Text(
                    "Records and settings from Google Drive will be merged into this " +
                            "phone. Local records that are not in the backup are kept. " +
                            "Your app PIN and encryption keys are not part of the backup."
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    confirmRestore = false
                    runRestore()
                }) { Text("Restore") }
            },
            dismissButton = {
                TextButton(onClick = { confirmRestore = false }) { Text("Cancel") }
            }
        )
    }
}

private fun lastTimeText(prefix: String, atMs: Long): String =
    if (atMs > 0) {
        prefix + DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT)
            .format(Date(atMs)) + "."
    } else {
        ""
    }

@Composable
private fun StatusCard(
    text: String,
    isError: Boolean,
    actions: @Composable () -> Unit
) {
    Surface(
        shape = MaterialTheme.shapes.extraLarge,
        color = if (isError) {
            MaterialTheme.colorScheme.errorContainer
        } else {
            MaterialTheme.colorScheme.surfaceVariant
        },
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp)
    ) {
        Column(Modifier.padding(16.dp)) {
            Text(
                text = text,
                style = MaterialTheme.typography.bodyMedium,
                color = if (isError) {
                    MaterialTheme.colorScheme.onErrorContainer
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                }
            )
            Spacer(Modifier.height(8.dp))
            actions()
        }
    }
}
