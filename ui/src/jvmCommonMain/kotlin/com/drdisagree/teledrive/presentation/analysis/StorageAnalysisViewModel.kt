package com.drdisagree.teledrive.presentation.analysis

import androidx.compose.foundation.layout.size
import androidx.compose.ui.semantics.selected
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.drdisagree.teledrive.core.common.AppResult
import com.drdisagree.teledrive.data.repository.StorageAnalyzer
import com.drdisagree.teledrive.domain.repository.TrashRepository
import com.drdisagree.teledrive.presentation.common.UiText
import com.drdisagree.teledrive.presentation.common.toUiText
import com.drdisagree.teledrive.resources.Res
import com.drdisagree.teledrive.resources.duplicates_trashed
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class StorageAnalysisViewModel(
    analyzer: StorageAnalyzer,
    private val trashRepository: TrashRepository
) : ViewModel() {

    private val selection = MutableStateFlow<Set<String>>(emptySet())

    private val _messages = MutableSharedFlow<UiText>(extraBufferCapacity = 4)
    val messages = _messages.asSharedFlow()

    val uiState: StateFlow<StorageAnalysisUiState> = combine(
        analyzer.observeLargest(),
        analyzer.observeFolderUsage(),
        analyzer.observeDuplicates(),
        selection
    ) { largest, folders, duplicates, selected ->
        val copies = duplicates.flatMapTo(HashSet()) { group -> group.copies.map { it.id } }
        StorageAnalysisUiState(
            loading = false,
            largest = largest,
            folders = folders,
            duplicates = duplicates,
            selection = selected.intersect(copies)
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), StorageAnalysisUiState())

    fun toggle(id: String) = selection.update { if (id in it) it - id else it + id }

    fun toggleAllExact() {
        val copies = uiState.value.exactCopies
        selection.update { if (it.containsAll(copies)) it - copies.toSet() else it + copies }
    }

    /** The kept copy of a group is never selectable, so one always survives. */
    fun trashSelected() {
        val ids = uiState.value.selection.toList()
        if (ids.isEmpty()) return
        viewModelScope.launch {
            when (val result = trashRepository.moveFilesToTrash(ids)) {
                is AppResult.Success -> {
                    selection.value = emptySet()
                    _messages.tryEmit(
                        UiText.PluralResource(Res.plurals.duplicates_trashed, ids.size, ids.size)
                    )
                }

                is AppResult.Failure -> _messages.tryEmit(result.error.toUiText())
            }
        }
    }
}
