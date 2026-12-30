package com.drdisagree.teledrive.presentation.sign

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.drdisagree.teledrive.core.documents.PageBox
import com.drdisagree.teledrive.core.documents.PageWords
import com.drdisagree.teledrive.core.documents.PdfMark
import com.drdisagree.teledrive.presentation.common.resolve
import com.drdisagree.teledrive.presentation.components.ConfirmDialog
import com.drdisagree.teledrive.presentation.components.EmptyState
import com.drdisagree.teledrive.presentation.components.IconTooltip
import com.drdisagree.teledrive.presentation.components.LoadingState
import com.drdisagree.teledrive.presentation.components.glass.GlassScaffold
import com.drdisagree.teledrive.presentation.components.glass.GlassToolbarItem
import com.drdisagree.teledrive.presentation.components.glass.GlassToolbarTitle
import com.drdisagree.teledrive.presentation.components.liftedTopAppBarColors
import com.drdisagree.teledrive.presentation.playlist.BackButton
import com.drdisagree.teledrive.presentation.tools.PaperViewModel
import com.drdisagree.teledrive.presentation.tools.ToolDialog
import com.drdisagree.teledrive.resources.Res
import com.drdisagree.teledrive.resources.common_save
import com.drdisagree.teledrive.resources.mark_blue
import com.drdisagree.teledrive.resources.mark_green
import com.drdisagree.teledrive.resources.mark_hint
import com.drdisagree.teledrive.resources.mark_hint_scan
import com.drdisagree.teledrive.resources.mark_name
import com.drdisagree.teledrive.resources.mark_note
import com.drdisagree.teledrive.resources.mark_note_label
import com.drdisagree.teledrive.resources.mark_pink
import com.drdisagree.teledrive.resources.mark_remove
import com.drdisagree.teledrive.resources.mark_remove_action
import com.drdisagree.teledrive.resources.mark_remove_message
import com.drdisagree.teledrive.resources.mark_title
import com.drdisagree.teledrive.resources.mark_undo
import com.drdisagree.teledrive.resources.mark_yellow
import com.drdisagree.teledrive.resources.sign_failed
import com.drdisagree.teledrive.resources.sign_page
import com.drdisagree.teledrive.resources.sign_page_after
import com.drdisagree.teledrive.resources.sign_page_before
import io.github.yuroyami.kitepdf.PdfDocument
import io.github.yuroyami.kitepdf.compose.rememberKitePageRasterizer
import kotlin.math.roundToInt
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel

