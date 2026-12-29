package com.drdisagree.teledrive.domain

import com.drdisagree.teledrive.domain.model.AppLanguage
import com.drdisagree.teledrive.domain.model.AppTheme
import com.drdisagree.teledrive.domain.model.PortableSettings
import com.drdisagree.teledrive.domain.model.StartPage
import com.drdisagree.teledrive.domain.model.UserPreferences
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test

class PortableSettingsTest {

    @Test
    fun `settings survive a round trip to another device`() {
        val source = UserPreferences(
            theme = AppTheme.DARK,
            language = AppLanguage.INDONESIAN,
            startPage = StartPage.GALLERY,
            gridSize = 5,
            colorfulDesign = false,
            transferConcurrency = 4
        )
        val decoded = PortableSettings.decode(PortableSettings.of(source).encode())!!

        assertEquals(source, decoded.applyTo(UserPreferences()))
    }

    @Test
    fun `accounts keys and destructive options never leave the device`() {
        val source = UserPreferences(
            storageChatId = 77_123L,
            appLockEnabled = true,
            encryptFiles = true,
            deleteAfterUpload = true,
            backupFolders = setOf("/secret/folder"),
            activeProxyId = "proxy-9",
            cloudMirrorProviders = setOf("GOOGLE_DRIVE")
        )
        val text = PortableSettings.of(source).encode()

        listOf("77123", "secret", "proxy-9", "GOOGLE_DRIVE", "appLock", "encryptFiles", "deleteAfterUpload")
            .forEach { assertFalse(it, text.contains(it)) }
        assertEquals(UserPreferences(), PortableSettings.decode(text)!!.applyTo(UserPreferences()))
    }

    @Test
    fun `importing keeps what the file does not mention`() {
        val current = UserPreferences(storageChatId = 5L, appLockEnabled = true, gridSize = 4)
        val file = PortableSettings.decode("""{"app":"RayDrive","version":1,"pureBlack":true}""")!!

        assertEquals(current.copy(pureBlack = true), file.applyTo(current))
    }

    @Test
    fun `values out of range and unknown names fall back safely`() {
        val file = PortableSettings.decode(
            """{"app":"RayDrive","gridSize":900,"transferConcurrency":-3,"theme":"NEON","future":1}"""
        )!!
        val applied = file.applyTo(UserPreferences())

        assertEquals(6, applied.gridSize)
        assertEquals(1, applied.transferConcurrency)
        assertEquals(AppTheme.SYSTEM, applied.theme)
    }

    @Test
    fun `other files are refused`() {
        assertNull(PortableSettings.decode("not json"))
        assertNull(PortableSettings.decode("{}"))
        assertNull(PortableSettings.decode("[1,2]"))
        assertNull(PortableSettings.decode("""{"app":"Other"}"""))
        assertNull(PortableSettings.decode("""{"app":"RayDrive","gridSize":"wide"}"""))
    }
}
