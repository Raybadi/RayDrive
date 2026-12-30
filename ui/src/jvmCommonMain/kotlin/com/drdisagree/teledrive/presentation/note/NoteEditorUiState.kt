package com.drdisagree.teledrive.presentation.note

data class NoteEditorUiState(
    val title: String = "",
    val body: String = "",
    val loading: Boolean = true,
    val saving: Boolean = false,
    val isNew: Boolean = true,
    /** Shown as a list to tick off instead of as text. */
    val asTasks: Boolean = false,
    val changed: Boolean = false
)
