package com.drdisagree.teledrive.presentation.tools

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import com.drdisagree.teledrive.presentation.components.dpadExit
import com.drdisagree.teledrive.resources.Res
import com.drdisagree.teledrive.resources.playlists_name
import com.drdisagree.teledrive.resources.playlists_new
import com.drdisagree.teledrive.resources.playlists_tracks
import com.drdisagree.teledrive.resources.tool_add_playlist
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun AddToPlaylistDialog(fileIds: List<String>, viewModel: FileToolsViewModel, onDismiss: () -> Unit) {
    val playlists by viewModel.allPlaylists.collectAsStateWithLifecycle()
    var name by remember { mutableStateOf("") }
    ToolDialog(
        title = stringResource(Res.string.tool_add_playlist),
        confirmLabel = stringResource(Res.string.playlists_new),
        canConfirm = name.isNotBlank(),
        onConfirm = {
            viewModel.addToPlaylist(null, name.trim(), fileIds)
            onDismiss()
        },
        onDismiss = onDismiss
    ) {
        playlists.forEach { playlist ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(MaterialTheme.shapes.medium)
                    .clickable(role = Role.Button) {
                        viewModel.addToPlaylist(playlist.id, playlist.name, fileIds)
                        onDismiss()
                    }
                    .padding(vertical = 10.dp, horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.AutoMirrored.Filled.QueueMusic, contentDescription = null)
                Spacer(Modifier.width(12.dp))
                Column {
                    Text(playlist.name, style = MaterialTheme.typography.bodyLarge)
                    Text(
                        stringResource(Res.string.playlists_tracks, playlist.trackCount),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
        OutlinedTextField(
            value = name,
            onValueChange = { name = it.take(MAX_NAME) },
            singleLine = true,
            label = { Text(stringResource(Res.string.playlists_name)) },
            modifier = Modifier.fillMaxWidth().dpadExit()
        )
    }
}

private const val MAX_NAME = 60
