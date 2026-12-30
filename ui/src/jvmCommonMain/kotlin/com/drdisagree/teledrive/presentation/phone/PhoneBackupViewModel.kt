package com.drdisagree.teledrive.presentation.phone

import kotlinx.coroutines.flow.update
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.drdisagree.teledrive.core.phone.PhoneBackup
import com.drdisagree.teledrive.domain.model.UserPreferences
import com.drdisagree.teledrive.domain.repository.SettingsRepository
import com.drdisagree.teledrive.presentation.common.UiText
import com.drdisagree.teledrive.resources.Res
import com.drdisagree.teledrive.resources.phone_events_added
import com.drdisagree.teledrive.resources.phone_failed
import com.drdisagree.teledrive.resources.phone_not_allowed
import com.drdisagree.teledrive.resources.phone_nothing_new
import com.drdisagree.teledrive.resources.phone_nothing_there
import com.drdisagree.teledrive.resources.phone_restore_failed
import com.drdisagree.teledrive.resources.phone_saved
import com.drdisagree.teledrive.resources.phone_shared_drive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class PhoneBackupViewModel(
    private val backup: PhoneBackup,
    private val settings: SettingsRepository
) : ViewModel() {

    data class State(val busy: Boolean = false, val hasContacts: Boolean = false, val hasCalendar: Boolean = false, val message: UiText? = null)

    val preferences: StateFlow<UserPreferences?> = settings.preferences
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private val _state = MutableStateFlow(State())
    val state: StateFlow<State> = _state.asStateFlow()

    init {
        viewModelScope.launch { look() }
    }

    private suspend fun look() {
        val contacts = backup.hasContacts()
        val calendar = backup.hasCalendar()
        _state.update { it.copy(hasContacts = contacts, hasCalendar = calendar) }
    }

    fun update(change: (UserPreferences) -> UserPreferences) = viewModelScope.launch { settings.update(change) }

    fun save() = work {
        when (backup.save()) {
            PhoneBackup.Outcome.SAVED -> Res.string.phone_saved
            PhoneBackup.Outcome.NOTHING_NEW -> Res.string.phone_nothing_new
            PhoneBackup.Outcome.NOTHING_THERE -> Res.string.phone_nothing_there
            PhoneBackup.Outcome.NOT_ALLOWED -> Res.string.phone_not_allowed
            PhoneBackup.Outcome.SHARED_DRIVE -> Res.string.phone_shared_drive
            PhoneBackup.Outcome.FAILED -> Res.string.phone_failed
        }.let { UiText.Resource(it) }.also { look() }
    }

    fun restoreContacts() = work { if (backup.restoreContacts()) null else UiText.Resource(Res.string.phone_restore_failed) }

    fun restoreCalendar() = work {
        backup.restoreCalendar()?.let { UiText.Resource(Res.string.phone_events_added, it) } ?: UiText.Resource(Res.string.phone_restore_failed)
    }

    private fun work(block: suspend () -> UiText?) {
        if (_state.value.busy) return
        _state.update { it.copy(busy = true, message = null) }
        viewModelScope.launch {
            val message = runCatching { block() }.getOrElse { UiText.Resource(Res.string.phone_failed) }
            _state.update { it.copy(busy = false, message = message) }
        }
    }
}
