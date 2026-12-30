package com.drdisagree.teledrive.presentation.assistant

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.drdisagree.teledrive.core.ai.AiAccount
import com.drdisagree.teledrive.core.ai.AiAccountStore
import com.drdisagree.teledrive.core.ai.AiAccounts
import com.drdisagree.teledrive.core.ai.AiClients
import com.drdisagree.teledrive.core.ai.AiException
import com.drdisagree.teledrive.core.ai.AssistantMemories
import com.drdisagree.teledrive.core.search.PhotoLabels
import com.drdisagree.teledrive.domain.model.AiProvider
import com.drdisagree.teledrive.domain.model.AssistantMemory
import com.drdisagree.teledrive.domain.repository.FileTextRepository
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class AiSetupViewModel(
    private val store: AiAccountStore,
    private val clients: AiClients,
    private val remembered: AssistantMemories,
    texts: FileTextRepository,
    labels: PhotoLabels
) : ViewModel() {

    data class State(
        val checking: Boolean = false,
        /** Null until a key was accepted. */
        val models: List<String>? = null,
        val problem: AiException.Reason? = null
    )

    private val _state = MutableStateFlow(State())
    val state: StateFlow<State> = _state.asStateFlow()

    val accounts: StateFlow<AiAccounts> = store.observeAll()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), AiAccounts())

    val readPhotos: StateFlow<Int> = texts.observeReadCount()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)

    val labelledPhotos: StateFlow<Int> = labels.observeCount()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)

    val memories: StateFlow<List<AssistantMemory>> = remembered.observe()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun rememberThis(text: String) {
        viewModelScope.launch { withContext(NonCancellable) { remembered.add(text) } }
    }

    fun forget(id: Long) {
        viewModelScope.launch { withContext(NonCancellable) { remembered.remove(id) } }
    }

    private var job: Job? = null

    fun check(account: AiAccount) {
        job?.cancel()
        _state.value = State(checking = true)
        job = viewModelScope.launch {
            _state.value = try {
                State(models = clients.of(account).models())
            } catch (e: AiException) {
                State(problem = e.reason)
            }
        }
    }

    fun reset() {
        job?.cancel()
        _state.value = State()
    }

    fun save(account: AiAccount) {
        viewModelScope.launch { withContext(NonCancellable) { store.save(account) } }
    }

    fun use(provider: AiProvider) {
        viewModelScope.launch { store.use(provider) }
    }

    fun remove(provider: AiProvider) {
        viewModelScope.launch { withContext(NonCancellable) { store.remove(provider) } }
    }
}
