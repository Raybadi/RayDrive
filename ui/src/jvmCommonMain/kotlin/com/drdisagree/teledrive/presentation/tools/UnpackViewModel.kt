package com.drdisagree.teledrive.presentation.tools

import kotlinx.coroutines.flow.update
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.drdisagree.teledrive.core.common.AppResult
import com.drdisagree.teledrive.core.common.SafeLog
import com.drdisagree.teledrive.core.documents.ArchiveUnpacker
import com.drdisagree.teledrive.domain.repository.FileRepository
import com.drdisagree.teledrive.presentation.common.UiText
import com.drdisagree.teledrive.presentation.common.UserNotices
import com.drdisagree.teledrive.presentation.common.toUiText
import com.drdisagree.teledrive.resources.Res
import com.drdisagree.teledrive.resources.error_incorrect_password
import com.drdisagree.teledrive.resources.unpack_done
import com.drdisagree.teledrive.resources.unpack_no_space
import com.drdisagree.teledrive.resources.unpack_not_fetched
import com.drdisagree.teledrive.resources.unpack_too_big
import com.drdisagree.teledrive.resources.unpack_unreadable
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.StringResource

class UnpackViewModel(
    private val unpacker: ArchiveUnpacker,
    private val files: FileRepository,
    private val notices: UserNotices
) : ViewModel() {

    data class State(
        val listing: ArchiveUnpacker.Listing? = null,
        val busy: Boolean = false,
        val progress: Float? = null,
        val needsPassword: Boolean = false,
        val problem: UiText? = null,
        val done: Boolean = false
    )

    private val _state = MutableStateFlow(State())
    val state: StateFlow<State> = _state.asStateFlow()
    private var job: Job? = null

    fun load(fileId: String, password: String? = null) {
        job?.cancel()
        _state.value = State(busy = true, needsPassword = password != null)
        job = viewModelScope.launch {
            val file = files.getFile(fileId) ?: return@launch
            tried { _state.value = State(listing = unpacker.list(file, password), needsPassword = password != null) }
        }
    }

    fun unpack(fileId: String, names: Set<String>, password: String?) {
        if (_state.value.busy) return
        _state.update { it.copy(busy = true, problem = null) }
        job = viewModelScope.launch {
            val file = files.getFile(fileId) ?: return@launch
            tried {
                val result = unpacker.unpack(file, names, password) { part -> _state.update { it.copy(progress = part) } }
                when (result) {
                    is AppResult.Success -> {
                        val got = result.value
                        notices.post(UiText.PluralResource(Res.plurals.unpack_done, got.files, got.files, got.folder))
                        _state.update { it.copy(busy = false, done = true) }
                    }
                    is AppResult.Failure -> _state.update { it.copy(busy = false, progress = null, problem = result.error.toUiText()) }
                }
            }
        }
    }

    fun cancel() {
        job?.cancel()
    }

    private suspend fun tried(block: suspend () -> Unit) {
        try {
            block()
        } catch (e: CancellationException) {
            throw e
        } catch (e: ArchiveUnpacker.Failure) {
            val locked = e.problem == ArchiveUnpacker.Problem.WRONG_PASSWORD
            _state.update {
                // The first try has no password yet, so asking for one is no mistake of the user.
                val firstAsk = locked && !it.needsPassword
                it.copy(busy = false, progress = null, needsPassword = it.needsPassword || locked, problem = if (firstAsk) null else UiText.Resource(e.problem.textRes))
            }
        } catch (e: Exception) {
            SafeLog.w(TAG, "The archive could not be unpacked", e)
            _state.update { it.copy(busy = false, progress = null, problem = UiText.Resource(Res.string.unpack_unreadable)) }
        }
    }

    private val ArchiveUnpacker.Problem.textRes: StringResource
        get() = when (this) {
            ArchiveUnpacker.Problem.WRONG_PASSWORD -> Res.string.error_incorrect_password
            ArchiveUnpacker.Problem.TOO_BIG -> Res.string.unpack_too_big
            ArchiveUnpacker.Problem.UNREADABLE -> Res.string.unpack_unreadable
            ArchiveUnpacker.Problem.NO_SPACE -> Res.string.unpack_no_space
            ArchiveUnpacker.Problem.NOT_FETCHED -> Res.string.unpack_not_fetched
        }

    private companion object {
        const val TAG = "Unpack"
    }
}
