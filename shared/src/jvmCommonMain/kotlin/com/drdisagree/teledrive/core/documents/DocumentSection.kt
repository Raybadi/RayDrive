package com.drdisagree.teledrive.core.documents


/** A page, slide, sheet or chapter; [title] is null when the document is one long text. */
data class DocumentSection(val title: String?, val text: String)
