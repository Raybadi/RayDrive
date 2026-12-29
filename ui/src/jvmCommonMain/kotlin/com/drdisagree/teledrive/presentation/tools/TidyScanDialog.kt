package com.drdisagree.teledrive.presentation.tools

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.drdisagree.teledrive.presentation.automation.CheckRow
import com.drdisagree.teledrive.presentation.common.Formatters
import com.drdisagree.teledrive.presentation.components.dpadExit
import com.drdisagree.teledrive.presentation.files.FolderPickerHost
import com.drdisagree.teledrive.presentation.navigation.Route
import com.drdisagree.teledrive.presentation.platform.ScannedDocument
import com.drdisagree.teledrive.resources.Res
import com.drdisagree.teledrive.resources.common_save
import com.drdisagree.teledrive.resources.pdf_name
import com.drdisagree.teledrive.resources.rules_folder_pick
import com.drdisagree.teledrive.resources.scan_ask
import com.drdisagree.teledrive.resources.scan_discard
import com.drdisagree.teledrive.resources.scan_folder
import com.drdisagree.teledrive.resources.scan_guessed
import com.drdisagree.teledrive.resources.scan_prompt
import com.drdisagree.teledrive.resources.scan_remind
import com.drdisagree.teledrive.resources.scan_tag
import com.drdisagree.teledrive.resources.scan_title
import com.drdisagree.teledrive.resources.scan_top
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel

/** Offers a name, a folder and a reminder for a new scan, guessed from the words on it. */
@Composable
internal fun TidyScanDialog(
    scan: ScannedDocument,
    startFolderId: String?,
    onGo: (Route) -> Unit,
    onDismiss: () -> Unit,
    viewModel: ScanViewModel = koinViewModel()
) {
    val insight = remember(scan) { viewModel.read(scan) }
    val fallback = remember(scan) { scan.path.substringAfterLast('/').substringAfterLast('\\').substringBeforeLast('.') }
    var name by rememberSaveable(scan.path) { mutableStateOf(insight?.name ?: fallback) }
    var folderId by rememberSaveable(scan.path) { mutableStateOf(startFolderId) }
    var remind by rememberSaveable(scan.path) { mutableStateOf(insight?.dueAt != null) }
    var tagged by rememberSaveable(scan.path) { mutableStateOf(insight?.tag != null) }
    var picking by rememberSaveable { mutableStateOf(false) }
    val path by produceState("", folderId) { value = folderId?.let { viewModel.pathOf(it) }.orEmpty() }
    LaunchedEffect(scan) { if (startFolderId == null && folderId == null) folderId = viewModel.folderFor(insight?.tag) }

    if (picking) {
        FolderPickerHost(
            title = stringResource(Res.string.scan_folder),
            confirmLabel = stringResource(Res.string.rules_folder_pick),
            loadChildren = viewModel::childFolders,
            createFolder = viewModel::createFolderIn,
            onConfirm = {
                folderId = it
                picking = false
            },
            onDismiss = { picking = false }
        )
        return
    }
    fun save(onSaved: (String) -> Unit = {}) {
        viewModel.save(
            scan, name, folderId,
            tag = insight?.tag?.takeIf { tagged },
            dueAt = insight?.dueAt?.takeIf { remind },
            onSaved = onSaved
        )
        onDismiss()
    }
    val ask = stringResource(Res.string.scan_prompt)
    ToolDialog(
        title = stringResource(Res.string.scan_title),
        confirmLabel = stringResource(Res.string.common_save),
        canConfirm = name.isNotBlank(),
        onConfirm = { save() },
        dismissLabel = stringResource(Res.string.scan_discard),
        onDismiss = {
            viewModel.discard(scan)
            onDismiss()
        },
        // A stray tap must not throw the scan away.
        onOutside = {}
    ) {
        OutlinedTextField(
            value = name,
            onValueChange = { name = it.replace('\n', ' ') },
            maxLines = 3,
            label = { Text(stringResource(Res.string.pdf_name)) },
            suffix = { Text(".pdf") },
            modifier = Modifier.fillMaxWidth().dpadExit()
        )
        if (insight != null) {
            Text(
                stringResource(Res.string.scan_guessed),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        OutlinedButton(onClick = { picking = true }, modifier = Modifier.fillMaxWidth()) {
            Icon(Icons.Outlined.Folder, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text(path.ifEmpty { stringResource(Res.string.scan_top) }, maxLines = 1, overflow = TextOverflow.StartEllipsis)
        }
        insight?.dueAt?.let { due ->
            CheckRow(stringResource(Res.string.scan_remind, Formatters.date(due)), remind) { remind = it }
        }
        insight?.tag?.let { tag -> CheckRow(stringResource(Res.string.scan_tag, tag), tagged) { tagged = it } }
        TextButton(
            onClick = { save { id -> onGo(Route.Assistant(prompt = ask, fileId = id)) } },
            enabled = name.isNotBlank()
        ) {
            Icon(Icons.Filled.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text(stringResource(Res.string.scan_ask))
        }
    }
}
