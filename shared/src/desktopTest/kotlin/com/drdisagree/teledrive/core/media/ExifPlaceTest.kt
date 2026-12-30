package com.drdisagree.teledrive.core.media

import java.nio.ByteBuffer
import java.nio.ByteOrder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ExifPlaceTest {

    private fun exif(latitudeRef: Char, longitudeRef: Char, order: ByteOrder): ByteArray {
        val tiff = ByteBuffer.allocate(200).order(order)
        tiff.put(if (order == ByteOrder.LITTLE_ENDIAN) "II".toByteArray() else "MM".toByteArray()).putShort(42).putInt(8)
        tiff.putShort(1).putShort(0x8825.toShort()).putShort(4).putInt(1).putInt(26).putInt(0)
        fun entry(tag: Int, type: Int, count: Int, value: () -> Unit) {
            tiff.putShort(tag.toShort()).putShort(type.toShort()).putInt(count)
            value()
        }
        tiff.putShort(4)
        entry(1, 2, 2) { tiff.put(latitudeRef.code.toByte()).put(0).put(0).put(0) }
        entry(2, 5, 3) { tiff.putInt(100) }
        entry(3, 2, 2) { tiff.put(longitudeRef.code.toByte()).put(0).put(0).put(0) }
        entry(4, 5, 3) { tiff.putInt(124) }
        tiff.position(100)
        listOf(6 to 1, 12 to 1, 3000 to 100, 106 to 1, 49 to 1, 0 to 1).forEach { (top, below) -> tiff.putInt(top).putInt(below) }
        return ByteArray(20) + "Exif".toByteArray() + ByteArray(2) + tiff.array()
    }

    @Test
    fun `degrees, minutes and seconds become signed decimals in both byte orders`() {
        listOf(ByteOrder.LITTLE_ENDIAN, ByteOrder.BIG_ENDIAN).forEach { order ->
            val (latitude, longitude) = requireNotNull(ExifPlace.find(exif('S', 'E', order)))
            assertEquals(-(6 + 12 / 60.0 + 30 / 3600.0), latitude, 1e-9)
            assertEquals(106 + 49 / 60.0, longitude, 1e-9)
        }
    }

    @Test
    fun `anything else is no place`() {
        assertNull(ExifPlace.find(ByteArray(0)))
        assertNull(ExifPlace.find("Exif".toByteArray() + ByteArray(2)))
        assertNull(ExifPlace.find(exif('S', 'E', ByteOrder.BIG_ENDIAN).copyOf(60)))
    }
}
