package com.drdisagree.teledrive.presentation.applock

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import com.drdisagree.teledrive.core.security.FolderLock
import com.drdisagree.teledrive.presentation.components.dpadExit

/** Digits only, never shown and never offered to a password manager as a login. */
@Composable
internal fun PinField(
    value: String,
    onChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    problem: String? = null,
    onDone: (() -> Unit)? = null
) = OutlinedTextField(
    value = value,
    onValueChange = { typed -> onChange(typed.filter { it in '0'..'9' }.take(FolderLock.MAX_PIN)) },
    label = { Text(label) },
    enabled = enabled,
    singleLine = true,
    isError = problem != null,
    supportingText = problem?.let { { Text(it) } },
    visualTransformation = PasswordVisualTransformation(),
    keyboardOptions = KeyboardOptions(
        keyboardType = KeyboardType.NumberPassword,
        imeAction = if (onDone != null) ImeAction.Done else ImeAction.Next
    ),
    keyboardActions = KeyboardActions(onDone = { onDone?.invoke() }),
    modifier = modifier.fillMaxWidth().dpadExit()
)
