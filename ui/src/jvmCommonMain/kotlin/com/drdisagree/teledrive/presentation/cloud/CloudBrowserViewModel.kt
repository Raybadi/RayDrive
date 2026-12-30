package com.drdisagree.teledrive.presentation.cloud

import androidx.compose.ui.semantics.selected
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import com.drdisagree.teledrive.core.cloud.CloudClients
import com.drdisagree.teledrive.core.cloud.CloudDrives
import com.drdisagree.teledrive.core.cloud.CloudException
import com.drdisagree.teledrive.core.cloud.CloudSyncEngine
import com.drdisagree.teledrive.core.common.AppResult
import com.drdisagree.teledrive.domain.model.CloudEntry
import com.drdisagree.teledrive.domain.model.CloudJobCounts
import com.drdisagree.teledrive.domain.model.CloudProgress
import com.drdisagree.teledrive.domain.model.CloudProvider
import com.drdisagree.teledrive.domain.model.DriveFolder
import com.drdisagree.teledrive.domain.repository.FileRepository
import com.drdisagree.teledrive.presentation.common.UiText
import com.drdisagree.teledrive.presentation.common.toUiText
import com.drdisagree.teledrive.presentation.navigation.Route
import com.drdisagree.teledrive.resources.Res
import com.drdisagree.teledrive.resources.cloud_download_started
import com.drdisagree.teledrive.resources.cloud_error_expired
import com.drdisagree.teledrive.resources.cloud_error_network
import com.drdisagree.teledrive.resources.cloud_error_not_found
import com.drdisagree.teledrive.resources.cloud_import_started
import com.drdisagree.teledrive.resources.cloud_not_downloadable
import com.drdisagree.teledrive.resources.cloud_nothing_to_copy
import com.drdisagree.teledrive.resources.cloud_transfer_started
import com.drdisagree.teledrive.resources.cloud_upload_started
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.PluralStringResource

