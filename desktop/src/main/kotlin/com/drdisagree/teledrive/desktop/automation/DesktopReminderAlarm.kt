package com.drdisagree.teledrive.desktop.automation

import com.drdisagree.teledrive.core.automation.ReminderAlarm
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collectLatest

/** Waits in the running app; there is nothing on a computer that would start it for a reminder. */
class DesktopReminderAlarm : ReminderAlarm {

    private val next = MutableStateFlow<Long?>(null)

    override fun setFor(millis: Long?) {
        next.value = millis
    }

    /** Calls [onDue] whenever the set time has come, also after the computer slept through it. */
    suspend fun run(onDue: suspend () -> Unit): Unit = next.collectLatest { at ->
        at ?: return@collectLatest
        while (System.currentTimeMillis() < at) {
            delay((at - System.currentTimeMillis()).coerceIn(1, LONGEST_WAIT_MS).milliseconds)
        }
        onDue()
    }

    private companion object {
        const val LONGEST_WAIT_MS = 5 * 60_000L
    }
}
