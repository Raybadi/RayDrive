package com.drdisagree.teledrive.presentation.sign

import androidx.compose.ui.semantics.contentDescription
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.drdisagree.teledrive.core.documents.Ink
import com.drdisagree.teledrive.presentation.automation.CheckRow
import com.drdisagree.teledrive.presentation.tools.ToolDialog
import com.drdisagree.teledrive.resources.Res
import com.drdisagree.teledrive.resources.common_done
import com.drdisagree.teledrive.resources.sign_black
import com.drdisagree.teledrive.resources.sign_blue
import com.drdisagree.teledrive.resources.sign_clear
import com.drdisagree.teledrive.resources.sign_draw
import com.drdisagree.teledrive.resources.sign_keep
import com.drdisagree.teledrive.resources.sign_pad
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun SignaturePad(hasOld: Boolean, onDone: (Ink, keep: Boolean) -> Unit, onDismiss: () -> Unit) {
    var strokes by remember { mutableStateOf(emptyList<List<Ink.Point>>()) }
    var blue by rememberSaveable { mutableStateOf(false) }
    var keep by rememberSaveable { mutableStateOf(hasOld) }
    val ink = if (blue) Ink(strokes, red = 0.07f, green = 0.2f, blue = 0.62f) else Ink(strokes)
    val label = stringResource(Res.string.sign_pad)
    ToolDialog(
        title = stringResource(Res.string.sign_draw),
        confirmLabel = stringResource(Res.string.common_done),
        canConfirm = strokes.isNotEmpty(),
        onConfirm = { onDone(ink, keep) },
        onOutside = { },
        onDismiss = onDismiss
    ) {
        Canvas(
            Modifier
                .fillMaxWidth()
                .aspectRatio(1 / PAD_RATIO)
                .clip(MaterialTheme.shapes.large)
                .background(Color.White)
                .border(1.dp, MaterialTheme.colorScheme.outline, MaterialTheme.shapes.large)
                .semantics { contentDescription = label }
                .pointerInput(Unit) {
                    fun at(position: Offset) = Ink.Point(
                        (position.x / size.width).coerceIn(0f, 1f), (position.y / size.height).coerceIn(0f, 1f)
                    )
                    awaitEachGesture {
                        val down = awaitFirstDown()
                        down.consume()
                        strokes = strokes + listOf(listOf(at(down.position)))
                        drag(down.id) { change ->
                            change.consume()
                            // Points between two frames keep fast curves round.
                            val passed = change.historical.map { at(it.position) } + at(change.position)
                            strokes = strokes.dropLast(1) + listOf(strokes.last() + passed)
                        }
                    }
                }
        ) { drawInk(ink, Offset.Zero, size) }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            FilterChip(selected = !blue, onClick = { blue = false }, label = { Text(stringResource(Res.string.sign_black)) })
            FilterChip(selected = blue, onClick = { blue = true }, label = { Text(stringResource(Res.string.sign_blue)) })
            TextButton(onClick = { strokes = emptyList() }, enabled = strokes.isNotEmpty()) { Text(stringResource(Res.string.sign_clear)) }
        }
        CheckRow(stringResource(Res.string.sign_keep), keep) { keep = it }
    }
}
