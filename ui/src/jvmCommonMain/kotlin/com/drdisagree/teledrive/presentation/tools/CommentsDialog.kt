package com.drdisagree.teledrive.presentation.tools

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.drdisagree.teledrive.core.telegram.DriveComments
import com.drdisagree.teledrive.domain.model.DriveComment
import com.drdisagree.teledrive.presentation.common.Formatters
import com.drdisagree.teledrive.presentation.common.resolve
import com.drdisagree.teledrive.resources.Res
import com.drdisagree.teledrive.resources.comments_delete
import com.drdisagree.teledrive.resources.comments_empty
import com.drdisagree.teledrive.resources.comments_off_member
import com.drdisagree.teledrive.resources.comments_off_owner
import com.drdisagree.teledrive.resources.comments_send
import com.drdisagree.teledrive.resources.comments_title
import com.drdisagree.teledrive.resources.comments_turn_on
import com.drdisagree.teledrive.resources.comments_write
import com.drdisagree.teledrive.resources.common_close
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel

@Composable
internal fun CommentsDialog(fileId: String, onDismiss: () -> Unit, viewModel: CommentsViewModel = koinViewModel(key = "comments-$fileId")) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    var text by remember { mutableStateOf("") }
    LaunchedEffect(fileId) { viewModel.load(fileId) }
    val asking = !state.loading && !state.on
    ToolDialog(
        title = stringResource(Res.string.comments_title),
        confirmLabel = stringResource(if (asking) Res.string.comments_turn_on else Res.string.comments_send),
        canConfirm = !state.busy && !state.loading && if (state.on) text.isNotBlank() else state.mayTurnOn && state.problem == null,
        onConfirm = {
            if (state.on) viewModel.send(fileId, text) { text = "" } else viewModel.turnOn(fileId)
        },
        dismissLabel = stringResource(Res.string.common_close),
        onDismiss = onDismiss
    ) {
        when {
            state.loading -> Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            state.on -> {
                if (state.comments.isEmpty() && state.problem == null) {
                    Text(stringResource(Res.string.comments_empty), color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                state.comments.forEach { comment -> CommentRow(comment, !state.busy) { viewModel.remove(comment) } }
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it.take(DriveComments.MAX_LENGTH) },
                    placeholder = { Text(stringResource(Res.string.comments_write)) },
                    maxLines = 5,
                    modifier = Modifier.fillMaxWidth()
                )
            }
            state.problem == null -> Text(
                stringResource(if (state.mayTurnOn) Res.string.comments_off_owner else Res.string.comments_off_member)
            )
        }
        state.problem?.let { Text(it.resolve(), color = MaterialTheme.colorScheme.error) }
    }
}

@Composable
private fun CommentRow(comment: DriveComment, enabled: Boolean, onRemove: () -> Unit) {
    Row(verticalAlignment = Alignment.Top) {
        Column(
            Modifier
                .weight(1f)
                .clip(MaterialTheme.shapes.large)
                .background(
                    if (comment.isMine) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerHighest
                )
                .padding(horizontal = 14.dp, vertical = 10.dp)
        ) {
            Text(
                "${comment.author} · ${Formatters.dateTime(comment.sentAt)}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(comment.text, style = MaterialTheme.typography.bodyMedium)
        }
        if (comment.isMine) IconButton(onClick = onRemove, enabled = enabled) {
            Icon(
                Icons.Filled.DeleteOutline,
                contentDescription = stringResource(Res.string.comments_delete),
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
