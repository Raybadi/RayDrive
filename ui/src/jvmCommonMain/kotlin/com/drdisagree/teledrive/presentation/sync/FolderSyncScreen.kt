package com.drdisagree.teledrive.presentation.sync

import com.drdisagree.teledrive.presentation.common.CollectSnackbarMessages
import com.drdisagree.teledrive.presentation.components.glass.GlassSnackbarHost
import com.drdisagree.teledrive.presentation.common.add
import com.drdisagree.teledrive.presentation.components.entrance
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.SyncDisabled
import androidx.compose.material.icons.outlined.Sync
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.drdisagree.teledrive.domain.model.SyncPair
import com.drdisagree.teledrive.domain.model.SyncProblem
import com.drdisagree.teledrive.presentation.common.Formatters
import com.drdisagree.teledrive.presentation.components.ConfirmDialog
import com.drdisagree.teledrive.presentation.components.EmptyState
import com.drdisagree.teledrive.presentation.components.IconTooltip
import com.drdisagree.teledrive.presentation.components.LoadingState
import com.drdisagree.teledrive.presentation.components.MenuAction
import com.drdisagree.teledrive.presentation.components.glass.GlassScaffold
import com.drdisagree.teledrive.presentation.components.glass.GlassToolbarItem
import com.drdisagree.teledrive.presentation.components.glass.GlassToolbarTitle
import com.drdisagree.teledrive.presentation.components.liftedTopAppBarColors
import com.drdisagree.teledrive.presentation.components.rememberEntranceState
import com.drdisagree.teledrive.presentation.components.rememberToolbarLift
import com.drdisagree.teledrive.presentation.files.FolderPickerHost
import com.drdisagree.teledrive.presentation.platform.LocalFolderPicker
import com.drdisagree.teledrive.presentation.platform.PickResult
import com.drdisagree.teledrive.presentation.playlist.BackButton
import com.drdisagree.teledrive.presentation.playlist.RowMenu
import com.drdisagree.teledrive.resources.Res
import com.drdisagree.teledrive.resources.sync_add
import com.drdisagree.teledrive.resources.sync_bring_back
import com.drdisagree.teledrive.resources.sync_drive_gone
import com.drdisagree.teledrive.resources.sync_empty
import com.drdisagree.teledrive.resources.sync_held_drive
import com.drdisagree.teledrive.resources.sync_held_local
import com.drdisagree.teledrive.resources.sync_last
import com.drdisagree.teledrive.resources.sync_local_gone
import com.drdisagree.teledrive.resources.sync_note
import com.drdisagree.teledrive.resources.sync_now
import com.drdisagree.teledrive.resources.sync_paused
import com.drdisagree.teledrive.resources.sync_pick_confirm
import com.drdisagree.teledrive.resources.sync_pick_drive
import com.drdisagree.teledrive.resources.sync_read_only
import com.drdisagree.teledrive.resources.sync_remove_too
import com.drdisagree.teledrive.resources.sync_running
import com.drdisagree.teledrive.resources.sync_some_failed
import com.drdisagree.teledrive.resources.sync_soon
import com.drdisagree.teledrive.resources.sync_stop
import com.drdisagree.teledrive.resources.sync_stop_message
import com.drdisagree.teledrive.resources.sync_stop_title
import com.drdisagree.teledrive.resources.sync_title
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FolderSyncScreen(onBack: () -> Unit, viewModel: FolderSyncViewModel = koinViewModel()) {
    val pairs by viewModel.pairs.collectAsStateWithLifecycle()
    val busy by viewModel.busy.collectAsStateWithLifecycle()
    val listState = rememberLazyListState()
    val lifted by rememberToolbarLift(listState)
    val entrance = rememberEntranceState(ready = pairs != null)
    val snackbar = remember { SnackbarHostState() }
    val picker = LocalFolderPicker.current
    var chosen by remember { mutableStateOf<String?>(null) }
    var removing by remember { mutableStateOf<SyncPair?>(null) }
    CollectSnackbarMessages(viewModel.messages, snackbar)
    val pick = {
        picker.pick { result ->
            when (result) {
                is PickResult.Canceled -> Unit
                is PickResult.Unreadable -> viewModel.unreadable()
                is PickResult.Picked -> chosen = result.path
            }
        }
    }

    chosen?.let { local ->
        FolderPickerHost(
            title = stringResource(Res.string.sync_pick_drive),
            confirmLabel = stringResource(Res.string.sync_pick_confirm),
            loadChildren = viewModel::childFolders,
            createFolder = viewModel::createFolderIn,
            onConfirm = {
                viewModel.add(local, it)
                chosen = null
            },
            onDismiss = { chosen = null }
        )
    }
    removing?.let { pair ->
        ConfirmDialog(
            title = stringResource(Res.string.sync_stop_title),
            message = stringResource(Res.string.sync_stop_message),
            confirmLabel = stringResource(Res.string.sync_stop),
            onConfirm = {
                viewModel.remove(pair.id)
                removing = null
            },
            onDismiss = { removing = null }
        )
    }

    GlassScaffold(
        snackbarHost = { GlassSnackbarHost(snackbar) },
        topBar = {
            TopAppBar(
                colors = liftedTopAppBarColors(lifted),
                title = { GlassToolbarTitle { Text(stringResource(Res.string.sync_title)) } },
                navigationIcon = { BackButton(onBack) },
                actions = {
                    GlassToolbarItem {
                        IconTooltip(label = stringResource(Res.string.sync_add)) {
                            IconButton(onClick = { pick() }) {
                                Icon(Icons.Filled.Add, contentDescription = stringResource(Res.string.sync_add))
                            }
                        }
                    }
                }
            )
        }
    ) { padding ->
        val list = pairs ?: return@GlassScaffold LoadingState(Modifier.padding(padding))
        if (list.isEmpty()) {
            EmptyState(
                icon = Icons.Outlined.Sync,
                title = stringResource(Res.string.sync_title),
                description = stringResource(Res.string.sync_empty),
                actionLabel = stringResource(Res.string.sync_add),
                onAction = { pick() },
                modifier = Modifier.padding(padding)
            )
            return@GlassScaffold
        }
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = padding.add(horizontal = 16.dp, top = 8.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            itemsIndexed(list, key = { _, it -> it.id }) { index, pair ->
                PairCard(pair, busy == pair.id, viewModel, { removing = pair }, Modifier.animateItem().entrance(entrance, index))
            }
            item(key = "note") {
                Text(
                    stringResource(Res.string.sync_note),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                )
            }
        }
    }
}

