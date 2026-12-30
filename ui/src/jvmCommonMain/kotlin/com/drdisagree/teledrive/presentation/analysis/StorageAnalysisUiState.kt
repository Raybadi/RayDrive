package com.drdisagree.teledrive.presentation.analysis

import com.drdisagree.teledrive.domain.model.DriveFile
import com.drdisagree.teledrive.domain.model.DuplicateGroup
import com.drdisagree.teledrive.domain.model.FolderUsage
import kotlinx.coroutines.flow.map

data class StorageAnalysisUiState(
    val loading: Boolean = true,
    val largest: List<DriveFile> = emptyList(),
    val folders: List<FolderUsage> = emptyList(),
    val duplicates: List<DuplicateGroup> = emptyList(),
    val selection: Set<String> = emptySet()
) {
    val selectedBytes: Long
        get() = duplicates.sumOf { group ->
            group.copies.filter { it.id in selection }.sumOf { it.sizeBytes }
        }

    val exactCopies: List<String>
        get() = duplicates.filter { it.exact }.flatMap { group -> group.copies.map { it.id } }
}
