package com.drdisagree.teledrive.core.documents


/** Pages written the way printers take them, such as "1-3, 7, 5". */
object PageRange {

    /** Pages counted from 1 in the written order, each once; null when the text makes no sense. */
    fun parse(text: String, pageCount: Int): List<Int>? {
        val parts = text.split(',', ' ', ';').map { it.trim() }.filter { it.isNotEmpty() }
        val pages = parts.flatMap { part ->
            val ends = part.split('-', '–').map { it.trim().toIntOrNull() ?: return null }
            if (ends.any { it !in 1..pageCount }) return null
            when (ends.size) {
                1 -> ends
                2 -> if (ends[0] <= ends[1]) (ends[0]..ends[1]).toList() else (ends[0] downTo ends[1]).toList()
                else -> return null
            }
        }
        return pages.distinct().takeIf { it.isNotEmpty() }
    }
}
