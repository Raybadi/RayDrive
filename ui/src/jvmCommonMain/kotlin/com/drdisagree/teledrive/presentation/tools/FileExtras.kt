package com.drdisagree.teledrive.presentation.tools

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.Title
import androidx.compose.material.icons.filled.Upload
import androidx.compose.material3.AssistChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.drdisagree.teledrive.domain.model.BackupState
import com.drdisagree.teledrive.domain.model.FileVersion
import com.drdisagree.teledrive.presentation.common.Formatters
import com.drdisagree.teledrive.presentation.components.ConfirmDialog
import com.drdisagree.teledrive.presentation.platform.LocalMultiFilePicker
import com.drdisagree.teledrive.resources.Res
import com.drdisagree.teledrive.resources.ai_copy
import com.drdisagree.teledrive.resources.ai_settings_change
import com.drdisagree.teledrive.resources.photo_text_title
import com.drdisagree.teledrive.resources.share_link
import com.drdisagree.teledrive.resources.share_link_action
import com.drdisagree.teledrive.resources.tags_add
import com.drdisagree.teledrive.resources.tool_more
import com.drdisagree.teledrive.resources.versions_none
import com.drdisagree.teledrive.resources.versions_not_ready
import com.drdisagree.teledrive.resources.versions_restore
import com.drdisagree.teledrive.resources.versions_restore_text
import com.drdisagree.teledrive.resources.versions_restore_title
import com.drdisagree.teledrive.resources.versions_title
import com.drdisagree.teledrive.resources.versions_upload
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel

/** The file's tags; any of them opens the picker. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FileTags(fileId: String) {
    val viewModel = koinViewModel<FileToolsViewModel>()
    val tools = LocalFileTools.current
    val file by remember(fileId) { viewModel.observeFile(fileId) }.collectAsStateWithLifecycle(null)
    val edit = { tools.open(FileToolRequest.EditTags(listOf(fileId))) }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        file?.tags.orEmpty().forEach { TagChip(it, onClick = edit) }
        AssistChip(
            onClick = edit,
            label = { Text(stringResource(Res.string.tags_add)) },
            leadingIcon = { Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(16.dp)) }
        )
    }
}

/** Tools, links, words in the photo and earlier versions, below the plain facts about a file. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FileExtras(fileId: String, onLeave: () -> Unit = {}) {
    val viewModel = koinViewModel<FileToolsViewModel>()
    val tools = LocalFileTools.current
    val latest by remember(fileId) { viewModel.observeFile(fileId) }.collectAsStateWithLifecycle(null)
    val versions by remember(fileId) { viewModel.observeVersions(fileId) }.collectAsStateWithLifecycle(emptyList())
    val links by remember(fileId) { viewModel.observeLinks(fileId) }.collectAsStateWithLifecycle(emptyList())
    val text by produceState<String?>(null, fileId) { value = viewModel.textOf(fileId)?.takeIf { it.isNotBlank() } }
    val copy = rememberTextCopier()
    val picker = LocalMultiFilePicker.current
    var restoring by remember { mutableStateOf<FileVersion?>(null) }
    val file = latest ?: return

    val special = specialActions(listOf(fileId), onUsed = onLeave)
    if (special.isNotEmpty()) {
        HorizontalDivider(Modifier.padding(vertical = 12.dp))
        Title(Res.string.tool_more)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            special.forEach { action ->
                AssistChip(
                    onClick = action.onClick,
                    label = { Text(action.label) },
                    leadingIcon = action.icon?.let { { Icon(it, contentDescription = null, modifier = Modifier.size(18.dp)) } }
                )
            }
        }
    }

    HorizontalDivider(Modifier.padding(vertical = 12.dp))
    Title(Res.string.share_link)
    links.forEach { link ->
        Text(
            link.url,
            style = MaterialTheme.typography.bodySmall,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
    TextButton(onClick = { tools.open(FileToolRequest.ShareLink(fileId)) }) {
        Icon(Icons.Filled.Link, contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(8.dp))
        Text(stringResource(if (links.isEmpty()) Res.string.share_link_action else Res.string.ai_settings_change))
    }

    text?.let { words ->
        HorizontalDivider(Modifier.padding(vertical = 12.dp))
        Title(Res.string.photo_text_title)
        SelectionContainer {
            Text(words, style = MaterialTheme.typography.bodyMedium, maxLines = 12, overflow = TextOverflow.Ellipsis)
        }
        TextButton(onClick = { copy(words) }) { Text(stringResource(Res.string.ai_copy)) }
    }

    HorizontalDivider(Modifier.padding(vertical = 12.dp))
    Title(Res.string.versions_title)
    if (versions.isEmpty()) {
        Text(
            stringResource(Res.string.versions_none),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
    versions.forEach { version ->
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(Formatters.dateTime(version.modifiedAt), style = MaterialTheme.typography.bodyMedium)
                Text(
                    Formatters.bytes(version.sizeBytes),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            TextButton(
                onClick = { restoring = version },
                enabled = file.backupState == BackupState.BACKED_UP
            ) { Text(stringResource(Res.string.versions_restore)) }
        }
    }
    if (file.backupState == BackupState.BACKED_UP) {
        TextButton(
            onClick = {
                picker.pick { paths -> paths.firstOrNull()?.let { viewModel.uploadVersion(fileId, it) } }
            }
        ) {
            Icon(Icons.Filled.Upload, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text(stringResource(Res.string.versions_upload))
        }
    } else {
        Text(
            stringResource(Res.string.versions_not_ready),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }

    restoring?.let { version ->
        ConfirmDialog(
            title = stringResource(Res.string.versions_restore_title),
            message = stringResource(Res.string.versions_restore_text),
            confirmLabel = stringResource(Res.string.versions_restore),
            onConfirm = {
                restoring = null
                viewModel.restoreVersion(fileId, version.messageId)
            },
            onDismiss = { restoring = null }
        )
    }
}

@Composable
private fun Title(text: StringResource) {
    Text(
        stringResource(text),
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(bottom = 8.dp)
    )
}
