package com.drdisagree.teledrive.core.ai

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import com.drdisagree.teledrive.core.ai.tools.AppTool
import com.drdisagree.teledrive.core.ai.tools.FileSelector
import com.drdisagree.teledrive.core.ai.tools.IdBook
import com.drdisagree.teledrive.core.ai.tools.LookTools
import com.drdisagree.teledrive.core.ai.tools.OrganizeTools
import com.drdisagree.teledrive.core.crypto.CredentialCipher
import com.drdisagree.teledrive.core.crypto.SecureFileDeleter
import com.drdisagree.teledrive.core.search.SmartQueryParser
import com.drdisagree.teledrive.data.repository.FileRepositoryImpl
import com.drdisagree.teledrive.data.repository.FileTextRepositoryImpl
import com.drdisagree.teledrive.data.repository.PlaylistRepositoryImpl
import com.drdisagree.teledrive.data.repository.StorageAnalyzer
import com.drdisagree.teledrive.data.repository.SyncHarness
import com.drdisagree.teledrive.data.repository.TEST_CHAT
import com.drdisagree.teledrive.data.repository.TagRepositoryImpl
import com.drdisagree.teledrive.data.repository.TrashRepositoryImpl
import com.drdisagree.teledrive.data.repository.document
import com.drdisagree.teledrive.data.repository.manifest
import com.drdisagree.teledrive.domain.model.AiProvider
import com.drdisagree.teledrive.domain.model.DriveChannel
import com.drdisagree.teledrive.domain.repository.ChannelRepository
import com.drdisagree.teledrive.domain.repository.TransferRepository
import com.drdisagree.teledrive.domain.usecase.MakeAvailableOfflineUseCase
import com.drdisagree.teledrive.testing.unused
import java.io.File
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AssistantSessionTest {

    private val harness = SyncHarness()
    private val rows = harness.database.fileDao()
    private val root = File.createTempFile("assistant", "").apply { delete(); mkdirs() }
    private val photos = ChatPhotos(harness.storagePaths)
    private val chatStore = ChatStore(harness.database.assistantChatDao(), photos)
    private lateinit var store: AiAccountStore

    /** Says the next scripted thing, whatever it is asked. */
    private class Script(private val answers: ArrayDeque<(List<AiTurn>) -> Any>) : AiClient {
        val asked = mutableListOf<List<AiTurn>>()
        override suspend fun models() = listOf("m")
        override suspend fun complete(system: String, turns: List<AiTurn>, tools: List<AiToolSpec>): AiTurn.Assistant {
            asked += turns
            return when (val next = answers.removeFirst()(turns)) {
                is AiException -> throw next
                is String -> AiTurn.Assistant(AiReply(next, emptyList()), JsonObject(emptyMap()))
                else -> {
                    @Suppress("UNCHECKED_CAST")
                    val calls = (next as List<Pair<String, String>>).mapIndexed { index, (name, args) ->
                        AiToolCall("call$index", name, Json.parseToJsonElement(args).jsonObject)
                    }
                    AiTurn.Assistant(AiReply("", calls), JsonObject(emptyMap()))
                }
            }
        }

        fun lastResults() = (asked.last().last() as AiTurn.Results).results
    }

    @After
    fun tearDown() {
        harness.close()
        root.deleteRecursively()
    }

    private fun tools(ids: IdBook): List<AppTool> {
        val database = harness.database
        val files = FileRepositoryImpl(
            fileDao = rows,
            folderDao = database.folderDao(),
            publishScheduler = harness.scheduler,
            localCopyDeleter = unused(),
            telegramClient = harness.telegram,
            manifestCodec = harness.codec,
            folderPathResolver = harness.folderPaths,
            activeChannel = harness.activeChannel,
            noteStore = harness.noteStore,
            streamCrypto = com.drdisagree.teledrive.core.crypto.StreamCrypto(),
            driveKeys = harness.driveKeys,
            settingsRepository = harness.settings,
            fileImporter = unused(),
            mediaMetadataExtractor = unused(),
            versionKeeper = harness.fileVersions
        )
        val transfers = object : TransferRepository by unused() {
            override suspend fun cancelForFiles(fileIds: List<String>) = Unit
        }
        val trash = TrashRepositoryImpl(
            storagePaths = harness.storagePaths,
            fileDao = rows,
            folderDao = database.folderDao(),
            backupDao = database.backupDao(),
            thumbnailDao = database.thumbnailDao(),
            telegramClient = harness.telegram,
            secureFileDeleter = SecureFileDeleter(),
            publishScheduler = harness.scheduler,
            pendingDeleteDao = database.pendingDeleteDao(),
            filePartDao = database.filePartDao(),
            activeChannel = harness.activeChannel,
            transferRepository = transfers,
            tombstoneDao = database.folderTombstoneDao(),
            fileVersionDao = database.fileVersionDao(),
            fileTextDao = database.fileTextDao(),
            playlistDao = database.playlistDao(),
            automationDao = database.automationDao(),
            photoPlaceDao = database.photoPlaceDao(),
            photoInsightDao = database.photoInsightDao(),
            fileCheckDao = database.fileCheckDao()
        )
        val tags = TagRepositoryImpl(database.tagDao(), rows, harness.activeChannel, harness.scheduler)
        val texts = FileTextRepositoryImpl(database.fileTextDao(), harness.activeChannel)
        val select = FileSelector(files, harness.folderPaths, ids)
        return LookTools(
            files, harness.fileVersions, texts, tags,
            StorageAnalyzer(rows, database.folderDao(), harness.activeChannel), unused(), select, SmartQueryParser(), harness.fetcher
        ).all() + OrganizeTools(
            files, trash, transfers, tags, PlaylistRepositoryImpl(database.playlistDao()), harness.fileVersions, texts,
            MakeAvailableOfflineUseCase(files, transfers), select
        ).all()
    }

    private suspend fun session(vararg answers: (List<AiTurn>) -> Any): Pair<AssistantSession, Script> {
        harness.telegram.documents = listOf(
            document(20, harness.caption(manifest("a", "struk.jpg", size = 5).copy(mimeType = "image/jpeg", createdAt = 1_700_000_000_000))),
            document(21, harness.caption(manifest("b", "pantai.jpg", size = 5).copy(mimeType = "image/jpeg", createdAt = 1_760_000_000_000))),
            document(22, harness.caption(manifest("c", "rahasia.jpg", size = 5).copy(mimeType = "image/jpeg", hidden = true)))
        )
        harness.newSync().fullResync()
        store = AiAccountStore(
            PreferenceDataStoreFactory.create { File(root, "s.preferences_pb") },
            object : CredentialCipher {
                override fun encrypt(plaintext: ByteArray) = plaintext.reversedArray()
                override fun decrypt(ciphertext: ByteArray) = ciphertext.reversedArray()
            }
        )
        store.save(AiAccount(AiProvider.CLAUDE, "k", "m"))
        val ids = IdBook()
        val script = Script(ArrayDeque(answers.toList()))
        val session = AssistantSession(
            store, { script }, tools(ids), ids, harness.settings,
            object : ChannelRepository by unused() {
                override fun observeChannels() = flowOf(emptyList<DriveChannel>())
            },
            chatStore, photos, AssistantMemories(harness.database.assistantMemoryDao())
        )
        return session to script
    }

    private suspend fun AssistantSession.idle() = withTimeout(10_000) { state.first { !it.busy } }

    private suspend fun AssistantSession.waiting() = withTimeout(10_000) { state.first { it.waiting != null } }

    private fun AssistantSession.steps() = state.value.items.filterIsInstance<ChatItem.Step>()

    @Test
    fun `it finds, tags and answers, and the change can be undone`() = runBlocking {
        val (session, script) = session(
            { listOf("search_files" to """{"words":["struk"]}""") },
            { turns ->
                assertTrue("struk.jpg" in (turns.last() as AiTurn.Results).results.single().text)
                listOf("tag_files" to """{"file_ids":["f1"],"add":["Belanja"]}""")
            },
            { "Sudah." }
        )

        session.send("tandai struk")
        session.idle()

        assertEquals("|Belanja|", rows.byId("a")!!.tags)
        assertEquals("Sudah.", (session.state.value.items.last() as ChatItem.Answer).text)
        val step = session.steps().last()
        assertTrue(step.canUndo)
        assertEquals(3, script.asked.size)

        session.undo(step.id)
        withTimeout(10_000) { session.state.first { s -> s.items.any { it is ChatItem.Step && it.status == StepStatus.UNDONE } } }
        assertEquals("", rows.byId("a")!!.tags)
    }

    @Test
    fun `nothing is trashed until the user agrees`() = runBlocking {
        val (session, script) = session(
            { listOf("search_files" to """{"words":["struk"]}""") },
            { listOf("trash_files" to """{"file_ids":["f1"]}""") },
            { "Baik." }
        )
        session.send("hapus struk")
        val step = session.waiting().waiting!!
        assertEquals(AiActionKind.TRASH, step.action.kind)
        assertEquals(listOf("struk.jpg"), step.action.names)
        assertEquals(null, rows.byId("a")!!.trashedAt)

        session.answerApproval(false)
        session.idle()

        assertEquals(null, rows.byId("a")!!.trashedAt)
        assertEquals(StepStatus.DECLINED, session.steps().last().status)
        assertTrue(script.lastResults().single().failed)
    }

    @Test
    fun `an agreed deletion can still be taken back from the trash`() = runBlocking {
        val (session, _) = session(
            { listOf("trash_files" to """{"filter":{"words":["struk"]}}""") },
            { "Selesai." }
        )
        session.send("hapus struk")
        session.waiting()
        session.answerApproval(true)
        session.idle()
        assertTrue(rows.byId("a")!!.trashedAt != null)

        session.undo(session.steps().last().id)
        withTimeout(10_000) { session.state.first { s -> s.items.any { it is ChatItem.Step && it.status == StepStatus.UNDONE } } }
        assertEquals(null, rows.byId("a")!!.trashedAt)
    }

    @Test
    fun `hidden files and made up ids stay out of reach`() = runBlocking {
        val (session, script) = session(
            { listOf("search_files" to """{"types":["image"]}""", "move_files" to """{"file_ids":["f99"],"to_folder_id":"root"}""") },
            { "Oke." }
        )
        session.send("semua foto")
        session.idle()

        val (search, move) = script.lastResults()
        assertTrue("\"total\":2" in search.text)
        assertFalse("rahasia" in search.text)
        assertTrue(move.failed)
    }

    @Test
    fun `sorting by year makes the folders and undo puts everything back`() = runBlocking {
        val (session, _) = session(
            { listOf("organize_files" to """{"filter":{"types":["image"]},"by":"year"}""") },
            { "Rapi." }
        )
        session.send("rapikan foto per tahun")
        session.idle()

        val names = harness.database.folderDao().allFolders(TEST_CHAT).associate { it.id to it.name }
        assertEquals("2023", names[rows.byId("a")!!.folderId])
        assertEquals("2025", names[rows.byId("b")!!.folderId])

        session.undo(session.steps().last().id)
        withTimeout(10_000) { session.state.first { s -> s.items.any { it is ChatItem.Step && it.status == StepStatus.UNDONE } } }
        assertEquals(null, rows.byId("a")!!.folderId)
    }

    @Test
    fun `with asking turned on even small changes wait`() = runBlocking {
        harness.settings.update { it.copy(aiAutoApply = false) }
        val (session, _) = session(
            { listOf("mark_files" to """{"filter":{"words":["struk"]},"mark":"favorite","on":true}""") },
            { "Ok" }
        )
        session.send("favoritkan")
        session.waiting()
        assertFalse(rows.byId("a")!!.isFavorite)
        session.answerApproval(true)
        session.idle()
        assertTrue(rows.byId("a")!!.isFavorite)
    }

    @Test
    fun `stopping while it waits leaves a conversation that can go on`() = runBlocking {
        val (session, script) = session(
            { listOf("trash_files" to """{"filter":{"words":["struk"]}}""") },
            { "Lanjut." }
        )
        session.send("hapus")
        session.waiting()
        session.stop()
        session.idle()
        session.send("tidak jadi")
        session.idle()

        val turns = script.asked.last()
        assertTrue(turns[turns.size - 2] is AiTurn.Results)
        assertEquals(null, rows.byId("a")!!.trashedAt)
        assertEquals("Lanjut.", (session.state.value.items.last() as ChatItem.Answer).text)
    }

    @Test
    fun `a chat is kept, can be opened after a restart and is retold to the model`() = runBlocking {
        val (first, _) = session({ "Hai juga." })
        first.send("halo dunia")
        first.idle()
        withTimeout(10_000) { while (chatStore.load().singleOrNull()?.items?.size != 2) kotlinx.coroutines.delay(20) }

        val script = Script(ArrayDeque(listOf({ _: List<AiTurn> -> "Lanjut." })))
        val ids = IdBook()
        val second = AssistantSession(
            store, { script }, tools(ids), ids, harness.settings,
            object : ChannelRepository by unused() {
                override fun observeChannels() = flowOf(emptyList<DriveChannel>())
            },
            chatStore, photos, AssistantMemories(harness.database.assistantMemoryDao())
        )
        val chat = withTimeout(10_000) { second.state.first { it.chats.isNotEmpty() } }.chats.single()
        assertEquals("halo dunia", chat.title)
        second.openChat(chat.id)
        second.send("terus?")
        second.idle()

        val told = script.asked.single()
        assertEquals("halo dunia", (told[0] as AiTurn.User).text)
        assertEquals("Hai juga.", (told[1] as AiTurn.Assistant).reply.text)
        assertEquals("terus?", (told[2] as AiTurn.User).text)
        assertEquals(4, second.state.value.items.size)
        assertEquals(4, second.state.value.items.map { it.id }.distinct().size)
    }

    @Test
    fun `an answer lands in its own chat even when another one is open`() = runBlocking {
        val gate = CompletableDeferred<Unit>()
        val (session, _) = session({ runBlocking { gate.await() }; "Ini." })
        session.send("satu")
        withTimeout(10_000) { session.state.first { it.items.size == 1 } }
        val firstChat = session.state.value.chatId!!
        session.newChat()
        withTimeout(10_000) { session.state.first { it.chatId == null } }
        gate.complete(Unit)
        session.idle()

        assertTrue(session.state.value.items.isEmpty())
        session.openChat(firstChat)
        val items = withTimeout(10_000) { session.state.first { it.items.isNotEmpty() } }.items
        assertEquals("Ini.", (items.last() as ChatItem.Answer).text)
    }

    @Test
    fun `a sent picture reaches the model once and goes with its chat`() = runBlocking {
        val (session, script) = session({ "Kucing." }, { "Ya." })
        session.send("ini apa", photo = byteArrayOf(1, 2, 3))
        session.idle()
        session.send("yakin?")
        session.idle()

        assertEquals(1, (script.asked[0].last() as AiTurn.User).images.size)
        assertTrue(script.asked[1].filterIsInstance<AiTurn.User>().all { it.images.isEmpty() })
        val name = (session.state.value.items.first() as ChatItem.Question).photo!!
        assertTrue(photos.file(name).isFile)
        session.deleteChat(session.state.value.chatId!!)
        withTimeout(10_000) { while (photos.file(name).exists()) kotlinx.coroutines.delay(20) }
        assertTrue(session.state.value.chats.isEmpty())
    }

    @Test
    fun `one account per provider, and switching keeps both`() = runBlocking {
        session()
        store.save(AiAccount(AiProvider.OPENAI, "o", "g"))
        assertEquals(AiProvider.OPENAI, store.get()!!.provider)
        store.use(AiProvider.CLAUDE)
        assertEquals("k", store.get()!!.apiKey)
        assertEquals(2, store.observeAll().first().all.size)
        store.remove(AiProvider.CLAUDE)
        assertEquals("o", store.get()!!.apiKey)
    }

    @Test
    fun `a refused key is reported and retry goes on without asking again`() = runBlocking {
        val (session, script) = session(
            { AiException(AiException.Reason.KEY_REFUSED) },
            { "Hai." }
        )
        session.send("halo")
        session.idle()
        assertEquals(AiException.Reason.KEY_REFUSED, (session.state.value.items.last() as ChatItem.Problem).reason)

        session.retry()
        session.idle()
        assertEquals(1, script.asked.last().size)
        assertEquals("Hai.", (session.state.value.items.last() as ChatItem.Answer).text)
    }

    @Test
    fun `a scheduled task puts deletions aside and they can be allowed later`() = runBlocking {
        val (session, script) = session(
            { listOf("search_files" to """{"words":["struk"]}""") },
            { listOf("trash_files" to """{"file_ids":["f1"]}""", "create_folder" to """{"name":"Arsip"}""") },
            { "1 struk menunggu izinmu." }
        )
        val outcome = session.runTask("Rapikan", "hapus struk lama", null)

        assertEquals(1, outcome.held)
        assertEquals("1 struk menunggu izinmu.", outcome.answer)
        assertEquals(null, session.state.value.chatId)
        assertEquals(1, session.state.value.chats.single().held)
        assertEquals("Rapikan", session.state.value.chats.single().title)
        assertEquals(null, rows.byId("a")!!.trashedAt)
        val results = script.lastResults()
        assertTrue(results[0].failed && !results[1].failed)

        // After a restart the short names are new, but the step still means the same file.
        val ids = IdBook().apply { file("something else") }
        val later = AssistantSession(
            store, { script }, tools(ids), ids, harness.settings, object : ChannelRepository by unused() {}, chatStore, photos,
            AssistantMemories(harness.database.assistantMemoryDao())
        )
        withTimeout(10_000) { later.state.first { it.chats.isNotEmpty() } }
        later.openChat(outcome.chatId)
        val step = later.steps().first { it.status == StepStatus.HELD }
        later.answerHeld(step.id, true)
        withTimeout(10_000) { later.state.first { s -> s.items.any { it.id == step.id && (it as ChatItem.Step).status == StepStatus.DONE } } }
        assertTrue(rows.byId("a")!!.trashedAt != null)
        assertEquals(null, rows.byId("b")!!.trashedAt)
    }

    @Test
    fun `declining what was put aside does nothing`() = runBlocking {
        val (session, _) = session({ listOf("trash_files" to """{"filter":{"words":["struk"]}}""") }, { "Oke." })
        val outcome = session.runTask("Rapikan", "hapus struk", null)
        session.openChat(outcome.chatId)
        val step = session.steps().single()
        session.answerHeld(step.id, false)
        assertEquals(StepStatus.DECLINED, session.steps().single().status)
        session.answerHeld(step.id, true)
        assertEquals(null, rows.byId("a")!!.trashedAt)
    }

    @Test
    fun `a task waits for the answer that is under way and starts fresh each time`() = runBlocking {
        val gate = CompletableDeferred<Unit>()
        val (session, script) = session(
            { runBlocking { gate.await() }; "Halo juga." }, { "Beres satu." }, { "Beres dua." }, { AiException(AiException.Reason.KEY_REFUSED) }
        )
        session.send("halo")
        val first = async { session.runTask("Harian", "cek", null) }
        delay(100)
        assertFalse(first.isCompleted)
        gate.complete(Unit)
        val chat = first.await().chatId
        assertEquals("Beres dua.", session.runTask("Harian", "cek", chat).answer)
        assertEquals(1, script.asked.last().size)
        val failed = session.runTask("Harian", "cek", chat)
        assertEquals(AiException.Reason.KEY_REFUSED, failed.problem)
        assertEquals(null, failed.answer)
        assertEquals(2, session.state.value.chats.size)
    }
}
