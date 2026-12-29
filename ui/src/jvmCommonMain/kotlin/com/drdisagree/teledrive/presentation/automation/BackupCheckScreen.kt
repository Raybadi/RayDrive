package com.drdisagree.teledrive.presentation.automation

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.HealthAndSafety
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.drdisagree.teledrive.domain.model.DriveFile
import com.drdisagree.teledrive.presentation.common.Formatters
import com.drdisagree.teledrive.presentation.common.add
import com.drdisagree.teledrive.presentation.components.FileListItem
import com.drdisagree.teledrive.presentation.components.glass.GlassScaffold
import com.drdisagree.teledrive.presentation.components.glass.GlassToolbarTitle
import com.drdisagree.teledrive.presentation.components.liftedTopAppBarColors
import com.drdisagree.teledrive.presentation.components.rememberToolbarLift
import com.drdisagree.teledrive.presentation.playlist.BackButton
import com.drdisagree.teledrive.presentation.preview.PreviewSequence
import com.drdisagree.teledrive.resources.Res
import com.drdisagree.teledrive.resources.check_failed
import com.drdisagree.teledrive.resources.check_found
import com.drdisagree.teledrive.resources.check_healthy
import com.drdisagree.teledrive.resources.check_last
import com.drdisagree.teledrive.resources.check_lost_text
import com.drdisagree.teledrive.resources.check_lost_title
import com.drdisagree.teledrive.resources.check_never
import com.drdisagree.teledrive.resources.check_progress
import com.drdisagree.teledrive.resources.check_repaired_title
import com.drdisagree.teledrive.resources.check_start
import com.drdisagree.teledrive.resources.check_stop
import com.drdisagree.teledrive.resources.check_text
import com.drdisagree.teledrive.resources.check_title
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel

@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun BackupCheckScreen(
    onBack: () -> Unit,
    onOpenFile: (String, PreviewSequence) -> Unit,
    viewModel: BackupCheckViewModel = koinViewModel()
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val last by viewModel.lastChecked.collectAsStateWithLifecycle()
    val lost by viewModel.lost.collectAsStateWithLifecycle()
    val repaired by viewModel.repaired.collectAsStateWithLifecycle()
    val listState = rememberLazyListState()
    val lifted by rememberToolbarLift(listState)

    GlassScaffold(
        topBar = {
            TopAppBar(
                colors = liftedTopAppBarColors(lifted),
                title = { GlassToolbarTitle { Text(stringResource(Res.string.check_title)) } },
                navigationIcon = { BackButton(onBack) }
            )
        }
    ) { padding ->
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = padding.add(horizontal = 16.dp, top = 8.dp, bottom = 24.dp)
        ) {
            item(key = "status") { Status(state, last, viewModel) }
            files(Res.string.check_lost_title, Res.string.check_lost_text, lost) {
                onOpenFile(it, viewModel.sequenceOf(lost))
            }
            files(Res.string.check_repaired_title, null, repaired) { onOpenFile(it, viewModel.sequenceOf(repaired)) }
        }
    }
}

@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
private fun Status(state: BackupCheckViewModel.State, last: Long?, viewModel: BackupCheckViewModel) {
    val progress = state.progress
    val problems = progress != null && progress.repaired + progress.lost > 0
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.extraLarge)
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                if (problems) Icons.Filled.Warning else Icons.Filled.HealthAndSafety,
                contentDescription = null,
                tint = if (problems) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(32.dp)
            )
            Spacer(Modifier.width(14.dp))
            Text(
                when {
                    state.unreachable -> stringResource(Res.string.check_failed)
                    progress != null && problems -> stringResource(Res.string.check_found, progress.repaired, progress.lost)
                    progress != null && progress.done > 0 -> stringResource(Res.string.check_healthy)
                    last != null -> stringResource(Res.string.check_last, Formatters.dateTime(last))
                    else -> stringResource(Res.string.check_never)
                },
                style = MaterialTheme.typography.titleMedium
            )
        }
        Text(
            stringResource(Res.string.check_text),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        if (progress != null) {
            LinearWavyProgressIndicator(
                progress = { if (progress.total == 0) 1f else progress.done / progress.total.toFloat() },
                modifier = Modifier.fillMaxWidth()
            )
            Text(
                stringResource(Res.string.check_progress, progress.done, progress.total),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        if (state.running) {
            OutlinedButton(onClick = viewModel::stop, shapes = ButtonDefaults.shapes()) { Text(stringResource(Res.string.check_stop)) }
        } else {
            Button(onClick = viewModel::start, shapes = ButtonDefaults.shapes()) { Text(stringResource(Res.string.check_start)) }
        }
    }
}

private fun LazyListScope.files(
    title: StringResource,
    text: StringResource?,
    list: List<DriveFile>,
    onOpen: (String) -> Unit
) {
    if (list.isEmpty()) return
    item(key = title.key) {
        Column(Modifier.padding(start = 8.dp, top = 24.dp, bottom = 8.dp)) {
            Text(stringResource(title), style = MaterialTheme.typography.titleMedium)
            text?.let {
                Text(
                    stringResource(it),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
    items(list, key = { "${title.key}-${it.id}" }) { file ->
        FileListItem(file = file, selected = false, selectionMode = false, onClick = { onOpen(file.id) }, onLongClick = {})
    }
}
