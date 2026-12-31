package com.drdisagree.teledrive.presentation.settings

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.drdisagree.teledrive.core.backup.BackupStartDateStore
import java.text.DateFormat
import java.util.Calendar
import java.util.Date
import java.util.TimeZone
import kotlinx.coroutines.launch
import org.koin.compose.koinInject
import com.drdisagree.teledrive.presentation.components.rgTapAnimation
import androidx.compose.ui.Modifier

/**
 * H Drive Settings > Backup > Backup Start Date: sirf chuni hui date/time
 * ke baad ki files backup hongi, us se pehle ki skip — chahe saare folders
 * select hon. Manual upload par asar nahi, files delete nahi hotin.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BackupStartDateSettingsSection() {
    val store = koinInject<BackupStartDateStore>()
    val scope = rememberCoroutineScope()
    val state by store.state.collectAsStateWithLifecycle(BackupStartDateStore.State())
    var showDatePicker by remember { mutableStateOf(false) }
    var pickedDateUtcMs by remember { mutableStateOf<Long?>(null) }

    SettingsGroup("Backup Start Date") {
        add {
            SettingsSwitchRow(
                title = "Backup from a date",
                subtitle = "Only files from the chosen date and time are backed " +
                        "up. Older files are skipped, even if all folders are " +
                        "selected. Manual uploads are not affected.",
                checked = state.enabled,
                onChange = { value ->
                    if (value && state.startAtMs <= 0L) {
                        showDatePicker = true
                    } else {
                        scope.launch { store.setEnabled(value) }
                    }
                }
            )
        }
        add {
            SettingsClickRow(
                title = "Start date and time",
                subtitle = if (state.startAtMs > 0L) {
                    formatDateTime(state.startAtMs) +
                            if (state.enabled) "" else " (off)"
                } else {
                    "Not set. Tap to choose a date, for example 26 Feb 2025."
                },
                onClick = { showDatePicker = true }
            )
        }
        if (state.startAtMs > 0L) {
            add {
                SettingsClickRow(
                    title = "Clear start date",
                    subtitle = "Back up files of every date again",
                    onClick = { scope.launch { store.clear() } }
                )
            }
        }
        add {
            SettingsClickRow(
                title = "Skipped by date",
                subtitle = skippedText(state),
                onClick = { scope.launch { store.resetCounters() } }
            )
        }
    }

    if (showDatePicker) {
        val dateState = rememberDatePickerState(
            initialSelectedDateMillis = state.startAtMs.takeIf { it > 0L }
                ?.let { localToUtcMidnight(it) }
        )
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(
modifier = Modifier.rgTapAnimation(),
                    onClick = {
                        pickedDateUtcMs = dateState.selectedDateMillis
                        showDatePicker = false
                    },
                    enabled = dateState.selectedDateMillis != null
                ) { Text("Next") }
            },
            dismissButton = {
                TextButton(
modifier = Modifier.rgTapAnimation(),onClick = { showDatePicker = false }) { Text("Cancel") }
            }
        ) {
            DatePicker(state = dateState)
        }
    }

    pickedDateUtcMs?.let { dateUtcMs ->
        val existing = Calendar.getInstance().apply {
            if (state.startAtMs > 0L) timeInMillis = state.startAtMs
        }
        val timeState = rememberTimePickerState(
            initialHour = if (state.startAtMs > 0L) {
                existing.get(Calendar.HOUR_OF_DAY)
            } else {
                0
            },
            initialMinute = if (state.startAtMs > 0L) {
                existing.get(Calendar.MINUTE)
            } else {
                0
            },
            is24Hour = false
        )
        AlertDialog(
            onDismissRequest = { pickedDateUtcMs = null },
            title = { Text("Start time") },
            text = { TimePicker(state = timeState) },
            confirmButton = {
                TextButton(
modifier = Modifier.rgTapAnimation(),
                    onClick = {
                        val startAt = combineDateAndTime(
                            dateUtcMs, timeState.hour, timeState.minute
                        )
                        pickedDateUtcMs = null
                        scope.launch { store.setStartAt(startAt) }
                    }
                ) { Text("Save") }
            },
            dismissButton = {
                TextButton(
modifier = Modifier.rgTapAnimation(),onClick = { pickedDateUtcMs = null }) { Text("Cancel") }
            }
        )
    }
}

private fun formatDateTime(ms: Long): String =
    DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(ms))

private fun skippedText(state: BackupStartDateStore.State): String {
    if (state.skippedTotal == 0L) {
        return "No files skipped by date yet. Tap to reset counters."
    }
    val last = if (state.lastSkippedAtMs > 0L) {
        " Last scan: ${formatDateTime(state.lastSkippedAtMs)}."
    } else {
        ""
    }
    return "${state.skippedTotal} older files skipped in total " +
            "(${state.lastScanSkipped} in the last backup scan).$last " +
            "Tap to reset counters."
}

/** DatePicker UTC midnight deta hai; usi calendar date ko local time ke saath jodo. */
private fun combineDateAndTime(dateUtcMs: Long, hour: Int, minute: Int): Long {
    val utc = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
        timeInMillis = dateUtcMs
    }
    return Calendar.getInstance().apply {
        clear()
        set(
            utc.get(Calendar.YEAR),
            utc.get(Calendar.MONTH),
            utc.get(Calendar.DAY_OF_MONTH),
            hour,
            minute,
            0
        )
    }.timeInMillis
}

/** Saved local date/time ko DatePicker ke liye UTC midnight me badlo. */
private fun localToUtcMidnight(ms: Long): Long {
    val local = Calendar.getInstance().apply { timeInMillis = ms }
    return Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
        clear()
        set(
            local.get(Calendar.YEAR),
            local.get(Calendar.MONTH),
            local.get(Calendar.DAY_OF_MONTH)
        )
    }.timeInMillis
}
