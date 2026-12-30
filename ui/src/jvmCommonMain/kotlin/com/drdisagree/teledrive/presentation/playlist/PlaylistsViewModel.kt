package com.drdisagree.teledrive.presentation.playlist

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.drdisagree.teledrive.domain.model.FileCategory
import com.drdisagree.teledrive.domain.model.FileQuerySpec
import com.drdisagree.teledrive.domain.model.Playlist
import com.drdisagree.teledrive.domain.repository.FileRepository
import com.drdisagree.teledrive.domain.repository.PlaylistRepository
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class PlaylistsViewModel(
    private val playlists: PlaylistRepository,
    fileRepository: FileRepository
) : ViewModel() {

    val all: StateFlow<List<Playlist>?> = playlists.observePlaylists()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val audioCount: StateFlow<Int> = fileRepository.observeFiles(AllAudio).map { it.size }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)

    fun create(name: String) {
        viewModelScope.launch { playlists.create(name) }
    }

    fun rename(id: String, name: String) {
        viewModelScope.launch { playlists.rename(id, name) }
    }

    fun delete(id: String) {
        viewModelScope.launch { playlists.delete(id) }
    }
}

internal val AllAudio = FileQuerySpec(categories = listOf(FileCategory.AUDIO))
