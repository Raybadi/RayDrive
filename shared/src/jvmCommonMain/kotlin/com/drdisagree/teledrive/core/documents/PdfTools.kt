package com.drdisagree.teledrive.core.documents

import androidx.datastore.preferences.core.edit
import io.github.yuroyami.kitepdf.PdfDocument
import io.github.yuroyami.kitepdf.PdfPage
import io.github.yuroyami.kitepdf.PdfPermissions
import io.github.yuroyami.kitepdf.core.KiteRectangle
import io.github.yuroyami.kitepdf.core.KiteWrongPasswordException
import io.github.yuroyami.kitepdf.core.render.RgbColor
import io.github.yuroyami.kitepdf.writer.PdfBuilder
import io.github.yuroyami.kitepdf.writer.PdfImage
import io.github.yuroyami.kitepdf.writer.PdfNewAnnotation
import io.github.yuroyami.kitepdf.writer.StandardFont
import io.github.yuroyami.kitepdf.writer.stringWidth
import java.io.File
import java.nio.charset.Charset
import java.security.SecureRandom
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.random.asKotlinRandom

/** Rearranges PDF files without turning pages into pictures, so text stays text. */
object PdfTools {

    /** [index] counts from 0 in the original; [turn] is in steps of 90 degrees clockwise. */
    data class PagePick(val index: Int, val turn: Int = 0)

    fun pageCount(file: File): Int = open(file).use { it.pageCount }

    fun merge(files: List<File>, target: File) {
        require(files.size > 1)
        val opened = mutableListOf<PdfDocument>()
        try {
            files.mapTo(opened, ::open)
            val editor = opened.first().edit()
            opened.drop(1).forEach(editor::mergeDocument)
            target.writeBytes(editor.saveRewritten())
        } finally {
            opened.forEach { runCatching { it.close() } }
        }
    }

    /** Keeps only [pages], in that order. */
    fun arrange(file: File, pages: List<PagePick>, target: File) {
        require(pages.isNotEmpty() && pages.distinctBy { it.index }.size == pages.size)
        open(file).use { document ->
            val editor = document.edit()
            pages.filter { it.turn.mod(4) != 0 }.forEach { pick ->
                val page = document.pages[pick.index]
                editor.rotatePage(page, (page.rotationNormalized + pick.turn.mod(4) * 90) % 360)
            }
            editor.setPageOrder(pages.map { requireNotNull(document.pages[it.index].reference) })
            target.writeBytes(editor.saveRewritten())
        }
    }

    /** One A4 page per photo, turned to fit the photo and with a small margin. */
    fun fromPhotos(photos: List<JpegPhoto>, target: File) {
        require(photos.isNotEmpty())
        val builder = PdfBuilder()
        photos.forEach { photo ->
            val wide = photo.width > photo.height
            val pageWidth = if (wide) A4_LONG else A4_SHORT
            val pageHeight = if (wide) A4_SHORT else A4_LONG
            val scale = minOf((pageWidth - 2 * MARGIN) / photo.width, (pageHeight - 2 * MARGIN) / photo.height)
            val width = photo.width * scale
            val height = photo.height * scale
            builder.page(pageWidth, pageHeight) {
                drawImage(
                    PdfImage.jpeg(photo.bytes, photo.width, photo.height),
                    x = (pageWidth - width) / 2,
                    y = (pageHeight - height) / 2,
                    width = width,
                    height = height
                )
            }
        }
        target.writeBytes(builder.build())
    }

    /** Whether the file asks for a password before it shows anything. */
    fun needsPassword(file: File): Boolean = try {
        open(file).close()
        false
    } catch (_: KiteWrongPasswordException) {
        true
    }

    /** AES-256; whoever has the password may do everything with the new file. */
    fun protect(file: File, password: String, target: File) {
        require(password.isNotEmpty())
        open(file).use { document ->
            val editor = document.edit(random)
            editor.encrypt(password, password, PdfPermissions.allowAll, random = random)
            target.writeBytes(editor.saveRewritten())
        }
    }

    /** Throws [WrongPassword], also when the password only allows reading. */
    fun unprotect(file: File, password: String, target: File) {
        val document = try {
            PdfDocument.open(file.readBytes(), password)
        } catch (_: KiteWrongPasswordException) {
            throw WrongPassword()
        }
        document.use {
            val editor = it.edit(random)
            editor.removeEncryption()
            target.writeBytes(editor.saveRewritten())
        }
    }

    class WrongPassword : Exception("The password does not open this PDF")

    /** Outlined letters across every page, so the text below stays readable. */
    fun watermark(file: File, text: String, target: File) {
        val line = text.trim().replace(Regex("\\s+"), " ")
        require(canWrite(line))
        open(file).use { document ->
            val editor = document.edit()
            document.pages.forEach { page ->
                val display = PageSpace(page)
                val diagonal = hypot(display.width, display.height)
                val size = (diagonal * 0.62 / FONT.stringWidth(line, 1.0)).coerceAtMost(display.width / 5)
                val width = FONT.stringWidth(line, size)
                val angle = atan2(display.height, display.width)
                // Centred on the page, with the middle of the letters on the diagonal.
                val startX = display.width / 2 - cos(angle) * width / 2 + sin(angle) * size * 0.35
                val startY = display.height / 2 + sin(angle) * width / 2 + cos(angle) * size * 0.35
                val start = display.toPage(startX, startY)
                val turn = angle + Math.toRadians(page.rotationNormalized.toDouble())
                editor.stampPage(page) {
                    transform(cos(turn), sin(turn), -sin(turn), cos(turn), start.first, start.second)
                    setLineWidth(size / 45)
                    setStrokeGray(0.62)
                    beginText()
                    setFont(FONT, size)
                    // Draws only the outline of the letters.
                    raw("1 Tr\n")
                    showText(line)
                    endText()
                }
            }
            target.writeBytes(editor.saveRewritten())
        }
    }

