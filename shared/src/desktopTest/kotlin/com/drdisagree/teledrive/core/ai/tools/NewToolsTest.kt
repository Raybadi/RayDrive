package com.drdisagree.teledrive.core.ai.tools

import com.drdisagree.teledrive.core.ai.AiRisk
import com.drdisagree.teledrive.core.ai.AssistantMemories
import com.drdisagree.teledrive.core.ai.AssistantTasks
import com.drdisagree.teledrive.core.common.AppResult
import com.drdisagree.teledrive.core.documents.DocumentReader
import com.drdisagree.teledrive.core.documents.PdfJobs
import com.drdisagree.teledrive.core.files.GeneratedFiles
import com.drdisagree.teledrive.core.media.VideoJobs
import com.drdisagree.teledrive.data.repository.SyncHarness
import com.drdisagree.teledrive.domain.model.BackupState
import com.drdisagree.teledrive.domain.model.DriveFile
import com.drdisagree.teledrive.domain.model.FileCategory
import com.drdisagree.teledrive.domain.repository.FileRepository
import com.drdisagree.teledrive.domain.repository.TransferRepository
import com.drdisagree.teledrive.testing.unused
import java.io.File
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class NewToolsTest {

    private val harness = SyncHarness()
    private val ids = IdBook()
    private var note: Pair<String, String>? = null
    private val made = mutableMapOf<String, ByteArray>()

    private fun drive(name: String) = DriveFile(
        id = name, folderId = null, name = name, sizeBytes = 1, mimeType = "", category = FileCategory.DOCUMENT, localPath = null,
        contentHash = null, chatId = 1, messageId = 1, remoteFileId = null, remoteUniqueId = null, backupState = BackupState.BACKED_UP,
        isHidden = false, isArchived = false, isFavorite = false, isEncrypted = false, width = null, height = null, durationMs = null,
        trashedAt = null, createdAt = 0, modifiedAt = 0, addedAt = 0
    )

    private val files = object : FileRepository by unused() {
        override suspend fun importLocalFile(localPath: String, folderId: String?, displayName: String?): AppResult<DriveFile> {
            made[displayName!!] = File(localPath).readBytes()
            return AppResult.Success(drive(displayName))
        }

        override suspend fun getFile(id: String): DriveFile? = drive(id).takeIf { id.endsWith(".md") }
        override suspend fun readNote(fileId: String) = AppResult.Success("# Belanja\n- [ ] Kopi\n- [ ] Gula")
        override suspend fun saveNote(fileId: String?, folderId: String?, title: String, body: String): AppResult<String> {
            note = title to body
            return AppResult.Success(fileId ?: "new.md")
        }
    }
    private val transfers = object : TransferRepository by unused() {
        override suspend fun enqueueUpload(fileId: String, priority: Int) = AppResult.Success("t")
    }
    private val generated = GeneratedFiles(harness.storagePaths, files, unused(), transfers)
    private val make = MakeTools(
        generated, PdfJobs(harness.fetcher, generated, unused()), VideoJobs(harness.fetcher, generated), null, files, transfers,
        FileSelector(files, harness.folderPaths, ids)
    ).all().associateBy { it.spec.name }
    private val memories = AssistantMemories(harness.database.assistantMemoryDao())
    private val tasks = AssistantTasks(harness.database.assistantTaskDao(), {}) { _, _, _ -> error("not now") }
    private val own = OwnTools(memories, { tasks }, ids).all().associateBy { it.spec.name }

    @After
    fun close() = harness.close()

    private fun Map<String, AppTool>.prepare(name: String, json: String) =
        runBlocking { getValue(name).prepare(ToolArgs(Json.parseToJsonElement(json).jsonObject)) }

    private fun refusal(run: () -> Unit) = assertThrows(ToolException::class.java) { run() }.message.orEmpty()

    @Test
    fun `a table becomes an Excel file`() = runBlocking {
        val step = make.prepare(
            "write_table", """{"name":"Rekap","sheets":[{"name":"Mei","rows":["Toko | Jumlah","| Warung A | 12000 |","Total | =SUM(B2:B2)"]}]}"""
        )
        assertEquals(AiRisk.CHANGE, step.risk)
        assertEquals(listOf("Rekap.xlsx"), step.action.names)
        assertTrue(made.isEmpty())
        step.run()
        val file = File.createTempFile("rekap", ".xlsx").apply { writeBytes(made.getValue("Rekap.xlsx")) }
        val text = DocumentReader.read(file).single().text
        assertTrue(text, text.contains("Warung A") && text.contains("12000"))
        file.delete()
        assertTrue(refusal { make.prepare("write_table", """{"name":"x","sheets":[]}""") }.contains("sheet"))
    }

    @Test
    fun `tasks are added and ticked off by their words`() = runBlocking {
        val id = ids.file("list.md")
        make.prepare("edit_checklist", """{"file_id":"$id","add":["Teh"],"done":["kopi"]}""").run()
        assertEquals("list" to "# Belanja\n- [x] Kopi\n- [ ] Gula\n- [ ] Teh", note)
        assertTrue(refusal { make.prepare("edit_checklist", """{"file_id":"$id","done":["Roti"]}""") }.contains("None"))
        make.prepare("edit_checklist", """{"title":"Baru","add":["Satu"]}""").run()
        assertEquals("Baru" to "- [ ] Satu", note)
    }

    @Test
    fun `a new task waits for a yes and can be taken back`(): Unit = runBlocking {
        val step = own.prepare("edit_task", """{"title":"Rapikan","what":"Rapikan unduhan","time":"7.30","days":["friday","monday"]}""")
        assertEquals(AiRisk.CONFIRM, step.risk)
        assertEquals("15@07:30", step.action.target)
        val done = step.run()
        val saved = tasks.observe().first().single()
        assertEquals(setOf(1, 5) to 450, saved.days to saved.minuteOfDay)
        val pause = own.prepare("edit_task", """{"task_id":"${ids.task(saved.id)}","on":false}""")
        assertEquals(AiRisk.CHANGE, pause.risk)
        pause.run()
        assertFalse(tasks.observe().first().single().enabled)
        done.undo!!()
        assertTrue(tasks.observe().first().isEmpty())
        refusal { own.prepare("edit_task", """{"what":"x","time":"25:00"}""") }
    }

    @Test
    fun `what it should remember is kept once and can be forgotten`() = runBlocking {
        own.prepare("remember", """{"text":"Struk di  folder Keuangan"}""").run()
        own.prepare("remember", """{"text":"struk di folder keuangan"}""").run()
        val memory = memories.all().single()
        assertEquals("Struk di folder Keuangan", memory.text)
        own.prepare("forget", """{"memory_id":"n${memory.id}"}""").run()
        assertTrue(memories.all().isEmpty())
    }
}
