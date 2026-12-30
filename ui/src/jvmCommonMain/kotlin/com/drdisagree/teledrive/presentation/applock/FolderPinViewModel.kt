package com.drdisagree.teledrive.presentation.applock

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.drdisagree.teledrive.core.security.FolderLock
import com.drdisagree.teledrive.presentation.common.UiText
import com.drdisagree.teledrive.presentation.common.UserNotices
import com.drdisagree.teledrive.resources.Res
import com.drdisagree.teledrive.resources.lock_done
import com.drdisagree.teledrive.resources.lock_removed
import com.drdisagree.teledrive.resources.pin_wait_minutes
import com.drdisagree.teledrive.resources.pin_wait_seconds
import com.drdisagree.teledrive.resources.pin_wrong
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

class FolderPinViewModel(private val locks: FolderLock, private val notices: UserNotices) : ViewModel() {

    /** Null while it is looked up. */
    private val _hasPin = MutableStateFlow<Boolean?>(null)
    val hasPin: StateFlow<Boolean?> = _hasPin.asStateFlow()

    private val _problem = MutableStateFlow<UiText?>(null)
    val problem: StateFlow<UiText?> = _problem.asStateFlow()

    private val _checking = MutableStateFlow(false)
    val checking: StateFlow<Boolean> = _checking.asStateFlow()

    fun load() {
        _problem.value = null
        viewModelScope.launch { _hasPin.value = locks.hasPin() }
    }

    fun clearProblem() {
        _problem.value = null
    }

    fun check(pin: String, onRight: () -> Unit = {}) = once {
        when (val attempt = locks.tryPin(pin)) {
            FolderLock.Attempt.Right -> onRight()
            is FolderLock.Attempt.Wrong ->
                _problem.value = UiText.PluralResource(Res.plurals.pin_wrong, attempt.triesLeft, attempt.triesLeft)
            is FolderLock.Attempt.Wait -> _problem.value = if (attempt.seconds < MINUTE) {
                UiText.PluralResource(Res.plurals.pin_wait_seconds, attempt.seconds, attempt.seconds)
            } else {
                val minutes = (attempt.seconds + MINUTE - 1) / MINUTE
                UiText.PluralResource(Res.plurals.pin_wait_minutes, minutes, minutes)
            }
        }
    }

    fun openForOwner() = locks.openForOwner()

    fun setPin(pin: String, then: () -> Unit) = once {
        locks.setPin(pin)
        _hasPin.value = true
        then()
    }

    fun lock(folderId: String) = viewModelScope.launch {
        locks.lock(folderId)
        locks.close()
        notices.post(UiText.Resource(Res.string.lock_done))
    }

    fun unlock(folderId: String) = viewModelScope.launch {
        locks.unlock(folderId)
        notices.post(UiText.Resource(Res.string.lock_removed))
    }

    private fun once(block: suspend () -> Unit) {
        if (_checking.value) return
        _checking.value = true
        _problem.value = null
        viewModelScope.launch {
            try {
                block()
            } finally {
                _checking.value = false
            }
        }
    }

    private companion object {
        const val MINUTE = 60
    }
}
