package com.drdisagree.teledrive.presentation.channels

import kotlinx.coroutines.flow.update
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.drdisagree.teledrive.core.common.AppResult
import com.drdisagree.teledrive.core.telegram.InvitedDrive
import com.drdisagree.teledrive.domain.model.DriveChannel
import com.drdisagree.teledrive.domain.repository.ChannelRepository
import com.drdisagree.teledrive.presentation.common.UiText
import com.drdisagree.teledrive.presentation.common.toUiText
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

class JoinDriveViewModel(private val channels: ChannelRepository) : ViewModel() {

    data class State(
        val busy: Boolean = false,
        val found: InvitedDrive? = null,
        val joined: DriveChannel? = null,
        val problem: UiText? = null
    )

    private val _state = MutableStateFlow(State())
    val state: StateFlow<State> = _state.asStateFlow()

    fun reset() {
        _state.value = State()
    }

    fun look(link: String) = run { channels.look(link).onValue { found -> _state.update { it.copy(found = found) } } }

    fun join(link: String) = run {
        channels.join(link).onValue { drive ->
            channels.switchTo(drive.chatId)
            _state.update { it.copy(joined = drive) }
        }
    }

    private inline fun <T> AppResult<T>.onValue(use: (T) -> Unit) = when (this) {
        is AppResult.Success -> use(value)
        is AppResult.Failure -> _state.update { it.copy(problem = error.toUiText()) }
    }

    private fun run(block: suspend () -> Unit) {
        if (_state.value.busy) return
        _state.update { it.copy(busy = true, problem = null) }
        viewModelScope.launch {
            try {
                block()
            } finally {
                _state.update { it.copy(busy = false) }
            }
        }
    }
}
