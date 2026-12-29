package com.drdisagree.teledrive.presentation.photoedit

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.RotateRight
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.BlurOn
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Crop
import androidx.compose.material.icons.filled.Draw
import androidx.compose.material.icons.filled.Rectangle
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.drdisagree.teledrive.presentation.components.glass.GlassAlertDialog
import com.drdisagree.teledrive.resources.Res
import com.drdisagree.teledrive.resources.common_cancel
import com.drdisagree.teledrive.resources.common_save
import com.drdisagree.teledrive.resources.edit_blur
import com.drdisagree.teledrive.resources.edit_copy_name
import com.drdisagree.teledrive.resources.edit_cover
import com.drdisagree.teledrive.resources.edit_cover_hint
import com.drdisagree.teledrive.resources.edit_crop
import com.drdisagree.teledrive.resources.edit_draw
import com.drdisagree.teledrive.resources.edit_failed
import com.drdisagree.teledrive.resources.edit_photo
import com.drdisagree.teledrive.resources.edit_save_copy
import com.drdisagree.teledrive.resources.edit_save_copy_text
import com.drdisagree.teledrive.resources.edit_save_replace
import com.drdisagree.teledrive.resources.edit_save_replace_no
import com.drdisagree.teledrive.resources.edit_save_replace_text
import com.drdisagree.teledrive.resources.edit_save_title
import com.drdisagree.teledrive.resources.edit_turn
import com.drdisagree.teledrive.resources.edit_undo
import kotlinx.coroutines.flow.mapNotNull
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel

private enum class Tool(val label: StringResource, val icon: ImageVector) {
    CROP(Res.string.edit_crop, Icons.Filled.Crop),
    DRAW(Res.string.edit_draw, Icons.Filled.Draw),
    COVER(Res.string.edit_cover, Icons.Filled.Rectangle),
    BLUR(Res.string.edit_blur, Icons.Filled.BlurOn)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PhotoEditorScreen(onBack: () -> Unit, viewModel: PhotoEditorViewModel = koinViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val edits by viewModel.edits.collectAsStateWithLifecycle()
    val edit = edits.last()
    var tool by rememberSaveable { mutableStateOf(Tool.CROP) }
    var color by remember { mutableStateOf(INKS.first()) }
    var saving by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(state.done) { if (state.done) onBack() }

    Scaffold(
        containerColor = Color.Black,
        contentColor = Color.White,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = Color.Black,
                    titleContentColor = Color.White,
                    navigationIconContentColor = Color.White,
                    actionIconContentColor = Color.White
                ),
                title = { Text(stringResource(Res.string.edit_photo)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.Filled.Close, contentDescription = stringResource(Res.string.common_cancel))
                    }
                },
                actions = {
                    IconButton(onClick = viewModel::undo, enabled = edits.size > 1) {
                        Icon(Icons.AutoMirrored.Filled.Undo, contentDescription = stringResource(Res.string.edit_undo))
                    }
                    TextButton(onClick = { saving = true }, enabled = edit.changed && !state.saving) {
                        Text(stringResource(Res.string.common_save))
                    }
                }
            )
        },
        bottomBar = {
            Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                if (tool == Tool.DRAW) Inks(color, onPick = { color = it })
                if (tool == Tool.BLUR) {
                    Text(
                        stringResource(Res.string.edit_cover_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White.copy(alpha = 0.7f),
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Tool.entries.forEach { choice ->
                        ToolButton(choice.icon, choice.label, selected = tool == choice) { tool = choice }
                    }
                    ToolButton(Icons.AutoMirrored.Filled.RotateRight, Res.string.edit_turn, selected = false) {
                        viewModel.apply(edit.turned())
                    }
                }
            }
        }
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
            val image = state.image
            when {
                state.failed -> Text(stringResource(Res.string.edit_failed), modifier = Modifier.padding(32.dp))
                image == null || state.saving -> CircularProgressIndicator(color = Color.White)
                else -> Editing(image, edit, tool, color, onEdit = viewModel::apply)
            }
        }
    }

    val file = state.file
    if (saving && file != null) {
        val copyName = stringResource(Res.string.edit_copy_name, file.name.substringBeforeLast('.'))
        GlassAlertDialog(
            onDismissRequest = { saving = false },
            title = { Text(stringResource(Res.string.edit_save_title)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SaveChoice(
                        Res.string.edit_save_replace,
                        if (state.canReplace) Res.string.edit_save_replace_text else Res.string.edit_save_replace_no,
                        enabled = state.canReplace
                    ) {
                        saving = false
                        viewModel.save(replace = true, copyName)
                    }
                    SaveChoice(Res.string.edit_save_copy, Res.string.edit_save_copy_text, enabled = true) {
                        saving = false
                        viewModel.save(replace = false, copyName)
                    }
                }
            },
            confirmButton = {},
            dismissButton = { TextButton(onClick = { saving = false }) { Text(stringResource(Res.string.common_cancel)) } }
        )
    }
}

