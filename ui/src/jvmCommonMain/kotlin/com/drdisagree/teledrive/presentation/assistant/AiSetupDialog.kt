package com.drdisagree.teledrive.presentation.assistant

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.drdisagree.teledrive.core.ai.AiAccount
import com.drdisagree.teledrive.domain.model.AiProvider
import com.drdisagree.teledrive.presentation.components.dpadExit
import com.drdisagree.teledrive.presentation.platform.LocalUrlOpener
import com.drdisagree.teledrive.presentation.tools.ToolDialog
import com.drdisagree.teledrive.resources.Res
import com.drdisagree.teledrive.resources.ai_error_empty_models
import com.drdisagree.teledrive.resources.ai_setup_check
import com.drdisagree.teledrive.resources.ai_setup_connect
import com.drdisagree.teledrive.resources.ai_setup_get_key
import com.drdisagree.teledrive.resources.ai_setup_key
import com.drdisagree.teledrive.resources.ai_setup_model
import com.drdisagree.teledrive.resources.ai_setup_model_hint
import com.drdisagree.teledrive.resources.ai_setup_text
import com.drdisagree.teledrive.resources.ai_setup_title
import com.drdisagree.teledrive.resources.ai_setup_url
import com.drdisagree.teledrive.resources.ai_setup_url_hint
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AiSetupDialog(onDismiss: () -> Unit, viewModel: AiSetupViewModel = koinViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val saved by viewModel.account.collectAsStateWithLifecycle()
    val urlOpener = LocalUrlOpener.current
    var picked by remember { mutableStateOf<AiProvider?>(null) }
    val provider = picked ?: saved?.provider ?: AiProvider.CLAUDE
    // The stored key is never shown again; leaving the field empty keeps it.
    var typedKey by remember { mutableStateOf("") }
    var typedUrl by remember { mutableStateOf<String?>(null) }
    var model by remember { mutableStateOf<String?>(null) }
    val url = typedUrl ?: saved?.customUrl.orEmpty()
    val key = typedKey.trim().ifEmpty { saved?.takeIf { it.provider == provider }?.apiKey.orEmpty() }
    val complete = if (provider == AiProvider.CUSTOM) url.isNotBlank() else key.isNotEmpty()
    val models = state.models
    val chosen = model ?: saved?.takeIf { it.provider == provider }?.model?.takeIf { models != null && it in models }
        ?: models?.firstOrNull()

    fun account(model: String) = AiAccount(provider, key, model, url.trim())
    fun changed() {
        model = null
        viewModel.reset()
    }

    DisposableEffect(Unit) { onDispose { viewModel.reset() } }

    ToolDialog(
        title = stringResource(Res.string.ai_setup_title),
        confirmLabel = stringResource(if (models == null) Res.string.ai_setup_check else Res.string.ai_setup_connect),
        canConfirm = !state.checking && if (models == null) complete else chosen != null,
        onConfirm = {
            if (models == null) {
                viewModel.check(account(""))
            } else {
                chosen?.let { viewModel.save(account(it)) }
                onDismiss()
            }
        },
        onDismiss = onDismiss
    ) {
        Text(stringResource(Res.string.ai_setup_text))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            AiProvider.entries.forEach { choice ->
                FilterChip(
                    selected = choice == provider,
                    onClick = {
                        picked = choice
                        typedKey = ""
                        changed()
                    },
                    label = { Text(stringResource(choice.titleRes)) }
                )
            }
        }
        if (provider == AiProvider.CUSTOM) {
            OutlinedTextField(
                value = url,
                onValueChange = {
                    typedUrl = it
                    changed()
                },
                singleLine = true,
                label = { Text(stringResource(Res.string.ai_setup_url)) },
                placeholder = { Text(stringResource(Res.string.ai_setup_url_hint)) },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, autoCorrectEnabled = false),
                modifier = Modifier.fillMaxWidth().dpadExit()
            )
        }
        OutlinedTextField(
            value = typedKey,
            onValueChange = {
                typedKey = it
                changed()
            },
            singleLine = true,
            visualTransformation = PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, autoCorrectEnabled = false),
            label = { Text(stringResource(Res.string.ai_setup_key)) },
            placeholder = { if (saved?.provider == provider && key.isNotEmpty()) Text(HIDDEN_KEY) },
            modifier = Modifier.fillMaxWidth().dpadExit()
        )
        provider.keyPage?.let { page ->
            TextButton(onClick = { urlOpener.open(page) }) {
                Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(stringResource(Res.string.ai_setup_get_key))
            }
        }
        if (state.checking) LinearWavyProgressIndicator(Modifier.fillMaxWidth())
        state.problem?.let { Text(it.label(), color = MaterialTheme.colorScheme.error) }
        if (models != null) {
            if (models.isEmpty()) {
                Text(stringResource(Res.string.ai_error_empty_models), color = MaterialTheme.colorScheme.error)
            } else {
                ModelPicker(models, chosen, onPick = { model = it })
            }
        }
    }
}

@Composable
private fun ModelPicker(models: List<String>, chosen: String?, onPick: (String) -> Unit) {
    var filter by remember { mutableStateOf("") }
    val shown = remember(models, filter) { models.filter { it.contains(filter.trim(), ignoreCase = true) } }
    Text(stringResource(Res.string.ai_setup_model), style = MaterialTheme.typography.titleSmall)
    Text(
        stringResource(Res.string.ai_setup_model_hint),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
    if (models.size > FILTER_FROM) {
        OutlinedTextField(
            value = filter,
            onValueChange = { filter = it },
            singleLine = true,
            leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
            modifier = Modifier.fillMaxWidth().dpadExit()
        )
    }
    LazyColumn(Modifier.fillMaxWidth().heightIn(max = 240.dp)) {
        items(shown, key = { it }) { name ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(MaterialTheme.shapes.medium)
                    .selectable(selected = name == chosen, role = Role.RadioButton) { onPick(name) }
                    .padding(horizontal = 4.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                RadioButton(selected = name == chosen, onClick = null)
                Spacer(Modifier.width(12.dp))
                Text(name)
            }
        }
    }
}

private const val HIDDEN_KEY = "••••••••••••"
private const val FILTER_FROM = 8
