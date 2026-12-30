package com.drdisagree.teledrive.presentation.sign

import androidx.navigation.toRoute
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.drdisagree.teledrive.core.common.SafeLog
import com.drdisagree.teledrive.core.documents.Ink
import com.drdisagree.teledrive.core.files.AppStoragePaths
import com.drdisagree.teledrive.core.files.FileFetcher
import com.drdisagree.teledrive.domain.model.DriveFile
import com.drdisagree.teledrive.domain.repository.FileRepository
import com.drdisagree.teledrive.presentation.navigation.Route
import io.github.yuroyami.kitepdf.PdfDocument
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

class SignPdfViewModel(
    savedStateHandle: SavedStateHandle,
    private val files: FileRepository,
    private val fetcher: FileFetcher,
    private val paths: AppStoragePaths
) : ViewModel() {

    data class State(val file: DriveFile? = null, val document: PdfDocument? = null, val failed: Boolean = false)

    private val _state = MutableStateFlow(State())
    val state: StateFlow<State> = _state.asStateFlow()

    init {
        val fileId = savedStateHandle.toRoute<Route.SignPdf>().fileId
        viewModelScope.launch {
            val file = files.getFile(fileId)
            val document = try {
                file?.let { source ->
                    fetcher.withFile(source) { copy -> withContext(Dispatchers.IO) { PdfDocument.open(copy.readBytes()) } }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                SafeLog.w(TAG, "The PDF could not be opened for signing", e)
                null
            }
            _state.value = State(file, document, failed = document == null)
        }
    }

    /** The last signature, kept on this device only, and only when asked to. */
    private val kept get() = File(File(paths.filesDir, "keys"), "signature.json")

    suspend fun keptInk(): Ink? = withContext(Dispatchers.IO) {
        runCatching { Json.decodeFromString<List<List<Float>>>(kept.readText()) }.getOrNull()
            ?.map { stroke -> stroke.chunked(2).filter { it.size == 2 }.map { Ink.Point(it[0], it[1]) } }
            ?.let { Ink(it) }
    }

    fun keep(ink: Ink?) = viewModelScope.launch(Dispatchers.IO) {
        if (ink == null) {
            kept.delete()
        } else {
            kept.parentFile?.mkdirs()
            kept.writeText(Json.encodeToString(ink.strokes.map { stroke -> stroke.flatMap { listOf(it.x, it.y) } }))
        }
    }

    override fun onCleared() {
        runCatching { _state.value.document?.close() }
    }

    private companion object {
        const val TAG = "SignPdf"
    }
}
