package com.drdisagree.teledrive.presentation.settings.sections

import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.TextFields
import androidx.compose.material.icons.filled.Visibility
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
import com.drdisagree.teledrive.presentation.assistant.AiSetupDialog
import com.drdisagree.teledrive.presentation.assistant.AiSetupViewModel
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
import com.drdisagree.teledrive.resources.settings_photo_text
import com.drdisagree.teledrive.resources.settings_photo_text_text
import com.drdisagree.teledrive.resources.settings_smart_search
import com.drdisagree.teledrive.resources.settings_smart_search_text
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel

@Composable
internal fun AssistantSection(
    state: SettingsUiState,
    viewModel: SettingsViewModel,
    setup: AiSetupViewModel = koinViewModel()
) {
    val account by setup.account.collectAsStateWithLifecycle()
    val prefs = state.preferences
    var settingUp by rememberSaveable { mutableStateOf(false) }
    var confirmRemove by remember { mutableStateOf(false) }

    SettingsGroup {
        add {
            SettingsClickRow(
                icon = Icons.Filled.Key,
                title = stringResource(Res.string.ai_settings_service),
                subtitle = account?.let { stringResource(it.provider.titleRes) + " · " + it.model }
                    ?: stringResource(Res.string.ai_settings_not_connected),
                onClick = { settingUp = true }
            )
        }
        add(visible = account != null) {
            SettingsClickRow(
                icon = Icons.Filled.DeleteOutline,
                title = stringResource(Res.string.ai_settings_remove),
                titleColor = MaterialTheme.colorScheme.error,
                onClick = { confirmRemove = true }
            )
        }
    }
    SettingsSectionTitle(stringResource(Res.string.ai_settings_permissions))
    SettingsGroup {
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
    }

    if (settingUp) AiSetupDialog(onDismiss = { settingUp = false }, viewModel = setup)
    if (confirmRemove) {
        ConfirmDialog(
            title = stringResource(Res.string.ai_settings_remove_title),
            message = stringResource(Res.string.ai_settings_remove_text),
            confirmLabel = stringResource(Res.string.ai_settings_remove),
            destructive = true,
            onConfirm = {
                confirmRemove = false
                setup.remove()
            },
            onDismiss = { confirmRemove = false }
        )
    }
}
