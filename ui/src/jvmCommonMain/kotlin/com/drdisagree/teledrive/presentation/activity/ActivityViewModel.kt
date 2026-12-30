package com.drdisagree.teledrive.presentation.activity

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.drdisagree.teledrive.core.automation.TemporaryFiles
import com.drdisagree.teledrive.core.common.AppResult
import com.drdisagree.teledrive.data.repository.ActivityLog
import com.drdisagree.teledrive.domain.model.Activity
import com.drdisagree.teledrive.domain.model.TemporaryFile
import com.drdisagree.teledrive.presentation.common.UiText
import com.drdisagree.teledrive.presentation.common.toUiText
import com.drdisagree.teledrive.resources.Res
import com.drdisagree.teledrive.resources.activity_undone_message
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class ActivityViewModel(private val log: ActivityLog, private val temporary: TemporaryFiles) : ViewModel() {

    val activities: StateFlow<List<Activity>?> = log.observe()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val expiring: StateFlow<List<TemporaryFile>> = temporary.observe()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _undoing = MutableStateFlow<Long?>(null)
    val undoing: StateFlow<Long?> = _undoing.asStateFlow()

    private val _messages = MutableSharedFlow<UiText>(extraBufferCapacity = 4)
    val messages: SharedFlow<UiText> = _messages.asSharedFlow()

    fun undo(id: Long) {
        if (!_undoing.compareAndSet(null, id)) return
        viewModelScope.launch {
            try {
                when (val result = withContext(NonCancellable) { log.undo(id) }) {
                    is AppResult.Success -> _messages.tryEmit(UiText.Resource(Res.string.activity_undone_message))
                    is AppResult.Failure -> _messages.tryEmit(result.error.toUiText())
                }
            } finally {
                _undoing.value = null
            }
        }
    }

    fun keep(fileId: String) = viewModelScope.launch { temporary.keep(listOf(fileId)) }

    fun clear() = viewModelScope.launch { log.clear() }
}