/** Drag over words to color them, tap an empty place to pin a note, and save a marked copy. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MarkPdfScreen(
    onBack: () -> Unit,
    viewModel: MarkPdfViewModel = koinViewModel(),
    paper: PaperViewModel = koinViewModel()
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val marks by viewModel.marks.collectAsStateWithLifecycle()
    val saving by paper.state.collectAsStateWithLifecycle()
    var page by rememberSaveable { mutableIntStateOf(0) }
    var color by rememberSaveable { mutableIntStateOf(COLORS.first()) }
    var noting by remember { mutableStateOf<Offset?>(null) }
    var reading by remember { mutableStateOf<PdfMark?>(null) }
    val document = state.document
    val file = state.file
    val copyName = file?.name?.substringBeforeLast('.')?.let { stringResource(Res.string.mark_name, it) }.orEmpty()
    LaunchedEffect(Unit) { paper.reset() }
    LaunchedEffect(saving.done) { if (saving.done) onBack() }

    noting?.let { at ->
        NoteDialog("", onSave = { viewModel.add(PdfMark.Note(page, at.x, at.y, it)) }, onRemove = null, onDismiss = { noting = null })
    }
    reading?.let { mark ->
        when (mark) {
            is PdfMark.Note -> NoteDialog(
                mark.text, onSave = { viewModel.replace(mark, mark.copy(text = it)) }, onRemove = { viewModel.replace(mark, null) },
                onDismiss = { reading = null }
            )
            is PdfMark.Highlight -> ConfirmDialog(
                title = stringResource(Res.string.mark_remove),
                message = mark.words.take(MAX_SHOWN).ifEmpty { stringResource(Res.string.mark_remove_message) },
                confirmLabel = stringResource(Res.string.mark_remove_action),
                onConfirm = {
                    viewModel.replace(mark, null)
                    reading = null
                },
                onDismiss = { reading = null }
            )
        }
    }
    GlassScaffold(
        topBar = {
            TopAppBar(
                colors = liftedTopAppBarColors(false),
                title = { GlassToolbarTitle { Text(stringResource(Res.string.mark_title)) } },
                navigationIcon = { BackButton(onBack) },
                actions = {
                    GlassToolbarItem {
                        IconTooltip(label = stringResource(Res.string.mark_undo)) {
                            IconButton(onClick = viewModel::undo, enabled = marks.isNotEmpty() && !saving.busy) {
                                Icon(Icons.AutoMirrored.Filled.Undo, contentDescription = stringResource(Res.string.mark_undo))
                            }
                        }
                    }
                    GlassToolbarItem {
                        TextButton(
                            enabled = marks.isNotEmpty() && file != null && !saving.busy,
                            onClick = { file?.let { paper.mark(it, marks, copyName) } }
                        ) { Text(stringResource(Res.string.common_save)) }
                    }
                }
            )
        }
    ) { padding ->
        when {
            state.failed -> EmptyState(
                icon = Icons.Filled.PictureAsPdf,
                title = stringResource(Res.string.mark_title),
                description = stringResource(Res.string.sign_failed),
                modifier = Modifier.padding(padding)
            )
            document == null || saving.busy -> LoadingState(Modifier.padding(padding))
            else -> Column(Modifier.fillMaxSize().padding(padding)) {
                saving.problem?.let { Text(it.resolve(), Modifier.padding(16.dp), color = MaterialTheme.colorScheme.error) }
                val words by produceState<PageWords?>(null, document, page) {
                    value = null
                    value = viewModel.wordsOf(page)
                }
                MarkedPage(
                    document, page, marks.filter { it.page == page }, words, color,
                    onHighlight = viewModel::add, onNote = { noting = it }, onOpen = { reading = it },
                    modifier = Modifier.weight(1f).fillMaxWidth().padding(16.dp)
                )
                Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 16.dp, vertical = 8.dp)) {
                    PageSwitch(page, document.pageCount) { page = it }
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.align(Alignment.CenterHorizontally)) {
                        COLORS.forEachIndexed { index, rgb ->
                            val name = stringResource(COLOR_NAMES[index])
                            Box(
                                Modifier
                                    .size(40.dp)
                                    .clip(CircleShape)
                                    .background(Color(0xFF000000 or rgb.toLong()))
                                    .border(if (color == rgb) 3.dp else 1.dp, if (color == rgb) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant, CircleShape)
                                    .selectable(color == rgb, role = Role.RadioButton) { color = rgb }
                                    .semantics { contentDescription = name }
                            )
                        }
                    }
                    Text(
                        stringResource(if (words?.all?.isEmpty() == true) Res.string.mark_hint_scan else Res.string.mark_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 8.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun NoteDialog(text: String, onSave: (String) -> Unit, onRemove: (() -> Unit)?, onDismiss: () -> Unit) {
    var value by remember { mutableStateOf(text) }
    ToolDialog(
        title = stringResource(Res.string.mark_note),
        confirmLabel = stringResource(Res.string.common_save),
        canConfirm = value.isNotBlank(),
        onConfirm = {
            onSave(value.trim())
            onDismiss()
        },
        onDismiss = onDismiss
    ) {
        OutlinedTextField(value, { value = it.take(MAX_NOTE) }, label = { Text(stringResource(Res.string.mark_note_label)) }, maxLines = 6, modifier = Modifier.fillMaxWidth())
        if (onRemove != null) TextButton(onClick = {
            onRemove()
            onDismiss()
        }) { Text(stringResource(Res.string.mark_remove_action)) }
    }
}

@Composable
internal fun PageSwitch(page: Int, count: Int, onGo: (Int) -> Unit) {
    if (count > 1) Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        val before = stringResource(Res.string.sign_page_before)
        val after = stringResource(Res.string.sign_page_after)
        IconButton(onClick = { onGo(page - 1) }, enabled = page > 0) {
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = before)
        }
        Text(stringResource(Res.string.sign_page, page + 1, count), Modifier.weight(1f), textAlign = TextAlign.Center)
        IconButton(onClick = { onGo(page + 1) }, enabled = page < count - 1) {
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = after)
        }
    }
}

@Composable
private fun MarkedPage(
    document: PdfDocument,
    index: Int,
    marks: List<PdfMark>,
    words: PageWords?,
    rgb: Int,
    onHighlight: (PdfMark) -> Unit,
    onNote: (Offset) -> Unit,
    onOpen: (PdfMark) -> Unit,
    modifier: Modifier
) {
    val rasterizer = rememberKitePageRasterizer()
    val page = document.pages[index]
    val ratio = (page.displayWidth / page.displayHeight).toFloat()
    val image by produceState<ImageBitmap?>(null, document, index) {
        value = null
        value = rasterizer.rasterizeOffMain(
            page, widthPx = RENDER_WIDTH, heightPx = (RENDER_WIDTH / ratio).roundToInt(), background = Color.White, hairlineWidthPx = 1f
        )
    }
    var drag by remember(index) { mutableStateOf<Pair<Offset, Offset>?>(null) }
    val shownMarks by rememberUpdatedState(marks)
    val color by rememberUpdatedState(rgb)
    fun picked(start: Offset, end: Offset): PdfMark.Highlight? {
        val text = words?.between(start.x, start.y, end.x, end.y)
        if (text != null) return PdfMark.Highlight(index, text.first, color, text.second)
        // On a scan there are no words, so the box that was drawn is colored.
        val box = PageBox(minOf(start.x, end.x), minOf(start.y, end.y), maxOf(start.x, end.x), maxOf(start.y, end.y))
        return PdfMark.Highlight(index, listOf(box), color).takeIf { box.right - box.left > 0.01f && box.bottom - box.top > 0.005f }
    }
    Box(modifier, contentAlignment = Alignment.Center) {
        val shown = image
        if (shown == null) {
            CircularProgressIndicator()
            return@Box
        }
        val label = stringResource(Res.string.sign_page, index + 1, document.pageCount)
        Canvas(
            Modifier
                .aspectRatio(ratio)
                .semantics { contentDescription = label }
                .pointerInput(index, words) {
                    detectDragGestures(
                        onDragStart = { drag = it.within(size) to it.within(size) },
                        onDragCancel = { drag = null },
                        onDragEnd = {
                            drag?.let { (start, end) -> picked(start, end) }?.let(onHighlight)
                            drag = null
                        }
                    ) { change, _ ->
                        change.consume()
                        drag = drag?.copy(second = change.position.within(size))
                    }
                }
                .pointerInput(index) {
                    detectTapGestures { tap ->
                        val at = tap.within(size)
                        val hit = shownMarks.lastOrNull { mark ->
                            when (mark) {
                                is PdfMark.Note -> (Offset(mark.x, mark.y) - at).getDistance() < 0.035f
                                is PdfMark.Highlight -> mark.boxes.any { it.distanceTo(at.x, at.y) == 0f }
                            }
                        }
                        if (hit != null) onOpen(hit) else onNote(at)
                    }
                }
        ) {
            drawImage(shown, dstSize = IntSize(size.width.roundToInt(), size.height.roundToInt()), filterQuality = FilterQuality.High)
            val underWay = drag?.let { (start, end) -> picked(start, end) }
            (marks + listOfNotNull(underWay)).forEach { mark ->
                when (mark) {
                    is PdfMark.Highlight -> mark.boxes.forEach { box ->
                        drawRect(
                            Color(0xFF000000 or mark.rgb.toLong()), Offset(box.left * size.width, box.top * size.height),
                            Size((box.right - box.left) * size.width, (box.bottom - box.top) * size.height), blendMode = BlendMode.Multiply
                        )
                    }
                    is PdfMark.Note -> {
                        val at = Offset(mark.x * size.width, mark.y * size.height)
                        drawCircle(Color.White, 13.dp.toPx(), at)
                        drawCircle(Color(0xFF3D6BFF), 11.dp.toPx(), at)
                        repeat(3) { line ->
                            val y = at.y + (line - 1) * 4.dp.toPx()
                            drawLine(Color.White, Offset(at.x - 5.dp.toPx(), y), Offset(at.x + (if (line == 2) 1 else 5).dp.toPx(), y), 1.6.dp.toPx())
                        }
                    }
                }
            }
        }
    }
}

private fun Offset.within(size: IntSize) = Offset((x / size.width).coerceIn(0f, 1f), (y / size.height).coerceIn(0f, 1f))

private val COLORS = listOf(0xFFE066, 0xA8E6A1, 0xFFB3C7, 0xA5D8FF)
private val COLOR_NAMES = listOf(Res.string.mark_yellow, Res.string.mark_green, Res.string.mark_pink, Res.string.mark_blue)
private const val RENDER_WIDTH = 1_400
private const val MAX_NOTE = 2_000
private const val MAX_SHOWN = 200
