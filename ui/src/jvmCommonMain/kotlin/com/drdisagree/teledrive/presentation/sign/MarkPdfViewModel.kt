package com.drdisagree.teledrive.presentation.sign

import kotlinx.coroutines.flow.update
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import com.drdisagree.teledrive.core.common.SafeLog
import com.drdisagree.teledrive.core.documents.PageWords
import com.drdisagree.teledrive.core.documents.PdfMark
import com.drdisagree.teledrive.core.documents.PdfTools
import com.drdisagree.teledrive.core.files.FileFetcher
import com.drdisagree.teledrive.domain.model.DriveFile
import com.drdisagree.teledrive.domain.repository.FileRepository
import com.drdisagree.teledrive.presentation.navigation.Route
import io.github.yuroyami.kitepdf.PdfDocument
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.mapNotNull
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MarkPdfViewModel(
    savedStateHandle: SavedStateHandle,
    private val files: FileRepository,
    private val fetcher: FileFetcher
) : ViewModel() {

    data class State(val file: DriveFile? = null, val document: PdfDocument? = null, val failed: Boolean = false)

    private val _state = MutableStateFlow(State())
    val state: StateFlow<State> = _state.asStateFlow()

    private val _marks = MutableStateFlow<List<PdfMark>>(emptyList())
    val marks: StateFlow<List<PdfMark>> = _marks.asStateFlow()

    init {
        val fileId = savedStateHandle.toRoute<Route.MarkPdf>().fileId
        viewModelScope.launch {
            val file = files.getFile(fileId)
            val document = try {
                file?.let { source ->
                    fetcher.withFile(source) { copy -> withContext(Dispatchers.IO) { PdfDocument.open(copy.readBytes()) } }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                SafeLog.w("MarkPdf", "The PDF could not be opened", e)
                null
            }
            _state.value = State(file, document, failed = document == null)
        }
    }

    suspend fun wordsOf(page: Int): PageWords? = withContext(Dispatchers.Default) {
        _state.value.document?.pages?.getOrNull(page)?.let { runCatching { PdfTools.wordsOf(it) }.getOrNull() }
    }

    fun add(mark: PdfMark) = _marks.update { it + mark }

    fun replace(old: PdfMark, new: PdfMark?) = _marks.update { marks -> marks.mapNotNull { if (it === old) new else it } }

    fun undo() = _marks.update { it.dropLast(1) }

    override fun onCleared() {
        runCatching { _state.value.document?.close() }
    }
}
