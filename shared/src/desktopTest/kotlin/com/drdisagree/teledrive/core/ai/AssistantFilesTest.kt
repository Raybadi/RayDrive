package com.drdisagree.teledrive.core.ai

import kotlinx.coroutines.flow.map
import com.drdisagree.teledrive.core.ai.tools.FileSelector
import com.drdisagree.teledrive.core.ai.tools.HistoryTools
import com.drdisagree.teledrive.core.ai.tools.IdBook
import com.drdisagree.teledrive.core.ai.tools.ToolArgs
import com.drdisagree.teledrive.core.ai.tools.ToolException
import com.drdisagree.teledrive.core.automation.TemporaryFiles
import com.drdisagree.teledrive.core.common.AppResult
import com.drdisagree.teledrive.core.documents.ArchiveUnpacker
import com.drdisagree.teledrive.data.repository.DriveFixture
import com.drdisagree.teledrive.domain.model.DriveFile
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class AssistantFilesTest {
    private val app = DriveFixture()
    private val files = AssistantFiles(app.files, app.locks)
    private val ids = IdBook()
    private val temporary = TemporaryFiles(
        app.harness.database.fileExpiryDao(), app.harness.database.fileDao(), app.guardedTrash, app.log, app.harness.activeChannel
    )
    private val tools = HistoryTools(
        app.log, temporary, ArchiveUnpacker(app.harness.fetcher, app.files, app.transfers, app.harness.storagePaths), files,
        FileSelector(files, app.harness.folderPaths, ids)
    ).all().associateBy { it.spec.name }

    @Before
    fun setUp() = runBlocking { app.drive() }

    @After
    fun tearDown() = app.close()

    private suspend fun run(name: String, args: String) =
        tools.getValue(name).prepare(ToolArgs(Json.parseToJsonElement(args).jsonObject)).let { it.risk to it.run().text }

    @Test
    fun `an id from before the lock leads nowhere until the folder is open`() = runBlocking {
        val folder = app.folder("Pribadi")
        val secret = app.local("ktp.jpg", folder)
        val known = ids.file(secret)
        app.locks.lock(folder)
        assertNull(files.getFile(ids.fileId(known)))
        assertNull(files.getFolder(folder))
        assertEquals(emptyList<DriveFile>(), files.filesByIds(listOf(secret)))
        assertTrue(files.readNote(secret) is AppResult.Failure)
        assertThrows(ToolException::class.java) { runBlocking { run("make_temporary", """{"file_ids":["$known"],"days":1}""") } }
        app.locks.openForOwner()
        assertEquals("ktp.jpg", files.getFile(secret)?.name)
    }

    @Test
    fun `changes are listed and one can be taken back`() = runBlocking {
        val file = app.local("lama.txt")
        app.files.renameFile(file, "baru.txt")
        val (risk, listed) = run("recent_activity", "{}")
        assertEquals(AiRisk.NONE, risk)
        val change = Json.parseToJsonElement(listed).jsonObject.getValue("changes").jsonArray.single().jsonObject
        assertEquals("renamed" to "lama.txt", change.getValue("what").jsonPrimitive.content to change.getValue("detail").jsonPrimitive.content)
        run("undo_activity", """{"change_id":"${change.getValue("id").jsonPrimitive.content}"}""")
        assertEquals("lama.txt", app.files.getFile(file)!!.name)
    }

    @Test
    fun `letting files disappear always asks and keeping them does not`() = runBlocking {
        val name = ids.file(app.local("struk.jpg"))
        assertEquals(AiRisk.CONFIRM, run("make_temporary", """{"file_ids":["$name"],"days":7}""").first)
        assertEquals(listOf("struk.jpg"), temporary.observe().first().map { it.file.name })
        assertEquals(AiRisk.CHANGE, run("make_temporary", """{"file_ids":["$name"],"days":0}""").first)
        assertEquals(0, temporary.observe().first().size)
    }
}
