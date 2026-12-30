package com.drdisagree.teledrive.presentation.photoedit

import androidx.compose.material.icons.filled.Map
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import kotlin.math.roundToInt

/** Draws [image] with its marks over [area]; what is cropped away is up to the caller. */
internal fun DrawScope.drawEdited(image: ImageBitmap, edit: PhotoEdit, area: Rect, blurs: Map<PhotoEdit.Mark.Cover, ImageBitmap>) {
    drawTurned(image, edit.turns, area)
    clipRect(area.left, area.top, area.right, area.bottom) {
        edit.marks.forEach { mark ->
            when (mark) {
                is PhotoEdit.Mark.Stroke -> drawStroke(mark, area)
                is PhotoEdit.Mark.Cover -> {
                    val place = mark.area.within(area)
                    val blocks = blurs[mark]
                    if (mark.blur && blocks != null) {
                        drawImage(
                            blocks,
                            dstOffset = IntOffset(place.left.roundToInt(), place.top.roundToInt()),
                            dstSize = IntSize(place.width.roundToInt().coerceAtLeast(1), place.height.roundToInt().coerceAtLeast(1)),
                            filterQuality = FilterQuality.None
                        )
                    } else {
                        drawRect(Color.Black, place.topLeft, place.size)
                    }
                }
            }
        }
    }
}

private fun DrawScope.drawStroke(mark: PhotoEdit.Mark.Stroke, area: Rect) {
    val width = mark.width * minOf(area.width, area.height)
    val points = mark.points.map { Offset(area.left + it.x * area.width, area.top + it.y * area.height) }
    if (points.size == 1) {
        drawCircle(mark.color, width / 2, points.single())
        return
    }
    val path = Path().apply {
        moveTo(points.first().x, points.first().y)
        points.drop(1).forEach { lineTo(it.x, it.y) }
    }
    drawPath(path, mark.color, style = Stroke(width, cap = StrokeCap.Round, join = StrokeJoin.Round))
}

private fun DrawScope.drawTurned(image: ImageBitmap, turns: Int, area: Rect) {
    val sideways = turns % 2 == 1
    val width = if (sideways) area.height else area.width
    val height = if (sideways) area.width else area.height
    withTransform({
        rotate(turns * 90f, area.center)
        translate(area.center.x - width / 2, area.center.y - height / 2)
    }) {
        drawImage(
            image,
            dstSize = IntSize(width.roundToInt(), height.roundToInt()),
            filterQuality = FilterQuality.Medium
        )
    }
}

internal fun Rect.within(area: Rect) = Rect(
    area.left + left * area.width,
    area.top + top * area.height,
    area.left + right * area.width,
    area.top + bottom * area.height
)

internal fun ImageBitmap.turnedSize(turns: Int): Size =
    if (turns % 2 == 1) Size(height.toFloat(), width.toFloat()) else Size(width.toFloat(), height.toFloat())

/** The covered part shrunk to a few blocks; what was there cannot be put back together from it. */
internal fun blocksOf(image: ImageBitmap, turns: Int, area: Rect): ImageBitmap {
    val whole = image.turnedSize(turns)
    val block = maxOf(minOf(whole.width, whole.height) / BLOCKS_ACROSS_PHOTO, maxOf(area.width * whole.width, area.height * whole.height) / MAX_BLOCKS)
    val columns = (area.width * whole.width / block).roundToInt().coerceAtLeast(1)
    val rows = (area.height * whole.height / block).roundToInt().coerceAtLeast(1)
    // Halving again and again averages every pixel, where one big step would only pick a few.
    var width = columns
    var height = rows
    while (width < area.width * whole.width / 2 && width < MAX_STEP) {
        width *= 2
        height *= 2
    }
    var current = paint(width, height) {
        val scale = Size(size.width / area.width, size.height / area.height)
        val full = Rect(Offset(-area.left * scale.width, -area.top * scale.height), scale)
        drawTurned(image, turns, full)
    }
    while (width > columns) {
        width /= 2
        height /= 2
        val larger = current
        current = paint(width, height) {
            drawImage(larger, dstSize = IntSize(size.width.toInt(), size.height.toInt()), filterQuality = FilterQuality.Low)
        }
    }
    return current
}

internal fun render(image: ImageBitmap, edit: PhotoEdit): ImageBitmap {
    val whole = image.turnedSize(edit.turns)
    val left = (edit.crop.left * whole.width).roundToInt()
    val top = (edit.crop.top * whole.height).roundToInt()
    val width = (edit.crop.width * whole.width).roundToInt().coerceAtLeast(1)
    val height = (edit.crop.height * whole.height).roundToInt().coerceAtLeast(1)
    val blurs = edit.marks.filterIsInstance<PhotoEdit.Mark.Cover>().filter { it.blur }
        .associateWith { blocksOf(image, edit.turns, it.area) }
    return paint(width, height) {
        drawEdited(image, edit, Rect(Offset(-left.toFloat(), -top.toFloat()), whole), blurs)
    }
}

private fun paint(width: Int, height: Int, draw: DrawScope.() -> Unit): ImageBitmap {
    val bitmap = ImageBitmap(width, height)
    CanvasDrawScope().draw(
        Density(1f), LayoutDirection.Ltr, Canvas(bitmap), Size(width.toFloat(), height.toFloat()), draw
    )
    return bitmap
}

private const val BLOCKS_ACROSS_PHOTO = 40f
private const val MAX_BLOCKS = 14f
private const val MAX_STEP = 2_048
