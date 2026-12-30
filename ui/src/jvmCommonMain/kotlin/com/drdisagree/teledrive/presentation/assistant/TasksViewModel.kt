package com.drdisagree.teledrive.presentation.assistant

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.drdisagree.teledrive.core.ai.AiAccountStore
import com.drdisagree.teledrive.core.ai.AssistantTasks
import com.drdisagree.teledrive.domain.model.AssistantTask
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class TasksViewModel(private val tasks: AssistantTasks, accounts: AiAccountStore) : ViewModel() {

    /** Null until they are read. */
    val all: StateFlow<List<AssistantTask>?> = tasks.observe()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val running: StateFlow<String?> = tasks.running

    val ready: StateFlow<Boolean> = accounts.observeAll().map { it.active != null }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), true)

    fun save(id: String?, title: String, prompt: String, minuteOfDay: Int, days: Set<Int>, enabled: Boolean) {
        viewModelScope.launch { withContext(NonCancellable) { tasks.save(id, title, prompt, minuteOfDay, days, enabled) } }
    }

    fun setEnabled(id: String, enabled: Boolean) {
        viewModelScope.launch { withContext(NonCancellable) { tasks.setEnabled(id, enabled) } }
    }

    fun remove(id: String) {
        viewModelScope.launch { withContext(NonCancellable) { tasks.remove(id) } }
    }

    fun runNow(id: String) = tasks.runNow(id)
}
