package com.drdisagree.teledrive.presentation.tools

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.drdisagree.teledrive.core.documents.PageRange
import com.drdisagree.teledrive.core.documents.PdfTools
import com.drdisagree.teledrive.presentation.components.dpadExit
import com.drdisagree.teledrive.resources.Res
import com.drdisagree.teledrive.resources.pdf_arrange
import com.drdisagree.teledrive.resources.pdf_failed
import com.drdisagree.teledrive.resources.pdf_make
import com.drdisagree.teledrive.resources.pdf_name
import com.drdisagree.teledrive.resources.pdf_new_name
import com.drdisagree.teledrive.resources.pdf_original_stays
import com.drdisagree.teledrive.resources.pdf_pages
import com.drdisagree.teledrive.resources.pdf_pages_hint
import com.drdisagree.teledrive.resources.pdf_turn
import org.jetbrains.compose.resources.stringResource

/** Splits, sorts and turns by naming the pages of the new PDF. */
@Composable
internal fun ArrangePdfDialog(fileId: String, viewModel: FileToolsViewModel, onDismiss: () -> Unit) {
    val file by remember(fileId) { viewModel.observeFile(fileId) }.collectAsStateWithLifecycle(null)
    var count by remember { mutableStateOf<Int?>(null) }
    var failed by remember { mutableStateOf(false) }
    LaunchedEffect(fileId) {
        count = viewModel.pageCount(fileId)
        failed = count == null
    }
    var typed by remember { mutableStateOf<String?>(null) }
    var turn by remember { mutableStateOf(0) }
    var typedName by remember { mutableStateOf<String?>(null) }
    val pages = typed ?: count?.let { "1-$it" }.orEmpty()
    val chosen = count?.let { PageRange.parse(pages, it) }
    val name = typedName ?: file?.name?.substringBeforeLast('.')
        ?.let { stringResource(Res.string.pdf_new_name, it) }.orEmpty()

    ToolDialog(
        title = stringResource(Res.string.pdf_arrange),
        confirmLabel = stringResource(Res.string.pdf_make),
        canConfirm = chosen != null && name.isNotBlank() && file != null,
        onConfirm = {
            file?.let { source -> chosen?.let { list -> viewModel.arrangePdf(source, list.map { PdfTools.PagePick(it - 1, turn) }, name) } }
            onDismiss()
        },
        onDismiss = onDismiss
    ) {
        val total = count
        if (failed) {
            Text(stringResource(Res.string.pdf_failed), color = MaterialTheme.colorScheme.error)
            return@ToolDialog
        }
        if (total == null) {
            LinearWavyProgressIndicator(Modifier.fillMaxWidth())
            return@ToolDialog
        }
        OutlinedTextField(
            value = pages,
            onValueChange = { typed = it },
            singleLine = true,
            isError = chosen == null,
            label = { Text(stringResource(Res.string.pdf_pages)) },
            supportingText = { Text(stringResource(Res.string.pdf_pages_hint, total)) },
            modifier = Modifier.fillMaxWidth().dpadExit()
        )
        Text(stringResource(Res.string.pdf_turn), style = MaterialTheme.typography.titleSmall)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            repeat(4) { step ->
                FilterChip(selected = turn == step, onClick = { turn = step }, label = { Text("${step * 90}°") })
            }
        }
        OutlinedTextField(
            value = name,
            onValueChange = { typedName = it },
            singleLine = true,
            label = { Text(stringResource(Res.string.pdf_name)) },
            suffix = { Text(".pdf") },
            modifier = Modifier.fillMaxWidth().dpadExit()
        )
        Text(
            stringResource(Res.string.pdf_original_stays),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
