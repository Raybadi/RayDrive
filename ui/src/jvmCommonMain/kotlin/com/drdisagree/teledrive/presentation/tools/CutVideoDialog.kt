package com.drdisagree.teledrive.presentation.tools

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RangeSlider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.drdisagree.teledrive.presentation.common.Formatters
import com.drdisagree.teledrive.presentation.common.resolve
import com.drdisagree.teledrive.resources.Res
import com.drdisagree.teledrive.resources.common_name
import com.drdisagree.teledrive.resources.common_save
import com.drdisagree.teledrive.resources.cut_from
import com.drdisagree.teledrive.resources.cut_length
import com.drdisagree.teledrive.resources.cut_name
import com.drdisagree.teledrive.resources.cut_name_sound
import com.drdisagree.teledrive.resources.cut_note
import com.drdisagree.teledrive.resources.cut_second_less
import com.drdisagree.teledrive.resources.cut_second_more
import com.drdisagree.teledrive.resources.cut_sound_title
import com.drdisagree.teledrive.resources.cut_title
import com.drdisagree.teledrive.resources.cut_until
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel

/** Both ends of the part are set with the slider and then nudged by the second. */
@Composable
internal fun CutVideoDialog(fileId: String, soundOnly: Boolean, onDismiss: () -> Unit, viewModel: CutVideoViewModel = koinViewModel(key = "cut-$fileId")) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    var range by remember(state.durationMs) { mutableStateOf(0f..state.durationMs.toFloat()) }
    val suffix = stringResource(if (soundOnly) Res.string.cut_name_sound else Res.string.cut_name)
    var name by remember(state.file?.id) { mutableStateOf(state.file?.name?.substringBeforeLast('.')?.let { "$it ($suffix)" }.orEmpty()) }
    LaunchedEffect(fileId) { viewModel.open(fileId) }
    LaunchedEffect(state.done) { if (state.done) onDismiss() }
    val whole = state.durationMs.toFloat()
    fun shift(start: Float, end: Float) {
        val from = start.coerceIn(0f, (whole - MIN_MS).coerceAtLeast(0f))
        range = from..end.coerceIn((from + MIN_MS).coerceAtMost(whole), whole)
    }
    ToolDialog(
        title = stringResource(if (soundOnly) Res.string.cut_sound_title else Res.string.cut_title),
        confirmLabel = stringResource(Res.string.common_save),
        canConfirm = !state.busy && whole > 0 && name.isNotBlank(),
        onConfirm = { viewModel.cut(range.start.toLong(), range.endInclusive.toLong(), soundOnly, name) },
        onOutside = { if (!state.busy) onDismiss() },
        onDismiss = onDismiss
    ) {
        if (whole > 0) {
            Text(
                stringResource(Res.string.cut_length, Formatters.duration((range.endInclusive - range.start).toLong())),
                style = MaterialTheme.typography.titleMedium
            )
            RangeSlider(value = range, onValueChange = { shift(it.start, it.endInclusive) }, valueRange = 0f..whole, enabled = !state.busy)
            End(stringResource(Res.string.cut_from), range.start, !state.busy) { shift(range.start + it, range.endInclusive) }
            End(stringResource(Res.string.cut_until), range.endInclusive, !state.busy) { shift(range.start, range.endInclusive + it) }
            if (!soundOnly) Text(
                stringResource(Res.string.cut_note),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text(stringResource(Res.string.common_name)) },
                enabled = !state.busy,
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
        }
        state.problem?.let { Text(it.resolve(), color = MaterialTheme.colorScheme.error) }
        if (state.busy) Working()
    }
}

@Composable
private fun End(label: String, at: Float, enabled: Boolean, onShift: (Float) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label, modifier = Modifier.weight(1f))
        IconButton(onClick = { onShift(-1000f) }, enabled = enabled) {
            Icon(Icons.Filled.Remove, contentDescription = stringResource(Res.string.cut_second_less, label))
        }
        Text(Formatters.duration(at.toLong()), style = MaterialTheme.typography.titleMedium)
        IconButton(onClick = { onShift(1000f) }, enabled = enabled) {
            Icon(Icons.Filled.Add, contentDescription = stringResource(Res.string.cut_second_more, label))
        }
    }
}

private const val MIN_MS = 500f
