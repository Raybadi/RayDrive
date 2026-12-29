package com.drdisagree.teledrive.core.media

import com.drdisagree.teledrive.core.documents.GrayPhoto
import kotlin.math.abs

/** How a photo looks, in numbers that can be compared. */
object PhotoLook {

    private const val SIDE = 8

    /**
     * One bit for each neighbour that is brighter, on a picture shrunk to nine by eight. Copies that
     * were resized or saved again keep almost all of their bits.
     */
    fun hash(photo: GrayPhoto): Long {
        val small = shrink(photo, SIDE + 1, SIDE)
        var bits = 0L
        for (y in 0 until SIDE) for (x in 0 until SIDE) {
            bits = bits shl 1 or if (small[y][x] > small[y][x + 1]) 1 else 0
        }
        return bits
    }

    fun distance(one: Long, other: Long): Int = (one xor other).countOneBits()

    /** Averages whole areas, so noise does not count. */
    private fun shrink(photo: GrayPhoto, width: Int, height: Int): Array<DoubleArray> = Array(height) { row ->
        DoubleArray(width) { column ->
            val left = column * photo.width / width
            val right = maxOf(left + 1, (column + 1) * photo.width / width).coerceAtMost(photo.width)
            val top = row * photo.height / height
            val bottom = maxOf(top + 1, (row + 1) * photo.height / height).coerceAtMost(photo.height)
            var sum = 0L
            for (y in top until bottom) for (x in left until right) sum += photo[x, y]
            sum.toDouble() / ((right - left) * (bottom - top))
        }
    }

    /**
     * From 0 for blurred to 1 for sharp: how much detail a second blur takes away. A sharp photo loses
     * most of it, one that is blurred already has little left to lose, however dark or pale it is. The
     * sharpest part counts, so a face before a soft background is fine. Null when the photo is too
     * plain to tell.
     */
    fun sharpness(photo: GrayPhoto): Double? {
        var best: Double? = null
        for (row in 0 until PARTS) for (column in 0 until PARTS) {
            val xs = column * photo.width / PARTS until (column + 1) * photo.width / PARTS
            val ys = row * photo.height / PARTS until (row + 1) * photo.height / PARTS
            val across = lost(ys, xs) { line, at -> photo[at, line] }
            val down = lost(xs, ys) { line, at -> photo[line, at] }
            listOfNotNull(best, across, down).maxOrNull()?.let { best = it }
        }
        return best
    }

    private inline fun lost(lines: IntRange, along: IntRange, light: (line: Int, at: Int) -> Int): Double? {
        val length = along.last - along.first + 1
        if (length <= WINDOW || lines.isEmpty()) return null
        val sums = IntArray(length + 1)
        var before = 0.0
        var taken = 0.0
        var steps = 0
        for (line in lines) {
            for (at in 0 until length) sums[at + 1] = sums[at] + light(line, along.first + at)
            // One step of a moving average is the difference between its two ends.
            for (at in WINDOW until length) {
                val middle = at - WINDOW / 2
                val step = abs(sums[middle + 1] - 2 * sums[middle] + sums[middle - 1])
                val smooth = abs((sums[at + 1] - sums[at]) - (sums[at - WINDOW + 1] - sums[at - WINDOW])).toDouble() / WINDOW
                before += step
                taken += maxOf(0.0, step - smooth)
                steps++
            }
        }
        return if (before / steps < PLAIN) null else taken / before
    }

    private const val PARTS = 4
    private const val WINDOW = 9

    /** Less change than this from one pixel to the next is sky or noise. */
    private const val PLAIN = 0.5
}
