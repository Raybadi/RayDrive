package com.drdisagree.teledrive.presentation.sign

import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.test.junit4.createComposeRule
import com.drdisagree.teledrive.core.documents.Ink
import com.drdisagree.teledrive.core.documents.PdfTools
import com.drdisagree.teledrive.presentation.photoedit.WatermarkPlace
import com.drdisagree.teledrive.presentation.photoedit.watermarked
import androidx.compose.ui.text.rememberTextMeasurer
import io.github.yuroyami.kitepdf.PdfDocument
import io.github.yuroyami.kitepdf.compose.rememberKitePageRasterizer
import io.github.yuroyami.kitepdf.writer.PdfBuilder
import java.io.File
import java.nio.file.Files
import kotlin.math.roundToInt
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/** Looks at the finished page, because the numbers in the file say little about where things end up. */
class SignedPdfTest {
    @get:Rule
    val rule = createComposeRule()
    private val folder = Files.createTempDirectory("signed").toFile()

    @After
    fun tearDown() {
        folder.deleteRecursively()
    }

    private fun blank(turn: Int): File {
        val plain = File(folder, "blank.pdf").apply {
            writeBytes(PdfBuilder().apply { page(300.0, 400.0) { rectangle(0.0, 0.0, 0.1, 0.1).fill() } }.build())
        }
        return File(folder, "turned$turn.pdf").also { PdfTools.arrange(plain, listOf(PdfTools.PagePick(0, turn)), it) }
    }

    private fun pictures(files: List<File>): List<ImageBitmap> {
        val images = mutableListOf<ImageBitmap>()
        rule.setContent {
            val rasterizer = rememberKitePageRasterizer()
            LaunchedEffect(Unit) {
                files.forEach { file ->
                    PdfDocument.open(file.readBytes()).use {
                        val page = it.pages[0]
                        images += rasterizer.rasterizeOffMain(
                            page, 600, (600 * page.displayHeight / page.displayWidth).roundToInt(), background = Color.White, hairlineWidthPx = 1f
                        )
                    }
                }
            }
        }
        rule.waitUntil(20_000) { images.size == files.size }
        return images
    }

    /** Edges of what is dark, as fractions of the picture. */
    private fun ImageBitmap.darkArea(): List<Float> {
        val map = toPixelMap()
        val dark = (0 until height).flatMap { y -> (0 until width).filter { x -> map[x, y].luminance() < 0.75f }.map { x -> x to y } }
            // The dot in the corner only keeps the page from being empty.
            .filterNot { (x, y) -> (x < 4 || x > width - 5) && (y < 4 || y > height - 5) }
        assertTrue("nothing was drawn", dark.isNotEmpty())
        return listOf(
            dark.minOf { it.first } / width.toFloat(), dark.minOf { it.second } / height.toFloat(),
            dark.maxOf { it.first } / width.toFloat(), dark.maxOf { it.second } / height.toFloat()
        )
    }

    @Test
    fun `a signature lands where it was put on pages turned any way`() {
        // An L: down the left edge of its box, then along the bottom.
        val ink = Ink(listOf(listOf(Ink.Point(0f, 0f), Ink.Point(0f, 1f), Ink.Point(1f, 1f))))
        val place = PdfTools.Place(0, left = 0.5f, top = 0.7f, width = 0.3f, height = 0.1f)
        val signed = (0..3).map { turn -> File(folder, "signed$turn.pdf").also { PdfTools.sign(blank(turn), ink, place, it) } }
        pictures(signed).forEachIndexed { turn, image ->
            val area = image.darkArea()
            listOf(0.5f, 0.7f, 0.8f, 0.8f).zip(area).forEach { (wanted, got) -> assertEquals("turn $turn: $area", wanted, got, 0.012f) }
            val map = image.toPixelMap()
            fun dark(x: Float, y: Float) = map[(x * image.width).roundToInt(), (y * image.height).roundToInt()].luminance() < 0.75f
            assertTrue("turn $turn is mirrored", dark(0.5f, 0.75f) && dark(0.65f, 0.8f) && !dark(0.8f, 0.75f) && !dark(0.65f, 0.7f))
        }
    }

    @Test
    fun `a signature is kept whole on the page however far it is dragged`() {
        for (center in listOf(Offset(-2f, -2f), Offset(3f, 3f), Offset(0.5f, 0.5f))) for (ratio in listOf(0.7f, 1.4f, 4f)) {
            val place = placeOn(2, ratio, center, 0.8f)
            assertTrue("$place", place.left >= 0f && place.top >= 0f && place.left + place.width <= 1.0001f && place.top + place.height <= 1.0001f)
            assertEquals(2, place.page)
        }
        assertEquals(PdfTools.Place(0, 0.4f, 0.45f, 0.2f, 0.1f), placeOn(0, 1f, Offset(0.5f, 0.5f), 0.2f))
    }

    @Test
    fun `a watermark runs across the middle on pages turned any way`() {
        val marked = (0..3).map { turn -> File(folder, "marked$turn.pdf").also { PdfTools.watermark(blank(turn), "HANYA UNTUK BANK", it) } }
        pictures(marked).forEachIndexed { turn, image ->
            val (left, top, right, bottom) = image.darkArea()
            assertEquals("turn $turn", 0.5f, (left + right) / 2, 0.04f)
            assertEquals("turn $turn", 0.5f, (top + bottom) / 2, 0.04f)
            assertTrue("turn $turn: $left $top $right $bottom", left > 0.05f && right < 0.95f && right - left > 0.4f && bottom - top > 0.3f)
        }
    }

    @Test
    fun `photo watermarks stay inside and show on light and dark`() {
        var results = emptyList<Pair<ImageBitmap, ImageBitmap>>()
        rule.setContent {
            val measurer = rememberTextMeasurer()
            LaunchedEffect(Unit) {
                results = listOf(Color.White, Color.Black).flatMap { color ->
                    val photo = ImageBitmap(400, 260).also { image ->
                        androidx.compose.ui.graphics.Canvas(image).drawRect(
                            0f, 0f, 400f, 260f, androidx.compose.ui.graphics.Paint().apply { this.color = color }
                        )
                    }
                    WatermarkPlace.entries.map { photo to watermarked(photo, "Milik Rayyan", it, measurer) }
                }
            }
        }
        rule.waitUntil(10_000) { results.size == 4 }
        results.forEach { (before, after) ->
            assertEquals(before.width to before.height, after.width to after.height)
            val old = before.toPixelMap()
            val now = after.toPixelMap()
            val changed = (0 until 260).sumOf { y -> (0 until 400).count { x -> kotlin.math.abs(old[x, y].luminance() - now[x, y].luminance()) > 0.08f } }
            assertTrue("$changed", changed > 150)
            listOf(0 to 0, 399 to 0, 0 to 259).forEach { (x, y) -> assertEquals(old[x, y], now[x, y]) }
        }
    }
}
