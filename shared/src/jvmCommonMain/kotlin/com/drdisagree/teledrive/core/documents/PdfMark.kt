package com.drdisagree.teledrive.core.documents

import kotlin.math.hypot

/** A place on a page as it is shown, in parts of its width and height from the top left corner. */
data class PageBox(val left: Float, val top: Float, val right: Float, val bottom: Float) {

    fun distanceTo(x: Float, y: Float): Float = hypot(
        maxOf(left - x, 0f, x - right), maxOf(top - y, 0f, y - bottom)
    )

    fun joined(other: PageBox) =
        PageBox(minOf(left, other.left), minOf(top, other.top), maxOf(right, other.right), maxOf(bottom, other.bottom))
}

/** What a reader adds to a page: color over the text, or a note pinned to a place. */
sealed interface PdfMark {
    val page: Int

    data class Highlight(override val page: Int, val boxes: List<PageBox>, val rgb: Int, val words: String = "") : PdfMark
    data class Note(override val page: Int, val x: Float, val y: Float, val text: String) : PdfMark
}

/** The words of a page in reading order, for picking them with a finger. */
class PageWords(val all: List<Word>) {

    class Word(val text: String, val box: PageBox)

    /** Everything from the word nearest to the start to the one nearest to the end, one box per line. */
    fun between(startX: Float, startY: Float, endX: Float, endY: Float): Pair<List<PageBox>, String>? {
        val from = nearest(startX, startY) ?: return null
        val to = nearest(endX, endY) ?: return null
        val chosen = all.subList(minOf(from, to), maxOf(from, to) + 1)
        val lines = mutableListOf<PageBox>()
        chosen.forEach { word ->
            val line = lines.lastOrNull()
            val middle = (word.box.top + word.box.bottom) / 2
            if (line != null && middle in line.top..line.bottom && word.box.left >= line.left) lines[lines.lastIndex] = line.joined(word.box)
            else lines += word.box
        }
        return lines to chosen.joinToString(" ") { it.text }
    }

    private fun nearest(x: Float, y: Float): Int? = all.indices.minByOrNull { all[it].box.distanceTo(x, y) }
        ?.takeIf { all[it].box.distanceTo(x, y) < REACH }

    /** All places where [text] stands, also over several words; for marking by name. */
    fun find(text: String): List<List<PageBox>> {
        val wanted = text.split(Regex("\\s+")).map(::plain).filter { it.isNotEmpty() }
        if (wanted.isEmpty()) return emptyList()
        val words = all.map { plain(it.text) }
        return (0..all.size - wanted.size).filter { at -> wanted.indices.all { words[at + it] == wanted[it] } }.map { at ->
            val first = all[at].box
            val last = all[at + wanted.size - 1].box
            between(first.left, (first.top + first.bottom) / 2, last.right, (last.top + last.bottom) / 2)!!.first
        }
    }

    private fun plain(word: String) = word.lowercase().trim { !it.isLetterOrDigit() }

    private companion object {
        const val REACH = 0.12f
    }
}
