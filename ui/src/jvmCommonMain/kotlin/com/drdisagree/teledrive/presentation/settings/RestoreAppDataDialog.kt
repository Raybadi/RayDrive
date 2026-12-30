package com.drdisagree.teledrive.presentation.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.drdisagree.teledrive.domain.model.AppDataCopy
import com.drdisagree.teledrive.presentation.automation.CheckRow
import com.drdisagree.teledrive.presentation.common.Formatters
import com.drdisagree.teledrive.presentation.tools.ToolDialog
import com.drdisagree.teledrive.resources.Res
import com.drdisagree.teledrive.resources.app_data_encrypted
import com.drdisagree.teledrive.resources.app_data_looking
import com.drdisagree.teledrive.resources.app_data_none
import com.drdisagree.teledrive.resources.app_data_other_device
import com.drdisagree.teledrive.resources.app_data_restore
import com.drdisagree.teledrive.resources.app_data_restore_about
import com.drdisagree.teledrive.resources.app_data_restore_do
import com.drdisagree.teledrive.resources.app_data_this_device
import com.drdisagree.teledrive.resources.app_data_with_settings
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel

@Composable
internal fun RestoreAppDataDialog(onDismiss: () -> Unit, viewModel: AppDataViewModel = koinViewModel()) {
    val copies by viewModel.copies.collectAsStateWithLifecycle()
    var chosen by remember { mutableStateOf<AppDataCopy?>(null) }
    var withSettings by remember { mutableStateOf(true) }
    LaunchedEffect(Unit) { viewModel.findCopies() }
    LaunchedEffect(copies) { if (chosen == null) chosen = copies?.firstOrNull() }
    ToolDialog(
        title = stringResource(Res.string.app_data_restore),
        confirmLabel = stringResource(Res.string.app_data_restore_do),
        canConfirm = chosen != null,
        onConfirm = {
            chosen?.let { viewModel.restore(it, withSettings) }
            onDismiss()
        },
        onDismiss = onDismiss
    ) {
        val found = copies
        when {
            found == null -> Row(verticalAlignment = Alignment.CenterVertically) {
                CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                Spacer(Modifier.width(12.dp))
                Text(stringResource(Res.string.app_data_looking))
            }

            found.isEmpty() -> Text(stringResource(Res.string.app_data_none))
            else -> {
                Text(stringResource(Res.string.app_data_restore_about), color = MaterialTheme.colorScheme.onSurfaceVariant)
                Column(Modifier.selectableGroup()) {
                    found.take(MAX_SHOWN).forEach { copy ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(MaterialTheme.shapes.medium)
                                .selectable(selected = chosen == copy, role = Role.RadioButton, onClick = { chosen = copy })
                                .padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(selected = chosen == copy, onClick = null)
                            Spacer(Modifier.width(12.dp))
                            Column {
                                Text(Formatters.dateTime(copy.savedAt))
                                Text(
                                    stringResource(if (copy.fromThisDevice) Res.string.app_data_this_device else Res.string.app_data_other_device) +
                                            if (copy.encrypted) " · " + stringResource(Res.string.app_data_encrypted) else "",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
                CheckRow(stringResource(Res.string.app_data_with_settings), withSettings) { withSettings = it }
            }
        }
    }
}

private const val MAX_SHOWN = 6
