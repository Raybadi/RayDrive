package com.drdisagree.teledrive.presentation.playlist

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.DriveFileRenameOutline
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.drdisagree.teledrive.domain.model.Playlist
import com.drdisagree.teledrive.presentation.common.add
import com.drdisagree.teledrive.presentation.components.ActionMenu
import com.drdisagree.teledrive.presentation.components.ConfirmDialog
import com.drdisagree.teledrive.presentation.components.IconTooltip
import com.drdisagree.teledrive.presentation.components.LoadingState
import com.drdisagree.teledrive.presentation.components.MenuAction
import com.drdisagree.teledrive.presentation.components.RenameDialog
import com.drdisagree.teledrive.presentation.components.entrance
import com.drdisagree.teledrive.presentation.components.glass.GlassScaffold
import com.drdisagree.teledrive.presentation.components.glass.GlassToolbarItem
import com.drdisagree.teledrive.presentation.components.glass.GlassToolbarTitle
import com.drdisagree.teledrive.presentation.components.liftedTopAppBarColors
import com.drdisagree.teledrive.presentation.components.rememberEntranceState
import com.drdisagree.teledrive.presentation.components.rememberToolbarLift
import com.drdisagree.teledrive.presentation.theme.accentTint
import com.drdisagree.teledrive.resources.Res
import com.drdisagree.teledrive.resources.common_back
import com.drdisagree.teledrive.resources.common_delete
import com.drdisagree.teledrive.resources.common_save
import com.drdisagree.teledrive.resources.playlists_all_audio
import com.drdisagree.teledrive.resources.playlists_delete
import com.drdisagree.teledrive.resources.playlists_delete_text
import com.drdisagree.teledrive.resources.playlists_empty_text
import com.drdisagree.teledrive.resources.playlists_new
import com.drdisagree.teledrive.resources.playlists_rename
import com.drdisagree.teledrive.resources.playlists_title
import com.drdisagree.teledrive.resources.playlists_track_menu
import com.drdisagree.teledrive.resources.playlists_tracks
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PlaylistsScreen(
    onBack: () -> Unit,
    onOpen: (String?) -> Unit,
    viewModel: PlaylistsViewModel = koinViewModel()
) {
    val playlists by viewModel.all.collectAsStateWithLifecycle()
    val audioCount by viewModel.audioCount.collectAsStateWithLifecycle()
    val listState = rememberLazyListState()
    val lifted by rememberToolbarLift(listState)
    var creating by remember { mutableStateOf(false) }
    var renaming by remember { mutableStateOf<Playlist?>(null) }
    var deleting by remember { mutableStateOf<Playlist?>(null) }
    val entrance = rememberEntranceState(ready = playlists != null)

    GlassScaffold(
        topBar = {
            TopAppBar(
                colors = liftedTopAppBarColors(lifted),
                title = { GlassToolbarTitle { Text(stringResource(Res.string.playlists_title)) } },
                navigationIcon = { BackButton(onBack) },
                actions = {
                    GlassToolbarItem {
                        IconTooltip(label = stringResource(Res.string.playlists_new)) {
                            IconButton(onClick = { creating = true }) {
                                Icon(Icons.Filled.Add, contentDescription = stringResource(Res.string.playlists_new))
                            }
                        }
                    }
                }
            )
        }
    ) { padding ->
        val list = playlists ?: return@GlassScaffold LoadingState(Modifier.padding(padding))
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = padding.add(
                horizontal = 16.dp,
                top = 8.dp,
                bottom = 24.dp + LocalMiniPlayerHeight.current
            ),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            item(key = "all") {
                PlaylistRow(
                    name = stringResource(Res.string.playlists_all_audio),
                    count = audioCount,
                    accent = 0,
                    onClick = { onOpen(null) },
                    modifier = Modifier.entrance(entrance, 0)
                )
            }
            itemsIndexed(list, key = { _, it -> it.id }) { index, playlist ->
                PlaylistRow(
                    name = playlist.name,
                    count = playlist.trackCount,
                    accent = index + 1,
                    onClick = { onOpen(playlist.id) },
                    modifier = Modifier.animateItem().entrance(entrance, index + 1),
                    menu = listOf(
                        MenuAction(
                            stringResource(Res.string.playlists_rename),
                            Icons.Filled.DriveFileRenameOutline
                        ) { renaming = playlist },
                        MenuAction(
                            stringResource(Res.string.playlists_delete),
                            Icons.Filled.DeleteOutline
                        ) { deleting = playlist }
                    )
                )
            }
            if (list.isEmpty()) {
                item(key = "hint") {
                    Text(
                        stringResource(Res.string.playlists_empty_text),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(16.dp).entrance(entrance, 1)
                    )
                }
            }
        }
    }

    if (creating) {
        RenameDialog(
            title = stringResource(Res.string.playlists_new),
            initialValue = "",
            confirmLabel = stringResource(Res.string.common_save),
            onConfirm = {
                creating = false
                viewModel.create(it)
            },
            onDismiss = { creating = false }
        )
    }
    renaming?.let { playlist ->
        RenameDialog(
            title = stringResource(Res.string.playlists_rename),
            initialValue = playlist.name,
            confirmLabel = stringResource(Res.string.common_save),
            onConfirm = {
                renaming = null
                viewModel.rename(playlist.id, it)
            },
            onDismiss = { renaming = null }
        )
    }
    deleting?.let { playlist ->
        ConfirmDialog(
            title = stringResource(Res.string.playlists_delete),
            message = stringResource(Res.string.playlists_delete_text),
            confirmLabel = stringResource(Res.string.common_delete),
            destructive = true,
            onConfirm = {
                deleting = null
                viewModel.delete(playlist.id)
            },
            onDismiss = { deleting = null }
        )
    }
}

@Composable
private fun PlaylistRow(
    name: String,
    count: Int,
    accent: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    menu: List<MenuAction> = emptyList()
) {
    val tint = accentTint(accent)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.extraLarge)
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(start = 14.dp, top = 10.dp, end = 6.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            Modifier.size(48.dp).background(tint.copy(alpha = 0.18f), MaterialTheme.shapes.large),
            contentAlignment = Alignment.Center
        ) {
            Icon(Icons.AutoMirrored.Filled.QueueMusic, contentDescription = null, tint = tint)
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(name, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                stringResource(Res.string.playlists_tracks, count),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        if (menu.isNotEmpty()) RowMenu(menu)
    }
}

@Composable
internal fun RowMenu(actions: List<MenuAction>) {
    var open by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { open = true }) {
            Icon(Icons.Filled.MoreVert, contentDescription = stringResource(Res.string.playlists_track_menu))
        }
        ActionMenu(expanded = open, onDismissRequest = { open = false }, actions = actions)
    }
}

@Composable
internal fun BackButton(onBack: () -> Unit) {
    GlassToolbarItem {
        IconTooltip(label = stringResource(Res.string.common_back)) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(Res.string.common_back))
            }
        }
    }
}
