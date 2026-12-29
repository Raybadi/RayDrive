package com.drdisagree.teledrive.core.documents


/** One byte per pixel, row by row; 0 is black and 255 white. */
class GrayPhoto(val width: Int, val height: Int, private val pixels: ByteArray) {

    init {
        require(pixels.size == width * height)
    }

    operator fun get(x: Int, y: Int): Int = pixels[y * width + x].toInt() and 0xFF

    companion object {

        /** From packed ARGB, the way both platforms hand out pixels. */
        fun of(width: Int, height: Int, argb: IntArray) = GrayPhoto(width, height, ByteArray(width * height) { index ->
            val color = argb[index]
            val red = color shr 16 and 0xFF
            val green = color shr 8 and 0xFF
            val blue = color and 0xFF
            ((red * 77 + green * 150 + blue * 29) shr 8).toByte()
        })
    }
}
