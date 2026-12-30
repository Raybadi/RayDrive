package com.drdisagree.teledrive.presentation.applock

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.drdisagree.teledrive.core.security.FolderLock
import com.drdisagree.teledrive.presentation.common.resolve
import com.drdisagree.teledrive.presentation.platform.LocalDeviceOwnerGate
import com.drdisagree.teledrive.presentation.tools.ToolDialog
import com.drdisagree.teledrive.resources.Res
import com.drdisagree.teledrive.resources.common_next
import com.drdisagree.teledrive.resources.lock_action
import com.drdisagree.teledrive.resources.lock_folder
import com.drdisagree.teledrive.resources.lock_gate_fingerprint_text
import com.drdisagree.teledrive.resources.lock_remove
import com.drdisagree.teledrive.resources.lock_remove_action
import com.drdisagree.teledrive.resources.lock_remove_text
import com.drdisagree.teledrive.resources.lock_text
import com.drdisagree.teledrive.resources.lock_use_fingerprint
import com.drdisagree.teledrive.resources.lock_use_pin
import com.drdisagree.teledrive.resources.pin_again
import com.drdisagree.teledrive.resources.pin_change
import com.drdisagree.teledrive.resources.pin_differs
import com.drdisagree.teledrive.resources.pin_label
import com.drdisagree.teledrive.resources.pin_new
import com.drdisagree.teledrive.resources.pin_new_text
import com.drdisagree.teledrive.resources.pin_save
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel

/** Locks a folder, and asks for a PIN first when there is none yet. */
@Composable
internal fun LockFolderDialog(folderId: String, onDismiss: () -> Unit, viewModel: FolderPinViewModel = koinViewModel()) {
    LaunchedEffect(Unit) { viewModel.load() }
    val hasPin = viewModel.hasPin.collectAsStateWithLifecycle().value ?: return
    if (!hasPin) {
        NewPinDialog(stringResource(Res.string.lock_folder), viewModel, onDismiss) {
            viewModel.lock(folderId)
            onDismiss()
        }
        return
    }
    ToolDialog(
        title = stringResource(Res.string.lock_folder),
        confirmLabel = stringResource(Res.string.lock_action),
        onConfirm = {
            viewModel.lock(folderId)
            onDismiss()
        },
        onDismiss = onDismiss
    ) { LockExplanation() }
}

/** Takes the lock off for good, which needs the PIN like opening does. */
@Composable
internal fun UnlockFolderDialog(folderId: String, onDismiss: () -> Unit, viewModel: FolderPinViewModel = koinViewModel()) =
    OldPinDialog(
        title = stringResource(Res.string.lock_remove),
        confirm = stringResource(Res.string.lock_remove_action),
        text = stringResource(Res.string.lock_remove_text),
        viewModel = viewModel,
        onDismiss = onDismiss
    ) {
        viewModel.unlock(folderId)
        onDismiss()
    }

@Composable
internal fun ChangePinDialog(onDismiss: () -> Unit, viewModel: FolderPinViewModel = koinViewModel()) {
    var known by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { viewModel.load() }
    val hasPin = viewModel.hasPin.collectAsStateWithLifecycle().value ?: return
    if (hasPin && !known) {
        OldPinDialog(
            title = stringResource(Res.string.pin_change),
            confirm = stringResource(Res.string.common_next),
            text = null,
            viewModel = viewModel,
            onDismiss = onDismiss
        ) { known = true }
    } else {
        NewPinDialog(stringResource(Res.string.pin_change), viewModel, onDismiss, onSet = onDismiss)
    }
}

@Composable
private fun OldPinDialog(
    title: String,
    confirm: String,
    text: String?,
    viewModel: FolderPinViewModel,
    onDismiss: () -> Unit,
    onRight: () -> Unit
) {
    val owner = LocalDeviceOwnerGate.current
    val problem by viewModel.problem.collectAsStateWithLifecycle()
    val checking by viewModel.checking.collectAsStateWithLifecycle()
    var pin by remember { mutableStateOf("") }
    val subtitle = stringResource(Res.string.lock_gate_fingerprint_text)
    val usePin = stringResource(Res.string.lock_use_pin)
    LaunchedEffect(Unit) { viewModel.clearProblem() }
    LaunchedEffect(problem) { if (problem != null) pin = "" }
    ToolDialog(
        title = title,
        confirmLabel = confirm,
        canConfirm = !checking && pin.length >= FolderLock.MIN_PIN,
        onConfirm = { viewModel.check(pin, onRight) },
        onDismiss = onDismiss
    ) {
        text?.let { Text(it) }
        PinField(
            value = pin,
            onChange = {
                pin = it
                if (it.isNotEmpty()) viewModel.clearProblem()
            },
            label = stringResource(Res.string.pin_label),
            enabled = !checking,
            problem = problem?.resolve(),
            onDone = { if (pin.length >= FolderLock.MIN_PIN) viewModel.check(pin, onRight) }
        )
        if (owner.canRecognise) TextButton(onClick = {
            owner.recognise(title, subtitle, usePin) {
                viewModel.openForOwner()
                onRight()
            }
        }) { Text(stringResource(Res.string.lock_use_fingerprint)) }
    }
}

@Composable
private fun NewPinDialog(title: String, viewModel: FolderPinViewModel, onDismiss: () -> Unit, onSet: () -> Unit) {
    val checking by viewModel.checking.collectAsStateWithLifecycle()
    var pin by remember { mutableStateOf("") }
    var again by remember { mutableStateOf("") }
    val matches = pin.length >= FolderLock.MIN_PIN && pin == again
    ToolDialog(
        title = title,
        confirmLabel = stringResource(Res.string.pin_save),
        canConfirm = matches && !checking,
        onConfirm = { viewModel.setPin(pin, onSet) },
        onDismiss = onDismiss
    ) {
        LockExplanation()
        Text(stringResource(Res.string.pin_new_text, FolderLock.MIN_PIN))
        PinField(pin, { pin = it }, stringResource(Res.string.pin_new))
        PinField(
            again, { again = it }, stringResource(Res.string.pin_again),
            problem = if (again.length >= pin.length && again.isNotEmpty() && again != pin) stringResource(Res.string.pin_differs) else null,
            onDone = { if (matches) viewModel.setPin(pin, onSet) }
        )
    }
}

@Composable
private fun LockExplanation() = Text(stringResource(Res.string.lock_text), color = MaterialTheme.colorScheme.onSurfaceVariant)
