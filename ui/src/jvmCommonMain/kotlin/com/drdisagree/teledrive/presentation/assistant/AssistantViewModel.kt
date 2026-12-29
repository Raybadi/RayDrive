package com.drdisagree.teledrive.presentation.assistant

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import com.drdisagree.teledrive.core.ai.AiAccountStore
import com.drdisagree.teledrive.core.ai.AssistantSession
import com.drdisagree.teledrive.core.ai.AssistantState
import com.drdisagree.teledrive.domain.model.DriveFile
import com.drdisagree.teledrive.domain.repository.FileRepository
import com.drdisagree.teledrive.presentation.navigation.Route
import com.drdisagree.teledrive.presentation.preview.PreviewLists
import com.drdisagree.teledrive.presentation.preview.PreviewSequence
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapNotNull
import kotlinx.coroutines.flow.stateIn

class AssistantViewModel(
    savedStateHandle: SavedStateHandle,
    private val session: AssistantSession,
    private val files: FileRepository,
    private val previewLists: PreviewLists,
    accounts: AiAccountStore
) : ViewModel() {

    val state: StateFlow<AssistantState> = session.state

    val ready: StateFlow<Boolean?> = accounts.observe().map { it != null }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** What another screen wanted to ask; the user still sends it, so nothing costs money by surprise. */
    val prompt: String = savedStateHandle.toRoute<Route.Assistant>().prompt.orEmpty()

    fun send(text: String) = session.send(text)

    fun retry() = session.retry()

    fun stop() = session.stop()

    fun clear() = session.clear()

    fun undo(stepId: Long) = session.undo(stepId)

    fun answer(approved: Boolean) = session.answerApproval(approved)

    /** Shown in the order the assistant gave, without files that are gone by now. */
    fun observeFiles(ids: List<String>): Flow<List<DriveFile>> = files.observeFilesByIds(ids).map { found ->
        val byId = found.associateBy { it.id }
        ids.mapNotNull(byId::get).filterNot { it.isTrashed }
    }

    fun sequenceOf(ids: List<String>): PreviewSequence = previewLists.keep(ids)
}
