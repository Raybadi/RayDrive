package com.drdisagree.teledrive.core.media

import java.io.File
import java.nio.file.Files
import kotlin.math.abs
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.mp4parser.muxer.container.mp4.MovieCreator

class VideoCutterTest {

    private val folder = Files.createTempDirectory("cut").toFile()
    private val clip = File(folder, "clip.mp4").apply {
        writeBytes(VideoCutterTest::class.java.getResourceAsStream("/media/clip.mp4")!!.readBytes())
    }

    @After
    fun close() {
        folder.deleteRecursively()
    }

    @Test
    fun `a part starts at the picture before and has the wanted length`() {
        assertEquals(12_000L, VideoCutter.durationMs(clip), 200)
        val part = File(folder, "part.mp4")
        // A whole picture comes every two seconds in this clip.
        assertEquals(4_000L, VideoCutter.cut(clip, part, 5_300, 9_000))
        assertEquals(5_000L, VideoCutter.durationMs(part), 200)
        assertTrue(part.length() < clip.length())
        MovieCreator.build(part.path).tracks.let { tracks ->
            assertEquals(listOf("vide", "soun"), tracks.map { it.handler }.sortedDescending())
            assertEquals(1L, tracks.first { it.handler == "vide" }.syncSamples.first())
        }
    }

    @Test
    fun `the sound comes out alone`() {
        val sound = File(folder, "sound.m4a")
        VideoCutter.sound(clip, sound, 1_000, 3_000)
        assertEquals(2_000L, VideoCutter.durationMs(sound), 150)
        assertEquals(listOf("soun"), MovieCreator.build(sound.path).tracks.map { it.handler })
    }

    @Test
    fun `what is no video says so`() {
        val text = File(folder, "a.mp4").apply { writeText("not a video at all, only words") }
        assertTrue(runCatching { VideoCutter.durationMs(text) }.exceptionOrNull() is VideoCutter.NotPossible)
        assertTrue(runCatching { VideoCutter.cut(clip, File(folder, "b.mp4"), 3_000, 3_000) }.exceptionOrNull() is VideoCutter.NotPossible)
    }

    private fun assertEquals(expected: Long, actual: Long, off: Long) = assertTrue("$actual", abs(expected - actual) <= off)
}
