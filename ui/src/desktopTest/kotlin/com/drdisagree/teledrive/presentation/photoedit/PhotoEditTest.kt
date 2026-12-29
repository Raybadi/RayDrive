package com.drdisagree.teledrive.presentation.photoedit

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.toPixelMap
import org.jetbrains.compose.resources.decodeToImageBitmap
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PhotoEditTest {

    /** Red on the left half, blue on the right, 40 by 20. */
    private val image = ImageBitmap(40, 20).also { bitmap ->
        val canvas = Canvas(bitmap)
        canvas.drawRect(Rect(0f, 0f, 20f, 20f), Paint().apply { color = Color.Red })
        canvas.drawRect(Rect(20f, 0f, 40f, 20f), Paint().apply { color = Color.Blue })
    }

    private fun ImageBitmap.at(x: Int, y: Int): Color = toPixelMap()[x, y]

    @Test
    fun `four turns bring everything back`() {
        val edit = PhotoEdit(
            crop = Rect(0.1f, 0.2f, 0.6f, 0.9f),
            marks = listOf(PhotoEdit.Mark.Cover(Rect(0.25f, 0.5f, 0.5f, 0.75f), blur = false))
        )
        val round = generateSequence(edit) { it.turned() }.elementAt(4)
        assertEquals(0, round.turns)
        assertEquals(edit.crop.left, round.crop.left, 1e-5f)
        assertEquals(edit.crop.bottom, round.crop.bottom, 1e-5f)
        assertEquals(0.25f, (round.marks.single() as PhotoEdit.Mark.Cover).area.left, 1e-5f)
    }

    @Test
    fun `turning clockwise puts the left side on top`() {
        val turned = render(image, PhotoEdit().turned())
        assertEquals(20 to 40, turned.width to turned.height)
        assertEquals(Color.Red, turned.at(10, 5))
        assertEquals(Color.Blue, turned.at(10, 35))
    }

    @Test
    fun `cropping keeps only the chosen part`() {
        val cut = render(image, PhotoEdit(crop = Rect(0.5f, 0f, 1f, 0.5f)))
        assertEquals(20 to 10, cut.width to cut.height)
        assertEquals(Color.Blue, cut.at(1, 1))
    }

    @Test
    fun `covers and marks turn together with the photo`() {
        val edit = PhotoEdit(marks = listOf(PhotoEdit.Mark.Cover(Rect(0f, 0f, 0.25f, 1f), blur = false))).turned()
        val result = render(image, edit)
        assertEquals(Color.Black, result.at(10, 4))
        assertEquals(Color.Red, result.at(10, 15))
    }

    @Test
    fun `blurring leaves blocks and nothing finer`() {
        // One pixel wide stripes: after blurring no single stripe may be left.
        val stripes = ImageBitmap(200, 200).also { bitmap ->
            val canvas = Canvas(bitmap)
            canvas.drawRect(Rect(0f, 0f, 200f, 200f), Paint().apply { color = Color.White })
            for (x in 0 until 200 step 2) canvas.drawRect(Rect(x.toFloat(), 0f, x + 1f, 200f), Paint().apply { color = Color.Black })
        }
        val result = render(stripes, PhotoEdit(marks = listOf(PhotoEdit.Mark.Cover(PhotoEdit.WHOLE, blur = true))))
        val shades = (0 until 200).map { result.at(it, 100).red }
        assertTrue("$shades", shades.max() - shades.min() < 0.2f)
        assertTrue("$shades", shades.zipWithNext().count { (one, next) -> one != next } < 14)
        assertEquals(0.5f, shades.average().toFloat(), 0.1f)
    }

    @Test
    fun `a saved photo can be opened again in both formats`() {
        listOf(true, false).forEach { png ->
            val again = image.encoded(png).decodeToImageBitmap()
            assertEquals(40 to 20, again.width to again.height)
            assertTrue(again.at(2, 10).red > 0.9f)
        }
    }

    @Test
    fun `the crop frame stays inside the photo and never closes`() {
        val crop = Rect(0.2f, 0.2f, 0.8f, 0.8f)
        assertEquals(Rect(0.4f, 0.4f, 1f, 1f).right, CropGrip.WHOLE.moved(crop, Offset(0.9f, 0.9f)).right, 1e-5f)
        assertTrue(CropGrip.TOP_LEFT.moved(crop, Offset(5f, 5f)).width > 0.04f)
        assertEquals(crop, CropGrip.NONE.moved(crop, Offset(0.1f, 0.1f)))
    }
}
