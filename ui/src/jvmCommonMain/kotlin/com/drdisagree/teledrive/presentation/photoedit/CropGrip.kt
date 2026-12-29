package com.drdisagree.teledrive.presentation.photoedit

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.drawscope.translate

/** Which part of the crop frame a finger holds. */
internal enum class CropGrip(val left: Boolean, val top: Boolean, val right: Boolean, val bottom: Boolean) {
    TOP_LEFT(true, true, false, false),
    TOP_RIGHT(false, true, true, false),
    BOTTOM_LEFT(true, false, false, true),
    BOTTOM_RIGHT(false, false, true, true),
    WHOLE(true, true, true, true),
    NONE(false, false, false, false);

    /** [by] is a part of the photo, like [crop]. */
    fun moved(crop: Rect, by: Offset): Rect = when (this) {
        NONE -> crop
        WHOLE -> crop.translate(by.x.coerceIn(-crop.left, 1 - crop.right), by.y.coerceIn(-crop.top, 1 - crop.bottom))
        else -> Rect(
            left = if (left) (crop.left + by.x).coerceIn(0f, crop.right - SMALLEST) else crop.left,
            top = if (top) (crop.top + by.y).coerceIn(0f, crop.bottom - SMALLEST) else crop.top,
            right = if (right) (crop.right + by.x).coerceIn(crop.left + SMALLEST, 1f) else crop.right,
            bottom = if (bottom) (crop.bottom + by.y).coerceIn(crop.top + SMALLEST, 1f) else crop.bottom
        )
    }

    companion object {
        private const val SMALLEST = 0.05f

        fun at(point: Offset, crop: Rect, reach: Float): CropGrip {
            val corner = listOf(
                TOP_LEFT to crop.topLeft,
                TOP_RIGHT to crop.topRight,
                BOTTOM_LEFT to crop.bottomLeft,
                BOTTOM_RIGHT to crop.bottomRight
            ).minBy { (it.second - point).getDistance() }
            return when {
                (corner.second - point).getDistance() <= reach -> corner.first
                crop.contains(point) -> WHOLE
                else -> NONE
            }
        }
    }
}
