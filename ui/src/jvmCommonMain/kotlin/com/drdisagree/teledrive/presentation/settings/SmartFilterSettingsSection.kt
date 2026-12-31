package com.drdisagree.teledrive.presentation.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.drdisagree.teledrive.core.filter.SmartFileFilter
import com.drdisagree.teledrive.core.filter.SmartFilterStore
import java.text.DateFormat
import java.util.Date
import kotlinx.coroutines.launch
import org.koin.compose.koinInject
import com.drdisagree.teledrive.presentation.components.rgTapAnimation

/**
 * H Drive Settings > Backup > Smart File Filter: junk/cache exclusion toggles,
 * magic-byte type validation, custom blacklist/whitelist and the persisted
 * excluded-file counter. Excluded files are only kept out of uploads/backups;
 * they are never deleted from the phone.
 */
@Composable
fun SmartFilterSettingsSection() {
    val store = koinInject<SmartFilterStore>()
    val scope = rememberCoroutineScope()
    val config by store.config.collectAsStateWithLifecycle(SmartFileFilter.Config())
    val summary by store.excludedSummary.collectAsStateWithLifecycle(
        SmartFilterStore.ExcludedSummary()
    )
    var editingList by remember { mutableStateOf<ListKind?>(null) }

    fun update(transform: (SmartFileFilter.Config) -> SmartFileFilter.Config) {
        scope.launch { store.updateConfig(transform) }
    }

    SettingsGroup("Smart File Filter") {
        add {
            SettingsSwitchRow(
                title = "Smart File Filter",
                subtitle = "Keep cache, temp and junk files out of uploads and backup. " +
                        "Files are never deleted from the phone.",
                checked = config.enabled,
                onChange = { value -> update { it.copy(enabled = value) } }
            )
        }
        if (config.enabled) {
            add {
                SettingsSwitchRow(
                    title = "Apply to manual uploads",
                    subtitle = "Also filter files you pick by hand, not only auto backup",
                    checked = config.applyToManualUploads,
                    onChange = { value -> update { it.copy(applyToManualUploads = value) } }
                )
            }
            add {
                SettingsSwitchRow(
                    title = "Exclude cache folders",
                    subtitle = "cache, .cache and code_cache folders",
                    checked = config.excludeCacheDirs,
                    onChange = { value -> update { it.copy(excludeCacheDirs = value) } }
                )
            }
            add {
                SettingsSwitchRow(
                    title = "Exclude app cache",
                    subtitle = "WhatsApp, GBWhatsApp and Telegram cache. Their Media " +
                            "photos, videos and documents are still backed up.",
                    checked = config.excludeAppCache,
                    onChange = { value -> update { it.copy(excludeAppCache = value) } }
                )
            }
            add {
                SettingsSwitchRow(
                    title = "Exclude temp files",
                    subtitle = ".tmp, .temp, .part, .crdownload and unfinished downloads",
                    checked = config.excludeTempFiles,
                    onChange = { value -> update { it.copy(excludeTempFiles = value) } }
                )
            }
            add {
                SettingsSwitchRow(
                    title = "Exclude thumbnails",
                    subtitle = ".thumbnails folders, thumbs.db and .thumbdata",
                    checked = config.excludeThumbnails,
                    onChange = { value -> update { it.copy(excludeThumbnails = value) } }
                )
            }
            add {
                SettingsSwitchRow(
                    title = "Exclude system files",
                    subtitle = ".nomedia, .DS_Store, desktop.ini and similar markers",
                    checked = config.excludeSystemFiles,
                    onChange = { value -> update { it.copy(excludeSystemFiles = value) } }
                )
            }
            add {
                SettingsSwitchRow(
                    title = "Exclude log files",
                    subtitle = ".log and crash/trace files",
                    checked = config.excludeLogs,
                    onChange = { value -> update { it.copy(excludeLogs = value) } }
                )
            }
            add {
                SettingsSwitchRow(
                    title = "Exclude zero-byte files",
                    subtitle = "Empty files with no contents",
                    checked = config.excludeZeroByte,
                    onChange = { value -> update { it.copy(excludeZeroByte = value) } }
                )
            }
            add {
                SettingsSwitchRow(
                    title = "Exclude tiny files under 1 KB",
                    subtitle = "Very small files are usually markers or fragments",
                    checked = config.minFileSizeBytes >= 1024,
                    onChange = { value ->
                        update { it.copy(minFileSizeBytes = if (value) 1024 else 0) }
                    }
                )
            }
            add {
                SettingsSwitchRow(
                    title = "Check real file type",
                    subtitle = "Verify contents (magic bytes) against the file extension, " +
                            "so a renamed file is not treated as a PDF/photo/video",
                    checked = config.validateMagicBytes,
                    onChange = { value -> update { it.copy(validateMagicBytes = value) } }
                )
            }
            if (config.validateMagicBytes) {
                add {
                    SettingsClickRow(
                        title = "If contents do not match the type",
                        subtitle = when (config.mismatchAction) {
                            SmartFileFilter.MismatchAction.ROUTE_OTHER ->
                                "Upload to Other Files (not Documents/Photos/etc.)"
                            SmartFileFilter.MismatchAction.REJECT ->
                                "Reject the file, do not upload it"
                        },
                        onClick = {
                            update {
                                it.copy(
                                    mismatchAction = when (it.mismatchAction) {
                                        SmartFileFilter.MismatchAction.ROUTE_OTHER ->
                                            SmartFileFilter.MismatchAction.REJECT
                                        SmartFileFilter.MismatchAction.REJECT ->
                                            SmartFileFilter.MismatchAction.ROUTE_OTHER
                                    }
                                )
                            }
                        }
                    )
                }
            }
            add {
                SettingsClickRow(
                    title = "Custom blacklist",
                    subtitle = if (config.customBlacklist.isEmpty()) {
                        "No custom rules. Tap to add extensions, names or path parts."
                    } else {
                        config.customBlacklist.sorted().joinToString(", ")
                    },
                    onClick = { editingList = ListKind.BLACKLIST }
                )
            }
            add {
                SettingsClickRow(
                    title = "Custom whitelist",
                    subtitle = if (config.customWhitelist.isEmpty()) {
                        "No custom rules. Whitelisted files always upload."
                    } else {
                        config.customWhitelist.sorted().joinToString(", ")
                    },
                    onClick = { editingList = ListKind.WHITELIST }
                )
            }
        }
        add {
            SettingsClickRow(
                title = "Excluded files",
                subtitle = excludedSummaryText(summary),
                onClick = { scope.launch { store.resetCounters() } }
            )
        }
    }

    editingList?.let { kind ->
        RuleListDialog(
            kind = kind,
            initial = when (kind) {
                ListKind.BLACKLIST -> config.customBlacklist
                ListKind.WHITELIST -> config.customWhitelist
            },
            onDismiss = { editingList = null },
            onSave = { rules ->
                editingList = null
                update {
                    when (kind) {
                        ListKind.BLACKLIST -> it.copy(customBlacklist = rules)
                        ListKind.WHITELIST -> it.copy(customWhitelist = rules)
                    }
                }
            }
        )
    }
}

