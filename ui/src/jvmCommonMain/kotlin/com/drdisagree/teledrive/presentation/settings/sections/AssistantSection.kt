package com.drdisagree.teledrive.presentation.settings.sections

import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ShortText
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.ImageSearch
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Lightbulb
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.TextFields
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.drdisagree.teledrive.domain.model.AiProvider
import com.drdisagree.teledrive.presentation.assistant.AiSetupDialog
import com.drdisagree.teledrive.presentation.assistant.AiSetupViewModel
import com.drdisagree.teledrive.presentation.assistant.MemoriesDialog
import com.drdisagree.teledrive.presentation.assistant.titleRes
import com.drdisagree.teledrive.presentation.components.ConfirmDialog
import com.drdisagree.teledrive.presentation.platform.LocalPlatformCapabilities
import com.drdisagree.teledrive.presentation.settings.SettingsClickRow
import com.drdisagree.teledrive.presentation.settings.SettingsGroup
import com.drdisagree.teledrive.presentation.settings.SettingsSectionTitle
import com.drdisagree.teledrive.presentation.settings.SettingsSwitchRow
import com.drdisagree.teledrive.presentation.settings.SettingsUiState
import com.drdisagree.teledrive.presentation.settings.SettingsViewModel
import com.drdisagree.teledrive.resources.Res
import com.drdisagree.teledrive.resources.ai_add_service
import com.drdisagree.teledrive.resources.ai_settings_auto
import com.drdisagree.teledrive.resources.ai_settings_auto_text
import com.drdisagree.teledrive.resources.ai_settings_not_connected
import com.drdisagree.teledrive.resources.ai_settings_permissions
import com.drdisagree.teledrive.resources.ai_settings_privacy
import com.drdisagree.teledrive.resources.ai_settings_read
import com.drdisagree.teledrive.resources.ai_settings_read_text
import com.drdisagree.teledrive.resources.ai_settings_remove
import com.drdisagree.teledrive.resources.ai_settings_remove_text
import com.drdisagree.teledrive.resources.ai_settings_remove_title
import com.drdisagree.teledrive.resources.ai_settings_service
import com.drdisagree.teledrive.resources.ai_settings_using
import com.drdisagree.teledrive.resources.ai_short_answers
import com.drdisagree.teledrive.resources.ai_short_answers_text
import com.drdisagree.teledrive.resources.ai_title
import com.drdisagree.teledrive.resources.autotasks_summary
import com.drdisagree.teledrive.resources.autotasks_title
import com.drdisagree.teledrive.resources.hints_setting
import com.drdisagree.teledrive.resources.hints_setting_text
import com.drdisagree.teledrive.resources.memory_count
import com.drdisagree.teledrive.resources.memory_none
import com.drdisagree.teledrive.resources.memory_title
import com.drdisagree.teledrive.resources.settings_photo_labels
import com.drdisagree.teledrive.resources.settings_photo_labels_text
import com.drdisagree.teledrive.resources.settings_photo_text
import com.drdisagree.teledrive.resources.settings_photo_text_text
import com.drdisagree.teledrive.resources.settings_smart_search
import com.drdisagree.teledrive.resources.settings_smart_search_text
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel

