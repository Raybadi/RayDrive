package com.drdisagree.teledrive.presentation.tools

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.drdisagree.teledrive.domain.model.DriveFile
import com.drdisagree.teledrive.presentation.components.FileThumbnail
import com.drdisagree.teledrive.presentation.components.dpadExit
import com.drdisagree.teledrive.resources.Res
import com.drdisagree.teledrive.resources.pdf_from_photos
import com.drdisagree.teledrive.resources.pdf_make
import com.drdisagree.teledrive.resources.pdf_merge
import com.drdisagree.teledrive.resources.pdf_move_down
import com.drdisagree.teledrive.resources.pdf_move_up
import com.drdisagree.teledrive.resources.pdf_name
import com.drdisagree.teledrive.resources.pdf_order_hint
import com.drdisagree.teledrive.resources.pdf_original_stays
import org.jetbrains.compose.resources.stringResource

/** Puts PDF files or photos into one new PDF, in an order the user can change. */
@Composable
internal fun MakePdfDialog(fileIds: List<String>, photos: Boolean, viewModel: FileToolsViewModel, onDismiss: () -> Unit) {
    var files by remember { mutableStateOf<List<DriveFile>>(emptyList()) }
    var name by remember { mutableStateOf("") }
    LaunchedEffect(fileIds) {
        files = viewModel.filesOf(fileIds)
        name = files.firstOrNull()?.name?.substringBeforeLast('.').orEmpty()
    }
    fun swap(index: Int, other: Int) {
        files = files.toMutableList().also { it.add(other, it.removeAt(index)) }
    }

    ToolDialog(
        title = stringResource(if (photos) Res.string.pdf_from_photos else Res.string.pdf_merge),
        confirmLabel = stringResource(Res.string.pdf_make),
        canConfirm = files.isNotEmpty() && name.isNotBlank(),
        onConfirm = {
            if (photos) viewModel.photosToPdf(files, name) else viewModel.mergePdfs(files, name)
            onDismiss()
        },
        onDismiss = onDismiss
    ) {
        OutlinedTextField(
            value = name,
            onValueChange = { name = it },
            singleLine = true,
            label = { Text(stringResource(Res.string.pdf_name)) },
            suffix = { Text(".pdf") },
            modifier = Modifier.fillMaxWidth().dpadExit()
        )
        Text(
            stringResource(Res.string.pdf_order_hint) + " " + stringResource(Res.string.pdf_original_stays),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        files.forEachIndexed { index, file ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                FileThumbnail(file, Modifier.size(40.dp).clip(MaterialTheme.shapes.small))
                Spacer(Modifier.width(10.dp))
                Text(file.name, maxLines = 1, overflow = TextOverflow.MiddleEllipsis, modifier = Modifier.weight(1f))
                IconButton(onClick = { swap(index, index - 1) }, enabled = index > 0) {
                    Icon(Icons.Filled.KeyboardArrowUp, contentDescription = stringResource(Res.string.pdf_move_up))
                }
                IconButton(onClick = { swap(index, index + 1) }, enabled = index < files.lastIndex) {
                    Icon(Icons.Filled.KeyboardArrowDown, contentDescription = stringResource(Res.string.pdf_move_down))
                }
            }
        }
    }
}