private enum class ListKind { BLACKLIST, WHITELIST }

private fun excludedSummaryText(summary: SmartFilterStore.ExcludedSummary): String {
    if (summary.total == 0L) return "Nothing excluded yet. Tap to reset counters."
    val reasons = summary.byReason.entries
        .sortedByDescending { it.value }
        .joinToString(", ") { "${it.key.label}: ${it.value}" }
    val last = if (summary.lastExcludedAtMs > 0) {
        " Last: " + DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT)
            .format(Date(summary.lastExcludedAtMs)) + "."
    } else {
        ""
    }
    return "${summary.total} excluded in total (${summary.lastScanExcluded} in the " +
            "last backup scan). $reasons.$last Tap to reset counters."
}

@Composable
private fun RuleListDialog(
    kind: ListKind,
    initial: Set<String>,
    onDismiss: () -> Unit,
    onSave: (Set<String>) -> Unit
) {
    var text by remember { mutableStateOf(initial.sorted().joinToString("\n")) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                when (kind) {
                    ListKind.BLACKLIST -> "Custom blacklist"
                    ListKind.WHITELIST -> "Custom whitelist"
                }
            )
        },
        text = {
            Column {
                Text(
                    text = "One rule per line: an extension (.xyz), a file name, a path " +
                            "part (WhatsApp/Media), or a pattern with * (for example " +
                            "**/Screenshots/**).",
                    style = MaterialTheme.typography.bodyMedium
                )
                Spacer(Modifier.height(12.dp))
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(160.dp),
                    placeholder = { Text(".xyz") }
                )
            }
        },
        confirmButton = {
            TextButton(
modifier = Modifier.rgTapAnimation(),
                onClick = {
                    onSave(
                        text.lines()
                            .map { it.trim() }
                            .filter { it.isNotEmpty() }
                            .toSet()
                    )
                }
            ) { Text("Save") }
        },
        dismissButton = {
            TextButton(
modifier = Modifier.rgTapAnimation(),onClick = onDismiss) { Text("Cancel") }
        }
    )
}
