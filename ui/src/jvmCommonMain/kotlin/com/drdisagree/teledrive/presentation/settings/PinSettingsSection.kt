package com.drdisagree.teledrive.presentation.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.drdisagree.teledrive.core.security.AppPinStore
import com.drdisagree.teledrive.presentation.applock.PinDots
import com.drdisagree.teledrive.presentation.applock.PinPad
import com.drdisagree.teledrive.presentation.platform.LocalDeviceOwnerGate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.koin.compose.koinInject
import com.drdisagree.teledrive.presentation.components.rgTapAnimation

/**
 * H Drive app PIN in Settings > Security: set (4 or 6 digits, with confirmation),
 * change and remove. Changing or removing first asks for the current PIN, or for
 * fingerprint / device credential as the recovery path. Setting a PIN also turns the
 * app lock on ([onPinSet]); removing the PIN leaves fingerprint lock as it was.
 */
@Composable
fun PinSettingsSection(onPinSet: () -> Unit) {
    val pinStore = koinInject<AppPinStore>()
    val pinState by pinStore.state.collectAsStateWithLifecycle()
    var flow by remember { mutableStateOf<PinFlow?>(null) }

    SettingsGroup("App PIN") {
        if (!pinState.isSet) {
            add {
                SettingsClickRow(
                    title = "Set app PIN",
                    subtitle = "Unlock with a 4 or 6 digit PIN instead of fingerprint",
                    onClick = { flow = PinFlow.SET }
                )
            }
        } else {
            add {
                SettingsClickRow(
                    title = "Change app PIN",
                    subtitle = "${pinState.length} digit PIN is set",
                    onClick = { flow = PinFlow.CHANGE }
                )
            }
            add {
                SettingsClickRow(
                    title = "Remove app PIN",
                    subtitle = "Fingerprint / screen lock stays as set above",
                    onClick = { flow = PinFlow.REMOVE }
                )
            }
        }
    }

    flow?.let { active ->
        PinFlowDialog(
            flow = active,
            pinStore = pinStore,
            currentLength = pinState.length,
            onDismiss = { flow = null },
            onDone = {
                flow = null
                if (active != PinFlow.REMOVE) onPinSet()
            }
        )
    }
}

private enum class PinFlow { SET, CHANGE, REMOVE }

private enum class PinStep { VERIFY_CURRENT, CHOOSE_LENGTH, ENTER_NEW, CONFIRM_NEW }

@Composable
private fun PinFlowDialog(
    flow: PinFlow,
    pinStore: AppPinStore,
    currentLength: Int,
    onDismiss: () -> Unit,
    onDone: () -> Unit
) {
    val scope = rememberCoroutineScope()
    val deviceOwnerGate = LocalDeviceOwnerGate.current
    var step by remember {
        mutableStateOf(
            if (flow == PinFlow.SET) PinStep.CHOOSE_LENGTH else PinStep.VERIFY_CURRENT
        )
    }
    var newLength by remember { mutableIntStateOf(4) }
    var entered by remember { mutableStateOf("") }
    var firstEntry by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }

    fun resetEntry(message: String? = null) {
        entered = ""
        error = message
    }

    fun finishRemove() {
        scope.launch {
            withContext(Dispatchers.IO) { pinStore.clear() }
            onDone()
        }
    }

    fun submitCurrent() {
        val pin = entered.toCharArray()
        busy = true
        scope.launch {
            val result = withContext(Dispatchers.IO) { pinStore.verify(pin) }
            pin.fill('0')
            busy = false
            when (result) {
                AppPinStore.VerifyResult.Success -> {
                    resetEntry()
                    if (flow == PinFlow.REMOVE) finishRemove() else step = PinStep.CHOOSE_LENGTH
                }
                AppPinStore.VerifyResult.Wrong -> resetEntry("Wrong PIN. Try again.")
                is AppPinStore.VerifyResult.LockedOut -> resetEntry(
                    "Too many wrong tries. Wait ${result.retryAfterMs / 1000 + 1} seconds."
                )
                AppPinStore.VerifyResult.Unreadable -> resetEntry(
                    "The saved PIN could not be read. Use fingerprint below to reset it."
                )
                AppPinStore.VerifyResult.NotSet -> onDismiss()
            }
        }
    }

    fun submitNew() {
        if (step == PinStep.ENTER_NEW) {
            firstEntry = entered
            step = PinStep.CONFIRM_NEW
            resetEntry()
            return
        }
        if (entered != firstEntry) {
            firstEntry = ""
            step = PinStep.ENTER_NEW
            resetEntry("PINs did not match. Enter the new PIN again.")
            return
        }
        val pin = entered.toCharArray()
        busy = true
        scope.launch {
            val ok = withContext(Dispatchers.IO) { pinStore.setPin(pin) }
            pin.fill('0')
            busy = false
            if (ok) onDone() else resetEntry("The PIN could not be saved.")
        }
    }

    val targetLength = if (step == PinStep.VERIFY_CURRENT) currentLength else newLength
    val title = when (flow) {
        PinFlow.SET -> "Set app PIN"
        PinFlow.CHANGE -> "Change app PIN"
        PinFlow.REMOVE -> "Remove app PIN"
    }
    val instruction = when (step) {
        PinStep.VERIFY_CURRENT -> "Enter your current PIN"
        PinStep.CHOOSE_LENGTH -> "Choose PIN length"
        PinStep.ENTER_NEW -> "Enter new $newLength digit PIN"
        PinStep.CONFIRM_NEW -> "Enter the new PIN again"
    }

    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        title = { Text(title) },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(instruction, style = MaterialTheme.typography.bodyMedium)
                Spacer(Modifier.height(16.dp))
                if (step == PinStep.CHOOSE_LENGTH) {
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        listOf(4, 6).forEach { length ->
                            OutlinedButton(
modifier = Modifier.rgTapAnimation(),onClick = {
                                newLength = length
                                step = PinStep.ENTER_NEW
                                resetEntry()
                            }) {
                                Text("$length digits")
                            }
                        }
                    }
                } else {
                    PinDots(entered = entered.length, length = targetLength)
                    Spacer(Modifier.height(16.dp))
                    if (busy) {
                        CircularProgressIndicator()
                        Spacer(Modifier.height(16.dp))
                    }
                    PinPad(
                        enabled = !busy,
                        onDigit = { digit ->
                            if (entered.length < targetLength) {
                                error = null
                                entered += digit
                                if (entered.length == targetLength) {
                                    if (step == PinStep.VERIFY_CURRENT) {
                                        submitCurrent()
                                    } else {
                                        submitNew()
                                    }
                                }
                            }
                        },
                        onBackspace = { entered = entered.dropLast(1) }
                    )
                }
                error?.let { message ->
                    Spacer(Modifier.height(12.dp))
                    Text(
                        text = message,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error
                    )
                }
                if (step == PinStep.VERIFY_CURRENT) {
                    Spacer(Modifier.height(8.dp))
                    TextButton(
modifier = Modifier.rgTapAnimation(),
                        enabled = !busy,
                        onClick = {
                            deviceOwnerGate.require(
                                title = title,
                                subtitle = "Confirm with fingerprint or screen lock",
                                onDenied = { denied -> error = denied }
                            ) {
                                resetEntry()
                                if (flow == PinFlow.REMOVE) {
                                    finishRemove()
                                } else {
                                    step = PinStep.CHOOSE_LENGTH
                                }
                            }
                        }
                    ) {
                        Text("Use fingerprint instead")
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(
modifier = Modifier.rgTapAnimation(),enabled = !busy, onClick = onDismiss) { Text("Cancel") }
        }
    )
}
