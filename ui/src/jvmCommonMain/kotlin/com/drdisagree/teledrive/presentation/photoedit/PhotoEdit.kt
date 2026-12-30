package com.drdisagree.teledrive.presentation.photoedit

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color

/**
 * Everything done to a photo, measured on the turned photo from 0 to 1, so the small picture on
 * screen and the full one that is saved come out the same.
 */
data class PhotoEdit(
    /** Quarter turns clockwise. */
    val turns: Int = 0,
    val crop: Rect = WHOLE,
    val marks: List<Mark> = emptyList()
) {

    sealed interface Mark {
        /** [width] is a part of the photo's shorter side. */
        data class Stroke(val points: List<Offset>, val color: Color, val width: Float) : Mark
        data class Cover(val area: Rect, val blur: Boolean) : Mark
    }

    val changed: Boolean get() = this != PhotoEdit()

    fun turned(): PhotoEdit = PhotoEdit(
        turns = (turns + 1) % 4,
        crop = crop.turned(),
        marks = marks.map { mark ->
            when (mark) {
                is Mark.Stroke -> mark.copy(points = mark.points.map { it.turned() })
                is Mark.Cover -> mark.copy(area = mark.area.turned())
            }
        }
    )

    private fun Offset.turned() = Offset(1 - y, x)

    private fun Rect.turned() = Rect(1 - bottom, left, 1 - top, right)

    companion object {
        val WHOLE = Rect(0f, 0f, 1f, 1f)
    }
}
