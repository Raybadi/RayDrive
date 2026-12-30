package com.drdisagree.teledrive.core.ai


/** Wakes the app when the next scheduled task of the assistant is due. */
fun interface TaskAlarm {

    /** Null when there is nothing to wake up for. */
    fun setFor(millis: Long?)
}
