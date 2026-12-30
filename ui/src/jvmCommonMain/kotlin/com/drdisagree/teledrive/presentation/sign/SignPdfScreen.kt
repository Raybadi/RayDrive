package com.drdisagree.teledrive.presentation.sign

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.drdisagree.teledrive.core.documents.Ink
import com.drdisagree.teledrive.core.documents.PdfTools
import com.drdisagree.teledrive.presentation.common.resolve
import com.drdisagree.teledrive.presentation.components.EmptyState
import com.drdisagree.teledrive.presentation.components.LoadingState
import com.drdisagree.teledrive.presentation.components.glass.GlassScaffold
import com.drdisagree.teledrive.presentation.components.glass.GlassToolbarTitle
import com.drdisagree.teledrive.presentation.components.liftedTopAppBarColors
import com.drdisagree.teledrive.presentation.playlist.BackButton
import com.drdisagree.teledrive.presentation.tools.PaperViewModel
import com.drdisagree.teledrive.resources.Res
import com.drdisagree.teledrive.resources.common_save
import com.drdisagree.teledrive.resources.sign_draw
import com.drdisagree.teledrive.resources.sign_draw_again
import com.drdisagree.teledrive.resources.sign_failed
import com.drdisagree.teledrive.resources.sign_hint
import com.drdisagree.teledrive.resources.sign_name
import com.drdisagree.teledrive.resources.sign_page
import com.drdisagree.teledrive.resources.sign_page_after
import com.drdisagree.teledrive.resources.sign_page_before
import com.drdisagree.teledrive.resources.sign_size
import com.drdisagree.teledrive.resources.sign_title
import io.github.yuroyami.kitepdf.PdfDocument
import io.github.yuroyami.kitepdf.compose.rememberKitePageRasterizer
import kotlin.math.roundToInt
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel

/** Draw a signature, drag it where it belongs, and save a signed copy. */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun SignPdfScreen(
    onBack: () -> Unit,
    viewModel: SignPdfViewModel = koinViewModel(),
    paper: PaperViewModel = koinViewModel()
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val saving by paper.state.collectAsStateWithLifecycle()
    var ink by remember { mutableStateOf<Ink?>(null) }
    var drawing by rememberSaveable { mutableStateOf(false) }
    var page by rememberSaveable { mutableIntStateOf(0) }
    var center by remember { mutableStateOf(Offset(0.68f, 0.8f)) }
    var width by rememberSaveable { mutableFloatStateOf(0.34f) }
    val document = state.document
    val file = state.file
    val place = document?.pages?.getOrNull(page)?.let { placeOn(page, (it.displayWidth / it.displayHeight).toFloat(), center, width) }
    val copyName = file?.name?.substringBeforeLast('.')?.let { stringResource(Res.string.sign_name, it) }.orEmpty()
    LaunchedEffect(Unit) { paper.reset() }
    LaunchedEffect(document) {
        if (document != null && ink == null) {
            ink = viewModel.keptInk()
            drawing = ink == null
        }
    }
    LaunchedEffect(saving.done) { if (saving.done) onBack() }
    if (drawing) SignaturePad(
        hasOld = ink != null,
        onDone = { drawn, keep ->
            ink = drawn
            viewModel.keep(drawn.takeIf { keep })
            drawing = false
        },
        onDismiss = { drawing = false }
    )

    GlassScaffold(
        topBar = {
            TopAppBar(
                colors = liftedTopAppBarColors(false),
                title = { GlassToolbarTitle { Text(stringResource(Res.string.sign_title)) } },
                navigationIcon = { BackButton(onBack) },
                actions = {
                    TextButton(
                        enabled = ink != null && document != null && !saving.busy,
                        onClick = {
                            val drawn = ink ?: return@TextButton
                            if (file != null && place != null) paper.sign(file, drawn, place, copyName)
                        }
                    ) { Text(stringResource(Res.string.common_save)) }
                }
            )
        }
    ) { padding ->
        when {
            state.failed -> EmptyState(
                icon = Icons.Filled.PictureAsPdf,
                title = stringResource(Res.string.sign_title),
                description = stringResource(Res.string.sign_failed),
                modifier = Modifier.padding(padding)
            )
            document == null || place == null || saving.busy -> LoadingState(Modifier.padding(padding))
            else -> Column(Modifier.fillMaxSize().padding(padding)) {
                saving.problem?.let {
                    Text(it.resolve(), Modifier.padding(16.dp), color = MaterialTheme.colorScheme.error)
                }
                SignedPage(
                    document, ink, place, Modifier.weight(1f).fillMaxWidth().padding(16.dp),
                    onMove = { center = it }
                )
                Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 16.dp, vertical = 8.dp)) {
                    if (document.pageCount > 1) Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        val before = stringResource(Res.string.sign_page_before)
                        val after = stringResource(Res.string.sign_page_after)
                        IconButton(onClick = { page-- }, enabled = page > 0) {
                            Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = before)
                        }
                        Text(
                            stringResource(Res.string.sign_page, page + 1, document.pageCount),
                            Modifier.weight(1f),
                            textAlign = TextAlign.Center
                        )
                        IconButton(onClick = { page++ }, enabled = page < document.pageCount - 1) {
                            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = after)
                        }
                    }
                    if (ink != null) {
                        val size = stringResource(Res.string.sign_size)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(size, style = MaterialTheme.typography.labelLarge)
                            Slider(
                                value = width,
                                onValueChange = { width = it },
                                valueRange = 0.12f..0.8f,
                                modifier = Modifier.weight(1f).padding(start = 12.dp).semantics { contentDescription = size }
                            )
                        }
                        Text(
                            stringResource(Res.string.sign_hint),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    TextButton(onClick = { drawing = true }, Modifier.align(Alignment.CenterHorizontally)) {
                        Text(stringResource(if (ink == null) Res.string.sign_draw else Res.string.sign_draw_again))
                    }
                }
            }
        }
    }
}

