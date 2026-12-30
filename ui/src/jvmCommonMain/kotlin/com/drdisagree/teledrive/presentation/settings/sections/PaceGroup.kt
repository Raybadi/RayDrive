package com.drdisagree.teledrive.presentation.settings.sections

import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.drdisagree.teledrive.domain.model.UserPreferences
import com.drdisagree.teledrive.presentation.common.Formatters
import com.drdisagree.teledrive.presentation.components.ChoiceDialog
import com.drdisagree.teledrive.presentation.settings.SettingsClickRow
import com.drdisagree.teledrive.presentation.settings.SettingsGroup
import com.drdisagree.teledrive.presentation.settings.SettingsSwitchRow
import com.drdisagree.teledrive.resources.Res
import com.drdisagree.teledrive.resources.pace_backup_waits
import com.drdisagree.teledrive.resources.pace_backup_waits_summary
import com.drdisagree.teledrive.resources.pace_download
import com.drdisagree.teledrive.resources.pace_free_hours
import com.drdisagree.teledrive.resources.pace_free_hours_summary
import com.drdisagree.teledrive.resources.pace_from
import com.drdisagree.teledrive.resources.pace_hours
import com.drdisagree.teledrive.resources.pace_proxy_note
import com.drdisagree.teledrive.resources.pace_title
import com.drdisagree.teledrive.resources.pace_unlimited
import com.drdisagree.teledrive.resources.pace_until
import com.drdisagree.teledrive.resources.pace_upload
import org.jetbrains.compose.resources.stringResource

/** How fast files travel, and the hours in which they may take all there is. */
@Composable
internal fun PaceGroup(prefs: UserPreferences, update: ((UserPreferences) -> UserPreferences) -> Unit) {
    var choosing by remember { mutableStateOf<Choice?>(null) }
    val hours = (0..23).map { it to "%02d.00".format(it) }
    when (choosing) {
        Choice.UPLOAD -> ChoiceDialog(
            stringResource(Res.string.pace_upload), SPEEDS.map { it to speedLabel(it) }, prefs.uploadLimitKb,
            onSelect = { picked -> update { it.copy(uploadLimitKb = picked) }.also { choosing = null } }, onDismiss = { choosing = null }
        )
        Choice.DOWNLOAD -> ChoiceDialog(
            stringResource(Res.string.pace_download), SPEEDS.map { it to speedLabel(it) }, prefs.downloadLimitKb,
            onSelect = { picked -> update { it.copy(downloadLimitKb = picked) }.also { choosing = null } }, onDismiss = { choosing = null }
        )
        Choice.START -> ChoiceDialog(
            stringResource(Res.string.pace_from), hours, prefs.freeHoursStart,
            onSelect = { picked -> update { it.copy(freeHoursStart = picked) }.also { choosing = Choice.END } }, onDismiss = { choosing = null }
        )
        Choice.END -> ChoiceDialog(
            stringResource(Res.string.pace_until), hours, prefs.freeHoursEnd,
            onSelect = { picked -> update { it.copy(freeHoursEnd = picked) }.also { choosing = null } }, onDismiss = { choosing = null }
        )
        null -> Unit
    }
    SettingsGroup(stringResource(Res.string.pace_title)) {
        add {
            SettingsClickRow(
                icon = Icons.Filled.CloudUpload,
                title = stringResource(Res.string.pace_upload),
                subtitle = speedLabel(prefs.uploadLimitKb),
                onClick = { choosing = Choice.UPLOAD }
            )
        }
        add {
            SettingsClickRow(
                icon = Icons.Filled.CloudDownload,
                title = stringResource(Res.string.pace_download),
                subtitle = speedLabel(prefs.downloadLimitKb),
                onClick = { choosing = Choice.DOWNLOAD }
            )
        }
        add {
            SettingsSwitchRow(
                icon = Icons.Filled.Bedtime,
                title = stringResource(Res.string.pace_free_hours),
                subtitle = stringResource(Res.string.pace_free_hours_summary),
                checked = prefs.freeHoursEnabled,
                onChange = { value -> update { it.copy(freeHoursEnabled = value) } }
            )
        }
        add(visible = prefs.freeHoursEnabled) {
            SettingsClickRow(
                icon = Icons.Filled.Schedule,
                title = stringResource(Res.string.pace_hours),
                subtitle = "%02d.00 – %02d.00".format(prefs.freeHoursStart, prefs.freeHoursEnd),
                onClick = { choosing = Choice.START }
            )
        }
        add(visible = prefs.freeHoursEnabled) {
            SettingsSwitchRow(
                icon = Icons.Filled.Backup,
                title = stringResource(Res.string.pace_backup_waits),
                subtitle = stringResource(Res.string.pace_backup_waits_summary),
                checked = prefs.backupInFreeHours,
                onChange = { value -> update { it.copy(backupInFreeHours = value) } }
            )
        }
    }
    if (prefs.proxyEnabled && (prefs.uploadLimitKb > 0 || prefs.downloadLimitKb > 0)) {
        Text(
            stringResource(Res.string.pace_proxy_note),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.error,
            modifier = Modifier.padding(horizontal = 32.dp)
        )
    }
}

private enum class Choice { UPLOAD, DOWNLOAD, START, END }

@Composable
private fun speedLabel(kb: Int): String =
    if (kb <= 0) stringResource(Res.string.pace_unlimited) else Formatters.speed(kb * 1024L)

private val SPEEDS = listOf(0, 64, 128, 256, 512, 1024, 2048, 5120, 10240)
