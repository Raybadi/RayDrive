package com.drdisagree.teledrive.presentation.playlist

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import com.drdisagree.teledrive.core.media.queue.AudioQueue
import com.drdisagree.teledrive.core.media.queue.AudioQueueState
import com.drdisagree.teledrive.domain.model.DriveFile
import com.drdisagree.teledrive.domain.repository.FileRepository
import com.drdisagree.teledrive.domain.repository.PlaylistRepository
import com.drdisagree.teledrive.presentation.navigation.Route
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class PlaylistViewModel(
    savedStateHandle: SavedStateHandle,
    private val playlists: PlaylistRepository,
    private val queue: AudioQueue,
    fileRepository: FileRepository
) : ViewModel() {

    /** Null for every audio file in the drive. */
    val id: String? = savedStateHandle.toRoute<Route.Playlist>().id

    val name: StateFlow<String?> = playlists.observePlaylists()
        .map { list -> list.firstOrNull { it.id == id }?.name }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val tracks: StateFlow<List<DriveFile>?> =
        (id?.let(playlists::observeTracks) ?: fileRepository.observeFiles(AllAudio))
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val playing: StateFlow<AudioQueueState> = queue.state

    fun play(title: String, startId: String?, shuffle: Boolean) =
        queue.play(title, tracks.value.orEmpty(), startId, shuffle)

    fun toggle() = queue.toggle()

    fun remove(fileId: String) {
        val playlist = id ?: return
        viewModelScope.launch { playlists.remove(playlist, listOf(fileId)) }
    }

    fun move(fileId: String, by: Int) {
        val playlist = id ?: return
        val order = tracks.value.orEmpty().map { it.id }.toMutableList()
        val from = order.indexOf(fileId)
        val to = from + by
        if (from < 0 || to !in order.indices) return
        order.add(to, order.removeAt(from))
        viewModelScope.launch { playlists.reorder(playlist, order) }
    }
}
