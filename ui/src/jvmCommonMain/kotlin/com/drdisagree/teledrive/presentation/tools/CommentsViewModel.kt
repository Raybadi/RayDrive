package com.drdisagree.teledrive.presentation.tools

import kotlinx.coroutines.flow.update
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.drdisagree.teledrive.core.common.AppResult
import com.drdisagree.teledrive.data.repository.FileTalk
import com.drdisagree.teledrive.domain.model.DriveComment
import com.drdisagree.teledrive.presentation.common.UiText
import com.drdisagree.teledrive.presentation.common.toUiText
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

class CommentsViewModel(private val talk: FileTalk) : ViewModel() {

    data class State(
        val loading: Boolean = true,
        val on: Boolean = false,
        val mayTurnOn: Boolean = false,
        val busy: Boolean = false,
        val comments: List<DriveComment> = emptyList(),
        val problem: UiText? = null
    )

    private val _state = MutableStateFlow(State())
    val state: StateFlow<State> = _state.asStateFlow()

    /** Telegram's search needs a moment to find what was just written. */
    private var fresh = emptyList<DriveComment>()

    fun load(fileId: String) = viewModelScope.launch {
        val mayTurnOn = talk.drive()?.isOwn == true
        when (val on = talk.isOn()) {
            is AppResult.Failure -> _state.update { it.copy(loading = false, problem = on.error.toUiText()) }
            is AppResult.Success -> {
                _state.update { it.copy(on = on.value, mayTurnOn = mayTurnOn) }
                if (on.value) read(fileId) else _state.update { it.copy(loading = false) }
            }
        }
    }

    private suspend fun read(fileId: String) {
        when (val result = talk.of(fileId)) {
            is AppResult.Failure -> _state.update { it.copy(loading = false, problem = result.error.toUiText()) }
            is AppResult.Success -> {
                val found = result.value
                fresh = fresh.filter { mine -> found.none { it.isMine && it.text == mine.text && it.sentAt >= mine.sentAt - MINUTE } }
                _state.update { it.copy(loading = false, comments = found + fresh, problem = null) }
            }
        }
    }

    fun turnOn(fileId: String) = work {
        talk.turnOn().also { if (it is AppResult.Success) _state.update { state -> state.copy(on = true) } }
            .also { read(fileId) }
    }

    fun send(fileId: String, text: String, onSent: () -> Unit) = work {
        talk.add(fileId, text).also { result ->
            if (result is AppResult.Success) {
                fresh = fresh + result.value
                _state.update { it.copy(comments = it.comments + result.value) }
                onSent()
            }
        }
    }

    fun remove(comment: DriveComment) = work {
        talk.remove(comment.id).also { result ->
            if (result is AppResult.Success) {
                fresh = fresh - comment
                _state.update { state -> state.copy(comments = state.comments - comment) }
            }
        }
    }

    private fun work(block: suspend () -> AppResult<*>) {
        if (_state.value.busy) return
        _state.update { it.copy(busy = true, problem = null) }
        viewModelScope.launch {
            val result = block()
            _state.update { it.copy(busy = false, problem = (result as? AppResult.Failure)?.error?.toUiText()) }
        }
    }

    private companion object {
        const val MINUTE = 60_000L
    }
}
