package com.drdisagree.teledrive.core.faces

import com.drdisagree.teledrive.core.media.RgbPhoto
import java.awt.RenderingHints
import java.awt.image.BufferedImage
import java.io.File
import javax.imageio.ImageIO
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test

/**
 * Runs only where the networks and photos are at hand: FACE_MODELS names a folder with the two files
 * and FACE_PHOTOS one with a folder per person.
 */
class FaceFinderTest {

    private val models = System.getenv("FACE_MODELS")?.let(::File)
    private val people = System.getenv("FACE_PHOTOS")?.let(::File)

    private fun photo(file: File): RgbPhoto {
        val image = if (file.extension == "pgm") pgm(file) else ImageIO.read(file)
        // Set in the middle of a larger picture, the way faces are in photos.
        val canvas = BufferedImage(1000, 800, BufferedImage.TYPE_INT_RGB)
        canvas.createGraphics().apply {
            setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC)
            drawImage(image, 300, 150, 400, 487, null)
        }
        return RgbPhoto(1000, 800, canvas.getRGB(0, 0, 1000, 800, null, 0, 1000))
    }

    private fun pgm(file: File): BufferedImage {
        val bytes = file.readBytes()
        val words = bytes.copyOf(60).toString(Charsets.ISO_8859_1).split(Regex("\\s+"))
        val width = words[1].toInt()
        val height = words[2].toInt()
        val start = bytes.size - width * height
        return BufferedImage(width, height, BufferedImage.TYPE_INT_RGB).apply {
            for (i in 0 until width * height) setRGB(i % width, i / width, (bytes[start + i].toInt() and 0xFF) * 0x010101)
        }
    }

    @Test
    fun `the same people end up together`() {
        assumeTrue(models != null && people != null)
        val finder = FaceFinder(
            OnnxFile.read(File(models, FaceModels.DETECTOR.name).readBytes()), OnnxFile.read(File(models, FaceModels.RECOGNIZER.name).readBytes())
        )
        val groups = FaceGroups(emptyList())
        val names = HashMap<Long, MutableMap<String, Int>>()
        var next = 1L
        var missed = 0
        var total = 0
        val began = System.currentTimeMillis()
        people!!.listFiles()!!.filter { it.isDirectory }.sorted().forEach { person ->
            person.listFiles()!!.filter { it.extension in setOf("pgm", "jpg", "png") }.sorted().forEach { file ->
                total++
                val photo = photo(file)
                val face = finder.find(photo).maxByOrNull { it.score }
                if (face == null) missed++ else {
                    val print = finder.print(photo, face)
                    val group = groups.find(print) ?: next++
                    groups.add(group, print)
                    names.getOrPut(group) { mutableMapOf() }.merge(person.name, 1, Int::plus)
                }
            }
        }
        println("FACES total=$total missed=$missed groups=${names.size} mixed=${names.values.count { it.size > 1 }} each=${(System.currentTimeMillis() - began) / total}ms")
        println("FACES " + names.entries.filter { it.value.size > 1 })
        assertTrue(missed * 50 <= total)
        assertTrue(names.values.count { it.size > 1 } * 20 <= names.size)
    }
}
