package com.drdisagree.teledrive.presentation.assistant

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.AssistChip
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.drdisagree.teledrive.domain.model.AiProvider
import com.drdisagree.teledrive.presentation.tools.ToolDialog
import com.drdisagree.teledrive.resources.Res
import com.drdisagree.teledrive.resources.ai_add_service
import com.drdisagree.teledrive.resources.ai_change_model
import com.drdisagree.teledrive.resources.ai_error_network
import com.drdisagree.teledrive.resources.ai_models_loading
import com.drdisagree.teledrive.resources.ai_short_answers
import com.drdisagree.teledrive.resources.ai_short_answers_text
import com.drdisagree.teledrive.resources.common_save
import org.jetbrains.compose.resources.stringResource

/** Which service and model answers from now on; every service with a key can be picked. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ModelDialog(viewModel: AssistantViewModel, onAddService: () -> Unit, onDismiss: () -> Unit) {
    val services by viewModel.services.collectAsStateWithLifecycle()
    val models by viewModel.models.collectAsStateWithLifecycle()
    val preferences by viewModel.preferences.collectAsStateWithLifecycle()
    var picked by remember { mutableStateOf<AiProvider?>(null) }
    var model by remember { mutableStateOf<String?>(null) }
    val account = services?.all?.firstOrNull { it.provider == picked } ?: services?.active ?: return
    LaunchedEffect(account.provider) { viewModel.loadModels(account.provider) }
    val offered = models[account.provider]
    val chosen = model ?: account.model

    ToolDialog(
        title = stringResource(Res.string.ai_change_model),
        confirmLabel = stringResource(Res.string.common_save),
        onConfirm = {
            viewModel.use(account.copy(model = chosen))
            onDismiss()
        },
        onDismiss = onDismiss
    ) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            services?.all?.forEach { service ->
                FilterChip(
                    selected = service.provider == account.provider,
                    onClick = {
                        picked = service.provider
                        model = null
                    },
                    label = { Text(stringResource(service.provider.titleRes)) }
                )
            }
            AssistChip(
                onClick = onAddService,
                label = { Text(stringResource(Res.string.ai_add_service)) },
                leadingIcon = { Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(16.dp)) }
            )
        }
        when {
            offered == null -> {
                Text(stringResource(Res.string.ai_models_loading), color = MaterialTheme.colorScheme.onSurfaceVariant)
                LinearWavyProgressIndicator(Modifier.fillMaxWidth())
            }

            offered.isEmpty() -> Text(stringResource(Res.string.ai_error_network), color = MaterialTheme.colorScheme.error)
            else -> ModelPicker(offered, chosen, onPick = { model = it })
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .toggleable(
                    value = preferences?.aiShortAnswers == true,
                    role = Role.Switch,
                    onValueChange = viewModel::setShortAnswers
                ),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Text(stringResource(Res.string.ai_short_answers))
                Text(
                    stringResource(Res.string.ai_short_answers_text),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(Modifier.width(12.dp))
            Switch(checked = preferences?.aiShortAnswers == true, onCheckedChange = null)
        }
    }
}
