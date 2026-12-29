package com.drdisagree.teledrive.presentation.search

import com.drdisagree.teledrive.domain.model.DriveFile
import com.drdisagree.teledrive.domain.model.DriveFolder
import com.drdisagree.teledrive.presentation.components.SelectionCapabilities

data class SearchUiState(
    val query: String = "",
    val filters: SearchFilters = SearchFilters(),
    val folders: List<DriveFolder> = emptyList(),
    val searched: Boolean = false,
    val selection: Set<String> = emptySet(),
    val selectedFiles: List<DriveFile> = emptyList(),
    val scopeName: String? = null,
    val scoped: Boolean = false,
    /** Parts of the query that were read as a filter, as typed. */
    val understood: List<String> = emptyList(),
    val tags: List<String> = emptyList(),
    val smart: Boolean = true
) {
    val canSave: Boolean get() = query.isNotBlank() || filters.category != null || filters.tag != null
    val selectionMode: Boolean get() = selection.isNotEmpty()
    val capabilities: SelectionCapabilities get() = SelectionCapabilities.of(selectedFiles)
    val allSelectedAvailableOffline: Boolean get() = selectionMode && !capabilities.anyNotAvailableOffline
    val soleFolderId: String? get() = selectedFiles.singleOrNull()?.folderId
    val allSelectedFavorite: Boolean get() = selectionMode && selectedFiles.all { it.isFavorite }
    val allSelectedArchived: Boolean get() = selectionMode && selectedFiles.all { it.isArchived }
}
