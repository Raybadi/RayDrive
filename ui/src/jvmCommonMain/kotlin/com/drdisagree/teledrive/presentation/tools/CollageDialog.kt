package com.drdisagree.teledrive.presentation.tools

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.drdisagree.teledrive.presentation.automation.CheckRow
import com.drdisagree.teledrive.presentation.common.Formatters
import com.drdisagree.teledrive.presentation.common.resolve
import com.drdisagree.teledrive.presentation.photoedit.CollageShape
import com.drdisagree.teledrive.presentation.photoedit.CollageStyle
import com.drdisagree.teledrive.presentation.photoedit.collageSpots
import com.drdisagree.teledrive.presentation.photoedit.drawCollage
import com.drdisagree.teledrive.resources.Res
import com.drdisagree.teledrive.resources.collage_dark
import com.drdisagree.teledrive.resources.collage_grid
import com.drdisagree.teledrive.resources.collage_hint
import com.drdisagree.teledrive.resources.collage_landscape
import com.drdisagree.teledrive.resources.collage_lead
import com.drdisagree.teledrive.resources.collage_name
import com.drdisagree.teledrive.resources.collage_portrait
import com.drdisagree.teledrive.resources.collage_rows
import com.drdisagree.teledrive.resources.collage_shuffle
import com.drdisagree.teledrive.resources.collage_spaced
import com.drdisagree.teledrive.resources.collage_square
import com.drdisagree.teledrive.resources.collage_title
import com.drdisagree.teledrive.resources.common_save
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun CollageDialog(fileIds: List<String>, onDismiss: () -> Unit, viewModel: CollageViewModel = koinViewModel(key = "collage-${fileIds.hashCode()}")) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    var style by remember { mutableStateOf(CollageStyle.GRID) }
    var shape by remember { mutableStateOf(CollageShape.SQUARE) }
    var spaced by remember { mutableStateOf(true) }
    var dark by remember { mutableStateOf(false) }
    val paper = if (dark) Color(0xFF101418) else Color.White
    val gap = if (spaced) 0.016f else 0f
    val corner = if (spaced) 0.02f else 0f
    val name = stringResource(Res.string.collage_name, Formatters.date(System.currentTimeMillis()))
    LaunchedEffect(Unit) { viewModel.open(fileIds) }
    LaunchedEffect(state.done) { if (state.done) onDismiss() }
    val photos = state.photos.orEmpty()
    ToolDialog(
        title = stringResource(Res.string.collage_title),
        confirmLabel = stringResource(Res.string.common_save),
        canConfirm = !state.busy && photos.size > 1,
        onConfirm = { viewModel.save(style, shape, gap, corner, paper, name) },
        onOutside = { if (!state.busy) onDismiss() },
        onDismiss = onDismiss
    ) {
        if (photos.isNotEmpty()) {
            Canvas(
                Modifier
                    .align(Alignment.CenterHorizontally)
                    .heightIn(max = 320.dp)
                    .aspectRatio(shape.ratio)
                    .clip(MaterialTheme.shapes.medium)
                    .pointerInput(photos, style, shape) {
                        detectTapGestures { at ->
                            val spot = Offset(at.x / size.width, at.y / size.height)
                            val index = collageSpots(photos.map { it.width / it.height.toFloat() }, style, shape.ratio).indexOfFirst { spot in it }
                            if (index > 0) viewModel.first(index)
                        }
                    }
            ) { drawCollage(photos, style, gap, corner, paper) }
            Text(
                stringResource(Res.string.collage_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                CollageStyle.entries.forEach { FilterChip(style == it, { style = it }, { Text(stringResource(it.label)) }) }
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                CollageShape.entries.forEach { FilterChip(shape == it, { shape = it }, { Text(stringResource(it.label)) }) }
            }
            CheckRow(stringResource(Res.string.collage_spaced), spaced) { spaced = it }
            if (spaced) CheckRow(stringResource(Res.string.collage_dark), dark) { dark = it }
            TextButton(onClick = viewModel::shuffle, enabled = !state.busy) { Text(stringResource(Res.string.collage_shuffle)) }
        }
        state.problem?.let { Text(it.resolve(), color = MaterialTheme.colorScheme.error) }
        if (state.busy) Working()
    }
}

private val CollageStyle.label
    get() = when (this) {
        CollageStyle.GRID -> Res.string.collage_grid
        CollageStyle.LEAD -> Res.string.collage_lead
        CollageStyle.ROWS -> Res.string.collage_rows
    }

private val CollageShape.label
    get() = when (this) {
        CollageShape.SQUARE -> Res.string.collage_square
        CollageShape.PORTRAIT -> Res.string.collage_portrait
        CollageShape.LANDSCAPE -> Res.string.collage_landscape
    }
