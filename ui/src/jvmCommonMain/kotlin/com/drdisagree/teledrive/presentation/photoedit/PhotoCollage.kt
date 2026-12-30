package com.drdisagree.teledrive.presentation.photoedit

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import kotlin.math.ceil
import kotlin.math.roundToInt
import kotlin.math.sqrt

/** How the photos of a collage share the page. */
enum class CollageStyle {
    /** All about the same size. */
    GRID,

    /** The first one large, the others beside it. */
    LEAD,

    /** Each one in its own shape, in rows. */
    ROWS
}

enum class CollageShape(val ratio: Float) { SQUARE(1f), PORTRAIT(4f / 5f), LANDSCAPE(16f / 9f) }

/** Where each photo goes, in parts of the page. [ratios] are width by height of the photos. */
internal fun collageSpots(ratios: List<Float>, style: CollageStyle, page: Float): List<Rect> {
    if (ratios.isEmpty()) return emptyList()
    if (ratios.size == 1) return listOf(Rect(0f, 0f, 1f, 1f))
    return when (style) {
        CollageStyle.GRID -> grid(ratios.size, Rect(0f, 0f, 1f, 1f), page)
        CollageStyle.LEAD -> {
            val beside = page >= 1f
            val share = if (ratios.size <= 3) 0.6f else 0.66f
            val lead = if (beside) Rect(0f, 0f, share, 1f) else Rect(0f, 0f, 1f, share)
            val rest = if (beside) Rect(share, 0f, 1f, 1f) else Rect(0f, share, 1f, 1f)
            listOf(lead) + strip(ratios.size - 1, rest, downwards = beside)
        }
        CollageStyle.ROWS -> rows(ratios, page)
    }
}

private fun grid(count: Int, area: Rect, page: Float): List<Rect> {
    val columns = ceil(sqrt(count * page)).toInt().coerceIn(1, count)
    val lines = ceil(count / columns.toFloat()).toInt()
    return (0 until count).map { index ->
        val line = index / columns
        // The last row stretches so no gap is left.
        val inLine = if (line == lines - 1) count - line * columns else columns
        cell(area, index - line * columns, inLine, line, lines)
    }
}

private fun strip(count: Int, area: Rect, downwards: Boolean): List<Rect> {
    val lanes = if (count > 4) 2 else 1
    val perLane = ceil(count / lanes.toFloat()).toInt()
    return (0 until count).map { index ->
        val lane = index / perLane
        val here = if (lane == lanes - 1) count - lane * perLane else perLane
        val along = index - lane * perLane
        if (downwards) cell(area, lane, lanes, along, here) else cell(area, along, here, lane, lanes)
    }
}

private fun cell(area: Rect, column: Int, columns: Int, line: Int, lines: Int) = Rect(
    area.left + area.width * column / columns, area.top + area.height * line / lines,
    area.left + area.width * (column + 1) / columns, area.top + area.height * (line + 1) / lines
)

/** Rows as high as their photos want, then all of them stretched to fill the page. */
private fun rows(ratios: List<Float>, page: Float): List<Rect> {
    val lines = sqrt(ratios.sum() / page).roundToInt().coerceIn(1, ratios.size)
    val target = ratios.sum() / lines
    val split = mutableListOf<MutableList<Float>>(mutableListOf())
    ratios.forEachIndexed { index, ratio ->
        val left = lines - split.size
        val mustBreak = ratios.size - index <= left
        if (split.last().isNotEmpty() && left > 0 && (mustBreak || split.last().sum() + ratio / 2 > target)) split += mutableListOf<Float>()
        split.last() += ratio
    }
    val heights = split.map { 1f / it.sum() }
    val spots = mutableListOf<Rect>()
    var top = 0f
    split.forEachIndexed { line, photos ->
        val height = heights[line] / heights.sum()
        var left = 0f
        photos.forEach { ratio ->
            val width = ratio / photos.sum()
            spots += Rect(left, top, left + width, top + height)
            left += width
        }
        top += height
    }
    return spots
}

/** Fills each spot with the middle of its photo. */
internal fun DrawScope.drawCollage(photos: List<ImageBitmap>, style: CollageStyle, gap: Float, corner: Float, paper: Color) {
    drawRect(paper)
    val space = minOf(size.width, size.height) * gap
    val area = Size(size.width - space, size.height - space)
    collageSpots(photos.map { it.width / it.height.toFloat() }, style, size.width / size.height).forEachIndexed { index, spot ->
        val photo = photos[index]
        val at = Rect(
            space + spot.left * area.width, space + spot.top * area.height, spot.right * area.width, spot.bottom * area.height
        )
        if (at.width <= 1f || at.height <= 1f) return@forEachIndexed
        val scale = maxOf(at.width / photo.width, at.height / photo.height)
        val seen = IntSize((at.width / scale).roundToInt().coerceIn(1, photo.width), (at.height / scale).roundToInt().coerceIn(1, photo.height))
        val round = CornerRadius(minOf(size.width, size.height) * corner)
        clipPath(Path().apply { addRoundRect(RoundRect(at, round)) }) {
            drawImage(
                photo,
                srcOffset = IntOffset((photo.width - seen.width) / 2, (photo.height - seen.height) / 2), srcSize = seen,
                dstOffset = IntOffset(at.left.roundToInt(), at.top.roundToInt()),
                dstSize = IntSize(at.width.roundToInt(), at.height.roundToInt()),
                filterQuality = FilterQuality.High
            )
        }
    }
}

internal fun collage(photos: List<ImageBitmap>, style: CollageStyle, shape: CollageShape, gap: Float, corner: Float, paper: Color): ImageBitmap {
    val width = if (shape.ratio >= 1f) LONG_SIDE else (LONG_SIDE * shape.ratio).roundToInt()
    val height = if (shape.ratio >= 1f) (LONG_SIDE / shape.ratio).roundToInt() else LONG_SIDE
    val bitmap = ImageBitmap(width, height)
    CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, Canvas(bitmap), Size(width.toFloat(), height.toFloat())) {
        drawCollage(photos, style, gap, corner, paper)
    }
    return bitmap
}

internal const val MAX_COLLAGE = 9
private const val LONG_SIDE = 2_700
