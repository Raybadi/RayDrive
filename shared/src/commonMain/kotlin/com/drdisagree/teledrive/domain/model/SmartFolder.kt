package com.drdisagree.teledrive.domain.model


/** A saved search. What it holds is looked up each time, so it is never out of date. */
data class SmartFolder(
    val id: String,
    val name: String,
    val query: String,
    val category: FileCategory? = null,
    val tag: String? = null
)
