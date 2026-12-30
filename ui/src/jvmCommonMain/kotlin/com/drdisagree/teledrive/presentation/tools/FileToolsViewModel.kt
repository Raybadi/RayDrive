package com.drdisagree.teledrive.presentation.tools

import androidx.compose.material.icons.filled.Map
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.drdisagree.teledrive.core.cloud.CloudDrives
import com.drdisagree.teledrive.core.cloud.CloudException
import com.drdisagree.teledrive.core.common.AppError
import com.drdisagree.teledrive.core.common.AppResult
import com.drdisagree.teledrive.core.common.SafeLog
import com.drdisagree.teledrive.core.documents.PdfJobs
import com.drdisagree.teledrive.core.documents.PdfTools
import com.drdisagree.teledrive.core.files.FileImporter
import com.drdisagree.teledrive.core.media.queue.SleepTimer
import com.drdisagree.teledrive.domain.model.CloudProvider
import com.drdisagree.teledrive.domain.model.DriveFile
import com.drdisagree.teledrive.domain.model.FileCategory
import com.drdisagree.teledrive.domain.model.FileTag
import com.drdisagree.teledrive.domain.model.FileVersion
import com.drdisagree.teledrive.domain.model.Playlist
import com.drdisagree.teledrive.domain.model.SharedLink
import com.drdisagree.teledrive.domain.model.TagColor
import com.drdisagree.teledrive.domain.repository.ChannelRepository
import com.drdisagree.teledrive.domain.repository.FileRepository
import com.drdisagree.teledrive.domain.repository.FileTextRepository
import com.drdisagree.teledrive.domain.repository.FileVersionRepository
import com.drdisagree.teledrive.domain.repository.PlaylistRepository
import com.drdisagree.teledrive.domain.repository.TagRepository
import com.drdisagree.teledrive.domain.repository.TransferRepository
import com.drdisagree.teledrive.presentation.common.UiText
import com.drdisagree.teledrive.presentation.common.UserNotices
import com.drdisagree.teledrive.presentation.common.toUiText
import com.drdisagree.teledrive.resources.Res
import com.drdisagree.teledrive.resources.cloud_error_network
import com.drdisagree.teledrive.resources.pdf_failed
import com.drdisagree.teledrive.resources.pdf_made
import com.drdisagree.teledrive.resources.pdf_making
import com.drdisagree.teledrive.resources.playlists_added
import com.drdisagree.teledrive.resources.playlists_only_media
import com.drdisagree.teledrive.resources.rename_many_done
import com.drdisagree.teledrive.resources.share_link_copied
import com.drdisagree.teledrive.resources.share_link_failed
import com.drdisagree.teledrive.resources.share_link_removed
import com.drdisagree.teledrive.resources.versions_replaced
import com.drdisagree.teledrive.resources.versions_restored
import com.drdisagree.teledrive.resources.versions_split
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class FileToolsViewModel(
    private val files: FileRepository,
    private val tags: TagRepository,
    private val playlists: PlaylistRepository,
    private val versions: FileVersionRepository,
    private val transfers: TransferRepository,
    private val texts: FileTextRepository,
    private val clouds: CloudDrives,
    private val importer: FileImporter,
    private val notices: UserNotices,
    private val pdfs: PdfJobs,
    channels: ChannelRepository,
    val sleepTimer: SleepTimer
) : ViewModel() {

    val allTags: StateFlow<List<FileTag>> = tags.observeTags()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val allPlaylists: StateFlow<List<Playlist>> = playlists.observePlaylists()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val readOnly: StateFlow<Boolean> = channels.observeChannels()
        .map { all -> all.firstOrNull { it.isActive }?.role?.canWrite == false }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    val shared: StateFlow<Boolean> = channels.observeChannels()
        .map { all -> all.firstOrNull { it.isActive }?.isShared == true }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    /** Null until the accounts are read, so "connect one first" never flashes up. */
    val connectedClouds: StateFlow<List<CloudProvider>?> = combine(
        CloudProvider.entries.map { provider ->
            clouds.observeAccount(provider).map { account -> provider.takeIf { account != null } }
        }
    ) { found -> found.filterNotNull() }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private val _sharing = MutableStateFlow<CloudProvider?>(null)
    val sharing: StateFlow<CloudProvider?> = _sharing.asStateFlow()

    fun observeFile(fileId: String): Flow<DriveFile?> = files.observeFile(fileId)

    fun observeVersions(fileId: String): Flow<List<FileVersion>> = versions.observeVersions(fileId)

    fun observeLinks(fileId: String): Flow<List<SharedLink>> = clouds.observeLinks(fileId)

    suspend fun textOf(fileId: String): String? = texts.textOf(fileId)

    suspend fun filesOf(ids: List<String>): List<DriveFile> =
        files.getFiles(ids).sortedWith(compareBy<DriveFile> { it.createdAt }.thenBy { it.name })

    fun changeTags(fileIds: List<String>, add: List<String>, remove: List<String>) = quietly {
        if (remove.isNotEmpty()) tags.removeFromFiles(fileIds, remove)
        if (add.isNotEmpty()) tags.addToFiles(fileIds, add)
    }

    suspend fun createTag(name: String, color: TagColor): FileTag? = tags.create(name, color)

    fun updateTag(name: String, newName: String, color: TagColor) = quietly {
        tags.setColor(name, color)
        if (newName.isNotBlank() && newName != name) tags.rename(name, newName)
    }

    fun deleteTag(name: String) = quietly { tags.delete(name) }

    fun rename(names: Map<String, String>) = quietly {
        val failure = names.firstNotNullOfOrNull { (id, name) -> files.renameFile(id, name) as? AppResult.Failure }
        notices.post(failure?.error?.toUiText() ?: UiText.Resource(Res.string.rename_many_done, names.size))
    }

    fun addToPlaylist(playlistId: String?, name: String, fileIds: List<String>) = quietly {
        val playable = files.getFiles(fileIds)
            .filter { it.category == FileCategory.AUDIO || it.category == FileCategory.VIDEO }.map { it.id }
        if (playable.isEmpty()) {
            return@quietly notices.post(UiText.Resource(Res.string.playlists_only_media))
        }
        playlists.add(playlistId ?: playlists.create(name), playable)
        notices.post(UiText.Resource(Res.string.playlists_added, name))
    }

    fun restoreVersion(fileId: String, messageId: Long) = quietly {
        when (val result = versions.restore(fileId, messageId)) {
            is AppResult.Success -> notices.post(UiText.Resource(Res.string.versions_restored))
            is AppResult.Failure -> notices.post(result.error.toUiText())
        }
    }

    fun uploadVersion(fileId: String, reference: String) = quietly {
        if (!versions.canReplace(fileId)) {
            notices.post(UiText.Resource(Res.string.versions_split))
            return@quietly
        }
        val picked = withContext(Dispatchers.IO) { importer.import(reference) }
            ?: return@quietly notices.post(AppError.NotFound.toUiText())
        when (val result = versions.replaceContent(fileId, picked.path)) {
            is AppResult.Success -> {
                transfers.enqueueUpload(fileId, priority = 1)
                notices.post(UiText.Resource(Res.string.versions_replaced))
            }

            is AppResult.Failure -> {
                importer.discard(picked)
                notices.post(result.error.toUiText())
            }
        }
    }

    suspend fun pageCount(fileId: String): Int? = try {
        files.getFile(fileId)?.let { pdfs.pageCount(it) }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        SafeLog.w(TAG, "The PDF could not be read", e)
        null
    }

    fun mergePdfs(chosen: List<DriveFile>, name: String) =
        makePdf { pdfs.merge(chosen, name, chosen.first().folderId) }

    fun photosToPdf(chosen: List<DriveFile>, name: String) =
        makePdf { pdfs.fromPhotos(chosen, name, chosen.first().folderId) }

    fun arrangePdf(file: DriveFile, pages: List<PdfTools.PagePick>, name: String) =
        makePdf { pdfs.arrange(file, pages, name, file.folderId) }

    private fun makePdf(make: suspend () -> AppResult<DriveFile>) = quietly {
        notices.post(UiText.Resource(Res.string.pdf_making))
        val message = try {
            when (val result = make()) {
                is AppResult.Success -> UiText.Resource(Res.string.pdf_made, result.value.name)
                is AppResult.Failure -> result.error.toUiText()
            }
        } catch (e: Exception) {
            SafeLog.w(TAG, "The PDF could not be made", e)
            UiText.Resource(Res.string.pdf_failed)
        }
        notices.post(message)
    }

    fun shareLink(fileId: String, provider: CloudProvider, onReady: (String) -> Unit) {
        if (!_sharing.compareAndSet(null, provider)) return
        viewModelScope.launch {
            try {
                onReady(clouds.shareLink(fileId, provider))
                notices.post(UiText.Resource(Res.string.share_link_copied))
            } catch (_: CloudException) {
                notices.post(UiText.Resource(Res.string.share_link_failed))
            } finally {
                _sharing.value = null
            }
        }
    }

    fun unshare(fileId: String, provider: CloudProvider) {
        viewModelScope.launch {
            try {
                clouds.unshare(fileId, provider)
                notices.post(UiText.Resource(Res.string.share_link_removed))
            } catch (_: CloudException) {
                notices.post(UiText.Resource(Res.string.cloud_error_network))
            }
        }
    }

    private companion object {
        const val TAG = "FileTools"
    }

    /** Closing the dialog must not stop half way through a list of files. */
    private fun quietly(block: suspend () -> Unit) {
        viewModelScope.launch { withContext(NonCancellable) { block() } }
    }
}
