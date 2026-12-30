package com.drdisagree.teledrive.core.automation


/** Wakes the app when a reminder is due. */
fun interface ReminderAlarm {

    /** Replaces the earlier alarm; null only removes it. */
    fun setFor(millis: Long?)
}
