package com.drdisagree.teledrive.data.repository

import com.drdisagree.teledrive.core.common.AppError
import com.drdisagree.teledrive.core.common.AppResult
import com.drdisagree.teledrive.core.telegram.DriveInvite
import com.drdisagree.teledrive.core.telegram.ReadOnlyDrives
import com.drdisagree.teledrive.core.telegram.TelegramException
import com.drdisagree.teledrive.domain.model.DriveRole
import java.io.File
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SharedDriveTest {
    private val app = DriveFixture()

    @After
    fun tearDown() = app.close()

    private fun AppResult<*>.error(): AppError? = (this as? AppResult.Failure)?.error

    @Test
    fun `a viewer changes nothing but may star a file`() = runBlocking {
        app.drive()
        val folder = app.folder("Foto")
        val file = app.local("a.jpg", folder)
        app.drive(role = DriveRole.VIEWER)

        assertEquals(AppError.ReadOnlyDrive, app.files.renameFile(file, "b.jpg").error())
        assertEquals(AppError.ReadOnlyDrive, app.files.moveFiles(listOf(file), null).error())
        assertEquals(AppError.ReadOnlyDrive, app.files.createFolder(null, "Baru").error())
        assertEquals(AppError.ReadOnlyDrive, app.trash.moveFilesToTrash(listOf(file)).error())
        assertEquals(AppError.ReadOnlyDrive, app.trash.emptyTrash().error())
        app.files.setFilesFavorite(listOf(file), true)

        val now = app.files.getFile(file)!!
        assertEquals("a.jpg", now.name)
        assertEquals(folder, now.folderId)
        assertTrue(now.isFavorite)
    }

    @Test
    fun `nothing is ever sent to a drive that can only be read`() = runBlocking {
        app.drive(role = DriveRole.VIEWER)
        val guarded = ReadOnlyDrives(app.harness.telegram, app.harness.database.storageChannelDao())
        val upload = File.createTempFile("upload", ".txt")
        val refused = listOf<suspend () -> Unit>(
            { guarded.uploadDocument(TEST_CHAT, upload.path, "x", "text/plain", "", null).collect { } },
            { guarded.deleteMessages(TEST_CHAT, listOf(1)) },
            { guarded.editCaption(TEST_CHAT, 1, "") }
        ).map { runCatching { it() }.exceptionOrNull() as? TelegramException }
        upload.delete()

        assertTrue(refused.all { it?.code == ReadOnlyDrives.REFUSED })
        assertTrue(app.harness.telegram.uploads.isEmpty() && app.harness.telegram.deletedMessages.isEmpty())
    }

    @Test
    fun `app data leaves the drive before anyone is invited`() = runBlocking {
        app.drive()
        assertEquals("https://t.me/+abcdefgh", (app.channels.inviteLink(TEST_CHAT) as AppResult.Success).value)
        assertEquals(listOf(TEST_CHAT), app.cleared)
        assertEquals(listOf("invite"), app.sharing.calls)
    }

    @Test
    fun `only the owner invites`() = runBlocking {
        app.drive(role = DriveRole.EDITOR)
        assertEquals(AppError.ReadOnlyDrive, app.channels.inviteLink(TEST_CHAT).error())
        assertTrue(app.sharing.calls.isEmpty())
    }

    @Test
    fun `joining adds the drive with its role and leaving takes it away`() = runBlocking {
        app.drive()
        assertEquals(AppError.NotADriveLink, app.channels.join("halo https://example.com/+abcdefgh").error())
        val joined = (app.channels.join("Ini undangannya: https://t.me/+AbC_def-123 ya") as AppResult.Success).value
        assertEquals(DriveRole.VIEWER, joined.role)
        assertEquals("Keluarga", joined.displayName)
        assertTrue(app.harness.driveKeys.isOthers(FakeSharing.OTHERS))

        // Asking to delete someone else's drive only ever leaves it.
        assertTrue(app.channels.deleteRemotely(FakeSharing.OTHERS) is AppResult.Success)
        assertEquals(listOf("leave ${FakeSharing.OTHERS}"), app.sharing.calls)
        assertNull(app.harness.database.storageChannelDao().byId(FakeSharing.OTHERS))
        assertFalse(app.harness.driveKeys.isOthers(FakeSharing.OTHERS))
    }

    @Test
    fun `the last own drive stays even when there are shared ones`() = runBlocking {
        app.drive()
        app.drive(FakeSharing.OTHERS, DriveRole.EDITOR)
        assertEquals(AppError.LastDriveRemaining, app.channels.deleteRemotely(TEST_CHAT).error())
    }

    @Test
    fun `backup folders of this device never go to a drive one can only look at`() = runBlocking {
        app.harness.settings.update { it.copy(backupFolders = setOf("/sdcard/DCIM")) }
        app.drive(role = DriveRole.VIEWER)
        assertEquals(emptySet<String>(), app.channels.backupFolders(TEST_CHAT))
        app.drive(role = DriveRole.EDITOR)
        assertEquals(emptySet<String>(), app.channels.backupFolders(TEST_CHAT))
        app.drive()
        assertEquals(setOf("/sdcard/DCIM"), app.channels.backupFolders(TEST_CHAT))
    }

    @Test
    fun `old trash of other people is left alone`() = runBlocking {
        app.drive()
        val file = app.local("a.txt")
        app.trash.moveFilesToTrash(listOf(file))
        app.harness.database.fileDao().update(app.harness.database.fileDao().byId(file)!!.copy(trashedAt = 1))
        app.drive(role = DriveRole.EDITOR)
        assertEquals(0, (app.trash.clearExpired(30) as AppResult.Success).value)
        app.drive()
        assertEquals(1, (app.trash.clearExpired(30) as AppResult.Success).value)
    }

    @Test
    fun `links are found in messages and nothing else is taken for one`() {
        assertEquals("https://t.me/+AbCdEfGh12", DriveInvite.linkIn("Yuk gabung t.me/+AbCdEfGh12."))
        assertEquals("https://t.me/+AbCdEfGh12", DriveInvite.linkIn("https://telegram.me/joinchat/AbCdEfGh12"))
        assertEquals("https://t.me/+AbCdEfGh12", DriveInvite.linkIn("tg://join?invite=AbCdEfGh12"))
        listOf("", "https://t.me/channel", "https://t.me/+ab", "https://evil.example/+AbCdEfGh12").forEach { assertNull(DriveInvite.linkIn(it)) }
    }
}
