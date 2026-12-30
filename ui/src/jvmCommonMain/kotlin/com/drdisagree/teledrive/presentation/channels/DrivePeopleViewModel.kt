package com.drdisagree.teledrive.presentation.channels

import kotlinx.coroutines.flow.update
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.drdisagree.teledrive.core.common.AppResult
import com.drdisagree.teledrive.domain.model.DriveMember
import com.drdisagree.teledrive.domain.model.DriveRole
import com.drdisagree.teledrive.domain.repository.ChannelRepository
import com.drdisagree.teledrive.presentation.common.UiText
import com.drdisagree.teledrive.presentation.common.toUiText
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** Who can reach one drive. */
class DrivePeopleViewModel(private val channels: ChannelRepository) : ViewModel() {

    data class State(
        val people: List<DriveMember>? = null,
        val link: String? = null,
        val busy: Boolean = false,
        val problem: UiText? = null
    )

    private val _state = MutableStateFlow(State())
    val state: StateFlow<State> = _state.asStateFlow()

    fun open(chatId: Long) {
        _state.value = State()
        load(chatId)
    }

    private fun load(chatId: Long) = working { refresh(chatId) }

    private suspend fun refresh(chatId: Long) {
        when (val result = channels.members(chatId)) {
            is AppResult.Success -> _state.update { it.copy(people = result.value) }
            is AppResult.Failure -> _state.update { it.copy(problem = result.error.toUiText()) }
        }
    }

    fun invite(chatId: Long) = working {
        when (val result = channels.inviteLink(chatId)) {
            is AppResult.Success -> _state.update { it.copy(link = result.value) }
            is AppResult.Failure -> _state.update { it.copy(problem = result.error.toUiText()) }
        }
    }

    fun revoke(chatId: Long) = change(chatId) { channels.revokeInvites(chatId).also { done -> if (done is AppResult.Success) forgetLink() } }

    fun setRole(chatId: Long, userId: Long, role: DriveRole) = change(chatId) { channels.setRole(chatId, userId, role) }

    fun remove(chatId: Long, userId: Long) =
        change(chatId) { channels.removeMember(chatId, userId).also { done -> if (done is AppResult.Success) forgetLink() } }

    private fun forgetLink() = _state.update { it.copy(link = null) }

    private fun change(chatId: Long, block: suspend () -> AppResult<Unit>) = working {
        val result = block()
        refresh(chatId)
        if (result is AppResult.Failure) _state.update { it.copy(problem = result.error.toUiText()) }
    }

    private fun working(block: suspend () -> Unit) {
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
