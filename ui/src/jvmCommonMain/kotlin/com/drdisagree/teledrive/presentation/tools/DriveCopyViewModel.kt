package com.drdisagree.teledrive.presentation.tools

import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.drdisagree.teledrive.core.common.AppResult
import com.drdisagree.teledrive.data.repository.DriveCopies
import com.drdisagree.teledrive.domain.model.DriveChannel
import com.drdisagree.teledrive.domain.repository.ChannelRepository
import com.drdisagree.teledrive.presentation.common.UiText
import com.drdisagree.teledrive.presentation.common.toUiText
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class DriveCopyViewModel(private val copies: DriveCopies, channels: ChannelRepository) : ViewModel() {

    data class State(
        val progress: DriveCopies.Progress? = null,
        val album: DriveCopies.Album? = null,
        val result: DriveCopies.Result? = null,
        val problem: UiText? = null
    )

    private val _state = MutableStateFlow(State())
    val state: StateFlow<State> = _state.asStateFlow()

    /** Other drives that take files; null until they are read. */
    val targets: StateFlow<List<DriveChannel>?> = channels.observeChannels()
        .map { all -> all.filter { !it.isActive && it.role.canWrite } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private var job: Job? = null

    fun reset() {
        if (job?.isActive != true) _state.value = State()
    }

    fun shareAlbum(name: String, fileIds: List<String>) = start {
        when (val result = copies.shareAlbum(name, fileIds, ::show)) {
            is AppResult.Success -> _state.value = State(album = result.value, result = result.value.result)
            is AppResult.Failure -> _state.value = State(problem = result.error.toUiText())
        }
    }

    fun copyTo(chatId: Long, fileIds: List<String>) = start {
        when (val result = copies.copy(fileIds, chatId, ::show)) {
            is AppResult.Success -> _state.value = State(result = result.value)
            is AppResult.Failure -> _state.value = State(problem = result.error.toUiText())
        }
    }

    fun cancel() {
        job?.cancel()
        _state.value = State()
    }

    private fun show(progress: DriveCopies.Progress) = _state.update { it.copy(progress = progress) }

    private fun start(block: suspend () -> Unit) {
        if (job?.isActive == true) return
        _state.value = State(progress = DriveCopies.Progress(0, 0, ""))
        job = viewModelScope.launch { block() }
    }
}