@Composable
internal fun AssistantSection(
    state: SettingsUiState,
    viewModel: SettingsViewModel,
    onOpenTasks: () -> Unit,
    setup: AiSetupViewModel = koinViewModel()
) {
    val accounts by setup.accounts.collectAsStateWithLifecycle()
    val prefs = state.preferences
    var settingUp by rememberSaveable { mutableStateOf(false) }
    var removing by remember { mutableStateOf<AiProvider?>(null) }

    SettingsGroup {
        accounts.all.forEach { account ->
            add {
                val using = account == accounts.active
                SettingsClickRow(
                    icon = if (using) Icons.Filled.CheckCircle else Icons.Filled.Key,
                    title = stringResource(account.provider.titleRes),
                    subtitle = if (using) stringResource(Res.string.ai_settings_using, account.model) else account.model,
                    onClick = { setup.use(account.provider) },
                    trailing = {
                        IconButton(onClick = { removing = account.provider }) {
                            Icon(
                                Icons.Filled.DeleteOutline,
                                contentDescription = stringResource(Res.string.ai_settings_remove),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                )
            }
        }
        add {
            SettingsClickRow(
                icon = Icons.Filled.Add,
                title = stringResource(
                    if (accounts.all.isEmpty()) Res.string.ai_settings_service else Res.string.ai_add_service
                ),
                subtitle = if (accounts.all.isEmpty()) stringResource(Res.string.ai_settings_not_connected) else null,
                onClick = { settingUp = true }
            )
        }
    }
    val memories by setup.memories.collectAsStateWithLifecycle()
    var showingMemories by rememberSaveable { mutableStateOf(false) }
    if (showingMemories) MemoriesDialog(memories, setup::rememberThis, setup::forget, onDismiss = { showingMemories = false })
    SettingsSectionTitle(stringResource(Res.string.ai_title))
    SettingsGroup {
        add {
            SettingsClickRow(
                icon = Icons.Filled.Schedule,
                title = stringResource(Res.string.autotasks_title),
                subtitle = stringResource(Res.string.autotasks_summary),
                onClick = onOpenTasks
            )
        }
        add {
            SettingsClickRow(
                icon = Icons.Filled.Psychology,
                title = stringResource(Res.string.memory_title),
                subtitle = if (memories.isEmpty()) stringResource(Res.string.memory_none)
                else pluralStringResource(Res.plurals.memory_count, memories.size, memories.size),
                onClick = { showingMemories = true }
            )
        }
        add {
            SettingsSwitchRow(
                icon = Icons.Filled.Lightbulb,
                title = stringResource(Res.string.hints_setting),
                subtitle = stringResource(Res.string.hints_setting_text),
                checked = prefs.aiSuggestions,
                onChange = { value -> viewModel.update { it.copy(aiSuggestions = value) } }
            )
        }
    }
    SettingsSectionTitle(stringResource(Res.string.ai_settings_permissions))
    SettingsGroup {
        add {
            SettingsSwitchRow(
                icon = Icons.AutoMirrored.Filled.ShortText,
                title = stringResource(Res.string.ai_short_answers),
                subtitle = stringResource(Res.string.ai_short_answers_text),
                checked = prefs.aiShortAnswers,
                onChange = { value -> viewModel.update { it.copy(aiShortAnswers = value) } }
            )
        }
        add {
            SettingsSwitchRow(
                icon = Icons.Filled.Bolt,
                title = stringResource(Res.string.ai_settings_auto),
                subtitle = stringResource(Res.string.ai_settings_auto_text),
                checked = prefs.aiAutoApply,
                onChange = { value -> viewModel.update { it.copy(aiAutoApply = value) } }
            )
        }
        add {
            SettingsSwitchRow(
                icon = Icons.Filled.Visibility,
                title = stringResource(Res.string.ai_settings_read),
                subtitle = stringResource(Res.string.ai_settings_read_text),
                checked = prefs.aiReadContents,
                onChange = { value -> viewModel.update { it.copy(aiReadContents = value) } }
            )
        }
    }
    Text(
        stringResource(Res.string.ai_settings_privacy),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(horizontal = 32.dp, vertical = 16.dp)
    )

    val readPhotos by setup.readPhotos.collectAsStateWithLifecycle()
    val labelledPhotos by setup.labelledPhotos.collectAsStateWithLifecycle()
    val canReadPhotos = LocalPlatformCapabilities.current.supportsPhotoText
    SettingsSectionTitle(stringResource(Res.string.settings_smart_search))
    SettingsGroup {
        add {
            SettingsSwitchRow(
                icon = Icons.Filled.Search,
                title = stringResource(Res.string.settings_smart_search),
                subtitle = stringResource(Res.string.settings_smart_search_text),
                checked = prefs.smartSearch,
                onChange = { value -> viewModel.update { it.copy(smartSearch = value) } }
            )
        }
        add(visible = canReadPhotos) {
            SettingsSwitchRow(
                icon = Icons.Filled.TextFields,
                title = stringResource(Res.string.settings_photo_text),
                subtitle = stringResource(Res.string.settings_photo_text_text, readPhotos),
                checked = prefs.readPhotoText,
                onChange = { value -> viewModel.update { it.copy(readPhotoText = value) } }
            )
        }
        add(visible = canReadPhotos) {
            SettingsSwitchRow(
                icon = Icons.Filled.ImageSearch,
                title = stringResource(Res.string.settings_photo_labels),
                subtitle = stringResource(Res.string.settings_photo_labels_text, labelledPhotos),
                checked = prefs.recognizePhotos,
                onChange = { value -> viewModel.update { it.copy(recognizePhotos = value) } }
            )
        }
    }

    if (settingUp) AiSetupDialog(onDismiss = { settingUp = false }, viewModel = setup)
    removing?.let { provider ->
        ConfirmDialog(
            title = stringResource(Res.string.ai_settings_remove_title),
            message = stringResource(Res.string.ai_settings_remove_text),
            confirmLabel = stringResource(Res.string.ai_settings_remove),
            destructive = true,
            onConfirm = {
                removing = null
                setup.remove(provider)
            },
            onDismiss = { removing = null }
        )
    }
}
