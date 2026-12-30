package com.drdisagree.teledrive.presentation.tools

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import com.drdisagree.teledrive.presentation.components.dpadExit
import com.drdisagree.teledrive.resources.Res
import com.drdisagree.teledrive.resources.link_field
import com.drdisagree.teledrive.resources.link_hint
import com.drdisagree.teledrive.resources.link_only_https
import com.drdisagree.teledrive.resources.link_start
import com.drdisagree.teledrive.resources.link_title
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel

@Composable
internal fun FromLinkDialog(folderId: String?, onDismiss: () -> Unit, viewModel: LinksViewModel = koinViewModel()) {
    var link by rememberSaveable { mutableStateOf("") }
    val clean = link.trim()
    val wrong = clean.isNotEmpty() && !clean.startsWith("https://", ignoreCase = true)
    ToolDialog(
        title = stringResource(Res.string.link_title),
        confirmLabel = stringResource(Res.string.link_start),
        canConfirm = clean.length > "https://".length && !wrong,
        onConfirm = {
            viewModel.start(clean, folderId)
            onDismiss()
        },
        onDismiss = onDismiss
    ) {
        OutlinedTextField(
            value = link,
            onValueChange = { link = it },
            singleLine = true,
            label = { Text(stringResource(Res.string.link_field)) },
            placeholder = { Text("https://") },
            isError = wrong,
            supportingText = if (wrong) ({ Text(stringResource(Res.string.link_only_https)) }) else null,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
            modifier = Modifier.fillMaxWidth().dpadExit()
        )
        Text(
            stringResource(Res.string.link_hint),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        LinkDownloadList(viewModel)
    }
}
