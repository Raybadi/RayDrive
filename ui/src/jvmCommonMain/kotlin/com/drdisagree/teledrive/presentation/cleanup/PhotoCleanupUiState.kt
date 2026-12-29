package com.drdisagree.teledrive.presentation.cleanup

import com.drdisagree.teledrive.domain.model.PhotoCleanupList

data class PhotoCleanupUiState(
    /** Null until it was worked out. */
    val found: PhotoCleanupList? = null,
    /** How many photos were looked at so far; null when that is finished. */
    val looking: Int? = null,
    val selection: Set<String> = emptySet()
) {
    val selectedBytes: Long
        get() = found?.let { list ->
            (list.similar.flatMap { it.photos } + list.blurred + list.screenshots).distinctBy { it.id }
                .filter { it.id in selection }.sumOf { it.sizeBytes }
        } ?: 0
}