class CloudBrowserViewModel(
    savedStateHandle: SavedStateHandle,
    private val clients: CloudClients,
    private val cloudDrives: CloudDrives,
    private val fileRepository: FileRepository,
    engine: CloudSyncEngine
) : ViewModel() {

    private val provider =
        CloudProvider.of(savedStateHandle.toRoute<Route.CloudBrowser>().provider)
            ?: CloudProvider.GOOGLE_DRIVE

    private val _uiState = MutableStateFlow(CloudBrowserUiState(provider))
    val uiState: StateFlow<CloudBrowserUiState> = _uiState.asStateFlow()

    private val _messages = MutableSharedFlow<UiText>(extraBufferCapacity = 4)
    val messages = _messages.asSharedFlow()

    val jobs: StateFlow<CloudJobCounts> = cloudDrives.observeJobCounts(provider)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), CloudJobCounts(0, 0))

    val progress: StateFlow<CloudProgress?> = engine.progress
        .map { current -> current?.takeIf { it.provider == provider } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** The other drive, once it is signed in. */
    val transferTarget: StateFlow<CloudProvider?> = CloudProvider.entries.first { it != provider }
        .let { other ->
            cloudDrives.observeAccount(other).map { account ->
                other.takeIf { account != null && !account.signInExpired }
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private var loading: Job? = null

    init {
        refresh()
    }

    fun refresh() {
        loading?.cancel()
        _uiState.update {
            it.copy(
                loading = true, loadingMore = false, problem = null,
                entries = emptyList(), nextPage = null, selection = emptySet()
            )
        }
        loading = viewModelScope.launch {
            try {
                val page = clients[provider].list(_uiState.value.folderId)
                _uiState.update {
                    it.copy(loading = false, entries = page.entries.sorted(), nextPage = page.nextPage)
                }
            } catch (e: CloudException) {
                _uiState.update { it.copy(loading = false, problem = e.reason) }
            }
        }
    }

    fun loadMore() {
        val page = _uiState.value.nextPage ?: return
        if (_uiState.value.loadingMore) return
        _uiState.update { it.copy(loadingMore = true) }
        loading = viewModelScope.launch {
            try {
                val more = clients[provider].list(_uiState.value.folderId, page)
                _uiState.update { state ->
                    state.copy(
                        loadingMore = false,
                        entries = (state.entries + more.entries).distinctBy { it.id }.sorted(),
                        nextPage = more.nextPage
                    )
                }
            } catch (e: CloudException) {
                _uiState.update { it.copy(loadingMore = false) }
                _messages.tryEmit(e.toMessage())
            }
        }
    }

    fun open(entry: CloudEntry) {
        when {
            _uiState.value.selection.isNotEmpty() -> toggle(entry)
            entry.isFolder -> {
                _uiState.update { it.copy(path = it.path + CloudFolder(entry.id, entry.name)) }
                refresh()
            }

            else -> toggle(entry)
        }
    }

    /** False at the top of the drive, where back leaves the screen. */
    fun goUp(): Boolean {
        val state = _uiState.value
        if (state.selection.isNotEmpty()) {
            clearSelection()
            return true
        }
        if (state.path.isEmpty()) return false
        _uiState.update { it.copy(path = it.path.dropLast(1)) }
        refresh()
        return true
    }

    fun toggle(entry: CloudEntry) {
        if (!entry.downloadable) {
            _messages.tryEmit(UiText.Resource(Res.string.cloud_not_downloadable))
            return
        }
        _uiState.update {
            it.copy(selection = if (entry.id in it.selection) it.selection - entry.id else it.selection + entry.id)
        }
    }

    fun clearSelection() = _uiState.update { it.copy(selection = emptySet()) }

    fun importSelected(targetFolderId: String?) = copySelected(Res.plurals.cloud_import_started) {
        cloudDrives.import(provider, it, targetFolderId)
    }

    fun transferSelected(target: CloudProvider, folderId: String?) =
        copySelected(Res.plurals.cloud_transfer_started) {
            cloudDrives.transfer(provider, it, target, folderId)
        }

    suspend fun remoteFolders(target: CloudProvider, parentId: String?): List<DriveFolder> = try {
        buildList {
            var page: String? = null
            do {
                val listed = clients[target].list(parentId, page)
                addAll(listed.entries.filter { it.isFolder })
                page = listed.nextPage
            } while (page != null)
        }.sorted().map { it.asFolder(parentId) }
    } catch (e: CloudException) {
        _messages.tryEmit(e.toMessage())
        emptyList()
    }

    suspend fun createRemoteFolder(target: CloudProvider, parentId: String?, name: String): Boolean = try {
        clients[target].createFolder(parentId, name)
        true
    } catch (e: CloudException) {
        _messages.tryEmit(e.toMessage())
        false
    }

    /** Lets the drive's own folder picker browse the other service. */
    private fun CloudEntry.asFolder(parentId: String?) = DriveFolder(
        id = id, parentId = parentId, name = name, isHidden = false, isArchived = false,
        isFavorite = false, trashedAt = null, createdAt = 0, modifiedAt = modifiedAt ?: 0
    )

    fun downloadSelected() = copySelected(Res.plurals.cloud_download_started) {
        cloudDrives.download(provider, it)
    }

    fun upload(references: List<String>) {
        if (references.isEmpty()) return
        val folderId = _uiState.value.folderId
        viewModelScope.launch {
            announce(Res.plurals.cloud_upload_started, cloudDrives.upload(provider, references, folderId))
        }
    }

    fun retryFailed() {
        viewModelScope.launch { cloudDrives.retryFailed(provider) }
    }

    fun clearFailed() {
        viewModelScope.launch { cloudDrives.clearFailed(provider) }
    }

    suspend fun childFolders(parentId: String?): List<DriveFolder> =
        fileRepository.observeFolders(parentId, showHidden = false, showArchived = false).first()

    suspend fun createFolder(parentId: String?, name: String): Boolean =
        when (val result = fileRepository.createFolder(parentId, name)) {
            is AppResult.Success -> true
            is AppResult.Failure -> {
                _messages.tryEmit(result.error.toUiText())
                false
            }
        }

    private fun copySelected(
        started: PluralStringResource,
        copy: suspend (List<CloudEntry>) -> Int
    ) {
        val selected = _uiState.value.selected
        if (selected.isEmpty()) return
        _uiState.update { it.copy(preparing = true, selection = emptySet()) }
        viewModelScope.launch {
            try {
                announce(started, copy(selected))
            } catch (e: CloudException) {
                _messages.tryEmit(e.toMessage())
            } finally {
                _uiState.update { it.copy(preparing = false) }
            }
        }
    }

    private fun announce(started: PluralStringResource, count: Int) {
        _messages.tryEmit(
            if (count == 0) UiText.Resource(Res.string.cloud_nothing_to_copy)
            else UiText.PluralResource(started, count, count)
        )
    }

    private fun CloudException.toMessage(): UiText = UiText.Resource(
        when (reason) {
            CloudException.Reason.SIGN_IN -> Res.string.cloud_error_expired
            CloudException.Reason.NOT_FOUND -> Res.string.cloud_error_not_found
            else -> Res.string.cloud_error_network
        }
    )

    private fun List<CloudEntry>.sorted(): List<CloudEntry> =
        sortedWith(compareByDescending<CloudEntry> { it.isFolder }.thenBy { it.name.lowercase() })
}
