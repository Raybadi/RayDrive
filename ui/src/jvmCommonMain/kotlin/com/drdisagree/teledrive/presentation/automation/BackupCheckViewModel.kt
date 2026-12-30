package com.drdisagree.teledrive.presentation.automation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.drdisagree.teledrive.core.transfer.BackupHealth
import com.drdisagree.teledrive.data.local.dao.FileCheckDao
import com.drdisagree.teledrive.data.mapper.toDomain
import com.drdisagree.teledrive.data.repository.ActiveChannel
import com.drdisagree.teledrive.domain.model.DriveFile
import com.drdisagree.teledrive.domain.model.FileCheckResult
import com.drdisagree.teledrive.presentation.preview.PreviewLists
import com.drdisagree.teledrive.presentation.preview.PreviewSequence
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class BackupCheckViewModel(
    private val health: BackupHealth,
    private val previewLists: PreviewLists,
    private val checks: FileCheckDao,
    private val activeChannel: ActiveChannel
) : ViewModel() {

    data class State(
        val running: Boolean = false,
        val progress: BackupHealth.Progress? = null,
        val unreachable: Boolean = false
    )

    private val _state = MutableStateFlow(State())
    val state: StateFlow<State> = _state.asStateFlow()

    @OptIn(ExperimentalCoroutinesApi::class)
    val lastChecked: StateFlow<Long?> = activeChannel.observe().flatMapLatest(checks::observeLastCheck)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val lost: StateFlow<List<DriveFile>> = filesWith(FileCheckResult.LOST)
    val repaired: StateFlow<List<DriveFile>> = filesWith(FileCheckResult.REPAIRED)

    @OptIn(ExperimentalCoroutinesApi::class)
    private fun filesWith(result: FileCheckResult): StateFlow<List<DriveFile>> = activeChannel.observe()
        .flatMapLatest { chatId -> checks.observe(chatId, result) }
        .map { rows -> rows.map { it.toDomain() }.filterNot { it.isHidden } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private var job: Job? = null

    fun start() {
        if (_state.value.running) return
        _state.value = State(running = true)
        job = viewModelScope.launch {
            try {
                val result = health.check { progress -> _state.update { it.copy(progress = progress) } }
                _state.update { it.copy(running = false, unreachable = result == null) }
            } finally {
                _state.update { it.copy(running = false) }
            }
        }
    }

    fun stop() {
        job?.cancel()
    }

    fun sequenceOf(list: List<DriveFile>): PreviewSequence = previewLists.keep(list.map { it.id })
}
