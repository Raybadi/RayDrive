package com.drdisagree.teledrive.presentation.preview.pdf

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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.drdisagree.teledrive.presentation.tools.PasswordField
import com.drdisagree.teledrive.resources.Res
import com.drdisagree.teledrive.resources.error_incorrect_password
import com.drdisagree.teledrive.resources.lock_open
import com.drdisagree.teledrive.resources.pdf_locked_title
import com.drdisagree.teledrive.resources.pdf_password
import org.jetbrains.compose.resources.stringResource

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun PdfPasswordPrompt(modifier: Modifier, wrong: Boolean, onOpen: (String) -> Unit) {
    var typed by remember { mutableStateOf("") }
    val open = { if (typed.isNotEmpty()) onOpen(typed) }
    Column(
        modifier.fillMaxSize().verticalScroll(rememberScrollState()).imePadding().padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically)
    ) {
        Icon(Icons.Filled.Lock, contentDescription = null, Modifier.size(48.dp), tint = MaterialTheme.colorScheme.primary)
        Text(stringResource(Res.string.pdf_locked_title), style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
        PasswordField(
            typed, { typed = it }, stringResource(Res.string.pdf_password), Modifier.widthIn(max = 320.dp),
            problem = if (wrong) stringResource(Res.string.error_incorrect_password) else null,
            onDone = open
        )
        Button(onClick = open, enabled = typed.isNotEmpty(), shapes = ButtonDefaults.shapes()) { Text(stringResource(Res.string.lock_open)) }
    }
}
