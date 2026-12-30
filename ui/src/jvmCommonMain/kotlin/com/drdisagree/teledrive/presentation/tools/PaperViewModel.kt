package com.drdisagree.teledrive.presentation.tools

import androidx.compose.ui.text.TextMeasurer
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.drdisagree.teledrive.core.common.AppError
import com.drdisagree.teledrive.core.common.AppResult
import com.drdisagree.teledrive.core.common.SafeLog
import com.drdisagree.teledrive.core.documents.Ink
import com.drdisagree.teledrive.core.documents.PdfJobs
import com.drdisagree.teledrive.core.documents.PdfMark
import com.drdisagree.teledrive.core.documents.PdfTools
import com.drdisagree.teledrive.core.documents.PhotoCodec
import com.drdisagree.teledrive.core.files.FileFetcher
import com.drdisagree.teledrive.core.files.GeneratedFiles
import com.drdisagree.teledrive.domain.model.DriveFile
import com.drdisagree.teledrive.domain.repository.FileRepository
import com.drdisagree.teledrive.presentation.common.UiText
import com.drdisagree.teledrive.presentation.common.UserNotices
import com.drdisagree.teledrive.presentation.common.toUiText
import com.drdisagree.teledrive.presentation.photoedit.WatermarkPlace
import com.drdisagree.teledrive.presentation.photoedit.encoded
import com.drdisagree.teledrive.presentation.photoedit.watermarked
import com.drdisagree.teledrive.resources.Res
import com.drdisagree.teledrive.resources.error_incorrect_password
import com.drdisagree.teledrive.resources.pdf_failed
import com.drdisagree.teledrive.resources.pdf_made
import com.drdisagree.teledrive.resources.watermark_done
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.decodeToImageBitmap

/** Watermarks, passwords and signatures. Every result is a new file. */
class PaperViewModel(
    private val files: FileRepository,
    private val fetcher: FileFetcher,
    private val codec: PhotoCodec,
    private val generated: GeneratedFiles,
    private val pdfs: PdfJobs,
    private val notices: UserNotices
) : ViewModel() {

    data class State(val busy: Boolean = false, val done: Boolean = false, val problem: UiText? = null)

    private val _state = MutableStateFlow(State())
    val state: StateFlow<State> = _state.asStateFlow()

    /** Null until it is known, and when the file could not be read. */
    private val _locked = MutableStateFlow<Boolean?>(null)
    val locked: StateFlow<Boolean?> = _locked.asStateFlow()

    fun reset() {
        _state.value = State()
        _locked.value = null
    }

    fun observeFile(fileId: String): Flow<DriveFile?> = files.observeFile(fileId)

    fun lookForPassword(fileId: String) = viewModelScope.launch {
        _state.value = State(busy = true)
        val problem = tried {
            _locked.value = files.getFile(fileId)?.let { pdfs.needsPassword(it) }
            null
        }
        _state.value = State(problem = problem)
    }

    fun protect(file: DriveFile, password: String, name: String) = make { pdfs.protect(file, password, name) }

    fun unprotect(file: DriveFile, password: String, name: String) = make { pdfs.unprotect(file, password, name) }

    fun sign(file: DriveFile, ink: Ink, place: PdfTools.Place, name: String) = make { pdfs.sign(file, ink, place, name) }

    fun mark(file: DriveFile, marks: List<PdfMark>, name: String) = make { pdfs.mark(file, marks, name) }

    /** [nameOf] adds what the copies are called to the name of the original. */
    fun watermark(fileIds: List<String>, text: String, place: WatermarkPlace, measurer: TextMeasurer, nameOf: (String) -> String) {
        if (_state.value.busy) return
        _state.value = State(busy = true)
        viewModelScope.launch {
            var made = 0
            var failure: UiText? = null
            withContext(NonCancellable) {
                files.getFiles(fileIds).forEach { file ->
                    val problem = tried { mark(file, text, place, measurer, nameOf(file.name.substringBeforeLast('.'))) }
                    if (problem == null) made++ else failure = problem
                }
            }
            if (made > 0) notices.post(UiText.PluralResource(Res.plurals.watermark_done, made, made))
            _state.value = State(done = made > 0 && failure == null, problem = failure)
        }
    }

    private suspend fun mark(
        file: DriveFile, text: String, place: WatermarkPlace, measurer: TextMeasurer, name: String
    ): UiText? {
        if (file.extension.equals("pdf", ignoreCase = true)) return (pdfs.watermark(file, text, name) as? AppResult.Failure)?.error?.toUiText()
        val png = file.extension.equals("png", ignoreCase = true)
        val bytes = fetcher.withFile(file) { copy ->
            withContext(Dispatchers.Default) {
                val source = if (png) copy.readBytes() else codec.jpeg(copy, MAX_SIDE)?.bytes
                source?.decodeToImageBitmap()?.let { watermarked(it, text, place, measurer).encoded(png) }
            }
        } ?: return AppError.NoRemoteCopy.toUiText()
        val saved = generated.save("$name.${if (png) "png" else "jpg"}", file.folderId) {
            it.writeBytes(bytes)
            it.setLastModified(file.createdAt)
        }
        return (saved as? AppResult.Failure)?.error?.toUiText()
    }

    private fun make(block: suspend () -> AppResult<DriveFile>) {
        if (_state.value.busy) return
        _state.value = State(busy = true)
        viewModelScope.launch {
            val problem = withContext(NonCancellable) {
                tried {
                    when (val result = block()) {
                        is AppResult.Success -> {
                            notices.post(UiText.Resource(Res.string.pdf_made, result.value.name))
                            null
                        }
                        is AppResult.Failure -> result.error.toUiText()
                    }
                }
            }
            _state.value = State(done = problem == null, problem = problem)
        }
    }

    private suspend fun tried(block: suspend () -> UiText?): UiText? = try {
        block()
    } catch (e: CancellationException) {
        throw e
    } catch (_: PdfTools.WrongPassword) {
        UiText.Resource(Res.string.error_incorrect_password)
    } catch (e: Exception) {
        SafeLog.w(TAG, "The file could not be made", e)
        UiText.Resource(Res.string.pdf_failed)
    }

    private companion object {
        const val TAG = "Paper"
        const val MAX_SIDE = 4_800
    }
}
