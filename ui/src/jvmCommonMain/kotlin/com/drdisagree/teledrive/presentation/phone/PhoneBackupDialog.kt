package com.drdisagree.teledrive.presentation.phone

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.drdisagree.teledrive.presentation.automation.CheckRow
import com.drdisagree.teledrive.presentation.common.Formatters
import com.drdisagree.teledrive.presentation.common.resolve
import com.drdisagree.teledrive.presentation.platform.PhoneDataAccess
import com.drdisagree.teledrive.presentation.tools.ToolDialog
import com.drdisagree.teledrive.resources.Res
import com.drdisagree.teledrive.resources.common_close
import com.drdisagree.teledrive.resources.phone_by_hand
import com.drdisagree.teledrive.resources.phone_calendar
import com.drdisagree.teledrive.resources.phone_contacts
import com.drdisagree.teledrive.resources.phone_last
import com.drdisagree.teledrive.resources.phone_monthly
import com.drdisagree.teledrive.resources.phone_restore_calendar
import com.drdisagree.teledrive.resources.phone_restore_contacts
import com.drdisagree.teledrive.resources.phone_save_now
import com.drdisagree.teledrive.resources.phone_text
import com.drdisagree.teledrive.resources.phone_title
import com.drdisagree.teledrive.resources.phone_weekly
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun PhoneBackupDialog(access: PhoneDataAccess, onDismiss: () -> Unit, viewModel: PhoneBackupViewModel = koinViewModel()) {
    val prefs = viewModel.preferences.collectAsStateWithLifecycle().value ?: return
    val state by viewModel.state.collectAsStateWithLifecycle()
    ToolDialog(
        title = stringResource(Res.string.phone_title),
        confirmLabel = stringResource(Res.string.phone_save_now),
        canConfirm = !state.busy && (prefs.phoneBackupContacts || prefs.phoneBackupCalendar),
        onConfirm = { access.request(prefs.phoneBackupContacts, prefs.phoneBackupCalendar) { viewModel.save() } },
        dismissLabel = stringResource(Res.string.common_close),
        onDismiss = onDismiss
    ) {
        Text(stringResource(Res.string.phone_text), style = MaterialTheme.typography.bodyMedium)
        CheckRow(stringResource(Res.string.phone_contacts), prefs.phoneBackupContacts) { on -> viewModel.update { it.copy(phoneBackupContacts = on) } }
        CheckRow(stringResource(Res.string.phone_calendar), prefs.phoneBackupCalendar) { on -> viewModel.update { it.copy(phoneBackupCalendar = on) } }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(0 to Res.string.phone_by_hand, 7 to Res.string.phone_weekly, 30 to Res.string.phone_monthly).forEach { (days, label) ->
                FilterChip(
                    selected = prefs.phoneBackupDays == days,
                    onClick = {
                        viewModel.update { it.copy(phoneBackupDays = days) }
                        if (days > 0) access.request(prefs.phoneBackupContacts, prefs.phoneBackupCalendar) { }
                    },
                    label = { Text(stringResource(label)) }
                )
            }
        }
        if (prefs.phoneBackupAt > 0) {
            Text(
                stringResource(Res.string.phone_last, Formatters.dateTime(prefs.phoneBackupAt)),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        if (state.hasContacts) TextButton(onClick = { viewModel.restoreContacts() }, enabled = !state.busy) { Text(stringResource(Res.string.phone_restore_contacts)) }
        if (state.hasCalendar) TextButton(
            onClick = { access.request(contacts = false, calendar = true) { viewModel.restoreCalendar() } }, enabled = !state.busy
        ) { Text(stringResource(Res.string.phone_restore_calendar)) }
        if (state.busy) LinearProgressIndicator(Modifier.fillMaxWidth())
        state.message?.let { Text(it.resolve(), color = MaterialTheme.colorScheme.primary) }
    }
}
