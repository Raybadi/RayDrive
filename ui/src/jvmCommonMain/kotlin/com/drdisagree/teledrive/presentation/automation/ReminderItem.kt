package com.drdisagree.teledrive.presentation.automation

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CheckCircle
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.drdisagree.teledrive.domain.model.Reminder
import com.drdisagree.teledrive.presentation.common.Formatters
import com.drdisagree.teledrive.resources.Res
import com.drdisagree.teledrive.resources.reminder_done
import com.drdisagree.teledrive.resources.reminder_due_in
import com.drdisagree.teledrive.resources.reminder_due_today
import com.drdisagree.teledrive.resources.reminder_overdue
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import org.jetbrains.compose.resources.stringResource

internal fun daysUntil(millis: Long): Int = ChronoUnit.DAYS.between(
    LocalDate.now(), Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()).toLocalDate()
).toInt()

@Composable
internal fun ReminderItem(
    reminder: Reminder,
    onClick: () -> Unit,
    onDone: () -> Unit,
    menu: @Composable () -> Unit = {}
) {
    val days = daysUntil(reminder.dueAt)
    val late = days < 0
    Row(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick).padding(start = 8.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconButton(onClick = onDone) {
            Icon(
                Icons.Outlined.CheckCircle,
                contentDescription = stringResource(Res.string.reminder_done),
                tint = if (late) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
            )
        }
        Spacer(Modifier.width(8.dp))
        Column(Modifier.weight(1f).padding(vertical = 12.dp)) {
            Text(
                reminder.note.ifEmpty { reminder.fileName },
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            val left = when {
                late -> stringResource(Res.string.reminder_overdue, -days)
                days == 0 -> stringResource(Res.string.reminder_due_today)
                else -> stringResource(Res.string.reminder_due_in, days)
            }
            Text(
                listOfNotNull(
                    Formatters.date(reminder.dueAt), left, reminder.fileName.takeIf { reminder.note.isNotEmpty() }
                ).joinToString(" · "),
                style = MaterialTheme.typography.bodySmall,
                color = if (late) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        menu()
    }
}
