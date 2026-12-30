package com.drdisagree.teledrive.presentation.photoedit

import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.sp
import kotlin.math.atan2
import kotlin.math.hypot

enum class WatermarkPlace { ACROSS, CORNER }

/** White letters with a dark edge, readable on light and dark photos alike. */
internal fun watermarked(image: ImageBitmap, text: String, place: WatermarkPlace, measurer: TextMeasurer): ImageBitmap {
    val line = text.trim().replace(Regex("\\s+"), " ")
    val width = image.width.toFloat()
    val height = image.height.toFloat()
    val across = place == WatermarkPlace.ACROSS
    val room = if (across) hypot(width, height) * 0.62f else width * 0.42f
    val layout = fitted(measurer, line, room, highest = minOf(width, height) / if (across) 5f else 16f)
    val bitmap = ImageBitmap(image.width, image.height)
    CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, Canvas(bitmap), Size(width, height)) {
        drawImage(image)
        val size = Size(layout.size.width.toFloat(), layout.size.height.toFloat())
        if (across) {
            rotate(-Math.toDegrees(atan2(height, width).toDouble()).toFloat()) {
                drawMark(layout, Offset((width - size.width) / 2, (height - size.height) / 2), alpha = 0.34f)
            }
        } else {
            val margin = minOf(width, height) * 0.03f
            drawMark(layout, Offset(width - size.width - margin, height - size.height - margin), alpha = 0.82f)
        }
    }
    return bitmap
}

private fun DrawScope.drawMark(layout: TextLayoutResult, at: Offset, alpha: Float) {
    val edge = layout.layoutInput.style.fontSize.value / 14f
    drawText(layout, Color.Black, at, alpha = alpha * 0.8f, drawStyle = Stroke(edge, join = StrokeJoin.Round))
    drawText(layout, Color.White, at, alpha = alpha)
}

/** Letters scale evenly, so one look at a known size tells the right one. */
private fun fitted(measurer: TextMeasurer, line: String, room: Float, highest: Float): TextLayoutResult {
    fun at(size: Float) = measurer.measure(
        line, TextStyle(fontSize = size.sp, fontWeight = FontWeight.Bold), softWrap = false, maxLines = 1,
        density = Density(1f), layoutDirection = LayoutDirection.Ltr
    )
    val probe = at(PROBE).size.width.coerceAtLeast(1)
    return at((PROBE * room / probe).coerceIn(8f, maxOf(8f, highest)))
}

private const val PROBE = 100f
