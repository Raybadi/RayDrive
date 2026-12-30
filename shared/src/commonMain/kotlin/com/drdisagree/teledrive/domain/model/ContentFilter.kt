package com.drdisagree.teledrive.domain.model

/**
 * What a file must be to match, on top of where it is. [literalName] is a second way in: a file
 * whose name simply contains it matches whatever the other fields say.
 */
data class ContentFilter(
    /** Each must appear in the name, a tag, the folder name or the words read from the file. */
    val terms: List<String> = emptyList(),
    val tags: List<String> = emptyList(),
    val categories: List<FileCategory> = emptyList(),
    val extensions: List<String> = emptyList(),
    val minSizeBytes: Long? = null,
    val maxSizeBytes: Long? = null,
    /** When a photo was taken, or a file created. */
    val createdAfter: Long? = null,
    val createdBefore: Long? = null,
    val favoritesOnly: Boolean = false,
    val notBackedUpOnly: Boolean = false,
    val literalName: String? = null
) {
    val isEmpty: Boolean get() = this == ContentFilter(literalName = literalName)
}
