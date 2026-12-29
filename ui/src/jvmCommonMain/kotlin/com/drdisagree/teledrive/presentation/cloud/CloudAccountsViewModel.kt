package com.drdisagree.teledrive.presentation.cloud

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.drdisagree.teledrive.core.cloud.CloudClients
import com.drdisagree.teledrive.core.cloud.CloudDrives
import com.drdisagree.teledrive.core.cloud.CloudException
import com.drdisagree.teledrive.core.cloud.CloudSyncEngine
import com.drdisagree.teledrive.domain.model.CloudAccount
import com.drdisagree.teledrive.domain.model.CloudJobCounts
import com.drdisagree.teledrive.domain.model.CloudMirrorCounts
import com.drdisagree.teledrive.domain.model.CloudProgress
import com.drdisagree.teledrive.domain.model.CloudProvider
import com.drdisagree.teledrive.domain.model.CloudQuota
import com.drdisagree.teledrive.domain.repository.SettingsRepository
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class CloudDriveState(
    val provider: CloudProvider,
    val account: CloudAccount? = null,
    val mirroring: Boolean = false,
    val mirrored: CloudMirrorCounts = CloudMirrorCounts(0, 0),
    val jobs: CloudJobCounts = CloudJobCounts(0, 0),
    val problem: CloudException.Reason? = null
)

class CloudAccountsViewModel(
    private val cloudDrives: CloudDrives,
    private val clients: CloudClients,
    engine: CloudSyncEngine,
    settingsRepository: SettingsRepository
) : ViewModel() {

    private val _messages = MutableSharedFlow<CloudMessage>(extraBufferCapacity = 4)
    val messages = _messages.asSharedFlow()

    private val _connecting = MutableStateFlow<CloudProvider?>(null)
    val connecting: StateFlow<CloudProvider?> = _connecting.asStateFlow()

    private val _quotas = MutableStateFlow<Map<CloudProvider, CloudQuota>>(emptyMap())
    val quotas: StateFlow<Map<CloudProvider, CloudQuota>> = _quotas.asStateFlow()

    val progress: StateFlow<CloudProgress?> = engine.progress

    private var signIn: Job? = null

    val drives: StateFlow<List<CloudDriveState>?> = combine(
        CloudProvider.entries.map { provider ->
            combine(
                cloudDrives.observeAccount(provider),
                settingsRepository.preferences.map { provider.name in it.cloudMirrorProviders }
                    .distinctUntilChanged(),
                cloudDrives.observeMirrorCounts(provider),
                cloudDrives.observeJobCounts(provider),
                engine.problems.map { it[provider] }.distinctUntilChanged()
            ) { account, mirroring, mirrored, jobs, problem ->
                CloudDriveState(provider, account, mirroring, mirrored, jobs, problem)
            }
        }
    ) { it.toList() }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    init {
        viewModelScope.launch {
            CloudProvider.entries.forEach { provider ->
                if (cloudDrives.savedClient(provider)?.expired == false) loadQuota(provider)
            }
        }
    }

    suspend fun savedClientId(provider: CloudProvider): String =
        cloudDrives.savedClient(provider)?.clientId.orEmpty()

    fun connect(
        provider: CloudProvider,
        clientId: String,
        clientSecret: String?,
        openUrl: (String) -> Unit
    ) {
        signIn?.cancel()
        _connecting.value = provider
        signIn = viewModelScope.launch {
            try {
                cloudDrives.connect(provider, clientId, clientSecret, openUrl)
                _messages.tryEmit(CloudMessage.Connected(provider))
                loadQuota(provider)
            } catch (e: CloudException) {
                _messages.tryEmit(
                    if (e.reason == CloudException.Reason.SIGN_IN || e.reason == CloudException.Reason.OTHER) {
                        CloudMessage.SignInFailed
                    } else {
                        CloudMessage.Problem(provider, e.reason)
                    }
                )
            } finally {
                _connecting.value = null
            }
        }
    }

    fun cancelConnecting() {
        signIn?.cancel()
        _connecting.value = null
    }

    fun disconnect(provider: CloudProvider) {
        viewModelScope.launch {
            cloudDrives.disconnect(provider)
            _quotas.update { it - provider }
        }
    }

    fun setMirroring(provider: CloudProvider, enabled: Boolean) {
        viewModelScope.launch { cloudDrives.setMirroring(provider, enabled) }
    }

    fun retryFailed(provider: CloudProvider) {
        viewModelScope.launch { cloudDrives.retryFailed(provider) }
    }

    fun clearFailed(provider: CloudProvider) {
        viewModelScope.launch { cloudDrives.clearFailed(provider) }
    }

    private suspend fun loadQuota(provider: CloudProvider) {
        try {
            val quota = clients[provider].quota()
            _quotas.update { it + (provider to quota) }
        } catch (_: CloudException) {
            /* The row simply shows no usage. */
        }
    }
}
