package com.drdisagree.teledrive.presentation.platform


/** [path] is a PDF this app owns; [text] is what was read from its pages, or empty. */
data class ScannedDocument(val path: String, val text: String)
