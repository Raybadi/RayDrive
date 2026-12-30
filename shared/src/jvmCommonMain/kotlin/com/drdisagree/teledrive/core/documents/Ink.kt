package com.drdisagree.teledrive.core.documents


/** Handwriting: every point is a fraction of the pad it was drawn on, [width] one of the pad's width. */
data class Ink(
    val strokes: List<List<Point>>,
    val width: Float = 0.012f,
    val red: Float = 0f,
    val green: Float = 0f,
    val blue: Float = 0f
) {
    data class Point(val x: Float, val y: Float)
}
