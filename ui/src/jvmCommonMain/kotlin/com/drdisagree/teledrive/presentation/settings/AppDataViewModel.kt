package com.drdisagree.teledrive.presentation.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.drdisagree.teledrive.core.common.AppResult
import com.drdisagree.teledrive.data.repository.AppDataBackup
import com.drdisagree.teledrive.domain.model.AppDataCopy
import com.drdisagree.teledrive.domain.model.UserPreferences
import com.drdisagree.teledrive.domain.repository.SettingsRepository
import com.drdisagree.teledrive.presentation.common.UiText
import com.drdisagree.teledrive.presentation.common.UserNotices
import com.drdisagree.teledrive.presentation.common.toUiText
import com.drdisagree.teledrive.resources.Res
import com.drdisagree.teledrive.resources.app_data_nothing_new
import com.drdisagree.teledrive.resources.app_data_restored
import com.drdisagree.teledrive.resources.app_data_saved
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class AppDataViewModel(
    private val backup: AppDataBackup,
    private val settings: SettingsRepository,
    private val notices: UserNotices
) : ViewModel() {

    val preferences: StateFlow<UserPreferences?> = settings.preferences
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val lastSavedAt: StateFlow<Long?> = backup.lastSavedAt

    private val _busy = MutableStateFlow(false)
    val busy: StateFlow<Boolean> = _busy.asStateFlow()

    /** Null while they are looked for. */
    private val _copies = MutableStateFlow<List<AppDataCopy>?>(null)
    val copies: StateFlow<List<AppDataCopy>?> = _copies.asStateFlow()

    fun update(change: (UserPreferences) -> UserPreferences) {
        viewModelScope.launch { settings.update(change) }
    }

    fun save() = work {
        when (val result = backup.save()) {
            is AppResult.Success -> notices.post(UiText.Resource(Res.string.app_data_saved))
            is AppResult.Failure -> notices.post(result.error.toUiText())
        }
    }

    fun findCopies() {
        _copies.value = null
        viewModelScope.launch {
            when (val result = backup.copies()) {
                is AppResult.Success -> _copies.value = result.value
                is AppResult.Failure -> {
                    _copies.value = emptyList()
                    notices.post(result.error.toUiText())
                }
            }
        }
    }

    fun restore(copy: AppDataCopy, withSettings: Boolean) = work {
        when (val result = backup.restore(copy.messageId, withSettings)) {
            is AppResult.Success -> notices.post(
                if (result.value.total == 0) UiText.Resource(Res.string.app_data_nothing_new)
                else UiText.PluralResource(Res.plurals.app_data_restored, result.value.total, result.value.total)
            )

            is AppResult.Failure -> notices.post(result.error.toUiText())
        }
    }

    private fun work(block: suspend () -> Unit) {
        if (!_busy.compareAndSet(false, true)) return
        viewModelScope.launch {
            try {
                withContext(NonCancellable) { block() }
            } finally {
                _busy.value = false
            }
        }
    }
}
