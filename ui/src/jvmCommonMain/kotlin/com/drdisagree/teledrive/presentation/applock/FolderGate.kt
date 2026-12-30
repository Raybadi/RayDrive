package com.drdisagree.teledrive.presentation.applock

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.drdisagree.teledrive.core.security.FolderLock
import com.drdisagree.teledrive.presentation.common.resolve
import com.drdisagree.teledrive.presentation.platform.LocalDeviceOwnerGate
import com.drdisagree.teledrive.presentation.tools.ToolDialog
import com.drdisagree.teledrive.resources.Res
import com.drdisagree.teledrive.resources.common_cancel
import com.drdisagree.teledrive.resources.common_done
import com.drdisagree.teledrive.resources.lock_gate_fingerprint_text
import com.drdisagree.teledrive.resources.lock_gate_title
import com.drdisagree.teledrive.resources.lock_open
import com.drdisagree.teledrive.resources.lock_use_fingerprint
import com.drdisagree.teledrive.resources.lock_use_pin
import com.drdisagree.teledrive.resources.pin_forgot
import com.drdisagree.teledrive.resources.pin_forgot_fingerprint
import com.drdisagree.teledrive.resources.pin_forgot_sign_out
import com.drdisagree.teledrive.resources.pin_label
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel

/** Stands where the content of a locked folder would be until the PIN is right. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun FolderGate(modifier: Modifier = Modifier, viewModel: FolderPinViewModel = koinViewModel()) {
    val owner = LocalDeviceOwnerGate.current
    val problem by viewModel.problem.collectAsStateWithLifecycle()
    val checking by viewModel.checking.collectAsStateWithLifecycle()
    var pin by remember { mutableStateOf("") }
    var forgotten by remember { mutableStateOf(false) }
    val title = stringResource(Res.string.lock_gate_title)
    val subtitle = stringResource(Res.string.lock_gate_fingerprint_text)
    val usePin = stringResource(Res.string.lock_use_pin)
    fun recognise(then: () -> Unit = {}) = owner.recognise(title, subtitle, usePin) {
        viewModel.openForOwner()
        then()
    }
    LaunchedEffect(Unit) {
        viewModel.load()
        if (owner.canRecognise) recognise()
    }
    LaunchedEffect(problem) { if (problem != null) pin = "" }

    if (forgotten) ToolDialog(
        title = stringResource(Res.string.pin_forgot),
        confirmLabel = stringResource(if (owner.canRecognise) Res.string.lock_use_fingerprint else Res.string.common_done),
        dismissLabel = if (owner.canRecognise) stringResource(Res.string.common_cancel) else null,
        onConfirm = {
            forgotten = false
            if (owner.canRecognise) recognise()
        },
        onDismiss = { forgotten = false }
    ) {
        Text(stringResource(if (owner.canRecognise) Res.string.pin_forgot_fingerprint else Res.string.pin_forgot_sign_out))
    }

    Column(
        modifier.fillMaxSize().verticalScroll(rememberScrollState()).imePadding().padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically)
    ) {
        Icon(Icons.Filled.Lock, contentDescription = null, Modifier.size(56.dp), tint = MaterialTheme.colorScheme.primary)
        Text(title, style = MaterialTheme.typography.headlineSmall)
        val open = { if (pin.length >= FolderLock.MIN_PIN) viewModel.check(pin) }
        PinField(
            value = pin,
            onChange = {
                pin = it
                if (it.isNotEmpty()) viewModel.clearProblem()
            },
            label = stringResource(Res.string.pin_label),
            enabled = !checking,
            problem = problem?.resolve(),
            onDone = open,
            modifier = Modifier.widthIn(max = 320.dp)
        )
        Button(
            onClick = open,
            enabled = !checking && pin.length >= FolderLock.MIN_PIN,
            shapes = ButtonDefaults.shapes()
        ) { Text(stringResource(Res.string.lock_open)) }
        if (owner.canRecognise) {
            TextButton(onClick = { recognise() }) { Text(stringResource(Res.string.lock_use_fingerprint)) }
        }
        TextButton(onClick = { forgotten = true }) { Text(stringResource(Res.string.pin_forgot)) }
    }
}
