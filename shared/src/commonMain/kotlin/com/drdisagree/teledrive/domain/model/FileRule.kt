package com.drdisagree.teledrive.domain.model


data class FileRule(
    val id: String,
    /** In the words smart search understands, such as "pdf invoice". */
    val condition: String,
    val targetFolderId: String?,
    val tags: List<String>,
    val favorite: Boolean,
    val enabled: Boolean
) {
    val doesSomething: Boolean get() = targetFolderId != null || tags.isNotEmpty() || favorite
}
