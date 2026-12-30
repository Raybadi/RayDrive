package com.drdisagree.teledrive.core.media

import kotlin.math.abs

/** Reads where a photo was taken from its first bytes; the rest of the picture is not needed. */
object ExifPlace {

    /** Enough for the whole EXIF block of a JPEG and for the start of most HEIC files. */
    const val HEAD_BYTES = 128 * 1024

    fun find(head: ByteArray): Pair<Double, Double>? {
        val marker = indexOf(head, MARKER)
        if (marker < 0) return null
        return runCatching { Tiff(head, marker + MARKER.size).place() }.getOrNull()
    }

    private fun indexOf(bytes: ByteArray, wanted: ByteArray): Int =
        (0..bytes.size - wanted.size).firstOrNull { start -> wanted.indices.all { bytes[start + it] == wanted[it] } } ?: -1

    private class Tiff(private val bytes: ByteArray, private val base: Int) {
        private val little = bytes[base] == 'I'.code.toByte()

        fun place(): Pair<Double, Double>? {
            val gps = entry(int(base + 4), TAG_GPS)?.let { int(it + 8) } ?: return null
            val latitude = degrees(gps, TAG_LATITUDE, TAG_LATITUDE_REF, 'S') ?: return null
            val longitude = degrees(gps, TAG_LONGITUDE, TAG_LONGITUDE_REF, 'W') ?: return null
            // Cameras without a fix write zeros.
            if (latitude == 0.0 && longitude == 0.0) return null
            return (latitude to longitude).takeIf { abs(latitude) <= 90 && abs(longitude) <= 180 }
        }

        private fun degrees(directory: Int, tag: Int, refTag: Int, negative: Char): Double? {
            val values = entry(directory, tag)?.let { base + int(it + 8) } ?: return null
            val (degrees, minutes, seconds) = List(3) { rational(values + it * 8) }
            val sign = entry(directory, refTag)?.let { bytes[it + 8].toInt().toChar() } == negative
            val value = degrees + minutes / 60 + seconds / 3600
            return (if (sign) -value else value).takeIf { it.isFinite() }
        }

        private fun rational(at: Int): Double {
            val below = int(at + 4).toUInt().toDouble()
            return if (below == 0.0) 0.0 else int(at).toUInt().toDouble() / below
        }

        /** Position of the 12 byte entry, or null. */
        private fun entry(directory: Int, tag: Int): Int? {
            val start = base + directory
            return (0 until short(start)).map { start + 2 + it * 12 }.firstOrNull { short(it) == tag }
        }

        private fun short(at: Int): Int {
            val first = bytes[at].toInt() and 0xFF
            val second = bytes[at + 1].toInt() and 0xFF
            return if (little) second shl 8 or first else first shl 8 or second
        }

        private fun int(at: Int): Int =
            if (little) short(at + 2) shl 16 or short(at) else short(at) shl 16 or short(at + 2)
    }

    private val MARKER = byteArrayOf('E'.code.toByte(), 'x'.code.toByte(), 'i'.code.toByte(), 'f'.code.toByte(), 0, 0)
    private const val TAG_GPS = 0x8825
    private const val TAG_LATITUDE_REF = 1
    private const val TAG_LATITUDE = 2
    private const val TAG_LONGITUDE_REF = 3
    private const val TAG_LONGITUDE = 4
}
