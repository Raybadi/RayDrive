package com.drdisagree.teledrive.presentation.photoedit

import androidx.compose.ui.graphics.ImageBitmap
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import com.drdisagree.teledrive.core.common.AppError
import com.drdisagree.teledrive.core.common.AppResult
import com.drdisagree.teledrive.core.common.SafeLog
import com.drdisagree.teledrive.core.documents.PhotoCodec
import com.drdisagree.teledrive.core.files.FileFetcher
import com.drdisagree.teledrive.core.files.GeneratedFiles
import com.drdisagree.teledrive.domain.model.BackupState
import com.drdisagree.teledrive.domain.model.DriveFile
import com.drdisagree.teledrive.domain.repository.FileRepository
import com.drdisagree.teledrive.domain.repository.FileVersionRepository
import com.drdisagree.teledrive.presentation.common.UiText
import com.drdisagree.teledrive.presentation.common.UserNotices
import com.drdisagree.teledrive.presentation.common.toUiText
import com.drdisagree.teledrive.presentation.navigation.Route
import com.drdisagree.teledrive.resources.Res
import com.drdisagree.teledrive.resources.edit_saved
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.decodeToImageBitmap

class PhotoEditorViewModel(
    savedStateHandle: SavedStateHandle,
    private val files: FileRepository,
    private val versions: FileVersionRepository,
    private val fetcher: FileFetcher,
    private val codec: PhotoCodec,
    private val generated: GeneratedFiles,
    private val notices: UserNotices
) : ViewModel() {

    data class State(
        val file: DriveFile? = null,
        val image: ImageBitmap? = null,
        val failed: Boolean = false,
        val canReplace: Boolean = false,
        val saving: Boolean = false,
        val done: Boolean = false
    )

    private val _state = MutableStateFlow(State())
    val state: StateFlow<State> = _state.asStateFlow()

    private val _edits = MutableStateFlow(listOf(PhotoEdit()))
    val edits: StateFlow<List<PhotoEdit>> = _edits.asStateFlow()

    init {
        val fileId = savedStateHandle.toRoute<Route.PhotoEditor>().fileId
        viewModelScope.launch {
            val file = files.getFile(fileId)
            val image = file?.let { load(it) }
            if (file == null || image == null) {
                _state.value = State(failed = true)
                return@launch
            }
            val sameKind = file.extension.lowercase() in REPLACEABLE
            _state.value = State(
                file = file,
                image = image,
                canReplace = sameKind && file.backupState == BackupState.BACKED_UP && versions.canReplace(file.id)
            )
        }
    }

    private suspend fun load(file: DriveFile): ImageBitmap? = try {
        fetcher.withFile(file) { copy ->
            withContext(Dispatchers.IO) {
                val bytes = if (file.isPng) copy.readBytes() else codec.jpeg(copy, MAX_SIDE)?.bytes
                bytes?.decodeToImageBitmap()
            }
        }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        SafeLog.w(TAG, "The photo could not be opened", e)
        null
    }

    private val DriveFile.isPng: Boolean get() = extension.equals("png", ignoreCase = true)

    fun apply(edit: PhotoEdit) = _edits.update { if (it.last() == edit) it else (it + edit).takeLast(MAX_UNDO) }

    fun undo() = _edits.update { if (it.size > 1) it.dropLast(1) else it }

    fun save(replace: Boolean, copyName: String) {
        val now = _state.value
        val file = now.file ?: return
        val image = now.image ?: return
        if (now.saving) return
        val edit = _edits.value.last()
        _state.update { it.copy(saving = true) }
        viewModelScope.launch {
            val worked = withContext(NonCancellable) {
                try {
                    val bytes = withContext(Dispatchers.Default) { render(image, edit).encoded(file.isPng) }
                    val write: suspend (File) -> Unit = {
                        it.writeBytes(bytes)
                        // A copy keeps its place in the gallery next to the original.
                        it.setLastModified(file.createdAt)
                    }
                    val extension = if (file.isPng) "png" else "jpg"
                    val result = if (replace) generated.replace(file, write)
                    else generated.save("$copyName.$extension", file.folderId, write)
                    result is AppResult.Success
                } catch (e: Exception) {
                    SafeLog.w(TAG, "The photo could not be saved", e)
                    false
                }
            }
            notices.post(if (worked) UiText.Resource(Res.string.edit_saved) else AppError.Unknown().toUiText())
            _state.update { it.copy(saving = false, done = worked) }
        }
    }

    private companion object {
        const val TAG = "PhotoEditor"
        const val MAX_SIDE = 4_800
        const val MAX_UNDO = 60
        val REPLACEABLE = setOf("jpg", "jpeg", "png")
    }
}
