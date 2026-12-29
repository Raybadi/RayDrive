package com.drdisagree.teledrive.presentation.playlist

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconToggleButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.drdisagree.teledrive.core.media.queue.AudioQueue
import com.drdisagree.teledrive.core.media.queue.AudioQueueState
import com.drdisagree.teledrive.core.media.queue.SleepTimer
import com.drdisagree.teledrive.presentation.common.Formatters
import com.drdisagree.teledrive.presentation.components.FileThumbnail
import com.drdisagree.teledrive.presentation.components.FocusRingHost
import com.drdisagree.teledrive.presentation.components.glass.GlassModalBottomSheet
import com.drdisagree.teledrive.presentation.tools.FileToolRequest
import com.drdisagree.teledrive.presentation.tools.LocalFileTools
import com.drdisagree.teledrive.presentation.tools.sleepTimerLabel
import com.drdisagree.teledrive.resources.Res
import com.drdisagree.teledrive.resources.playlists_failed
import com.drdisagree.teledrive.resources.playlists_next
import com.drdisagree.teledrive.resources.playlists_pause
import com.drdisagree.teledrive.resources.playlists_play
import com.drdisagree.teledrive.resources.playlists_previous
import com.drdisagree.teledrive.resources.playlists_repeat
import com.drdisagree.teledrive.resources.playlists_shuffle
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.koinInject

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun NowPlayingSheet(state: AudioQueueState, queue: AudioQueue, onDismiss: () -> Unit) {
    val track = state.current ?: return
    val tools = LocalFileTools.current
    val sleepTimer = koinInject<SleepTimer>()
    var dragged by remember { mutableStateOf<Float?>(null) }
    GlassModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ) {
        FocusRingHost {
            Column(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp).padding(bottom = 32.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                FileThumbnail(
                    file = track,
                    contentDescription = null,
                    modifier = Modifier.size(200.dp).clip(MaterialTheme.shapes.extraLarge)
                )
                Spacer(Modifier.height(20.dp))
                Text(
                    track.name.substringBeforeLast('.'),
                    style = MaterialTheme.typography.titleLarge,
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    if (state.failed) stringResource(Res.string.playlists_failed)
                    else "${state.title} · ${state.index + 1}/${state.tracks.size}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (state.failed) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(12.dp))
                Slider(
                    value = dragged ?: state.fraction,
                    onValueChange = { dragged = it },
                    onValueChangeFinished = {
                        dragged?.let { queue.seekTo((it * state.durationMs).toLong()) }
                        dragged = null
                    },
                    enabled = state.durationMs > 0
                )
                Row(Modifier.fillMaxWidth()) {
                    Text(
                        Formatters.duration(dragged?.let { (it * state.durationMs).toLong() } ?: state.positionMs),
                        style = MaterialTheme.typography.labelMedium
                    )
                    Spacer(Modifier.weight(1f))
                    Text(Formatters.duration(state.durationMs), style = MaterialTheme.typography.labelMedium)
                }
                Spacer(Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    IconToggleButton(checked = state.shuffle, onCheckedChange = { queue.setShuffle(it) }) {
                        Icon(Icons.Filled.Shuffle, contentDescription = stringResource(Res.string.playlists_shuffle))
                    }
                    IconButton(onClick = queue::previous) {
                        Icon(Icons.Filled.SkipPrevious, contentDescription = stringResource(Res.string.playlists_previous))
                    }
                    FilledIconButton(onClick = queue::toggle, modifier = Modifier.size(64.dp)) {
                        Icon(
                            if (state.playing) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                            contentDescription = stringResource(
                                if (state.playing) Res.string.playlists_pause else Res.string.playlists_play
                            ),
                            modifier = Modifier.size(32.dp)
                        )
                    }
                    IconButton(onClick = queue::next, enabled = state.hasNext) {
                        Icon(Icons.Filled.SkipNext, contentDescription = stringResource(Res.string.playlists_next))
                    }
                    IconToggleButton(checked = state.repeat, onCheckedChange = { queue.setRepeat(it) }) {
                        Icon(Icons.Filled.Repeat, contentDescription = stringResource(Res.string.playlists_repeat))
                    }
                }
                TextButton(
                    onClick = {
                        onDismiss()
                        tools.open(FileToolRequest.PickSleepTimer)
                    }
                ) {
                    Icon(Icons.Filled.Bedtime, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(sleepTimerLabel(sleepTimer))
                }
            }
        }
    }
}
