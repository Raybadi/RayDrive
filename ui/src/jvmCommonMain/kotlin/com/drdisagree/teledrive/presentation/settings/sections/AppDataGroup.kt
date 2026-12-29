package com.drdisagree.teledrive.presentation.settings.sections

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.SettingsBackupRestore
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.drdisagree.teledrive.presentation.common.Formatters
import com.drdisagree.teledrive.presentation.settings.AppDataViewModel
import com.drdisagree.teledrive.presentation.settings.SettingsClickRow
import com.drdisagree.teledrive.presentation.settings.SettingsGroup
import com.drdisagree.teledrive.presentation.settings.SettingsSectionTitle
import com.drdisagree.teledrive.presentation.settings.SettingsSwitchRow
import com.drdisagree.teledrive.presentation.tools.FileToolRequest
import com.drdisagree.teledrive.presentation.tools.LocalFileTools
import com.drdisagree.teledrive.resources.Res
import com.drdisagree.teledrive.resources.app_data_auto
import com.drdisagree.teledrive.resources.app_data_auto_text
import com.drdisagree.teledrive.resources.app_data_busy
import com.drdisagree.teledrive.resources.app_data_chats
import com.drdisagree.teledrive.resources.app_data_chats_text
import com.drdisagree.teledrive.resources.app_data_last
import com.drdisagree.teledrive.resources.app_data_never
import com.drdisagree.teledrive.resources.app_data_now
import com.drdisagree.teledrive.resources.app_data_restore
import com.drdisagree.teledrive.resources.app_data_restore_text
import com.drdisagree.teledrive.resources.app_data_title
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel

/** Rules, reminders, smart folders, playlists, tags and chats, kept in the drive for the next phone. */
@Composable
internal fun AppDataGroup(viewModel: AppDataViewModel = koinViewModel()) {
    val prefs = viewModel.preferences.collectAsStateWithLifecycle().value ?: return
    val saved by viewModel.lastSavedAt.collectAsStateWithLifecycle()
    val busy by viewModel.busy.collectAsStateWithLifecycle()
    val tools = LocalFileTools.current
    SettingsSectionTitle(stringResource(Res.string.app_data_title))
    SettingsGroup {
        add {
            SettingsSwitchRow(
                icon = Icons.Filled.CloudSync,
                title = stringResource(Res.string.app_data_auto),
                subtitle = stringResource(Res.string.app_data_auto_text),
                checked = prefs.appDataBackup,
                onChange = { value -> viewModel.update { it.copy(appDataBackup = value) } }
            )
        }
        add {
            SettingsSwitchRow(
                icon = Icons.Filled.AutoAwesome,
                title = stringResource(Res.string.app_data_chats),
                subtitle = stringResource(Res.string.app_data_chats_text),
                checked = prefs.appDataChats,
                onChange = { value -> viewModel.update { it.copy(appDataChats = value) } }
            )
        }
        add {
            SettingsClickRow(
                icon = Icons.Filled.CloudUpload,
                title = stringResource(if (busy) Res.string.app_data_busy else Res.string.app_data_now),
                subtitle = saved?.let { stringResource(Res.string.app_data_last, Formatters.date(it)) }
                    ?: stringResource(Res.string.app_data_never),
                onClick = viewModel::save
            )
        }
        add {
            SettingsClickRow(
                icon = Icons.Filled.SettingsBackupRestore,
                title = stringResource(Res.string.app_data_restore),
                subtitle = stringResource(Res.string.app_data_restore_text),
                onClick = { tools.open(FileToolRequest.RestoreAppData) }
            )
        }
    }
}
