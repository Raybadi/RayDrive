package com.drdisagree.teledrive.presentation.assistant

import androidx.compose.material.icons.filled.Map
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import com.drdisagree.teledrive.core.ai.AiAccount
import com.drdisagree.teledrive.core.ai.AiAccountStore
import com.drdisagree.teledrive.core.ai.AiAccounts
import com.drdisagree.teledrive.core.ai.AiClients
import com.drdisagree.teledrive.core.ai.AiException
import com.drdisagree.teledrive.core.ai.AssistantHints
import com.drdisagree.teledrive.core.ai.AssistantSession
import com.drdisagree.teledrive.core.ai.AssistantState
import com.drdisagree.teledrive.core.ai.ChatPhotos
import com.drdisagree.teledrive.core.documents.PhotoCodec
import com.drdisagree.teledrive.domain.model.AiProvider
import com.drdisagree.teledrive.domain.model.DriveFile
import com.drdisagree.teledrive.domain.model.UserPreferences
import com.drdisagree.teledrive.domain.repository.FileRepository
import com.drdisagree.teledrive.domain.repository.SettingsRepository
import com.drdisagree.teledrive.presentation.common.UiText
import com.drdisagree.teledrive.presentation.common.UserNotices
import com.drdisagree.teledrive.presentation.navigation.Route
import com.drdisagree.teledrive.presentation.preview.PreviewLists
import com.drdisagree.teledrive.presentation.preview.PreviewSequence
import com.drdisagree.teledrive.resources.Res
import com.drdisagree.teledrive.resources.ai_attach_failed
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapNotNull
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class AssistantViewModel(
    savedStateHandle: SavedStateHandle,
    private val session: AssistantSession,
    private val files: FileRepository,
    private val previewLists: PreviewLists,
    private val accounts: AiAccountStore,
    private val clients: AiClients,
    private val settings: SettingsRepository,
    private val codec: PhotoCodec,
    private val photos: ChatPhotos,
    private val notices: UserNotices,
    assistantHints: AssistantHints
) : ViewModel() {

    /** What the drive could use some help with right now. */
    val hints: StateFlow<List<AssistantHints.Hint>> = assistantHints.observe()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val state: StateFlow<AssistantState> = session.state

    /** Null until they are read. */
    val services: StateFlow<AiAccounts?> = accounts.observeAll()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val preferences: StateFlow<UserPreferences?> = settings.preferences
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private val route = savedStateHandle.toRoute<Route.Assistant>()

    /** What another screen wanted to ask; the user still sends it, so nothing costs money by surprise. */
    val prompt: String = route.prompt.orEmpty()

    private var talk = route.talk

    /** True once, so turning the phone does not start listening again. */
    fun takeTalk(): Boolean = talk.also { talk = false }

    /** Null while a photo is not attached. */
    private val _photo = MutableStateFlow<ByteArray?>(null)
    val photo: StateFlow<ByteArray?> = _photo.asStateFlow()

    private val _file = MutableStateFlow<Pair<String, String>?>(null)

    /** Id and name of the file the next question is about. */
    val file: StateFlow<Pair<String, String>?> = _file.asStateFlow()

    /** What each service offers; an empty list means it could not be asked. */
    private val _models = MutableStateFlow<Map<AiProvider, List<String>>>(emptyMap())
    val models: StateFlow<Map<AiProvider, List<String>>> = _models.asStateFlow()

    init {
        if (route.prompt != null || route.fileId != null || route.talk) session.newChat()
        route.chatId?.let(session::openChat)
        route.fileId?.let { id ->
            viewModelScope.launch { files.getFile(id)?.let { _file.value = it.id to it.name } }
        }
    }

    fun send(text: String) {
        session.send(text, _photo.value, _file.value)
        _photo.value = null
        _file.value = null
    }

    fun attach(path: String) {
        viewModelScope.launch {
            val jpeg = withContext(Dispatchers.IO) { runCatching { codec.jpeg(File(path), PHOTO_SIDE) }.getOrNull() }
            if (jpeg == null) notices.post(UiText.Resource(Res.string.ai_attach_failed)) else _photo.value = jpeg.bytes
        }
    }

    fun dropPhoto() {
        _photo.value = null
    }

    fun dropFile() {
        _file.value = null
    }

    fun photoFile(name: String): File = photos.file(name)

    fun retry() = session.retry()

    fun stop() = session.stop()

    fun newChat() = session.newChat()

    fun openChat(id: String) = session.openChat(id)

    fun renameChat(id: String, title: String) = session.renameChat(id, title)

    fun pinChat(id: String, pinned: Boolean) = session.pinChat(id, pinned)

    fun deleteChat(id: String) = session.deleteChat(id)

    fun undo(stepId: Long) = session.undo(stepId)

    fun answerHeld(stepId: Long, approved: Boolean) = session.answerHeld(stepId, approved)

    fun answer(approved: Boolean) = session.answerApproval(approved)

    fun toggleFavorite(text: String) = change { prefs ->
        val kept = prefs.aiFavorites - text
        prefs.copy(aiFavorites = if (text in prefs.aiFavorites) kept else (listOf(text) + kept).take(MAX_FAVORITES))
    }

    fun setShortAnswers(on: Boolean) = change { it.copy(aiShortAnswers = on) }

    private fun change(edit: (UserPreferences) -> UserPreferences) {
        viewModelScope.launch { settings.update(edit) }
    }

    fun loadModels(provider: AiProvider) {
        if (!_models.value[provider].isNullOrEmpty()) return
        viewModelScope.launch {
            val account = accounts.observeAll().first().all.firstOrNull { it.provider == provider } ?: return@launch
            val found = try {
                clients.of(account).models()
            } catch (_: AiException) {
                emptyList()
            }
            _models.update { it + (provider to found) }
        }
    }

    fun use(account: AiAccount) {
        viewModelScope.launch { accounts.save(account) }
    }

    /** Shown in the order the assistant gave, without files that are gone by now. */
    fun observeFiles(ids: List<String>): Flow<List<DriveFile>> = files.observeFilesByIds(ids).map { found ->
        val byId = found.associateBy { it.id }
        ids.mapNotNull(byId::get).filterNot { it.isTrashed }
    }

    fun sequenceOf(ids: List<String>): PreviewSequence = previewLists.keep(ids)

    private companion object {
        /** Plenty to read a receipt, and cheap to send. */
        const val PHOTO_SIDE = 1_280
        const val MAX_FAVORITES = 8
    }
}
