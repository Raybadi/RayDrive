package com.drdisagree.teledrive.presentation.cloud

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.DriveFileMove
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.SyncAlt
import androidx.compose.material.icons.filled.Upload
import androidx.compose.material.icons.outlined.FolderOff
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.drdisagree.teledrive.domain.model.CloudProvider
import com.drdisagree.teledrive.presentation.common.AppBackHandler
import com.drdisagree.teledrive.presentation.common.CollectSnackbarMessages
import com.drdisagree.teledrive.presentation.components.BlockingProgressDialog
import com.drdisagree.teledrive.presentation.components.EmptyState
import com.drdisagree.teledrive.presentation.components.ErrorState
import com.drdisagree.teledrive.presentation.components.IconTooltip
import com.drdisagree.teledrive.presentation.components.LoadingState
import com.drdisagree.teledrive.presentation.components.glass.GlassScaffold
import com.drdisagree.teledrive.presentation.components.glass.GlassSnackbarHost
import com.drdisagree.teledrive.presentation.components.glass.GlassToolbarItem
import com.drdisagree.teledrive.presentation.components.glass.GlassToolbarTitle
import com.drdisagree.teledrive.presentation.components.label
import com.drdisagree.teledrive.presentation.components.liftedTopAppBarColors
import com.drdisagree.teledrive.presentation.components.rememberToolbarLift
import com.drdisagree.teledrive.presentation.files.FolderPickerHost
import com.drdisagree.teledrive.presentation.platform.LocalMultiFilePicker
import com.drdisagree.teledrive.resources.Res
import com.drdisagree.teledrive.resources.cloud_empty
import com.drdisagree.teledrive.resources.cloud_import
import com.drdisagree.teledrive.resources.cloud_import_here
import com.drdisagree.teledrive.resources.cloud_load_more
import com.drdisagree.teledrive.resources.cloud_preparing
import com.drdisagree.teledrive.resources.cloud_send_here
import com.drdisagree.teledrive.resources.cloud_send_to
import com.drdisagree.teledrive.resources.cloud_upload
import com.drdisagree.teledrive.resources.common_back
import com.drdisagree.teledrive.resources.common_clear_selection
import com.drdisagree.teledrive.resources.common_download
import com.drdisagree.teledrive.resources.common_refresh
import com.drdisagree.teledrive.resources.common_selection_count
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CloudBrowserScreen(
    onBack: () -> Unit,
    viewModel: CloudBrowserViewModel = koinViewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val jobs by viewModel.jobs.collectAsStateWithLifecycle()
    val progress by viewModel.progress.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val filePicker = LocalMultiFilePicker.current
    val transferTarget by viewModel.transferTarget.collectAsStateWithLifecycle()
    var sendTo by remember { mutableStateOf<CloudProvider?>(null) }
    var pickTarget by remember { mutableStateOf(false) }
    val selecting = state.selection.isNotEmpty()
    CollectSnackbarMessages(viewModel.messages, snackbarHostState)
    AppBackHandler(enabled = selecting || state.path.isNotEmpty()) { viewModel.goUp() }

    if (state.preparing) {
        BlockingProgressDialog(message = stringResource(Res.string.cloud_preparing))
    }

    val listState = rememberLazyListState()
    val lifted by rememberToolbarLift(listState)
    GlassScaffold(
        snackbarHost = { GlassSnackbarHost(snackbarHostState) },
        floatingActionButton = {
            if (!selecting && state.problem == null) {
                IconTooltip(label = stringResource(Res.string.cloud_upload)) {
                    FloatingActionButton(onClick = { filePicker.pick(viewModel::upload) }) {
                        Icon(
                            Icons.Filled.Upload,
                            contentDescription = stringResource(Res.string.cloud_upload)
                        )
                    }
                }
            }
        },
        topBar = {
            TopAppBar(
                colors = liftedTopAppBarColors(lifted),
                title = {
                    GlassToolbarTitle {
                        Text(
                            text = if (selecting) {
                                stringResource(Res.string.common_selection_count, state.selection.size)
                            } else {
                                state.path.lastOrNull()?.name
                                    ?: stringResource(state.provider.titleRes)
                            },
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                },
                navigationIcon = {
                    GlassToolbarItem {
                        val label = stringResource(
                            if (selecting) Res.string.common_clear_selection else Res.string.common_back
                        )
                        IconTooltip(label = label) {
                            IconButton(onClick = { if (!viewModel.goUp()) onBack() }) {
                                Icon(
                                    if (selecting) Icons.Filled.Close
                                    else Icons.AutoMirrored.Filled.ArrowBack,
                                    contentDescription = label
                                )
                            }
                        }
                    }
                },
                actions = {
                    GlassToolbarItem {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (selecting) {
                                transferTarget?.let { target ->
                                    ToolbarAction(
                                        Icons.Filled.SyncAlt,
                                        stringResource(Res.string.cloud_send_to, stringResource(target.titleRes))
                                    ) { sendTo = target }
                                }
                                ToolbarAction(Icons.Filled.Download, stringResource(Res.string.common_download)) {
                                    viewModel.downloadSelected()
                                }
                                ToolbarAction(
                                    Icons.AutoMirrored.Filled.DriveFileMove, stringResource(Res.string.cloud_import)
                                ) { pickTarget = true }
                            } else {
                                ToolbarAction(Icons.Filled.Refresh, stringResource(Res.string.common_refresh)) {
                                    viewModel.refresh()
                                }
                            }
                        }
                    }
                }
            )
        }
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            if (progress != null || jobs.waiting > 0 || jobs.failed > 0) {
                Surface(
                    shape = MaterialTheme.shapes.large,
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                ) {
                    CloudActivity(
                        provider = state.provider,
                        jobs = jobs,
                        progress = progress,
                        problem = null,
                        onRetry = viewModel::retryFailed,
                        onClear = viewModel::clearFailed
                    )
                }
            }
            val problem = state.problem
            when {
                state.loading -> LoadingState()
                problem != null -> ErrorState(
                    message = problem.label(state.provider),
                    onRetry = viewModel::refresh
                )

                state.entries.isEmpty() && state.nextPage == null -> EmptyState(
                    icon = Icons.Outlined.FolderOff,
                    title = stringResource(Res.string.cloud_empty)
                )

                else -> LazyColumn(
                    state = listState,
                    contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 96.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    items(state.entries, key = { it.id }) { entry ->
                        CloudEntryRow(
                            entry = entry,
                            isSelected = entry.id in state.selection,
                            onClick = { viewModel.open(entry) },
                            onSelect = { viewModel.toggle(entry) }
                        )
                    }
                    if (state.nextPage != null) {
                        item(key = "more") {
                            TextButton(
                                onClick = viewModel::loadMore,
                                enabled = !state.loadingMore,
                                modifier = Modifier.fillMaxWidth()
                            ) { Text(stringResource(Res.string.cloud_load_more)) }
                        }
                    }
                }
            }
        }
    }

    sendTo?.let { target ->
        FolderPickerHost(
            title = stringResource(Res.string.cloud_send_to, stringResource(target.titleRes)),
            confirmLabel = stringResource(Res.string.cloud_send_here),
            loadChildren = { viewModel.remoteFolders(target, it) },
            createFolder = { parentId, name -> viewModel.createRemoteFolder(target, parentId, name) },
            onConfirm = { folderId ->
                sendTo = null
                viewModel.transferSelected(target, folderId)
            },
            onDismiss = { sendTo = null }
        )
    }
    if (pickTarget) {
        FolderPickerHost(
            title = stringResource(Res.string.cloud_import),
            confirmLabel = stringResource(Res.string.cloud_import_here),
            loadChildren = viewModel::childFolders,
            createFolder = viewModel::createFolder,
            onConfirm = { target ->
                pickTarget = false
                viewModel.importSelected(target)
            },
            onDismiss = { pickTarget = false }
        )
    }
}

@Composable
private fun ToolbarAction(icon: ImageVector, label: String, onClick: () -> Unit) {
    IconTooltip(label = label) {
        IconButton(onClick = onClick) { Icon(icon, contentDescription = label) }
    }
}
