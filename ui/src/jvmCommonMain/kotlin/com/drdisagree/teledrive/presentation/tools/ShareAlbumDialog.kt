package com.drdisagree.teledrive.presentation.tools

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.drdisagree.teledrive.data.repository.DriveCopies
import com.drdisagree.teledrive.presentation.channels.components.InviteLink
import com.drdisagree.teledrive.presentation.common.resolve
import com.drdisagree.teledrive.presentation.components.dpadExit
import com.drdisagree.teledrive.resources.Res
import com.drdisagree.teledrive.resources.album_action
import com.drdisagree.teledrive.resources.album_done_text
import com.drdisagree.teledrive.resources.album_done_title
import com.drdisagree.teledrive.resources.album_name
import com.drdisagree.teledrive.resources.album_text
import com.drdisagree.teledrive.resources.album_title
import com.drdisagree.teledrive.resources.common_cancel
import com.drdisagree.teledrive.resources.common_done
import com.drdisagree.teledrive.resources.copy_drive_failed
import com.drdisagree.teledrive.resources.copy_drive_progress
import kotlinx.coroutines.cancel
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel

/** Puts the chosen files in a new drive of their own and hands out the link to it. */
@Composable
internal fun ShareAlbumDialog(fileIds: List<String>, suggested: String, onDismiss: () -> Unit, viewModel: DriveCopyViewModel = koinViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    var name by rememberSaveable { mutableStateOf(suggested) }
    LaunchedEffect(Unit) { viewModel.reset() }
    val album = state.album
    val working = state.progress != null

    ToolDialog(
        title = stringResource(if (album == null) Res.string.album_title else Res.string.album_done_title),
        confirmLabel = stringResource(if (album == null) Res.string.album_action else Res.string.common_done),
        canConfirm = !working && (album != null || name.isNotBlank()),
        dismissLabel = if (album == null) stringResource(Res.string.common_cancel) else null,
        onConfirm = { if (album == null) viewModel.shareAlbum(name.trim(), fileIds) else onDismiss() },
        onOutside = { if (!working) onDismiss() },
        onDismiss = {
            viewModel.cancel()
            onDismiss()
        }
    ) {
        if (album != null) {
            Text(stringResource(Res.string.album_done_text))
            InviteLink(album.link)
            CopyOutcome(album.result)
        } else {
            Text(pluralStringResource(Res.plurals.album_text, fileIds.size, fileIds.size))
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text(stringResource(Res.string.album_name)) },
                enabled = !working,
                singleLine = true,
                modifier = Modifier.fillMaxWidth().dpadExit()
            )
            state.problem?.let { Text(it.resolve(), color = MaterialTheme.colorScheme.error) }
            state.progress?.let { CopyProgress(it) }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun CopyProgress(progress: DriveCopies.Progress) {
    if (progress.total == 0) {
        LinearWavyProgressIndicator(Modifier.fillMaxWidth())
        return
    }
    Text(
        stringResource(Res.string.copy_drive_progress, (progress.done + 1).coerceAtMost(progress.total), progress.total),
        style = MaterialTheme.typography.bodySmall
    )
    LinearWavyProgressIndicator(progress = { progress.done.toFloat() / progress.total }, modifier = Modifier.fillMaxWidth())
}

/** Silent when everything went through. */
@Composable
internal fun CopyOutcome(result: DriveCopies.Result) {
    if (result.failed > 0) {
        Text(
            pluralStringResource(Res.plurals.copy_drive_failed, result.failed, result.failed),
            color = MaterialTheme.colorScheme.error
        )
    }
}
