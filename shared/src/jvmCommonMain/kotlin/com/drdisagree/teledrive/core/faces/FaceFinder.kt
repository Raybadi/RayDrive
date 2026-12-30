package com.drdisagree.teledrive.core.faces

import com.drdisagree.teledrive.core.media.RgbPhoto
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.sqrt
import kotlinx.coroutines.flow.mapNotNull

/** Where a face is, in pixels, with its eyes, nose and corners of the mouth, and how sure that is. */
class FoundFace(val left: Float, val top: Float, val right: Float, val bottom: Float, val points: FloatArray, val score: Float) {
    val width get() = right - left
    val height get() = bottom - top
}

/** Finds faces in a photo and turns each into numbers that are close together for the same person. */
class FaceFinder(detector: OnnxFile, recognizer: OnnxFile) {

    private val finding = TinyNet(detector)
    private val comparing = TinyNet(recognizer)

    fun find(photo: RgbPhoto): List<FoundFace> {
        val scale = SEARCH_SIDE / maxOf(photo.width, photo.height).toFloat()
        val width = roundUp((photo.width * scale).toInt())
        val height = roundUp((photo.height * scale).toInt())
        val output = finding.run(Tensor(intArrayOf(1, 3, height, width), shrunk(photo, scale, width, height)))
        val found = STRIDES.flatMap { stride -> read(output, stride, width / stride) }
        return distinct(found).map { face ->
            FoundFace(
                (face.left / scale).coerceIn(0f, photo.width.toFloat()), (face.top / scale).coerceIn(0f, photo.height.toFloat()),
                (face.right / scale).coerceIn(0f, photo.width.toFloat()), (face.bottom / scale).coerceIn(0f, photo.height.toFloat()),
                FloatArray(face.points.size) { face.points[it] / scale }, face.score
            )
        }
    }

    private fun roundUp(size: Int) = (maxOf(size, 1) + BLOCK - 1) / BLOCK * BLOCK

    /** Averages the pixels that fall together, so small faces do not turn into noise. Blue comes first. */
    private fun shrunk(photo: RgbPhoto, scale: Float, width: Int, height: Int): FloatArray {
        val result = FloatArray(3 * width * height)
        val area = width * height
        val step = 1 / scale
        for (y in 0 until height) {
            val top = (y * step).toInt()
            if (top >= photo.height) break
            val bottom = ((y + 1) * step).toInt().coerceIn(top + 1, maxOf(top + 1, photo.height)).coerceAtMost(photo.height)
            for (x in 0 until width) {
                val left = (x * step).toInt()
                if (left >= photo.width) break
                val right = ((x + 1) * step).toInt().coerceIn(left + 1, maxOf(left + 1, photo.width)).coerceAtMost(photo.width)
                var red = 0
                var green = 0
                var blue = 0
                for (row in top until bottom) for (column in left until right) {
                    val color = photo.pixels[row * photo.width + column]
                    red += color shr 16 and 0xFF
                    green += color shr 8 and 0xFF
                    blue += color and 0xFF
                }
                val count = ((bottom - top) * (right - left)).toFloat()
                val at = y * width + x
                result[at] = blue / count
                result[area + at] = green / count
                result[2 * area + at] = red / count
            }
        }
        return result
    }

    private fun read(output: Map<String, Tensor>, stride: Int, columns: Int): List<FoundFace> {
        val kind = output.getValue("cls_$stride").data
        val sure = output.getValue("obj_$stride").data
        val boxes = output.getValue("bbox_$stride").data
        val points = output.getValue("kps_$stride").data
        return kind.indices.mapNotNull { i ->
            val score = sqrt(kind[i].coerceIn(0f, 1f) * sure[i].coerceIn(0f, 1f))
            if (score < MIN_SCORE) return@mapNotNull null
            val column = i % columns
            val row = i / columns
            val x = (column + boxes[i * 4]) * stride
            val y = (row + boxes[i * 4 + 1]) * stride
            val width = exp(boxes[i * 4 + 2]) * stride
            val height = exp(boxes[i * 4 + 3]) * stride
            FoundFace(
                x - width / 2, y - height / 2, x + width / 2, y + height / 2,
                FloatArray(10) { (points[i * 10 + it] + if (it % 2 == 0) column else row) * stride }, score
            )
        }
    }