    /** The fonts every PDF reader brings along only know western letters. */
    fun canWrite(text: String): Boolean = text.isNotBlank() && Charset.forName("windows-1252").newEncoder().canEncode(text)

    /** Where a signature goes: fractions of the page as it is shown, from its top left corner. */
    data class Place(val page: Int, val left: Float, val top: Float, val width: Float, val height: Float)

    /** Draws [ink] as lines rather than a picture, so it stays sharp; points are fractions of [place]. */
    fun sign(file: File, ink: Ink, place: Place, target: File) {
        require(ink.strokes.any { it.isNotEmpty() })
        open(file).use { document ->
            val page = document.pages[place.page]
            val display = PageSpace(page)
            val editor = document.edit()
            fun at(point: Ink.Point) = display.toPage(
                (place.left + point.x * place.width) * display.width,
                (place.top + point.y * place.height) * display.height
            )
            editor.stampPage(page) {
                setLineWidth((ink.width * place.width * display.width).coerceAtLeast(0.5))
                setStrokeRgb(ink.red.toDouble(), ink.green.toDouble(), ink.blue.toDouble())
                raw("1 J 1 j\n")
                ink.strokes.filter { it.isNotEmpty() }.forEach { stroke ->
                    val points = stroke.map(::at)
                    moveTo(points.first().first, points.first().second)
                    // A dot is a line to itself, which the round ends turn into a circle.
                    points.drop(1).ifEmpty { points }.forEach { lineTo(it.first, it.second) }
                    stroke()
                }
            }
            target.writeBytes(editor.saveRewritten())
        }
    }

    /** Empty for scans, whose words are only a picture. */
    fun wordsOf(page: PdfPage): PageWords {
        val width = page.displayWidth.toFloat()
        val height = page.displayHeight.toFloat()
        val words = page.textContent()?.words().orEmpty().filter { it.text.any(Char::isLetterOrDigit) }
        return PageWords(words.map { word ->
            val box = word.bounds.normalized()
            PageWords.Word(
                word.text,
                PageBox((box.left / width).toFloat(), (box.bottom / height).toFloat(), (box.right / width).toFloat(), (box.top / height).toFloat())
            )
        })
    }

    /** Adds [marks] the way every PDF reader knows them, so they can be changed or removed elsewhere too. */
    fun mark(file: File, marks: List<PdfMark>, target: File) {
        require(marks.isNotEmpty())
        open(file).use { document ->
            val editor = document.edit()
            marks.forEach { mark ->
                val page = document.pages[mark.page]
                val display = PageSpace(page)
                fun at(x: Float, y: Float) = display.toPage(x * display.width, y * display.height)
                when (mark) {
                    is PdfMark.Highlight -> editor.addAnnotation(
                        page,
                        PdfNewAnnotation.Highlight(
                            mark.boxes.flatMap { box ->
                                listOf(at(box.left, box.top), at(box.right, box.top), at(box.left, box.bottom), at(box.right, box.bottom))
                                    .flatMap { listOf(it.first, it.second) }
                            },
                            RgbColor((mark.rgb shr 16 and 0xFF) / 255.0, (mark.rgb shr 8 and 0xFF) / 255.0, (mark.rgb and 0xFF) / 255.0)
                        )
                    )

                    is PdfMark.Note -> {
                        val (x, y) = at(mark.x, mark.y)
                        editor.addAnnotation(
                            page, PdfNewAnnotation.Text(KiteRectangle(x - NOTE / 2, y - NOTE / 2, x + NOTE / 2, y + NOTE / 2), mark.text)
                        )
                    }
                }
            }
            target.writeBytes(editor.saveRewritten())
        }
    }

    /** Turns places on the page as shown, counted from the top left, into the page's own coordinates. */
    private class PageSpace(page: PdfPage) {
        private val box = page.displayBox
        private val turn = page.rotationNormalized
        val width = page.displayWidth
        val height = page.displayHeight

        fun toPage(x: Double, y: Double): Pair<Double, Double> = when (turn) {
            90 -> box.left + y to box.bottom + x
            180 -> box.right - x to box.bottom + y
            270 -> box.right - y to box.top - x
            else -> box.left + x to box.top - y
        }
    }

    private fun open(file: File): PdfDocument = PdfDocument.open(file.readBytes())

    private val FONT = StandardFont.HelveticaBold
    private val random = SecureRandom().asKotlinRandom()

    private const val A4_SHORT = 595.0
    private const val A4_LONG = 842.0
    private const val MARGIN = 24.0
    private const val NOTE = 20.0
}