@Composable
private fun PairCard(pair: SyncPair, busy: Boolean, viewModel: FolderSyncViewModel, onRemove: () -> Unit, modifier: Modifier) {
    val path by produceState(pair.folderName, pair.folderId) { value = viewModel.pathOf(pair.folderId) }
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.extraLarge)
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .padding(start = 20.dp, top = 12.dp, end = 4.dp, bottom = 16.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f).alpha(if (pair.enabled) 1f else 0.5f)) {
                Text(path, style = MaterialTheme.typography.titleMedium)
                Text(
                    Formatters.leftToRight(pair.localPath),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Switch(checked = pair.enabled, onCheckedChange = { viewModel.setEnabled(pair.id, it) })
            RowMenu(
                listOf(
                    MenuAction(stringResource(Res.string.sync_now), Icons.Filled.Sync) { viewModel.runNow(pair.id) },
                    MenuAction(stringResource(Res.string.sync_stop), Icons.Filled.SyncDisabled) { onRemove() }
                )
            )
        }
        val problem = pair.problem
        Text(
            when {
                busy -> stringResource(Res.string.sync_running)
                !pair.enabled -> stringResource(Res.string.sync_paused)
                problem != null -> stringResource(problem.label)
                pair.lastRunAt == null -> stringResource(Res.string.sync_soon)
                else -> stringResource(Res.string.sync_last, Formatters.dateTime(pair.lastRunAt!!))
            },
            style = MaterialTheme.typography.bodyMedium,
            color = if (problem != null && !busy && pair.enabled) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(top = 8.dp, end = 16.dp)
        )
        if (pair.needsAnswer && !busy) {
            Text(
                listOfNotNull(
                    stringResource(Res.string.sync_held_drive, pair.heldDrive).takeIf { pair.heldDrive > 0 },
                    stringResource(Res.string.sync_held_local, pair.heldLocal).takeIf { pair.heldLocal > 0 }
                ).joinToString("\n"),
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.padding(top = 8.dp, end = 16.dp)
            )
            Row(Modifier.padding(top = 8.dp, end = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { viewModel.answer(pair.id, remove = false) }) { Text(stringResource(Res.string.sync_bring_back)) }
                OutlinedButton(onClick = { viewModel.answer(pair.id, remove = true) }) { Text(stringResource(Res.string.sync_remove_too)) }
            }
        }
    }
}

private val SyncProblem.label
    get() = when (this) {
        SyncProblem.LOCAL_FOLDER_GONE -> Res.string.sync_local_gone
        SyncProblem.DRIVE_FOLDER_GONE -> Res.string.sync_drive_gone
        SyncProblem.READ_ONLY -> Res.string.sync_read_only
        SyncProblem.SOME_FAILED -> Res.string.sync_some_failed
    }
