package com.drdisagree.teledrive.domain.model


/** A file on its way from a link into the drive; [total] is null when the server does not say. */
data class LinkDownload(
    val id: String,
    val name: String,
    val done: Long = 0,
    val total: Long? = null
)
