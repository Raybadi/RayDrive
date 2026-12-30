package com.drdisagree.teledrive.desktop.automation

import com.drdisagree.teledrive.core.ai.TaskAlarm

/** Like [DesktopReminderAlarm], for the scheduled tasks of the assistant. */
class DesktopTaskAlarm : TaskAlarm {

    private val clock = DesktopReminderAlarm()

    override fun setFor(millis: Long?) = clock.setFor(millis)

    suspend fun run(onDue: suspend () -> Unit): Unit = clock.run(onDue)
}
