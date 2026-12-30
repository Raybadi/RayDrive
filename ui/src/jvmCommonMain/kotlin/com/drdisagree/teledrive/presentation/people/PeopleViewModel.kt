package com.drdisagree.teledrive.presentation.people

import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import androidx.compose.ui.graphics.ImageBitmap
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.drdisagree.teledrive.core.common.SafeLog
import com.drdisagree.teledrive.core.faces.People
import com.drdisagree.teledrive.core.settings.SettingsChanges
import com.drdisagree.teledrive.domain.model.Person
import com.drdisagree.teledrive.domain.repository.SettingsRepository
import com.drdisagree.teledrive.presentation.common.UiText
import com.drdisagree.teledrive.resources.Res
import com.drdisagree.teledrive.resources.people_fetch_failed
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.decodeToImageBitmap

class PeopleViewModel(
    private val people: People,
    private val settings: SettingsRepository,
    private val changes: SettingsChanges
) : ViewModel() {

    val on: StateFlow<Boolean?> = settings.preferences.map { it.groupFaces }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val all: StateFlow<List<Person>?> = people.observe()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val waiting: StateFlow<Int> = people.observeWaiting()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), 0)

    /** How much of the download is done; null while nothing is downloaded. */
    private val _fetching = MutableStateFlow<Float?>(null)
    val fetching: StateFlow<Float?> = _fetching.asStateFlow()

    private val _messages = MutableSharedFlow<UiText>(extraBufferCapacity = 2)
    val messages: SharedFlow<UiText> = _messages.asSharedFlow()

    fun turnOn() {
        if (_fetching.value != null) return
        _fetching.value = 0f
        viewModelScope.launch {
            try {
                people.prepare { _fetching.value = it }
                // Through here, because this also starts the work in the background.
                changes.update { it.copy(groupFaces = true) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                SafeLog.w("People", "The networks could not be fetched", e)
                _messages.tryEmit(UiText.Resource(Res.string.people_fetch_failed))
            } finally {
                _fetching.value = null
            }
        }
    }

    fun turnOff() = viewModelScope.launch {
        changes.update { it.copy(groupFaces = false) }
        people.forget()
    }

    suspend fun portrait(id: Long): ImageBitmap? = withContext(Dispatchers.IO) {
        people.portrait(id)?.let { runCatching { it.decodeToImageBitmap() }.getOrNull() }
    }
}
