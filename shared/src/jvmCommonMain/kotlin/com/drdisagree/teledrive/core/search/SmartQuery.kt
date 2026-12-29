package com.drdisagree.teledrive.core.search

import com.drdisagree.teledrive.domain.model.ContentFilter
import com.drdisagree.teledrive.domain.model.FileSortField
import com.drdisagree.teledrive.domain.model.SortDirection

data class SmartQuery(
    val filter: ContentFilter,
    /** The words that were read as a filter, as typed, for showing what was understood. */
    val understood: List<Clue> = emptyList(),
    val sortField: FileSortField? = null,
    val sortDirection: SortDirection? = null
) {
    data class Clue(val kind: Kind, val text: String)

    enum class Kind { TYPE, DATE, SIZE, TAG, STATUS, SORT }
}
