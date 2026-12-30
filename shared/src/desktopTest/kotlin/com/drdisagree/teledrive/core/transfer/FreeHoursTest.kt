package com.drdisagree.teledrive.core.transfer

import com.drdisagree.teledrive.core.network.NetworkStatus
import com.drdisagree.teledrive.domain.model.BackupHold
import com.drdisagree.teledrive.domain.model.UserPreferences
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FreeHoursTest {

    private val night = UserPreferences(freeHoursEnabled = true, freeHoursStart = 23, freeHoursEnd = 5, uploadLimitKb = 300)

    @Test
    fun `hours may cross midnight`() {
        assertTrue(FreeHours.isNow(night, 23 * 60))
        assertTrue(FreeHours.isNow(night, 0))
        assertTrue(FreeHours.isNow(night, 4 * 60 + 59))
        assertFalse(FreeHours.isNow(night, 5 * 60))
        assertFalse(FreeHours.isNow(night, 22 * 60 + 59))
        val noon = night.copy(freeHoursStart = 11, freeHoursEnd = 13)
        assertTrue(FreeHours.isNow(noon, 12 * 60))
        assertFalse(FreeHours.isNow(noon, 13 * 60))
    }

    @Test
    fun `the limit rests during the free hours`() {
        assertEquals(0, FreeHours.uploadLimit(night, 60))
        assertEquals(300, FreeHours.uploadLimit(night, 12 * 60))
        assertEquals(300, FreeHours.uploadLimit(night.copy(freeHoursEnabled = false), 60))
        assertEquals(60, FreeHours.minutesUntilStart(night, 22 * 60))
        assertEquals(23 * 60, FreeHours.minutesUntilStart(night, 0))
    }

    @Test
    fun `backups wait for the hours only when asked to`() {
        fun hold(prefs: UserPreferences, minute: Int) = BackupGate.hold(prefs, NetworkStatus.UNMETERED, charging = true, minute)
        assertNull(hold(night, 12 * 60))
        assertEquals(BackupHold.HOURS, hold(night.copy(backupInFreeHours = true), 12 * 60))
        assertNull(hold(night.copy(backupInFreeHours = true), 60))
    }
}
