package com.drdisagree.teledrive.presentation.playlist

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.RemoveCircleOutline
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.drdisagree.teledrive.domain.model.DriveFile
import com.drdisagree.teledrive.presentation.common.Formatters
import com.drdisagree.teledrive.presentation.common.add
import com.drdisagree.teledrive.presentation.components.EmptyState
import com.drdisagree.teledrive.presentation.components.FileThumbnail
import com.drdisagree.teledrive.presentation.components.LoadingState
import com.drdisagree.teledrive.presentation.components.MenuAction
import com.drdisagree.teledrive.presentation.components.VerticalScrollbar
import com.drdisagree.teledrive.presentation.components.glass.GlassScaffold
import com.drdisagree.teledrive.presentation.components.glass.GlassToolbarTitle
import com.drdisagree.teledrive.presentation.components.liftedTopAppBarColors
import com.drdisagree.teledrive.presentation.components.rememberToolbarLift
import com.drdisagree.teledrive.resources.Res
import com.drdisagree.teledrive.resources.playlists_all_audio
import com.drdisagree.teledrive.resources.playlists_empty_text
import com.drdisagree.teledrive.resources.playlists_empty_tracks
import com.drdisagree.teledrive.resources.playlists_move_down
import com.drdisagree.teledrive.resources.playlists_move_up
import com.drdisagree.teledrive.resources.playlists_pause
import com.drdisagree.teledrive.resources.playlists_play
import com.drdisagree.teledrive.resources.playlists_play_all
import com.drdisagree.teledrive.resources.playlists_remove_track
import com.drdisagree.teledrive.resources.playlists_shuffle
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun PlaylistScreen(onBack: () -> Unit, viewModel: PlaylistViewModel = koinViewModel()) {
    val tracks by viewModel.tracks.collectAsStateWithLifecycle()
    val name by viewModel.name.collectAsStateWithLifecycle()
    val playing by viewModel.playing.collectAsStateWithLifecycle()
    val listState = rememberLazyListState()
    val lifted by rememberToolbarLift(listState)
    val title = if (viewModel.id == null) stringResource(Res.string.playlists_all_audio) else name.orEmpty()

    GlassScaffold(
        topBar = {
            TopAppBar(
                colors = liftedTopAppBarColors(lifted),
                title = {
                    GlassToolbarTitle { Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                },
                navigationIcon = { BackButton(onBack) }
            )
        }
    ) { padding ->
        val list = tracks ?: return@GlassScaffold LoadingState(Modifier.padding(padding))
        if (list.isEmpty()) {
            EmptyState(
                icon = Icons.AutoMirrored.Filled.QueueMusic,
                title = stringResource(Res.string.playlists_empty_tracks),
                description = stringResource(Res.string.playlists_empty_text),
                modifier = Modifier.padding(padding)
            )
            return@GlassScaffold
        }
        Box {
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = padding.add(
                    horizontal = 12.dp,
                    top = 8.dp,
                    bottom = 24.dp + LocalMiniPlayerHeight.current
                )
            ) {
                item(key = "actions") {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.padding(start = 4.dp, bottom = 12.dp)
                    ) {
                        Button(
                            onClick = { viewModel.play(title, null, shuffle = false) },
                            shapes = ButtonDefaults.shapes()
                        ) {
                            Icon(Icons.Filled.PlayArrow, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text(stringResource(Res.string.playlists_play_all))
                        }
                        FilledTonalButton(
                            onClick = { viewModel.play(title, null, shuffle = true) },
                            shapes = ButtonDefaults.shapes()
                        ) {
                            Icon(Icons.Filled.Shuffle, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text(stringResource(Res.string.playlists_shuffle))
                        }
                    }
                }
                itemsIndexed(list, key = { _, it -> it.id }) { index, track ->
                    val current = playing.current?.id == track.id
                    TrackRow(
                        track = track,
                        current = current,
                        playing = current && playing.playing,
                        onClick = {
                            if (current) viewModel.toggle()
                            else viewModel.play(title, track.id, shuffle = playing.shuffle)
                        },
                        menu = if (viewModel.id == null) emptyList() else buildList {
                            if (index > 0) add(
                                MenuAction(stringResource(Res.string.playlists_move_up), Icons.Filled.ArrowUpward) {
                                    viewModel.move(track.id, -1)
                                }
                            )
                            if (index < list.lastIndex) add(
                                MenuAction(stringResource(Res.string.playlists_move_down), Icons.Filled.ArrowDownward) {
                                    viewModel.move(track.id, 1)
                                }
                            )
                            add(
                                MenuAction(
                                    stringResource(Res.string.playlists_remove_track),
                                    Icons.Filled.RemoveCircleOutline
                                ) { viewModel.remove(track.id) }
                            )
                        },
                        modifier = Modifier.animateItem()
                    )
                }
            }
            VerticalScrollbar(
                listState,
                PaddingValues(top = padding.calculateTopPadding(), bottom = padding.calculateBottomPadding())
            )
        }
    }
}

@Composable
private fun TrackRow(
    track: DriveFile,
    current: Boolean,
    playing: Boolean,
    onClick: () -> Unit,
    menu: List<MenuAction>,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.large)
            .background(if (current) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(start = 10.dp, top = 6.dp, end = 2.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(contentAlignment = Alignment.Center) {
            FileThumbnail(
                file = track,
                contentDescription = null,
                modifier = Modifier.size(44.dp).clip(MaterialTheme.shapes.medium)
            )
            if (current) {
                Box(
                    Modifier
                        .size(44.dp)
                        .background(Color.Black.copy(alpha = 0.5f), MaterialTheme.shapes.medium),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        if (playing) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                        contentDescription = stringResource(
                            if (playing) Res.string.playlists_pause else Res.string.playlists_play
                        ),
                        tint = Color.White
                    )
                }
            }
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(
                track.name.substringBeforeLast('.'),
                style = MaterialTheme.typography.bodyLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                listOfNotNull(
                    track.durationMs?.takeIf { it > 0 }?.let(Formatters::duration),
                    Formatters.bytes(track.sizeBytes)
                ).joinToString(" · "),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        if (menu.isNotEmpty()) RowMenu(menu)
    }
}
