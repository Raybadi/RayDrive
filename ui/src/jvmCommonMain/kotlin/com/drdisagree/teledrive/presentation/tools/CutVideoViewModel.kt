package com.drdisagree.teledrive.presentation.tools

import kotlinx.coroutines.flow.update
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.drdisagree.teledrive.core.common.AppResult
import com.drdisagree.teledrive.core.common.SafeLog
import com.drdisagree.teledrive.core.media.VideoJobs
import com.drdisagree.teledrive.domain.model.DriveFile
import com.drdisagree.teledrive.domain.repository.FileRepository
import com.drdisagree.teledrive.presentation.common.UiText
import com.drdisagree.teledrive.presentation.common.UserNotices
import com.drdisagree.teledrive.presentation.common.toUiText
import com.drdisagree.teledrive.resources.Res
import com.drdisagree.teledrive.resources.cut_failed
import com.drdisagree.teledrive.resources.cut_not_fetched
import com.drdisagree.teledrive.resources.pdf_made
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class CutVideoViewModel(
    private val files: FileRepository,
    private val videos: VideoJobs,
    private val notices: UserNotices
) : ViewModel() {

    data class State(
        val file: DriveFile? = null,
        val durationMs: Long = 0,
        val busy: Boolean = true,
        val done: Boolean = false,
        val problem: UiText? = null
    )

    private val _state = MutableStateFlow(State())
    val state: StateFlow<State> = _state.asStateFlow()

    fun open(fileId: String) = viewModelScope.launch {
        _state.value = State()
        val file = files.getFile(fileId)
        val problem = tried { _state.value = State(file, file?.let { videos.durationMs(it) } ?: 0, busy = false) }
        if (problem != null) _state.value = State(file, busy = false, problem = problem)
    }

    fun cut(fromMs: Long, toMs: Long, soundOnly: Boolean, name: String) {
        val file = _state.value.file ?: return
        if (_state.value.busy) return
        _state.update { it.copy(busy = true, problem = null) }
        viewModelScope.launch {
            var refused: UiText? = null
            val problem = withContext(NonCancellable) {
                tried {
                    when (val made = videos.cut(file, fromMs, toMs, soundOnly, name)) {
                        is AppResult.Success -> notices.post(UiText.Resource(Res.string.pdf_made, made.value.name))
                        is AppResult.Failure -> refused = made.error.toUiText()
                    }
                }
            } ?: refused
            _state.update { it.copy(busy = false, done = problem == null, problem = problem) }
        }
    }

    private suspend fun tried(block: suspend () -> Unit): UiText? = try {
        block()
        null
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        SafeLog.w("CutVideo", "The video could not be cut", e)
        UiText.Resource(if (e is VideoJobs.NotFetched) Res.string.cut_not_fetched else Res.string.cut_failed)
    }
}
