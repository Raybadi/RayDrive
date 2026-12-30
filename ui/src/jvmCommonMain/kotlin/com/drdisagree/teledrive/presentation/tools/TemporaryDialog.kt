package com.drdisagree.teledrive.presentation.tools

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.drdisagree.teledrive.presentation.activity.expiryText
import com.drdisagree.teledrive.resources.Res
import com.drdisagree.teledrive.resources.temporary_action
import com.drdisagree.teledrive.resources.temporary_day
import com.drdisagree.teledrive.resources.temporary_hour
import com.drdisagree.teledrive.resources.temporary_keep
import com.drdisagree.teledrive.resources.temporary_month
import com.drdisagree.teledrive.resources.temporary_quarter
import com.drdisagree.teledrive.resources.temporary_text
import com.drdisagree.teledrive.resources.temporary_title
import com.drdisagree.teledrive.resources.temporary_week
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel

/** After how long the chosen files go to the trash. */
@Composable
internal fun TemporaryDialog(fileIds: List<String>, onDismiss: () -> Unit, viewModel: TemporaryViewModel = koinViewModel()) {
    var hours by rememberSaveable { mutableStateOf(DAY * 7) }
    val current by remember(fileIds) { viewModel.expiryOf(fileIds) }.collectAsStateWithLifecycle(null)
    ToolDialog(
        title = stringResource(Res.string.temporary_title),
        confirmLabel = stringResource(Res.string.temporary_action),
        onConfirm = {
            viewModel.set(fileIds, hours)
            onDismiss()
        },
        onDismiss = onDismiss
    ) {
        Text(pluralStringResource(Res.plurals.temporary_text, fileIds.size, fileIds.size))
        current?.let {
            Text(expiryText(it), color = MaterialTheme.colorScheme.tertiary)
            TextButton(onClick = {
                viewModel.keep(fileIds)
                onDismiss()
            }) { Text(stringResource(Res.string.temporary_keep)) }
        }
        Column(Modifier.selectableGroup()) {
            listOf(
                1 to Res.string.temporary_hour, DAY to Res.string.temporary_day, DAY * 7 to Res.string.temporary_week,
                DAY * 30 to Res.string.temporary_month, DAY * 90 to Res.string.temporary_quarter
            ).forEach { (value, label) ->
                Row(
                    Modifier
                        .fillMaxWidth()
                        .selectable(hours == value, role = Role.RadioButton) { hours = value }
                        .padding(vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    RadioButton(selected = hours == value, onClick = null)
                    Text(stringResource(label), Modifier.padding(start = 12.dp))
                }
            }
        }
    }
}

private const val DAY = 24
