package com.drdisagree.teledrive.presentation.tools

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Group
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.drdisagree.teledrive.presentation.common.resolve
import com.drdisagree.teledrive.resources.Res
import com.drdisagree.teledrive.resources.channels_shared
import com.drdisagree.teledrive.resources.common_cancel
import com.drdisagree.teledrive.resources.common_done
import com.drdisagree.teledrive.resources.copy_drive_action
import com.drdisagree.teledrive.resources.copy_drive_done
import com.drdisagree.teledrive.resources.copy_drive_none
import com.drdisagree.teledrive.resources.copy_drive_text
import com.drdisagree.teledrive.resources.copy_drive_title
import kotlinx.coroutines.cancel
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel

@Composable
internal fun CopyToDriveDialog(fileIds: List<String>, onDismiss: () -> Unit, viewModel: DriveCopyViewModel = koinViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val targets by viewModel.targets.collectAsStateWithLifecycle()
    var chosen by rememberSaveable { mutableStateOf<Long?>(null) }
    LaunchedEffect(Unit) { viewModel.reset() }
    val drives = targets ?: return
    val target = drives.firstOrNull { it.chatId == chosen } ?: drives.firstOrNull()
    val result = state.result
    val working = state.progress != null
    val finished = result != null || target == null

    ToolDialog(
        title = stringResource(Res.string.copy_drive_title),
        confirmLabel = stringResource(if (finished) Res.string.common_done else Res.string.copy_drive_action),
        canConfirm = !working,
        dismissLabel = if (finished) null else stringResource(Res.string.common_cancel),
        onConfirm = { if (result != null || target == null) onDismiss() else viewModel.copyTo(target.chatId, fileIds) },
        onOutside = { if (!working) onDismiss() },
        onDismiss = {
            viewModel.cancel()
            onDismiss()
        }
    ) {
        when {
            target == null -> Text(stringResource(Res.string.copy_drive_none))
            result != null -> {
                Text(pluralStringResource(Res.plurals.copy_drive_done, result.copied, result.copied, target.displayName))
                CopyOutcome(result)
            }
            else -> {
                Text(pluralStringResource(Res.plurals.copy_drive_text, fileIds.size, fileIds.size))
                Column(Modifier.selectableGroup()) {
                    drives.forEach { drive ->
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .selectable(drive == target, enabled = !working, role = Role.RadioButton) { chosen = drive.chatId }
                                .padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(selected = drive == target, onClick = null, enabled = !working)
                            Text(drive.displayName, Modifier.padding(start = 12.dp))
                            if (drive.isShared) {
                                Icon(
                                    Icons.Filled.Group,
                                    contentDescription = stringResource(Res.string.channels_shared),
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.padding(start = 8.dp).size(18.dp)
                                )
                            }
                        }
                    }
                }
                state.problem?.let { Text(it.resolve(), color = MaterialTheme.colorScheme.error) }
                state.progress?.let { CopyProgress(it) }
            }
        }
    }
}
