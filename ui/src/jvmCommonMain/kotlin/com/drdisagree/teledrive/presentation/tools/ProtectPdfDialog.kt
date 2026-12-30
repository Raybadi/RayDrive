package com.drdisagree.teledrive.presentation.tools

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.drdisagree.teledrive.presentation.common.resolve
import com.drdisagree.teledrive.presentation.components.dpadExit
import com.drdisagree.teledrive.resources.Res
import com.drdisagree.teledrive.resources.pdf_locked_name
import com.drdisagree.teledrive.resources.pdf_make
import com.drdisagree.teledrive.resources.pdf_open_name
import com.drdisagree.teledrive.resources.pdf_password
import com.drdisagree.teledrive.resources.pdf_password_again
import com.drdisagree.teledrive.resources.pdf_password_differs
import com.drdisagree.teledrive.resources.pdf_protect
import com.drdisagree.teledrive.resources.pdf_protect_text
import com.drdisagree.teledrive.resources.pdf_unprotect
import com.drdisagree.teledrive.resources.pdf_unprotect_text
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel

/** Gives a PDF a password, or takes it off one that has it. */
@Composable
internal fun ProtectPdfDialog(fileId: String, onDismiss: () -> Unit, viewModel: PaperViewModel = koinViewModel()) {
    val file by remember(fileId) { viewModel.observeFile(fileId) }.collectAsStateWithLifecycle(null)
    val state by viewModel.state.collectAsStateWithLifecycle()
    val locked by viewModel.locked.collectAsStateWithLifecycle()
    var password by remember { mutableStateOf("") }
    var again by remember { mutableStateOf("") }
    LaunchedEffect(fileId) {
        viewModel.reset()
        viewModel.lookForPassword(fileId)
    }
    LaunchedEffect(state.done) { if (state.done) onDismiss() }
    val base = file?.name?.substringBeforeLast('.').orEmpty()
    val name = stringResource(if (locked == true) Res.string.pdf_open_name else Res.string.pdf_locked_name, base)

    ToolDialog(
        title = stringResource(if (locked == true) Res.string.pdf_unprotect else Res.string.pdf_protect),
        confirmLabel = stringResource(Res.string.pdf_make),
        canConfirm = !state.busy && password.isNotEmpty() && (locked == true || locked == false && password == again),
        onConfirm = {
            file?.let { if (locked == true) viewModel.unprotect(it, password, name) else viewModel.protect(it, password, name) }
        },
        onOutside = { if (!state.busy) onDismiss() },
        onDismiss = onDismiss
    ) {
        if (locked != null) {
            Text(stringResource(if (locked == true) Res.string.pdf_unprotect_text else Res.string.pdf_protect_text))
            PasswordField(password, { password = it }, stringResource(Res.string.pdf_password), enabled = !state.busy)
            if (locked == false) PasswordField(
                again, { again = it }, stringResource(Res.string.pdf_password_again), enabled = !state.busy,
                problem = if (again.isNotEmpty() && again.length >= password.length && again != password) {
                    stringResource(Res.string.pdf_password_differs)
                } else {
                    null
                }
            )
        }
        state.problem?.let { Text(it.resolve(), color = MaterialTheme.colorScheme.error) }
        if (state.busy) Working()
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun Working() = LinearWavyProgressIndicator(Modifier.fillMaxWidth())

@Composable
internal fun PasswordField(
    value: String,
    onChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    problem: String? = null,
    onDone: (() -> Unit)? = null
) = OutlinedTextField(
    value = value,
    onValueChange = onChange,
    label = { Text(label) },
    enabled = enabled,
    singleLine = true,
    isError = problem != null,
    supportingText = problem?.let { { Text(it) } },
    visualTransformation = PasswordVisualTransformation(),
    keyboardOptions = KeyboardOptions(
        keyboardType = KeyboardType.Password,
        imeAction = if (onDone != null) ImeAction.Done else ImeAction.Next
    ),
    keyboardActions = KeyboardActions(onDone = { onDone?.invoke() }),
    modifier = modifier.fillMaxWidth().dpadExit()
)
