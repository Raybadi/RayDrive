package com.drdisagree.teledrive.core.search

import com.drdisagree.teledrive.domain.model.ContentFilter
import com.drdisagree.teledrive.domain.model.FileQuerySpec
import com.drdisagree.teledrive.domain.model.SmartFolder

private val parser = SmartQueryParser()

/** What a smart folder holds right now, read the way the search screen reads the same words. */
fun SmartFolder.spec(): FileQuerySpec {
    val understood = query.takeIf { it.isNotBlank() }?.let(parser::parse)
    val content = understood?.filter ?: ContentFilter()
    return FileQuerySpec(
        content = tag?.let { content.copy(tags = content.tags + it, literalName = null) } ?: content,
        categories = listOfNotNull(category),
        showArchived = true
    )
}
