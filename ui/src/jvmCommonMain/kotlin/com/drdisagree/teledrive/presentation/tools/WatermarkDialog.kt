package com.drdisagree.teledrive.presentation.tools

import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.drdisagree.teledrive.core.documents.PdfTools
import com.drdisagree.teledrive.presentation.common.resolve
import com.drdisagree.teledrive.presentation.components.dpadExit
import com.drdisagree.teledrive.presentation.photoedit.WatermarkPlace
import com.drdisagree.teledrive.resources.Res
import com.drdisagree.teledrive.resources.watermark_across
import com.drdisagree.teledrive.resources.watermark_action
import com.drdisagree.teledrive.resources.watermark_corner
import com.drdisagree.teledrive.resources.watermark_example
import com.drdisagree.teledrive.resources.watermark_label
import com.drdisagree.teledrive.resources.watermark_letters
import com.drdisagree.teledrive.resources.watermark_name
import com.drdisagree.teledrive.resources.watermark_text
import com.drdisagree.teledrive.resources.watermark_title
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel

@Composable
internal fun WatermarkDialog(fileIds: List<String>, photos: Boolean, onDismiss: () -> Unit, viewModel: PaperViewModel = koinViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val measurer = rememberTextMeasurer()
    var text by rememberSaveable { mutableStateOf("") }
    var place by rememberSaveable { mutableStateOf(WatermarkPlace.ACROSS) }
    val pattern = stringResource(Res.string.watermark_name, "%s")
    LaunchedEffect(Unit) { viewModel.reset() }
    LaunchedEffect(state.done) { if (state.done) onDismiss() }
    val writable = photos || text.isBlank() || PdfTools.canWrite(text)

    ToolDialog(
        title = stringResource(Res.string.watermark_title),
        confirmLabel = stringResource(Res.string.watermark_action),
        canConfirm = !state.busy && text.isNotBlank() && writable,
        onConfirm = { viewModel.watermark(fileIds, text, place, measurer) { pattern.replace("%s", it) } },
        onOutside = { if (!state.busy) onDismiss() },
        onDismiss = onDismiss
    ) {
        Text(pluralStringResource(Res.plurals.watermark_text, fileIds.size, fileIds.size))
        OutlinedTextField(
            value = text,
            onValueChange = { text = it.take(MAX_LETTERS) },
            label = { Text(stringResource(Res.string.watermark_label)) },
            placeholder = { Text(stringResource(Res.string.watermark_example)) },
            enabled = !state.busy,
            singleLine = true,
            isError = !writable,
            supportingText = if (writable) null else ({ Text(stringResource(Res.string.watermark_letters)) }),
            modifier = Modifier.fillMaxWidth().dpadExit()
        )
        if (photos) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(
                selected = place == WatermarkPlace.ACROSS,
                onClick = { place = WatermarkPlace.ACROSS },
                label = { Text(stringResource(Res.string.watermark_across)) }
            )
            FilterChip(
                selected = place == WatermarkPlace.CORNER,
                onClick = { place = WatermarkPlace.CORNER },
                label = { Text(stringResource(Res.string.watermark_corner)) }
            )
        }
        state.problem?.let { Text(it.resolve(), color = MaterialTheme.colorScheme.error) }
        if (state.busy) Working()
    }
}

private const val MAX_LETTERS = 60