    private fun distinct(faces: List<FoundFace>): List<FoundFace> {
        val kept = mutableListOf<FoundFace>()
        faces.sortedByDescending { it.score }.forEach { face -> if (kept.none { overlap(it, face) > MAX_OVERLAP }) kept += face }
        return kept
    }

    private fun overlap(a: FoundFace, b: FoundFace): Float {
        val width = minOf(a.right, b.right) - maxOf(a.left, b.left)
        val height = minOf(a.bottom, b.bottom) - maxOf(a.top, b.top)
        if (width <= 0 || height <= 0) return 0f
        val shared = width * height
        return shared / (a.width * a.height + b.width * b.height - shared)
    }

    /** The numbers of a face, with a length of one so that comparing them is a single sum. */
    fun print(photo: RgbPhoto, face: FoundFace): FloatArray {
        val upright = straighten(photo, face.points)
        val numbers = comparing.run(Tensor(intArrayOf(1, 3, FACE_SIDE, FACE_SIDE), upright)).values.single().data
        val length = sqrt(numbers.fold(0f) { sum, value -> sum + value * value }).coerceAtLeast(1e-6f)
        return FloatArray(numbers.size) { numbers[it] / length }
    }

    /** Turns, scales and moves the photo so that eyes, nose and mouth sit where the network expects them. Red comes first. */
    private fun straighten(photo: RgbPhoto, points: FloatArray): FloatArray {
        var fromX = 0f
        var fromY = 0f
        var toX = 0f
        var toY = 0f
        for (i in 0 until 5) {
            fromX += points[i * 2] / 5
            fromY += points[i * 2 + 1] / 5
            toX += EXPECTED[i * 2] / 5
            toY += EXPECTED[i * 2 + 1] / 5
        }
        // The best fit from the expected face to the photo: x' = a x - b y, y' = b x + a y.
        var a = 0f
        var b = 0f
        var size = 0f
        for (i in 0 until 5) {
            val x = EXPECTED[i * 2] - toX
            val y = EXPECTED[i * 2 + 1] - toY
            val u = points[i * 2] - fromX
            val v = points[i * 2 + 1] - fromY
            a += x * u + y * v
            b += x * v - y * u
            size += x * x + y * y
        }
        a /= size
        b /= size
        val area = FACE_SIDE * FACE_SIDE
        val result = FloatArray(3 * area)
        for (row in 0 until FACE_SIDE) for (column in 0 until FACE_SIDE) {
            val x = column - toX
            val y = row - toY
            sample(photo, a * x - b * y + fromX, b * x + a * y + fromY, result, row * FACE_SIDE + column, area)
        }
        return result
    }

    private fun sample(photo: RgbPhoto, x: Float, y: Float, into: FloatArray, at: Int, area: Int) {
        val left = floor(x).toInt()
        val top = floor(y).toInt()
        for (row in top..top + 1) for (column in left..left + 1) {
            if (row !in 0 until photo.height || column !in 0 until photo.width) continue
            val share = (1 - abs(x - column)) * (1 - abs(y - row))
            val color = photo.pixels[row * photo.width + column]
            into[at] += share * (color shr 16 and 0xFF)
            into[area + at] += share * (color shr 8 and 0xFF)
            into[2 * area + at] += share * (color and 0xFF)
        }
    }

    companion object {
        private const val SEARCH_SIDE = 640
        private const val BLOCK = 32
        private const val MIN_SCORE = 0.8f
        private const val MAX_OVERLAP = 0.3f
        private const val FACE_SIDE = 112
        private val STRIDES = listOf(8, 16, 32)

        /** Right eye, left eye, nose, right and left corner of the mouth. */
        private val EXPECTED = floatArrayOf(
            38.2946f, 51.6963f, 73.5318f, 51.5014f, 56.0252f, 71.7366f, 41.5493f, 92.3655f, 70.7299f, 92.2041f
        )

        fun likeness(a: FloatArray, b: FloatArray): Float {
            var sum = 0f
            for (i in a.indices) sum += a[i] * b[i]
            return sum
        }
    }
}