@Composable
private fun SignedPage(
    document: PdfDocument,
    ink: Ink?,
    place: PdfTools.Place,
    modifier: Modifier,
    onMove: (Offset) -> Unit
) {
    val rasterizer = rememberKitePageRasterizer()
    val index = place.page
    val page = document.pages[index]
    val ratio = (page.displayWidth / page.displayHeight).toFloat()
    val image by produceState<ImageBitmap?>(null, document, index) {
        value = null
        value = rasterizer.rasterizeOffMain(
            page, widthPx = RENDER_WIDTH, heightPx = (RENDER_WIDTH / ratio).roundToInt(), background = Color.White, hairlineWidthPx = 1f
        )
    }
    val at by rememberUpdatedState(Offset(place.left + place.width / 2, place.top + place.height / 2))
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
                .pointerInput(index) {
                    detectDragGestures { change, drag ->
                        change.consume()
                        onMove(Offset(at.x + drag.x / size.width, at.y + drag.y / size.height))
                    }
                }
                .pointerInput(index) {
                    detectTapGestures { tap -> onMove(Offset(tap.x / size.width, tap.y / size.height)) }
                }
        ) {
            drawImage(shown, dstSize = IntSize(size.width.roundToInt(), size.height.roundToInt()), filterQuality = FilterQuality.High)
            if (ink != null) {
                val box = Size(place.width * size.width, place.height * size.height)
                val corner = Offset(place.left * size.width, place.top * size.height)
                drawInk(ink, corner, box)
                drawRect(
                    Color(0xFF3D6BFF), corner, box,
                    style = Stroke(1.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 4.dp.toPx())))
                )
            }
        }
    }
}

/** Where a signature of this [width] around [center] goes, kept whole on a page that is [ratio] times as wide as high. */
internal fun placeOn(page: Int, ratio: Float, center: Offset, width: Float): PdfTools.Place {
    val height = (width * PAD_RATIO * ratio).coerceAtMost(1f)
    return PdfTools.Place(
        page,
        left = (center.x - width / 2).coerceIn(0f, 1f - width),
        top = (center.y - height / 2).coerceIn(0f, 1f - height),
        width = width,
        height = height
    )
}

internal fun DrawScope.drawInk(ink: Ink, corner: Offset, box: Size) {
    val color = Color(ink.red, ink.green, ink.blue)
    val line = ink.width * box.width
    ink.strokes.forEach { stroke ->
        val points = stroke.map { Offset(corner.x + it.x * box.width, corner.y + it.y * box.height) }
        when (points.size) {
            0 -> Unit
            1 -> drawCircle(color, line / 2, points.single())
            else -> drawPath(
                Path().apply {
                    moveTo(points.first().x, points.first().y)
                    points.drop(1).forEach { lineTo(it.x, it.y) }
                },
                color, style = Stroke(line, cap = StrokeCap.Round, join = StrokeJoin.Round)
            )
        }
    }
}

/** The pad is twice as wide as it is high, and so is the place of the signature on the page. */
internal const val PAD_RATIO = 0.5f
private const val RENDER_WIDTH = 1_400
