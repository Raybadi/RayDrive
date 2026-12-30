package com.drdisagree.teledrive.presentation.sync

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.drdisagree.teledrive.core.common.AppResult
import com.drdisagree.teledrive.core.sync.FolderSync
import com.drdisagree.teledrive.data.repository.FolderPathResolver
import com.drdisagree.teledrive.domain.model.DriveFolder
import com.drdisagree.teledrive.domain.model.SyncPair
import com.drdisagree.teledrive.domain.repository.FileRepository
import com.drdisagree.teledrive.presentation.common.UiText
import com.drdisagree.teledrive.resources.Res
import com.drdisagree.teledrive.resources.sync_add_not_folder
import com.drdisagree.teledrive.resources.sync_add_overlaps
import com.drdisagree.teledrive.resources.sync_read_only
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class FolderSyncViewModel(
    private val sync: FolderSync,
    private val files: FileRepository,
    private val paths: FolderPathResolver
) : ViewModel() {

    val pairs: StateFlow<List<SyncPair>?> = sync.observe()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val busy: StateFlow<String?> = sync.busy

    private val _messages = MutableSharedFlow<UiText>(extraBufferCapacity = 4)
    val messages: SharedFlow<UiText> = _messages.asSharedFlow()

    suspend fun childFolders(parentId: String?): List<DriveFolder> =
        files.observeFolders(parentId, showHidden = false, showArchived = true).first()

    suspend fun createFolderIn(parentId: String?, name: String): Boolean =
        files.createFolder(parentId, name) is AppResult.Success

    suspend fun pathOf(folderId: String): String = paths.pathOf(folderId)

    /** At the top of the drive the folder gets a place of its own with the same name. */
    fun add(localPath: String, folderId: String?) {
        viewModelScope.launch {
            val name = localPath.trimEnd('/', '\\').substringAfterLast('/').substringAfterLast('\\').ifEmpty { "Sync" }
            val target = folderId ?: files.resolveImportFolder(name, null)
            val problem = if (target == null) FolderSync.AddProblem.READ_ONLY else sync.add(localPath, target)
            problem?.let {
                _messages.tryEmit(
                    UiText.Resource(
                        when (it) {
                            FolderSync.AddProblem.NOT_A_FOLDER -> Res.string.sync_add_not_folder
                            FolderSync.AddProblem.OVERLAPS -> Res.string.sync_add_overlaps
                            FolderSync.AddProblem.READ_ONLY -> Res.string.sync_read_only
                        }
                    )
                )
            }
        }
    }

    fun unreadable() = _messages.tryEmit(UiText.Resource(Res.string.sync_add_not_folder))

    fun setEnabled(id: String, enabled: Boolean) = viewModelScope.launch { sync.setEnabled(id, enabled) }

    fun runNow(id: String) = viewModelScope.launch { sync.run(id) }

    fun answer(id: String, remove: Boolean) = viewModelScope.launch { sync.answer(id, remove) }

    fun remove(id: String) = viewModelScope.launch { sync.remove(id) }
}
