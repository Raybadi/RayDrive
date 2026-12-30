package com.drdisagree.teledrive.core.transfer

import com.drdisagree.teledrive.domain.model.UserPreferences

/** The hours in which transfers run at full speed. They may cross midnight; the same hour twice means all day. */
object FreeHours {

    fun isNow(prefs: UserPreferences, minuteOfDay: Int): Boolean {
        if (!prefs.freeHoursEnabled) return false
        val start = prefs.freeHoursStart * MINUTES
        val end = prefs.freeHoursEnd * MINUTES
        return when {
            start == end -> true
            start < end -> minuteOfDay in start until end
            else -> minuteOfDay !in end until start
        }
    }

    fun minutesUntilStart(prefs: UserPreferences, minuteOfDay: Int): Int =
        (prefs.freeHoursStart * MINUTES - minuteOfDay).mod(DAY)

    fun uploadLimit(prefs: UserPreferences, minuteOfDay: Int): Int =
        if (isNow(prefs, minuteOfDay)) 0 else prefs.uploadLimitKb

    fun downloadLimit(prefs: UserPreferences, minuteOfDay: Int): Int =
        if (isNow(prefs, minuteOfDay)) 0 else prefs.downloadLimitKb

    private const val MINUTES = 60
    private const val DAY = 24 * 60
}
