package com.drdisagree.teledrive.presentation.automation

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.drdisagree.teledrive.domain.model.Reminder
import com.drdisagree.teledrive.domain.model.ReminderRepeat
import com.drdisagree.teledrive.presentation.common.Formatters
import com.drdisagree.teledrive.presentation.components.dpadExit
import com.drdisagree.teledrive.presentation.platform.LocalPlatformCapabilities
import com.drdisagree.teledrive.presentation.tools.ToolDialog
import com.drdisagree.teledrive.resources.Res
import com.drdisagree.teledrive.resources.common_cancel
import com.drdisagree.teledrive.resources.common_ok
import com.drdisagree.teledrive.resources.common_save
import com.drdisagree.teledrive.resources.reminder_before
import com.drdisagree.teledrive.resources.reminder_before_0
import com.drdisagree.teledrive.resources.reminder_before_days
import com.drdisagree.teledrive.resources.reminder_date
import com.drdisagree.teledrive.resources.reminder_edit
import com.drdisagree.teledrive.resources.reminder_note
import com.drdisagree.teledrive.resources.reminder_note_hint
import com.drdisagree.teledrive.resources.reminder_repeat
import com.drdisagree.teledrive.resources.reminder_repeat_monthly
import com.drdisagree.teledrive.resources.reminder_repeat_never
import com.drdisagree.teledrive.resources.reminder_repeat_yearly
import com.drdisagree.teledrive.resources.reminder_set
import com.drdisagree.teledrive.resources.reminders_desktop_note
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
internal fun ReminderDialog(reminder: Reminder, viewModel: AutomationViewModel, onDismiss: () -> Unit) {
    val name by produceState(reminder.fileName, reminder.fileId) {
        if (value.isEmpty()) value = viewModel.fileName(reminder.fileId)
    }
    var note by remember { mutableStateOf(reminder.note) }
    var due by remember { mutableStateOf(reminder.dueAt.takeIf { it > 0 }) }
    var before by remember { mutableStateOf(reminder.daysBefore) }
    var repeats by remember { mutableStateOf(reminder.repeats) }
    var picking by remember { mutableStateOf(false) }

    if (picking) {
        // The picker thinks in UTC days while the reminder is kept in local ones.
        val state = rememberDatePickerState(initialSelectedDateMillis = due?.let(::utcDay))
        DatePickerDialog(
            onDismissRequest = { picking = false },
            confirmButton = {
                TextButton(
                    enabled = state.selectedDateMillis != null,
                    onClick = {
                        due = state.selectedDateMillis?.let(::localDay)
                        picking = false
                    }
                ) { Text(stringResource(Res.string.common_ok)) }
            },
            dismissButton = {
                TextButton(onClick = { picking = false }) { Text(stringResource(Res.string.common_cancel)) }
            }
        ) { DatePicker(state = state) }
    }

    ToolDialog(
        title = stringResource(if (reminder.id.isEmpty()) Res.string.reminder_set else Res.string.reminder_edit),
        confirmLabel = stringResource(Res.string.common_save),
        canConfirm = due != null,
        onConfirm = {
            due?.let { viewModel.save(reminder.copy(note = note, dueAt = it, daysBefore = before, repeats = repeats)) }
            onDismiss()
        },
        onDismiss = onDismiss
    ) {
        Text(name, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.MiddleEllipsis)
        OutlinedTextField(
            value = note,
            onValueChange = { note = it.take(MAX_NOTE) },
            singleLine = true,
            label = { Text(stringResource(Res.string.reminder_note)) },
            placeholder = { Text(stringResource(Res.string.reminder_note_hint)) },
            modifier = Modifier.fillMaxWidth().dpadExit()
        )
        OutlinedButton(onClick = { picking = true }, modifier = Modifier.fillMaxWidth()) {
            Icon(Icons.Filled.CalendarMonth, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text(due?.let { Formatters.date(it) } ?: stringResource(Res.string.reminder_date))
        }
        Text(stringResource(Res.string.reminder_before), style = MaterialTheme.typography.titleSmall)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            (BEFORE + before).distinct().sorted().forEach { days ->
                FilterChip(
                    selected = before == days,
                    onClick = { before = days },
                    label = {
                        Text(
                            if (days == 0) stringResource(Res.string.reminder_before_0)
                            else stringResource(Res.string.reminder_before_days, days)
                        )
                    }
                )
            }
        }
        Text(stringResource(Res.string.reminder_repeat), style = MaterialTheme.typography.titleSmall)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ReminderRepeat.entries.forEach { choice ->
                FilterChip(
                    selected = repeats == choice,
                    onClick = { repeats = choice },
                    label = { Text(stringResource(choice.titleRes)) }
                )
            }
        }
        if (LocalPlatformCapabilities.current.usesPointerSelection) {
            Text(
                stringResource(Res.string.reminders_desktop_note),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

private val ReminderRepeat.titleRes: StringResource
    get() = when (this) {
        ReminderRepeat.NEVER -> Res.string.reminder_repeat_never
        ReminderRepeat.MONTHLY -> Res.string.reminder_repeat_monthly
        ReminderRepeat.YEARLY -> Res.string.reminder_repeat_yearly
    }

internal fun utcDay(local: Long): Long = Instant.ofEpochMilli(local).atZone(ZoneId.systemDefault()).toLocalDate()
    .atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()

internal fun localDay(utc: Long): Long = Instant.ofEpochMilli(utc).atZone(ZoneOffset.UTC).toLocalDate()
    .atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()

private const val MAX_NOTE = 200
private val BEFORE = listOf(0, 1, 7, 30)
