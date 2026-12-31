package com.drdisagree.teledrive.presentation.applock

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import org.jetbrains.compose.resources.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.drdisagree.teledrive.core.security.AppPinStore
import com.drdisagree.teledrive.presentation.platform.LocalDeviceOwnerGate
import com.drdisagree.teledrive.resources.Res
import com.drdisagree.teledrive.resources.lock_prompt_title
import com.drdisagree.teledrive.resources.lock_screen_title
import com.drdisagree.teledrive.resources.lock_unlock
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.koin.compose.koinInject
import com.drdisagree.teledrive.presentation.components.rgTapAnimation

/**
 * Falls back to the device credential when biometrics are unavailable or locked out.
 * H Drive: when an app PIN is set it is offered first as an alternative to
 * fingerprint; fingerprint / screen lock remains available and is also the recovery
 * path for a forgotten PIN (it clears the PIN, then unlocks).
 */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun LockScreen(onUnlocked: () -> Unit) {
    val deviceOwnerGate = LocalDeviceOwnerGate.current
    val pinStore = koinInject<AppPinStore>()
    val pinState by pinStore.state.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    var statusText by remember { mutableStateOf<String?>(null) }
    var promptTrigger by remember { mutableIntStateOf(0) }
    var entered by remember { mutableStateOf("") }
    var checking by remember { mutableStateOf(false) }
    val promptTitle = stringResource(Res.string.lock_prompt_title)

    LaunchedEffect(promptTrigger) {
        // With a PIN set, wait for the PIN instead of jumping straight to fingerprint.
        if (promptTrigger == 0 && pinState.isSet) return@LaunchedEffect
        deviceOwnerGate.require(
            title = promptTitle,
            subtitle = "",
            onDenied = { error -> statusText = error }
        ) {
            onUnlocked()
        }
    }

    fun submitPin() {
        val pin = entered.toCharArray()
        entered = ""
        checking = true
        scope.launch {
            val result = withContext(Dispatchers.IO) { pinStore.verify(pin) }
            pin.fill('0')
            checking = false
            when (result) {
                AppPinStore.VerifyResult.Success -> onUnlocked()
                AppPinStore.VerifyResult.Wrong -> statusText = "Wrong PIN. Try again."
                is AppPinStore.VerifyResult.LockedOut ->
                    statusText =
                        "Too many wrong tries. Wait ${result.retryAfterMs / 1000 + 1} seconds, " +
                                "or use fingerprint."
                AppPinStore.VerifyResult.Unreadable ->
                    statusText = "The saved PIN could not be read. Use fingerprint to reset it."
                AppPinStore.VerifyResult.NotSet -> statusText = null
            }
        }
    }

    Surface(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .verticalScroll(rememberScrollState())
                .padding(32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = Icons.Filled.Lock,
                contentDescription = null,
                modifier = Modifier.size(56.dp),
                tint = MaterialTheme.colorScheme.primary
            )
            Spacer(Modifier.height(20.dp))
            Text(
                text = stringResource(Res.string.lock_screen_title),
                style = MaterialTheme.typography.titleLarge
            )
            statusText?.let { message ->
                Spacer(Modifier.height(8.dp))
                Text(
                    text = message,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (pinState.isSet) {
                Spacer(Modifier.height(24.dp))
                Text(
                    text = "Enter PIN",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(14.dp))
                PinDots(entered = entered.length, length = pinState.length)
                Spacer(Modifier.height(18.dp))
                if (checking) {
                    CircularProgressIndicator()
                    Spacer(Modifier.height(18.dp))
                }
                PinPad(
                    enabled = !checking,
                    onDigit = { digit ->
                        if (entered.length < pinState.length) {
                            statusText = null
                            entered += digit
                            if (entered.length == pinState.length) submitPin()
                        }
                    },
                    onBackspace = { entered = entered.dropLast(1) }
                )
                Spacer(Modifier.height(10.dp))
                TextButton(
modifier = Modifier.rgTapAnimation(),
                    enabled = !checking,
                    onClick = {
                        deviceOwnerGate.require(
                            title = "Reset app PIN",
                            subtitle = "Confirm with fingerprint or screen lock",
                            onDenied = { error -> statusText = error }
                        ) {
                            scope.launch {
                                withContext(Dispatchers.IO) { pinStore.clear() }
                                onUnlocked()
                            }
                        }
                    }
                ) {
                    Text("Forgot PIN?")
                }
            }
            Spacer(Modifier.height(20.dp))
            Button(
modifier = Modifier.rgTapAnimation(),
                onClick = { promptTrigger++ },
                shapes = ButtonDefaults.shapes()
            ) {
                Icon(Icons.Filled.Fingerprint, contentDescription = null)
                Spacer(Modifier.size(8.dp))
                Text(stringResource(Res.string.lock_unlock))
            }
        }
    }
}
