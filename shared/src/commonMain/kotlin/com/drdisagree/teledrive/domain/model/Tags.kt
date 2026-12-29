package com.drdisagree.teledrive.domain.model

/**
 * A file's tags are packed as "|Work|Tax 2026|" in one column, so a single LIKE finds a whole tag
 * and never part of another one.
 */
object Tags {

    const val MAX_LENGTH = 24
    const val MAX_PER_FILE = 6

    fun pack(tags: Collection<String>): String {
        val clean = tags.mapNotNull(::clean).distinctBy { it.lowercase() }.take(MAX_PER_FILE)
        return if (clean.isEmpty()) "" else clean.joinToString(SEPARATOR, SEPARATOR, SEPARATOR)
    }

    fun unpack(packed: String): List<String> = packed.split(SEPARATOR).filter { it.isNotEmpty() }

    /** Null when nothing usable is left of [name]. */
    fun clean(name: String): String? = name
        .replace(SEPARATOR, " ")
        .trim().trimStart('#')
        .replace(Regex("\\s+"), " ")
        .trim()
        .take(MAX_LENGTH)
        .trim()
        .takeIf { it.isNotEmpty() }

    private const val SEPARATOR = "|"
}