@Composable
private fun SaveChoice(title: StringResource, text: StringResource, enabled: Boolean, onClick: () -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.large)
            .background(MaterialTheme.colorScheme.surfaceContainerHighest)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .alpha(if (enabled) 1f else 0.5f)
            .padding(16.dp)
    ) {
        Text(stringResource(title), style = MaterialTheme.typography.titleMedium)
        Text(stringResource(text), style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
private fun ToolButton(icon: ImageVector, label: StringResource, selected: Boolean, onClick: () -> Unit) {
    val tint = if (selected) MaterialTheme.colorScheme.primary else Color.White
    Column(
        modifier = Modifier
            .clip(MaterialTheme.shapes.large)
            .background(if (selected) Color.White.copy(alpha = 0.14f) else Color.Transparent)
            .selectable(selected = selected, role = Role.Button, onClick = onClick)
            .widthIn(min = 64.dp)
            .padding(horizontal = 6.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Icon(icon, contentDescription = null, tint = if (selected) Color.White else tint)
        Text(stringResource(label), style = MaterialTheme.typography.labelSmall, color = Color.White, maxLines = 1)
    }
}

@Composable
private fun Inks(selected: Color, onPick: (Color) -> Unit) {
    Row(Modifier.padding(bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        INKS.forEach { ink ->
            Box(
                Modifier
                    .size(34.dp)
                    .clip(CircleShape)
                    .background(ink)
                    .border(if (ink == selected) 3.dp else 1.dp, if (ink == selected) Color.White else Color.Gray, CircleShape)
                    .selectable(selected = ink == selected, role = Role.RadioButton) { onPick(ink) }
            )
        }
    }
}

/** The photo with what is being drawn right now; an edit is handed over once the finger lifts. */
@Composable
private fun Editing(image: ImageBitmap, edit: PhotoEdit, tool: Tool, color: Color, onEdit: (PhotoEdit) -> Unit) {
    var live by remember(edit) { mutableStateOf(edit) }
    val covers = live.marks.filterIsInstance<PhotoEdit.Mark.Cover>().filter { it.blur }
    val known = remember(image) { mutableStateMapOf<Pair<Int, Rect>, ImageBitmap>() }
    val blurs = covers.associateWith { cover ->
        // While it is being dragged out a plain box is enough.
        if (cover in edit.marks) known.getOrPut(edit.turns to cover.area) { blocksOf(image, edit.turns, cover.area) } else null
    }.mapNotNull { (cover, blocks) -> blocks?.let { cover to it } }.toMap()
    val handle = with(LocalDensity.current) { 28.dp.toPx() }

    BoxWithConstraints(Modifier.fillMaxSize().padding(12.dp)) {
        val whole = image.turnedSize(edit.turns)
        val room = Size(constraints.maxWidth.toFloat(), constraints.maxHeight.toFloat())
        val scale = minOf(room.width / whole.width, room.height / whole.height)
        val shown = Size(whole.width * scale, whole.height * scale)
        val area = Rect(Offset((room.width - shown.width) / 2, (room.height - shown.height) / 2), shown)
        fun onPhoto(at: Offset) = Offset(
            ((at.x - area.left) / area.width).coerceIn(0f, 1f),
            ((at.y - area.top) / area.height).coerceIn(0f, 1f)
        )
        Canvas(
            Modifier.fillMaxSize().pointerInput(edit, tool, color, area) {
                var grip = CropGrip.NONE
                var start = Offset.Zero
                detectDragGestures(
                    onDragStart = { at ->
                        start = onPhoto(at)
                        when (tool) {
                            Tool.CROP -> grip = CropGrip.at(at, edit.crop.within(area), handle)
                            Tool.DRAW -> live = edit.copy(marks = edit.marks + PhotoEdit.Mark.Stroke(listOf(start), color, INK_WIDTH))
                            else -> Unit
                        }
                    },
                    onDragEnd = { if (live.isWorthKeeping(edit)) onEdit(live) else live = edit },
                    onDragCancel = { live = edit }
                ) { change, drag ->
                    change.consume()
                    val at = onPhoto(change.position)
                    live = when (tool) {
                        Tool.CROP -> live.copy(crop = grip.moved(live.crop, Offset(drag.x / area.width, drag.y / area.height)))
                        Tool.DRAW -> {
                            val stroke = live.marks.last() as PhotoEdit.Mark.Stroke
                            live.copy(marks = live.marks.dropLast(1) + stroke.copy(points = stroke.points + at))
                        }

                        else -> edit.copy(
                            marks = edit.marks + PhotoEdit.Mark.Cover(
                                Rect(minOf(start.x, at.x), minOf(start.y, at.y), maxOf(start.x, at.x), maxOf(start.y, at.y)),
                                blur = tool == Tool.BLUR
                            )
                        )
                    }
                }
            }
        ) {
            drawEdited(image, live, area, blurs)
            drawCrop(live.crop.within(area), area, active = tool == Tool.CROP)
        }
    }
}

private fun PhotoEdit.isWorthKeeping(before: PhotoEdit): Boolean {
    val last = marks.lastOrNull().takeIf { marks.size > before.marks.size } as? PhotoEdit.Mark.Cover ?: return this != before
    return last.area.width > TOO_SMALL && last.area.height > TOO_SMALL
}

private fun DrawScope.drawCrop(crop: Rect, area: Rect, active: Boolean) {
    val dim = Color.Black.copy(alpha = if (active) 0.55f else 0.85f)
    drawRect(dim, area.topLeft, Size(area.width, crop.top - area.top))
    drawRect(dim, Offset(area.left, crop.bottom), Size(area.width, area.bottom - crop.bottom))
    drawRect(dim, Offset(area.left, crop.top), Size(crop.left - area.left, crop.height))
    drawRect(dim, Offset(crop.right, crop.top), Size(area.right - crop.right, crop.height))
    if (!active) return
    val line = 1.5.dp.toPx()
    drawRect(Color.White, crop.topLeft, crop.size, style = Stroke(line))
    val thirds = Color.White.copy(alpha = 0.35f)
    for (step in 1..2) {
        val x = crop.left + crop.width * step / 3
        val y = crop.top + crop.height * step / 3
        drawLine(thirds, Offset(x, crop.top), Offset(x, crop.bottom), line / 2)
        drawLine(thirds, Offset(crop.left, y), Offset(crop.right, y), line / 2)
    }
    listOf(crop.topLeft, crop.topRight, crop.bottomLeft, crop.bottomRight).forEach { drawCircle(Color.White, 7.dp.toPx(), it) }
}

private const val INK_WIDTH = 0.012f
private const val TOO_SMALL = 0.005f
private val INKS = listOf(
    Color(0xFFEF4444), Color(0xFFFACC15), Color(0xFF22C55E), Color(0xFF3B82F6), Color.White, Color.Black
)
