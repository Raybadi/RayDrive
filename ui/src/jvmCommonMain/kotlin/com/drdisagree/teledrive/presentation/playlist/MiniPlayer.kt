package com.drdisagree.teledrive.presentation.playlist

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.drdisagree.teledrive.core.media.queue.AudioQueue
import com.drdisagree.teledrive.core.media.queue.AudioQueueState
import com.drdisagree.teledrive.presentation.components.FileThumbnail
import com.drdisagree.teledrive.resources.Res
import com.drdisagree.teledrive.resources.playlists_close
import com.drdisagree.teledrive.resources.playlists_failed
import com.drdisagree.teledrive.resources.playlists_next
import com.drdisagree.teledrive.resources.playlists_pause
import com.drdisagree.teledrive.resources.playlists_play
import org.jetbrains.compose.resources.stringResource

/** Room the mini player takes at the bottom of a list, 0 while nothing plays. */
val LocalMiniPlayerHeight = compositionLocalOf { 0.dp }

internal val MiniPlayerHeight = 76.dp

@Composable
internal fun MiniPlayer(state: AudioQueueState, queue: AudioQueue, onOpen: () -> Unit, modifier: Modifier = Modifier) {
    val track = state.current ?: return
    Column(
        modifier = modifier
            .padding(horizontal = 12.dp)
            .widthIn(max = 560.dp)
            .fillMaxWidth()
            .shadow(6.dp, MaterialTheme.shapes.extraLarge)
            .clip(MaterialTheme.shapes.extraLarge)
            .background(MaterialTheme.colorScheme.surfaceContainerHighest)
            .clickable(role = Role.Button, onClick = onOpen)
    ) {
        Row(
            modifier = Modifier.padding(start = 10.dp, top = 8.dp, end = 4.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            FileThumbnail(
                file = track,
                contentDescription = null,
                modifier = Modifier.size(44.dp).clip(MaterialTheme.shapes.large)
            )
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    track.name.substringBeforeLast('.'),
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    if (state.failed) stringResource(Res.string.playlists_failed) else state.title,
                    style = MaterialTheme.typography.bodySmall,
                    color = if (state.failed) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            IconButton(onClick = queue::toggle) {
                Icon(
                    if (state.playing) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                    contentDescription = stringResource(
                        if (state.playing) Res.string.playlists_pause else Res.string.playlists_play
                    )
                )
            }
            IconButton(onClick = queue::next, enabled = state.hasNext) {
                Icon(Icons.Filled.SkipNext, contentDescription = stringResource(Res.string.playlists_next))
            }
            IconButton(onClick = queue::stop) {
                Icon(Icons.Filled.Close, contentDescription = stringResource(Res.string.playlists_close))
            }
        }
        LinearProgressIndicator(
            progress = { state.fraction },
            modifier = Modifier.fillMaxWidth().height(3.dp),
            drawStopIndicator = {}
        )
    }
}

internal val AudioQueueState.fraction: Float
    get() = if (durationMs > 0) (positionMs.toFloat() / durationMs).coerceIn(0f, 1f) else 0f
