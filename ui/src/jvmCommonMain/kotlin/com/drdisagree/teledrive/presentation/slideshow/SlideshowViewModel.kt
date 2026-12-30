package com.drdisagree.teledrive.presentation.slideshow

import kotlinx.coroutines.flow.update
import androidx.compose.ui.graphics.ImageBitmap
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import com.drdisagree.teledrive.core.documents.PhotoCodec
import com.drdisagree.teledrive.core.files.FileFetcher
import com.drdisagree.teledrive.core.media.queue.AudioQueue
import com.drdisagree.teledrive.domain.model.DriveFile
import com.drdisagree.teledrive.domain.model.FileCategory
import com.drdisagree.teledrive.domain.model.FileQuerySpec
import com.drdisagree.teledrive.domain.model.FileSortField
import com.drdisagree.teledrive.domain.model.Playlist
import com.drdisagree.teledrive.domain.repository.FileRepository
import com.drdisagree.teledrive.domain.repository.PlaylistRepository
import com.drdisagree.teledrive.domain.repository.SettingsRepository
import com.drdisagree.teledrive.presentation.navigation.Route
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.decodeToImageBitmap

class SlideshowViewModel(
    savedStateHandle: SavedStateHandle,
    private val files: FileRepository,
    private val fetcher: FileFetcher,
    private val codec: PhotoCodec,
    private val playlists: PlaylistRepository,
    private val queue: AudioQueue,
    private val settings: SettingsRepository
) : ViewModel() {

    private val route = savedStateHandle.toRoute<Route.Slideshow>()

    data class Slide(val number: Int, val image: ImageBitmap)

    data class State(
        val total: Int = 0,
        val slide: Slide? = null,
        val playing: Boolean = true,
        val seconds: Int = 5,
        val finished: Boolean = false,
        val music: String? = null
    )

    private val _state = MutableStateFlow(State())
    val state: StateFlow<State> = _state.asStateFlow()

    val music: StateFlow<List<Playlist>> = playlists.observePlaylists()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private var photos = emptyList<DriveFile>()
    private var ahead: Pair<Int, Deferred<ImageBitmap?>>? = null
    private var showing: Job? = null

    init {
        viewModelScope.launch {
            photos = chosen()
            val seconds = settings.preferences.first().slideshowSeconds
            _state.update { it.copy(total = photos.size, seconds = seconds, finished = photos.isEmpty()) }
            show(photos.indexOfFirst { it.id == route.startId }.coerceAtLeast(0))
        }
    }

    /** The chosen photos, or for a single one all that are in its folder. */
    private suspend fun chosen(): List<DriveFile> {
        val given = files.getFiles(route.fileIds)
        val sole = given.singleOrNull() ?: return given.filter { it.category == FileCategory.IMAGE }
        return files.listFiles(
            FileQuerySpec(folderId = sole.folderId, filterByFolder = true, categories = listOf(FileCategory.IMAGE), sortField = FileSortField.DATE_TAKEN)
        ).ifEmpty { given }
    }

    private fun load(index: Int): Deferred<ImageBitmap?> = viewModelScope.async(Dispatchers.Default) {
        runCatching {
            fetcher.withFile(photos[index]) { codec.jpeg(it, MAX_SIDE)?.bytes?.decodeToImageBitmap() }
        }.onFailure { if (it is CancellationException) throw it }.getOrNull()
    }

    fun go(by: Int) {
        if (photos.isEmpty()) return
        val now = _state.value.slide?.number ?: 0
        show((now + by).mod(photos.size))
    }

    private fun show(first: Int) {
        if (photos.isEmpty()) return
        showing?.cancel()
        showing = viewModelScope.launch {
            var index = first
            var missing = 0
            while (true) {
                val image = (ahead?.takeIf { it.first == index }?.second ?: load(index)).await()
                val next = (index + 1).mod(photos.size)
                if (image == null) {
                    // Photos that cannot be had are passed over, but not round and round.
                    if (++missing >= photos.size) return@launch _state.update { it.copy(finished = true) }
                    index = next
                    continue
                }
                missing = 0
                _state.update { it.copy(slide = Slide(index, image)) }
                if (photos.size > 1 && ahead?.first != next) ahead = next to load(next)
                delay((_state.value.seconds * 1000L).milliseconds)
                _state.first { it.playing }
                index = next
            }
        }
    }

    fun toggle() = _state.update { it.copy(playing = !it.playing) }

    fun setSeconds(seconds: Int) {
        _state.update { it.copy(seconds = seconds) }
        viewModelScope.launch { settings.update { it.copy(slideshowSeconds = seconds) } }
    }

    fun play(playlist: Playlist?) {
        if (playlist == null) {
            queue.stop()
            _state.update { it.copy(music = null) }
            return
        }
        viewModelScope.launch {
            val tracks = playlists.observeTracks(playlist.id).first()
            if (tracks.isEmpty()) return@launch
            queue.play(playlist.name, tracks, shuffle = true)
            _state.update { it.copy(music = playlist.name) }
        }
    }

    override fun onCleared() {
        if (_state.value.music != null) queue.stop()
    }

    private companion object {
        const val MAX_SIDE = 2_160
    }
}
