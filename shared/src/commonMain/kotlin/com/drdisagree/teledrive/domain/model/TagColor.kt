package com.drdisagree.teledrive.domain.model

enum class TagColor {
    RED,
    ORANGE,
    YELLOW,
    GREEN,
    TEAL,
    BLUE,
    PURPLE,
    PINK;

    companion object {
        fun at(index: Int): TagColor = entries[index.mod(entries.size)]

        /** So a tag made on another device gets the same color here before anyone picks one. */
        fun forName(name: String): TagColor {
            val sum = name.lowercase().fold(7) { sum, char -> sum * 31 + char.code }
            // 31 is one off a multiple of eight, so without mixing most names land on the same few colors.
            return at((sum * -0x61c88647) ushr 29)
        }
    }
}
