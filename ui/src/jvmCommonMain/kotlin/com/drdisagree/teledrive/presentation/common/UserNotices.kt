package com.drdisagree.teledrive.presentation.common

import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow

class UserNotices {

    private val _messages = MutableSharedFlow<UiText>(extraBufferCapacity = 4)
    val messages: SharedFlow<UiText> = _messages.asSharedFlow()

    private val _offers = MutableSharedFlow<Offer>(extraBufferCapacity = 1)
    val offers: SharedFlow<Offer> = _offers.asSharedFlow()

    fun post(message: UiText) {
        _messages.tryEmit(message)
    }

    /** A message with a button. */
    fun offer(message: UiText, label: UiText, run: () -> Unit) {
        _offers.tryEmit(Offer(message, label, run))
    }

    class Offer(val message: UiText, val label: UiText, val run: () -> Unit)
}
