package com.drdisagree.teledrive.presentation.search

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import androidx.paging.PagingData
import androidx.paging.cachedIn
import com.drdisagree.teledrive.core.common.AppResult
import com.drdisagree.teledrive.core.search.SmartQuery
import com.drdisagree.teledrive.core.search.SmartQueryParser
import com.drdisagree.teledrive.domain.model.ContentFilter
import com.drdisagree.teledrive.domain.model.DriveFile
import com.drdisagree.teledrive.domain.model.DriveFolder
import com.drdisagree.teledrive.domain.model.FileCategory
import com.drdisagree.teledrive.domain.model.FileQuerySpec
import com.drdisagree.teledrive.domain.model.FileSortField
import com.drdisagree.teledrive.domain.model.SmartFolder
import com.drdisagree.teledrive.domain.model.SortDirection
import com.drdisagree.teledrive.domain.repository.FileRepository
import com.drdisagree.teledrive.domain.repository.SettingsRepository
import com.drdisagree.teledrive.domain.repository.SmartFolderRepository
import com.drdisagree.teledrive.domain.repository.TagRepository
import com.drdisagree.teledrive.domain.repository.TransferRepository
import com.drdisagree.teledrive.domain.repository.TrashRepository
import com.drdisagree.teledrive.domain.usecase.MakeAvailableOfflineUseCase
import com.drdisagree.teledrive.presentation.common.UiText
import com.drdisagree.teledrive.presentation.common.UserNotices
import com.drdisagree.teledrive.presentation.common.folderPathOf
import com.drdisagree.teledrive.presentation.common.toUiText
import com.drdisagree.teledrive.presentation.components.FileInfoTarget
import com.drdisagree.teledrive.presentation.files.RenameTarget
import com.drdisagree.teledrive.presentation.files.ShareRequest
import com.drdisagree.teledrive.presentation.navigation.Route
import com.drdisagree.teledrive.presentation.preview.PreviewLists
import com.drdisagree.teledrive.presentation.preview.PreviewSequence
import com.drdisagree.teledrive.resources.Res
import com.drdisagree.teledrive.resources.files_copied_all
import com.drdisagree.teledrive.resources.files_copied_partial
import com.drdisagree.teledrive.resources.files_share_needs_local
import com.drdisagree.teledrive.resources.message_moved_count
import com.drdisagree.teledrive.resources.smart_folder_saved
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapNotNull
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Queries only the local index; nothing remote happens while typing. */
@OptIn(ExperimentalCoroutinesApi::class, FlowPreview::class)
class SearchViewModel(
    savedStateHandle: SavedStateHandle,
    private val fileRepository: FileRepository,
    private val trashRepository: TrashRepository,
    private val transferRepository: TransferRepository,
    private val makeAvailableOffline: MakeAvailableOfflineUseCase,
    private val notices: UserNotices,
    settingsRepository: SettingsRepository,
    tagRepository: TagRepository,
    private val previewLists: PreviewLists,
    private val smartFolders: SmartFolderRepository
) : ViewModel() {

    private val selection = MutableStateFlow<Set<String>>(emptySet())
    private val _clickSelection = MutableStateFlow(false)
    val clickSelection: StateFlow<Boolean> = _clickSelection.asStateFlow()

    private val route = savedStateHandle.toRoute<Route.Search>()
    private val query = MutableStateFlow(route.text.orEmpty())

    /** Written in the same frame as the key press; going through [uiState] would lose fast typing. */
    var queryText by mutableStateOf(route.text.orEmpty())
        private set

    /** Nothing was asked for yet, so the keyboard may as well be open. */
    val startsEmpty: Boolean = route.text == null && route.category == null && route.tag == null
    private val filters = MutableStateFlow(
        SearchFilters(
            category = route.category
                ?.let { name -> FileCategory.entries.firstOrNull { it.name == name } },
            tag = route.tag
        )
    )
    private val scoped = MutableStateFlow(route.folderId != null)
    private val scopePath = route.folderId
        ?.let { fileRepository.observeFolderPath(it) }
        ?: flowOf(emptyList())
    private val scope = combine(scoped, scopePath) { on, path ->
        path.lastOrNull()?.takeIf { on }?.let { SearchScope(it.id, path.any { folder -> folder.isHidden }) }
    }.distinctUntilChanged()
    private val parser = SmartQueryParser()
    private val smart = settingsRepository.preferences.map { it.smartSearch }.distinctUntilChanged()
    private val reading: Flow<Pair<String, SmartQuery?>> = combine(
        query.debounce(250.milliseconds).distinctUntilChanged(),
        smart
    ) { text, on -> text to if (on && text.isNotBlank()) parser.parse(text) else null }
    private var shownSpec: FileQuerySpec? = null

    private val searchSpec: Flow<FileQuerySpec?> = combine(
        reading,
        filters,
        scope
    ) { (text, understood), filterValues, searchScope ->
        if (text.isBlank() && filterValues.category == null &&
            !filterValues.backedUpOnly && !filterValues.notBackedUpOnly &&
            filterValues.minSizeMb == null && filterValues.tag == null
        ) {
            null
        } else {
            FileQuerySpec(
                nameQuery = text.takeIf { it.isNotBlank() && understood == null },
                content = (understood?.filter ?: ContentFilter()).withTag(filterValues.tag),
                categories = filterValues.category?.let { listOf(it) } ?: emptyList(),
                backedUpOnly = filterValues.backedUpOnly,
                notBackedUpOnly = filterValues.notBackedUpOnly,
                minSizeBytes = filterValues.minSizeMb?.let { it.toLong() * 1024 * 1024 },
                underFolderId = searchScope?.folderId,
                showHidden = searchScope?.hidden == true,
                showArchived = true,
                sortField = understood?.sortField ?: filterValues.sortField,
                sortDirection = understood?.sortDirection ?: filterValues.sortDirection
            )
        }
    }.distinctUntilChanged().onEach { shownSpec = it }

    private fun ContentFilter.withTag(tag: String?): ContentFilter? =
        (if (tag == null) this else copy(tags = tags + tag, literalName = null)).takeUnless { it == ContentFilter() }

    /** So paging sideways in a preview walks exactly these results. */
    fun previewSequence(): PreviewSequence = shownSpec?.let(previewLists::keep) ?: PreviewSequence()

    val pagedResults: Flow<PagingData<DriveFile>> = searchSpec
        .flatMapLatest { spec -> spec?.let(fileRepository::pagedFiles) ?: flowOf(PagingData.empty()) }
        .cachedIn(viewModelScope)

    private val selectedFiles: Flow<List<DriveFile>> = selection.flatMapLatest { ids ->
        fileRepository.observeFilesByIds(ids.toList())
    }

    private val folderResults = combine(
        query.debounce(250.milliseconds).distinctUntilChanged(),
        filters,
        scope
    ) { text, filterValues, searchScope -> Triple(text, filterValues, searchScope) }
        .flatMapLatest { (text, filterValues, searchScope) ->
            val fileOnlyFilterActive = filterValues.category != null ||
                    filterValues.backedUpOnly ||
                    filterValues.notBackedUpOnly ||
                    filterValues.minSizeMb != null ||
                    filterValues.tag != null
            if (text.isBlank() || fileOnlyFilterActive) {
                flowOf(emptyList())
            } else {
                fileRepository.searchFolders(
                    text,
                    showHidden = searchScope?.hidden == true,
                    showArchived = true,
                    underFolderId = searchScope?.folderId
                )
            }
        }

    private val base: Flow<SearchUiState> = combine(
        query,
        filters,
        folderResults
    ) { text, filterValues, folderList ->
        SearchUiState(
            query = text,
            filters = filterValues,
            folders = folderList,
            searched = text.isNotBlank() || filterValues != SearchFilters()
        )
    }

    val uiState: StateFlow<SearchUiState> = combine(
        base,
        combine(selection, selectedFiles) { selected, files -> selected to files },
        combine(scoped, scopePath, ::Pair),
        combine(reading, smart, ::Pair),
        tagRepository.observeTags()
    ) { state, (selected, files), (isScoped, path), (read, smartOn), tags ->
        state.copy(
            selection = selected,
            selectedFiles = files.filter { it.id in selected },
            scopeName = path.lastOrNull()?.name,
            scoped = isScoped,
            understood = read.second?.understood.orEmpty().map { it.text }.takeIf { state.query.isNotBlank() }.orEmpty(),
            tags = tags.filter { it.fileCount > 0 }.map { it.name },
            smart = smartOn
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SearchUiState())

    fun toggleSelection(id: String) {
        _clickSelection.update { false }
        selection.update { current -> if (id in current) current - id else current + id }
    }

    fun clearSelection() = selection.update { emptySet() }

    fun selectOnly(id: String, byClick: Boolean) {
        _clickSelection.update { byClick }
        selection.update { setOf(id) }
    }

    fun selectRange(ids: List<String>) {
        _clickSelection.update { false }
        selection.update { ids.toSet() }
    }

    fun selectAll() {
        _clickSelection.update { false }
        viewModelScope.launch {
            val spec = searchSpec.first() ?: return@launch
            selection.value = fileRepository.fileIds(spec).toSet()
        }
    }

    fun downloadSelected() {
        val ids = selection.value.toList()
        clearSelection()
        viewModelScope.launch { ids.forEach { transferRepository.enqueueDownload(it) } }
    }

    private val _shareRequests = MutableSharedFlow<ShareRequest>(extraBufferCapacity = 2)
    val shareRequests = _shareRequests.asSharedFlow()

    private val _renameTarget = MutableStateFlow<RenameTarget?>(null)
    val renameTarget: StateFlow<RenameTarget?> = _renameTarget.asStateFlow()

    private val _infoTarget = MutableStateFlow<FileInfoTarget?>(null)
    val infoTarget: StateFlow<FileInfoTarget?> = _infoTarget.asStateFlow()

    fun favoriteSelected(favorite: Boolean) {
        val ids = selection.value.toList()
        clearSelection()
        viewModelScope.launch { fileRepository.setFilesFavorite(ids, favorite) }
    }

    fun hideSelected() {
        val ids = selection.value.toList()
        clearSelection()
        viewModelScope.launch { fileRepository.setFilesHidden(ids, true) }
    }

    fun archiveSelected(archived: Boolean) {
        val ids = selection.value.toList()
        clearSelection()
        viewModelScope.launch { fileRepository.setFilesArchived(ids, archived) }
    }

    fun moveSelected(targetFolderId: String?) {
        val ids = selection.value.toList()
        clearSelection()
        viewModelScope.launch {
            when (val result = fileRepository.moveFiles(ids, targetFolderId)) {
                is AppResult.Success ->
                    notices.post(UiText.Resource(Res.string.message_moved_count, ids.size))

                is AppResult.Failure -> notices.post(result.error.toUiText())
            }
        }
    }

    fun copySelected(targetFolderId: String?) {
        val ids = selection.value.toList()
        clearSelection()
        viewModelScope.launch {
            when (val result = fileRepository.copyFiles(ids, targetFolderId)) {
                is AppResult.Success -> notices.post(
                    if (result.value == ids.size) {
                        UiText.Resource(Res.string.files_copied_all, result.value)
                    } else {
                        UiText.Resource(Res.string.files_copied_partial, result.value, ids.size)
                    }
                )

                is AppResult.Failure -> notices.post(result.error.toUiText())
            }
        }
    }

    fun shareSelected() {
        val files = uiState.value.selectedFiles
        if (files.isEmpty()) return
        clearSelection()
        val paths = files.mapNotNull { it.localPath }
        if (paths.size < files.size) {
            notices.post(UiText.Resource(Res.string.files_share_needs_local))
        }
        if (paths.isEmpty()) return
        val mimeType = files.map { it.mimeType }.distinct().singleOrNull() ?: "*/*"
        _shareRequests.tryEmit(ShareRequest(paths, mimeType))
    }

    fun requestRenameSelected() {
        val file = uiState.value.selectedFiles.singleOrNull() ?: return
        _renameTarget.value = RenameTarget(file.id, file.name, isFolder = false)
    }

    fun dismissRename() {
        _renameTarget.value = null
    }

    fun confirmRename(newName: String) {
        val target = _renameTarget.value ?: return
        _renameTarget.value = null
        clearSelection()
        viewModelScope.launch {
            val result = fileRepository.renameFile(target.id, newName)
            if (result is AppResult.Failure) notices.post(result.error.toUiText())
        }
    }

    fun showInfoForSelection() {
        val file = uiState.value.selectedFiles.singleOrNull() ?: return
        clearSelection()
        viewModelScope.launch {
            _infoTarget.value = FileInfoTarget(file, fileRepository.folderPathOf(file.folderId))
        }
    }

    fun dismissInfo() {
        _infoTarget.value = null
    }

    suspend fun childFolders(parentId: String?): List<DriveFolder> =
        fileRepository.observeFolders(parentId, showHidden = true, showArchived = true).first()

    suspend fun createFolderIn(parentId: String?, name: String): Boolean =
        when (val result = fileRepository.createFolder(parentId, name)) {
            is AppResult.Success -> true
            is AppResult.Failure -> {
                notices.post(result.error.toUiText())
                false
            }
        }

    fun setSelectedAvailableOffline(available: Boolean) {
        val ids = selection.value.toList()
        clearSelection()
        viewModelScope.launch { makeAvailableOffline(ids, available = available) }
    }

    fun trashSelected() {
        val ids = selection.value.toList()
        clearSelection()
        viewModelScope.launch {
            withContext(NonCancellable) { trashRepository.moveFilesToTrash(ids) }
        }
    }

    fun setQuery(value: String) {
        if (query.value != value) clearSelection()
        queryText = value
        query.update { value }
    }

    /** Saves the words, kind and tag that are being searched for right now. */
    fun saveSmartFolder(name: String) {
        val state = uiState.value
        viewModelScope.launch {
            smartFolders.save(SmartFolder("", name, state.query, state.filters.category, state.filters.tag))
            notices.post(UiText.Resource(Res.string.smart_folder_saved))
        }
    }

    fun toggleScope() {
        clearSelection()
        scoped.update { !it }
    }

    fun setCategory(category: FileCategory?) = updateFilters { it.copy(category = category) }

    fun setTag(tag: String?) = updateFilters { it.copy(tag = tag) }

    fun setBackedUpOnly(value: Boolean) = updateFilters {
        it.copy(backedUpOnly = value, notBackedUpOnly = if (value) false else it.notBackedUpOnly)
    }

    fun setNotBackedUpOnly(value: Boolean) = updateFilters {
        it.copy(notBackedUpOnly = value, backedUpOnly = if (value) false else it.backedUpOnly)
    }

    private fun updateFilters(transform: (SearchFilters) -> SearchFilters) {
        val updated = transform(filters.value)
        if (updated != filters.value) clearSelection()
        filters.value = updated
    }

    fun setSort(field: FileSortField, direction: SortDirection) = filters.update {
        it.copy(sortField = field, sortDirection = direction)
    }
}
