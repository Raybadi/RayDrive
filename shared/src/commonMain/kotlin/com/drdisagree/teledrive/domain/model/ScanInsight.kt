package com.drdisagree.teledrive.domain.model


/** What the words on a scanned page tell; everything is only a suggestion. */
data class ScanInsight(
    val name: String,
    /** The day something is due or runs out, as the start of that day. */
    val dueAt: Long? = null,
    val tag: String? = null
)
