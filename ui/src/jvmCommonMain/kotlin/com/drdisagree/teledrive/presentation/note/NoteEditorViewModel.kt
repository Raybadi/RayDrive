package com.drdisagree.teledrive.presentation.note

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import com.drdisagree.teledrive.core.common.AppResult
import com.drdisagree.teledrive.core.files.Checklist
import com.drdisagree.teledrive.domain.repository.FileRepository
import com.drdisagree.teledrive.domain.repository.TransferRepository
import com.drdisagree.teledrive.presentation.common.UiText
import com.drdisagree.teledrive.presentation.common.toUiText
import com.drdisagree.teledrive.presentation.navigation.Route
import com.drdisagree.teledrive.resources.Res
import com.drdisagree.teledrive.resources.note_saved
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class NoteEditorViewModel(
    private val fileRepository: FileRepository,
    private val transferRepository: TransferRepository,
    savedStateHandle: SavedStateHandle
) : ViewModel() {

    private val route = savedStateHandle.toRoute<Route.NoteEditor>()

    private val _uiState = MutableStateFlow(NoteEditorUiState(isNew = route.fileId == null, asTasks = route.checklist))
    val uiState: StateFlow<NoteEditorUiState> = _uiState.asStateFlow()

    private val _messages = MutableSharedFlow<UiText>(extraBufferCapacity = 2)
    val messages = _messages.asSharedFlow()

    private val _saved = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
    val saved = _saved.asSharedFlow()

    init {
        val fileId = route.fileId
        if (fileId == null) {
            _uiState.update { it.copy(body = route.sharedText.orEmpty(), loading = false) }
        } else {
            viewModelScope.launch { load(fileId) }
        }
    }

    private suspend fun load(fileId: String) {
        when (val result = fileRepository.readNote(fileId)) {
            is AppResult.Success -> _uiState.update {
                it.copy(
                    title = route.title.orEmpty(), body = result.value, loading = false,
                    asTasks = Checklist.isIn(result.value)
                )
            }

            is AppResult.Failure -> {
                _messages.tryEmit(result.error.toUiText())
                _uiState.update { it.copy(loading = false) }
            }
        }
    }

    fun setTitle(value: String) = _uiState.update { it.copy(title = value, changed = true) }

    fun setBody(value: String) = _uiState.update { it.copy(body = value, changed = true) }

    fun setAsTasks(value: Boolean) = _uiState.update { it.copy(asTasks = value) }

    /** The note once it is in the drive, also when it was saved here a moment ago. */
    private var savedId = route.fileId

    /** Saves first, because a reminder needs a file it can be about. */
    fun remind() {
        val state = _uiState.value
        val known = savedId
        if (known != null && !state.changed) {
            _remind.tryEmit(known)
        } else {
            save { _remind.tryEmit(it) }
        }
    }

    private val _remind = MutableSharedFlow<String>(extraBufferCapacity = 1)
    val remind = _remind.asSharedFlow()

    fun save(then: ((String) -> Unit)? = null) {
        val state = _uiState.value
        if (state.saving || state.body.isBlank()) return
        _uiState.update { it.copy(saving = true) }
        viewModelScope.launch {
            val result = fileRepository.saveNote(
                fileId = savedId,
                folderId = route.folderId,
                title = state.title.trim(),
                body = state.body.trim()
            )
            when (result) {
                is AppResult.Success -> {
                    transferRepository.enqueueUpload(result.value)
                    savedId = result.value
                    _uiState.update { it.copy(changed = it.body != state.body || it.title != state.title, saving = false) }
                    if (then != null) {
                        then(result.value)
                    } else {
                        _messages.tryEmit(UiText.Resource(Res.string.note_saved))
                        _saved.tryEmit(Unit)
                    }
                }

                is AppResult.Failure -> {
                    _messages.tryEmit(result.error.toUiText())
                    _uiState.update { it.copy(saving = false) }
                }
            }
        }
    }
}
