package com.drdisagree.teledrive.presentation.cleanup

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.drdisagree.teledrive.core.common.AppResult
import com.drdisagree.teledrive.core.media.PhotoCleanup
import com.drdisagree.teledrive.domain.model.DriveFile
import com.drdisagree.teledrive.domain.repository.TrashRepository
import com.drdisagree.teledrive.presentation.common.UiText
import com.drdisagree.teledrive.presentation.common.toUiText
import com.drdisagree.teledrive.presentation.preview.PreviewLists
import com.drdisagree.teledrive.presentation.preview.PreviewSequence
import com.drdisagree.teledrive.resources.Res
import com.drdisagree.teledrive.resources.cleanup_trashed
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class PhotoCleanupViewModel(
    private val cleanup: PhotoCleanup,
    private val trash: TrashRepository,
    private val previewLists: PreviewLists
) : ViewModel() {

    private val selection = MutableStateFlow<Set<String>>(emptySet())
    private val looking = MutableStateFlow<Int?>(0)

    private val _messages = MutableSharedFlow<UiText>(extraBufferCapacity = 4)
    val messages = _messages.asSharedFlow()

    val uiState: StateFlow<PhotoCleanupUiState> = combine(cleanup.observe(), looking, selection) { found, done, selected ->
        // The best of a group is never offered, so one always survives.
        val offered = found.similar.flatMap { it.photos.drop(1) } + found.blurred + found.screenshots
        PhotoCleanupUiState(found, done, selected intersect offered.mapTo(HashSet()) { it.id })
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), PhotoCleanupUiState())

    init {
        viewModelScope.launch {
            try {
                cleanup.look { looking.value = it }
            } finally {
                looking.value = null
            }
        }
    }

    fun toggle(id: String) = selection.update { if (id in it) it - id else it + id }

    fun toggleAll(ids: List<String>) = selection.update { if (it.containsAll(ids)) it - ids.toSet() else it + ids }

    fun trashSelected() {
        val ids = uiState.value.selection.toList()
        if (ids.isEmpty()) return
        viewModelScope.launch {
            when (val result = trash.moveFilesToTrash(ids)) {
                is AppResult.Success -> {
                    selection.value = emptySet()
                    _messages.tryEmit(UiText.PluralResource(Res.plurals.cleanup_trashed, ids.size, ids.size))
                }

                is AppResult.Failure -> _messages.tryEmit(result.error.toUiText())
            }
        }
    }

    fun sequenceOf(photos: List<DriveFile>): PreviewSequence = previewLists.keep(photos.map { it.id })
}
