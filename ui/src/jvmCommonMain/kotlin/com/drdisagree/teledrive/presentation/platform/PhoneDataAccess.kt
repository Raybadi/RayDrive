package com.drdisagree.teledrive.presentation.platform

import androidx.compose.runtime.staticCompositionLocalOf

/** Lets the user allow reading contacts and calendars. Null where there are none, such as on a computer. */
fun interface PhoneDataAccess {
    fun request(contacts: Boolean, calendar: Boolean, onDone: () -> Unit)
}

val LocalPhoneDataAccess = staticCompositionLocalOf<PhoneDataAccess?> { null }
