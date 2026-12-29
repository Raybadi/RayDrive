package com.drdisagree.teledrive.presentation.map

import androidx.compose.ui.graphics.ImageBitmap
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.drdisagree.teledrive.core.media.MapTiles
import com.drdisagree.teledrive.core.media.PhotoPlaces
import com.drdisagree.teledrive.domain.model.DriveFile
import com.drdisagree.teledrive.domain.model.PhotoPlace
import com.drdisagree.teledrive.domain.repository.FileRepository
import com.drdisagree.teledrive.domain.repository.SettingsRepository
import com.drdisagree.teledrive.presentation.preview.PreviewLists
import com.drdisagree.teledrive.presentation.preview.PreviewSequence
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.decodeToImageBitmap

class PhotoMapViewModel(
    private val photoPlaces: PhotoPlaces,
    private val tiles: MapTiles,
    private val files: FileRepository,
    private val previewLists: PreviewLists,
    private val settings: SettingsRepository
) : ViewModel() {

    val places: StateFlow<List<PhotoPlace>?> = photoPlaces.observe()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val unread: StateFlow<Int> = photoPlaces.observeUnreadCount()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)

    /** Null until it is known. */
    val noticeSeen: StateFlow<Boolean?> = settings.preferences.map { it.mapNoticeSeen }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** How many photos were read so far; null while nothing is being read. */
    private val _reading = MutableStateFlow<Int?>(null)
    val reading: StateFlow<Int?> = _reading.asStateFlow()

    init {
        viewModelScope.launch { tiles.trim() }
    }

    fun acceptNotice() {
        viewModelScope.launch { settings.update { it.copy(mapNoticeSeen = true) } }
    }

    fun read(localOnly: Boolean) {
        if (!_reading.compareAndSet(null, 0)) return
        viewModelScope.launch {
            try {
                photoPlaces.read(localOnly) { _reading.value = it }
            } finally {
                _reading.value = null
            }
        }
    }

    suspend fun tile(tile: MapTiles.Tile): ImageBitmap? = tiles.load(tile)?.let { bytes ->
        withContext(Dispatchers.Default) { runCatching { bytes.decodeToImageBitmap() }.getOrNull() }
    }

    fun observeFiles(ids: List<String>): Flow<List<DriveFile>> = files.observeFilesByIds(ids).map { found ->
        found.filterNot { it.isHidden || it.isTrashed }.sortedByDescending { it.createdAt }
    }

    fun sequenceOf(list: List<DriveFile>): PreviewSequence = previewLists.keep(list.map { it.id })
}
