package com.drdisagree.teledrive.presentation.tools

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.drdisagree.teledrive.core.common.AppResult
import com.drdisagree.teledrive.core.documents.PhotoCodec
import com.drdisagree.teledrive.core.files.FileFetcher
import com.drdisagree.teledrive.core.files.GeneratedFiles
import com.drdisagree.teledrive.domain.model.DriveFile
import com.drdisagree.teledrive.domain.repository.FileRepository
import com.drdisagree.teledrive.presentation.common.UiText
import com.drdisagree.teledrive.presentation.common.UserNotices
import com.drdisagree.teledrive.presentation.common.toUiText
import com.drdisagree.teledrive.presentation.photoedit.CollageShape
import com.drdisagree.teledrive.presentation.photoedit.CollageStyle
import com.drdisagree.teledrive.presentation.photoedit.MAX_COLLAGE
import com.drdisagree.teledrive.presentation.photoedit.collage
import com.drdisagree.teledrive.presentation.photoedit.encoded
import com.drdisagree.teledrive.resources.Res
import com.drdisagree.teledrive.resources.collage_some_missing
import com.drdisagree.teledrive.resources.pdf_failed
import com.drdisagree.teledrive.resources.pdf_made
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.mapNotNull
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.decodeToImageBitmap

class CollageViewModel(
    private val files: FileRepository,
    private val fetcher: FileFetcher,
    private val codec: PhotoCodec,
    private val generated: GeneratedFiles,
    private val notices: UserNotices
) : ViewModel() {

    data class State(val photos: List<ImageBitmap>? = null, val busy: Boolean = false, val done: Boolean = false, val problem: UiText? = null)

    private val _state = MutableStateFlow(State())
    val state: StateFlow<State> = _state.asStateFlow()
    private var folderId: String? = null

    fun open(fileIds: List<String>) {
        if (_state.value.photos != null || _state.value.busy) return
        _state.value = State(busy = true)
        viewModelScope.launch {
            val chosen = files.getFiles(fileIds).take(MAX_COLLAGE)
            folderId = chosen.firstOrNull()?.folderId
            val photos = chosen.mapNotNull { file -> runCatching { load(file) }.onFailure { if (it is CancellationException) throw it }.getOrNull() }
            _state.value = State(photos, problem = if (photos.size < chosen.size) UiText.Resource(Res.string.collage_some_missing) else null)
        }
    }

    private suspend fun load(file: DriveFile): ImageBitmap? = fetcher.withFile(file) { copy ->
        withContext(Dispatchers.Default) { codec.jpeg(copy, MAX_SIDE)?.bytes?.decodeToImageBitmap() }
    }

    fun first(index: Int) = _state.update { state ->
        val photos = state.photos ?: return@update state
        state.copy(photos = listOf(photos[index]) + photos.filterIndexed { at, _ -> at != index })
    }

    fun shuffle() = _state.update { it.copy(photos = it.photos?.shuffled()) }

    fun save(style: CollageStyle, shape: CollageShape, gap: Float, corner: Float, paper: Color, name: String) {
        val photos = _state.value.photos?.takeIf { it.size > 1 } ?: return
        if (_state.value.busy) return
        _state.update { it.copy(busy = true, problem = null) }
        viewModelScope.launch {
            val problem = withContext(NonCancellable) {
                runCatching {
                    val bytes = withContext(Dispatchers.Default) { collage(photos, style, shape, gap, corner, paper).encoded(png = false) }
                    when (val saved = generated.save("$name.jpg", folderId) { it.writeBytes(bytes) }) {
                        is AppResult.Success -> null.also { notices.post(UiText.Resource(Res.string.pdf_made, saved.value.name)) }
                        is AppResult.Failure -> saved.error.toUiText()
                    }
                }.getOrElse { UiText.Resource(Res.string.pdf_failed) }
            }
            _state.update { it.copy(busy = false, done = problem == null, problem = problem) }
        }
    }

    private companion object {
        const val MAX_SIDE = 1_800
    }
}
