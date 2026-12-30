package com.drdisagree.teledrive.domain.model


data class Activity(
    val id: Long,
    val kind: ActivityKind,
    val title: String,
    val detail: String?,
    val count: Int,
    val canUndo: Boolean,
    val undone: Boolean,
    val createdAt: Long
)
