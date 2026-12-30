package com.drdisagree.teledrive.core.ai

import androidx.datastore.preferences.core.edit
import com.drdisagree.teledrive.core.ai.AiException.Reason
import com.drdisagree.teledrive.core.ai.tools.AppTool
import com.drdisagree.teledrive.core.ai.tools.IdBook
import com.drdisagree.teledrive.core.ai.tools.Prepared
import com.drdisagree.teledrive.core.ai.tools.ToolArgs
import com.drdisagree.teledrive.core.ai.tools.ToolException
import com.drdisagree.teledrive.core.ai.tools.ToolOutput
import com.drdisagree.teledrive.core.ai.tools.tool
import com.drdisagree.teledrive.core.common.SafeLog
import com.drdisagree.teledrive.domain.model.DriveChannel
import com.drdisagree.teledrive.domain.repository.ChannelRepository
import com.drdisagree.teledrive.domain.repository.SettingsRepository
import java.time.ZonedDateTime
import java.util.UUID
import java.util.concurrent.atomic.AtomicLong
import kotlin.concurrent.Volatile
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put

/**
 * The conversations with the assistant. They keep going while the app runs, so leaving the screen
 * does not stop the work. Whether an action needs a yes is decided here and never by the model.
 */
class AssistantSession(
    private val accounts: AiAccountStore,
    private val clients: AiClients,
    appTools: List<AppTool>,
    private val ids: IdBook,
    private val settings: SettingsRepository,
    private val channels: ChannelRepository,
    private val store: ChatStore,
    private val photos: ChatPhotos,
    private val memories: AssistantMemories,
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
) {

    private data class Shelf(
        val chats: List<ChatStore.Chat> = emptyList(),
        val open: String? = null,
        val busy: String? = null
    )

    @Volatile
    private var shelf = Shelf()

    private val _state = MutableStateFlow(AssistantState())
    val state: StateFlow<AssistantState> = _state.asStateFlow()

    private fun arrange(change: (Shelf) -> Shelf) = synchronized(_state) {
        shelf = change(shelf)
        _state.value = shelf.toState()
    }

    private fun Shelf.toState() = AssistantState(
        chatId = open,
        items = chats.firstOrNull { it.id == open }?.items.orEmpty(),
        chats = chats.sortedWith(compareByDescending<ChatStore.Chat> { it.pinned }.thenByDescending { it.updatedAt })
            .map { chat ->
                ChatSummary(
                    chat.id, chat.title, chat.pinned, chat.updatedAt,
                    chat.items.count { it is ChatItem.Question || it is ChatItem.Answer },
                    chat.items.count { it is ChatItem.Step && it.status == StepStatus.HELD }
                )
            },
        busyChat = busy
    )

    private val _destinations = MutableSharedFlow<AiDestination>(extraBufferCapacity = 4)
    val destinations: SharedFlow<AiDestination> = _destinations.asSharedFlow()

    private val _finished = MutableSharedFlow<String>(extraBufferCapacity = 4)

    /** Chats that just got their answer, for telling a user who went somewhere else. */
    val finished: SharedFlow<String> = _finished.asSharedFlow()

    private val tools = (appTools + undoTool()).associateBy { it.spec.name }

    /** What the provider saw of the chat in [turnsOf]. */
    private val turns = mutableListOf<AiTurn>()
    private var turnsOf: Any? = null

    /** The last question in [turns]; going on after a problem must not ask it twice. */
    private var toldUpTo = 0L
    private val undos = LinkedHashMap<Long, suspend () -> Unit>()
    private val nextId = AtomicLong(1)
    private var job: Job? = null
    private var approval: CompletableDeferred<Boolean>? = null

    /** The title of the scheduled task that is running, while nobody is there to be asked. */
    @Volatile
    private var task: String? = null

    private val loading = scope.launch { load() }

    /** Shows chats that were put into the store from outside, such as from a backup. */
    fun reload() {
        scope.launch {
            loading.join()
            load()
        }
    }

    private suspend fun load() {
        val saved = runCatching { store.load() }.onFailure { SafeLog.w(TAG, "Chats could not be read", it) }.getOrDefault(emptyList())
        nextId.updateAndGet { maxOf(it, (saved.flatMap { chat -> chat.items }.maxOfOrNull { item -> item.id } ?: 0) + 1) }
        arrange { shelf ->
            val here = shelf.chats.mapTo(HashSet()) { it.id }
            shelf.copy(chats = shelf.chats + saved.filterNot { it.id in here })
        }
    }

    /** [photo] is a JPEG; [file] is the drive file the question is about. */
    fun send(text: String, photo: ByteArray? = null, file: Pair<String, String>? = null) {
        val clean = text.trim()
        if (clean.isEmpty() && photo == null || shelf.busy != null) return
        val chatId = shelf.open ?: UUID.randomUUID().toString()
        start(chatId) {
            val question = ChatItem.Question(nextId.getAndIncrement(), clean, photo?.let { photos.keep(it) }, file?.first, file?.second)
            ask(chatId, question, titleOf(question))
        }
    }

    private suspend fun ask(chatId: String, question: ChatItem.Question, title: String) {
        arrange { shelf ->
            val chat = shelf.chats.firstOrNull { it.id == chatId } ?: ChatStore.Chat(chatId, title, false, 0, emptyList())
            val next = chat.copy(items = chat.items + question, updatedAt = System.currentTimeMillis())
            shelf.copy(chats = shelf.chats.filterNot { it.id == chatId } + next)
        }
        save(chatId)
    }

    data class TaskOutcome(
        val chatId: String,
        /** The last thing that was said; null when it did not get that far. */
        val answer: String?,
        /** Steps that wait for a yes. */
        val held: Int,
        val problem: Reason?
    )

    /**
     * Does [prompt] with nobody watching, after whatever is being answered now. Each run starts fresh in
     * the task's own chat, and what needs a yes is put aside there instead of waiting for it.
     */
    suspend fun runTask(title: String, prompt: String, chatId: String?): TaskOutcome {
        loading.join()
        val chat = chatId ?: UUID.randomUUID().toString()
        val first = nextId.get()
        while (true) {
            state.first { !it.busy }
            val running = start(chat, show = false) {
                task = title
                turnsOf = null
                ask(chat, ChatItem.Question(nextId.getAndIncrement(), prompt, scheduled = true), title)
            } ?: continue
            try {
                running.join()
            } catch (e: CancellationException) {
                running.cancel()
                throw e
            }
            break
        }
        val items = shelf.chats.firstOrNull { it.id == chat }?.items.orEmpty().filter { it.id >= first }
        return TaskOutcome(
            chat,
            (items.lastOrNull { it is ChatItem.Answer } as? ChatItem.Answer)?.text,
            items.count { it is ChatItem.Step && it.status == StepStatus.HELD },
            (items.lastOrNull { it is ChatItem.Problem } as? ChatItem.Problem)?.reason
        )
    }

    /** Does or drops what a scheduled task had put aside. */
    fun answerHeld(stepId: Long, approved: Boolean) {
        val step = step(stepId)?.takeIf { it.status == StepStatus.HELD } ?: return
        val call = step.held
        if (!approved || call == null) {
            change(stepId) { it.copy(status = StepStatus.DECLINED, held = null) }
            synchronized(notes) { notes += "The user declined: ${actionOf(stepId)}" }
            saveChatOf(stepId)
            return
        }
        change(stepId) { it.copy(status = StepStatus.RUNNING) }
        scope.launch {
            val result = carryOut(stepId, AiToolCall("held", call.name, renewed(call))) { prepared ->
                val same = prepared.action == step.action
                // The drive has changed since, so the user sees what it means now before it happens.
                if (!same) change(stepId) { it.copy(action = prepared.action, status = StepStatus.HELD) }
                same
            }
            if (result != null) {
                change(stepId) { it.copy(held = null) }
                synchronized(notes) { notes += "The user approved ${actionOf(stepId)}. Result: ${result.text.take(MAX_NOTE)}" }
            }
            saveChatOf(stepId)
        }
    }

    private fun renewed(call: HeldCall): JsonObject {
        val names = ids.renew(call.ids)
        val text = SHORT_NAME.replace(call.arguments.toString()) { found -> names[found.groupValues[1]]?.let { "\"$it\"" } ?: found.value }
        return Json.parseToJsonElement(text).jsonObject
    }

    private fun saveChatOf(stepId: Long) {
        val chatId = shelf.chats.firstOrNull { chat -> chat.items.any { it.id == stepId } }?.id ?: return
        scope.launch { save(chatId) }
    }

    private fun titleOf(question: ChatItem.Question): String =
        question.text.lineSequence().first().take(TITLE_LENGTH).ifEmpty { question.fileName ?: "…" }

    /** Goes on after a problem without asking again. */
    fun retry() {
        val chatId = shelf.open ?: return
        if (shelf.busy != null) return
        start(chatId) { edit(chatId) { items -> items.filterNot { it is ChatItem.Problem } } }
    }

    fun stop() {
        job?.cancel()
    }

    fun answerApproval(approved: Boolean) {
        approval?.complete(approved)
    }

    fun newChat() = arrange { it.copy(open = null) }

    fun openChat(id: String) = arrange { shelf -> if (shelf.chats.any { it.id == id }) shelf.copy(open = id) else shelf }

    fun renameChat(id: String, title: String) {
        val clean = title.trim().take(MAX_TITLE)
        if (clean.isNotEmpty()) changeChat(id) { it.copy(title = clean) }
    }

    fun pinChat(id: String, pinned: Boolean) = changeChat(id) { it.copy(pinned = pinned) }

    private fun changeChat(id: String, change: (ChatStore.Chat) -> ChatStore.Chat) {
        arrange { shelf -> shelf.copy(chats = shelf.chats.map { if (it.id == id) change(it) else it }) }
        scope.launch { save(id) }
    }

    fun deleteChat(id: String) {
        if (shelf.busy == id) stop()
        val running = job
        arrange { shelf ->
            shelf.copy(chats = shelf.chats.filterNot { it.id == id }, open = shelf.open.takeIf { it != id })
        }
        scope.launch {
            running?.join()
            store.delete(id)
            store.prune(shelf.chats)
        }
    }

    /** For signing out: neither keys nor conversations stay. */
    suspend fun forgetAll() {
        stop()
        job?.join()
        arrange { Shelf() }
        turns.clear()
        turnsOf = null
        synchronized(notes) { notes.clear() }
        synchronized(undos) { undos.clear() }
        ids.clear()
        store.clear()
        accounts.removeAll()
        photos.keepOnly(emptySet())
        memories.clear()
    }

    fun undo(stepId: Long) {
        val revert = synchronized(undos) { undos.remove(stepId) } ?: return
        scope.launch {
            val worked = runCatching { revert() }.onFailure { SafeLog.w(TAG, "Undo failed", it) }.isSuccess
            change(stepId) { it.copy(canUndo = false, status = if (worked) StepStatus.UNDONE else StepStatus.FAILED) }
            if (worked) synchronized(notes) { notes += "The user pressed undo on: ${actionOf(stepId)}" }
        }
    }

    /** Notes reach the model with the user's next message, never in the middle of a tool call. */
    private val notes = mutableListOf<String>()

    private fun step(id: Long): ChatItem.Step? =
        shelf.chats.firstNotNullOfOrNull { chat -> chat.items.firstOrNull { it.id == id } } as? ChatItem.Step

    private fun actionOf(stepId: Long): String = step(stepId)?.action?.let { action ->
        "${action.kind.name.lowercase()} ${action.names.joinToString()}"
    }.orEmpty()

    /** Only one answer at a time: null when another one is still being worked on. */
    private fun start(chatId: String, show: Boolean = true, before: suspend () -> Unit): Job? {
        val free = synchronized(_state) {
            (shelf.busy == null).also { free -> if (free) arrange { it.copy(open = if (show) chatId else it.open, busy = chatId) } }
        }
        if (!free) return null
        val previous = job
        return scope.launch {
            loading.join()
            previous?.join()
            try {
                before()
                converse(chatId)
                if (show) _finished.tryEmit(chatId)
            } catch (e: CancellationException) {
                throw e
            } catch (e: AiException) {
                add(chatId, ChatItem.Problem(nextId.getAndIncrement(), e.reason, e.message))
            } catch (e: Exception) {
                SafeLog.w(TAG, "The assistant stopped", e)
                add(chatId, ChatItem.Problem(nextId.getAndIncrement(), Reason.OTHER, e.message))
            } finally {
                task = null
                withContext(NonCancellable) { settle(chatId) }
            }
        }.also { job = it }
    }

    /**
     * Carries on with what the provider already has, or tells it the story so far in plain text:
     * its own signed messages mean nothing to another provider and are not kept on disk.
     */
    private suspend fun catchUp(chatId: String, account: AiAccount) {
        val items = shelf.chats.first { it.id == chatId }.items
        val key = Triple(chatId, account.provider, account.model)
        if (turnsOf == key && turns.isNotEmpty()) {
            val question = items.last { it is ChatItem.Question } as ChatItem.Question
            if (question.id > toldUpTo) {
                forgetPictures()
                turns += userTurn(question, attachNotes())
                toldUpTo = question.id
            }
            return
        }
        turnsOf = null
        turns.clear()
        synchronized(notes) { notes.clear() }
        // A scheduled run costs the same each time, however often it ran before.
        turns += retell(if (task != null) items.takeLast(1) else items)
        turnsOf = key
        toldUpTo = items.last { it is ChatItem.Question }.id
    }

    private suspend fun userTurn(question: ChatItem.Question, before: String = ""): AiTurn.User {
        val about = question.fileId?.let { "[The user asks about the file ${ids.file(it)} \"${question.fileName}\"]\n" }.orEmpty()
        val picture = question.photo?.let { photos.read(it) }
        val text = question.text.ifEmpty { "What is in this picture?" }
        return AiTurn.User(before + about + text, listOfNotNull(picture))
    }

    private suspend fun retell(items: List<ChatItem>): List<AiTurn> {
        val story = mutableListOf<AiTurn>()
        val said = StringBuilder()
        fun flush() {
            if (said.isEmpty()) return
            val text = said.toString().trim()
            said.clear()
            if (story.isNotEmpty()) story += AiTurn.Assistant(AiReply(text, emptyList()), plainAnswer(text))
        }
        val recent = items.takeLast(MAX_RETOLD)
        recent.forEach { item ->
            when (item) {
                is ChatItem.Question -> {
                    flush()
                    // Only the newest picture is worth its price.
                    story += userTurn(if (item.id == recent.last().id) item else item.copy(photo = null))
                }

                is ChatItem.Answer -> said.append(item.text).append('\n')
                is ChatItem.Step -> said.append("[${item.action.kind.name.lowercase()} ${item.action.names.joinToString()}: ${item.status.name.lowercase()}]\n")
                is ChatItem.Files -> said.append("[showed ${item.fileIds.size} files]\n")
                is ChatItem.Problem -> Unit
            }
        }
        if (said.isNotEmpty()) {
            flush()
            story += AiTurn.User("[Go on]")
        }
        return story
    }

    private fun plainAnswer(text: String): JsonObject = buildJsonObject {
        put("role", "assistant")
        put("content", text)
    }

    private fun attachNotes(): String = synchronized(notes) {
        if (notes.isEmpty()) "" else notes.joinToString("\n", "[", "]\n").also { notes.clear() }
    }

    private suspend fun converse(chatId: String) {
        val account = accounts.get() ?: throw AiException(Reason.NOT_SET_UP)
        val client = clients.of(account)
        catchUp(chatId, account)
        val specs = tools.values.map { it.spec }
        repeat(MAX_ROUNDS) {
            trim()
            val drive = channels.observeChannels().first().firstOrNull { it.isActive }?.displayName
                ?: DriveChannel.displayNameOf("")
            val system = AssistantPrompt.system(
                ZonedDateTime.now(), drive, settings.preferences.first().aiShortAnswers, memories.all(), task
            )
            val answer = withRetries { client.complete(system, turns.toList(), specs) }
            val reply = answer.reply
            if (reply.text.isEmpty() && reply.calls.isEmpty()) throw AiException(Reason.OTHER, "Empty answer")
            turns += answer
            if (reply.text.isNotEmpty()) {
                add(chatId, ChatItem.Answer(nextId.getAndIncrement(), reply.text, account.model, System.currentTimeMillis()))
            }
            if (reply.calls.isEmpty()) return
            runCalls(chatId, reply.calls)
        }
        throw AiException(Reason.TOO_LONG)
    }

    private suspend fun withRetries(ask: suspend () -> AiTurn.Assistant): AiTurn.Assistant {
        RETRY_WAITS_MS.forEach { wait ->
            try {
                return ask()
            } catch (e: AiException) {
                if (e.reason != Reason.RATE_LIMITED && e.reason != Reason.NETWORK) throw e
                delay(wait.milliseconds)
            }
        }
        return ask()
    }

    /** Every call gets an answer even when stopped, or the provider would refuse the conversation. */
    private suspend fun runCalls(chatId: String, calls: List<AiToolCall>) {
        val results = mutableListOf<AiToolResult>()
        try {
            for (call in calls) results += run(chatId, call)
        } finally {
            val answered = results.map { it.callId }.toSet()
            calls.filter { it.id !in answered }.forEach {
                results += AiToolResult(it.id, "The user stopped this before it ran or finished.", failed = true)
            }
            turns += AiTurn.Results(results)
        }
    }

    private suspend fun run(chatId: String, call: AiToolCall): AiToolResult {
        val id = nextId.getAndIncrement()
        var held = false
        val result = carryOut(id, call) { prepared ->
            when (allowed(chatId, id, call, prepared)) {
                Permission.YES -> true
                Permission.NO -> false
                Permission.LATER -> false.also { held = true }
            }
        }
        return result ?: AiToolResult(
            call.id,
            if (held) {
                "This needs the user's yes. It has been put aside and the app will ask later. Do not repeat it; go on with the rest."
            } else {
                "The user declined this. Do not retry it or work around it."
            },
            failed = true
        )
    }

    /** Null when [mayRun] did not let it. */
    private suspend fun carryOut(id: Long, call: AiToolCall, mayRun: suspend (Prepared) -> Boolean): AiToolResult? {
        return try {
            val tool = tools[call.name] ?: throw ToolException("There is no tool \"${call.name}\".")
            if (task != null && call.name in NOT_ALONE) throw ToolException("A scheduled task cannot do this.")
            val prepared = tool.prepare(ToolArgs(call.arguments))
            if (!mayRun(prepared)) return null
            val output = prepared.run()
            output.undo?.let { undo ->
                synchronized(undos) {
                    undos[id] = undo
                    while (undos.size > MAX_UNDOS) {
                        val oldest = undos.keys.first()
                        undos.remove(oldest)
                        change(oldest) { it.copy(canUndo = false) }
                    }
                }
            }
            change(id) { it.copy(status = StepStatus.DONE, canUndo = output.undo != null) }
            val chatId = shelf.chats.firstOrNull { chat -> chat.items.any { it.id == id } }?.id
            if (output.files.isNotEmpty() && chatId != null) add(chatId, ChatItem.Files(nextId.getAndIncrement(), output.files))
            // Nobody asked to be taken anywhere by something that runs by itself.
            if (task == null) output.open?.let { _destinations.tryEmit(it) }
            AiToolResult(call.id, output.text.capped(), images = output.images)
        } catch (e: CancellationException) {
            change(id) { it.copy(status = StepStatus.FAILED) }
            throw e
        } catch (e: ToolException) {
            change(id) { it.copy(status = StepStatus.FAILED) }
            AiToolResult(call.id, e.message.orEmpty(), failed = true)
        } catch (e: Exception) {
            SafeLog.w(TAG, "Tool ${call.name} failed", e)
            change(id) { it.copy(status = StepStatus.FAILED) }
            AiToolResult(call.id, "It failed unexpectedly.", failed = true)
        }
    }

    private enum class Permission { YES, NO, LATER }

    private suspend fun allowed(chatId: String, id: Long, call: AiToolCall, prepared: Prepared): Permission {
        val prefs = settings.preferences.first()
        val ask = prepared.risk.needsApproval(prefs.aiAutoApply, prefs.aiReadContents, prepared.action.count)
        if (ask && task != null) {
            val later = HeldCall(call.name, call.arguments, ids.meanings(call.arguments.toString()))
            // The same question from the run before is still open; asking it once is enough.
            edit(chatId) { items ->
                items.filterNot { it is ChatItem.Step && it.status == StepStatus.HELD && it.action == prepared.action && it.held?.name == call.name }
            }
            add(chatId, ChatItem.Step(id, prepared.action, StepStatus.HELD, held = later))
            return Permission.LATER
        }
        // Ready before the question shows, so a quick answer is never lost.
        val decision = CompletableDeferred<Boolean>()
        if (ask) approval = decision
        add(chatId, ChatItem.Step(id, prepared.action, if (ask) StepStatus.WAITING else StepStatus.RUNNING))
        if (!ask) return Permission.YES
        val approved = try {
            decision.await()
        } finally {
            approval = null
        }
        change(id) { it.copy(status = if (approved) StepStatus.RUNNING else StepStatus.DECLINED) }
        return if (approved) Permission.YES else Permission.NO
    }

    private fun undoTool() = tool(
        "undo_last_change", "Undo the latest change you made that can still be undone."
    ) {
        val stepId = synchronized(undos) { undos.keys.lastOrNull() } ?: throw ToolException("Nothing can be undone.")
        val step = step(stepId) ?: throw ToolException("Nothing can be undone.")
        Prepared(AiAction(AiActionKind.UNDO, names = step.action.names), AiRisk.CHANGE) {
            val revert = synchronized(undos) { undos.remove(stepId) } ?: throw ToolException("Already undone.")
            revert()
            change(stepId) { it.copy(status = StepStatus.UNDONE, canUndo = false) }
            ToolOutput("Undone.")
        }
    }

    private suspend fun settle(chatId: String) {
        edit(chatId) { items ->
            items.map { item ->
                if (item is ChatItem.Step && (item.status == StepStatus.WAITING || item.status == StepStatus.RUNNING)) {
                    item.copy(status = StepStatus.FAILED)
                } else {
                    item
                }
            }
        }
        arrange { it.copy(busy = null) }
        save(chatId)
        val kept = store.prune(shelf.chats).map { it.id }.toSet()
        arrange { shelf -> shelf.copy(chats = shelf.chats.filter { it.id in kept || it.id == shelf.busy }) }
    }

    private suspend fun save(chatId: String) {
        shelf.chats.firstOrNull { it.id == chatId }?.let { store.save(it) }
    }

    /** Pictures cost the most and are of no use once their question is answered. */
    private fun forgetPictures() {
        turns.replaceAll { turn ->
            if (turn is AiTurn.User && turn.images.isNotEmpty()) {
                AiTurn.User(turn.text)
            } else if (turn is AiTurn.Results && turn.results.any { it.images.isNotEmpty() }) {
                AiTurn.Results(turn.results.map { AiToolResult(it.callId, it.text, it.failed) })
            } else {
                turn
            }
        }
    }

    /** Drops whole exchanges from the start, because a tool answer cannot stand without its call. */
    private fun trim() {
        while (turns.sumOf(::sizeOf) > MAX_CHARS) {
            val second = turns.drop(1).indexOfFirst { it is AiTurn.User }
            if (second < 0) return
            repeat(second + 1) { turns.removeAt(0) }
        }
    }

    private fun sizeOf(turn: AiTurn): Int = when (turn) {
        is AiTurn.User -> turn.text.length
        is AiTurn.Assistant -> turn.raw.toString().length
        is AiTurn.Results -> turn.results.sumOf { it.text.length }
    }

    private fun String.capped() = if (length <= MAX_RESULT) this else take(MAX_RESULT) + "\n[cut short; ask for less at a time]"

    private fun add(chatId: String, item: ChatItem) = edit(chatId) { it + item }

    private fun edit(chatId: String, change: (List<ChatItem>) -> List<ChatItem>) = arrange { shelf ->
        shelf.copy(
            chats = shelf.chats.map { chat ->
                if (chat.id == chatId) chat.copy(items = change(chat.items), updatedAt = System.currentTimeMillis()) else chat
            }
        )
    }

    private fun change(id: Long, edit: (ChatItem.Step) -> ChatItem.Step) = arrange { shelf ->
        shelf.copy(
            chats = shelf.chats.map { chat ->
                if (chat.items.none { it.id == id }) return@map chat
                chat.copy(items = chat.items.map { if (it.id == id && it is ChatItem.Step) edit(it) else it })
            }
        )
    }

    private companion object {
        const val TAG = "Assistant"
        const val MAX_ROUNDS = 40
        const val TITLE_LENGTH = 42
        const val MAX_TITLE = 60

        /** Enough to follow the talk without paying for all of it again. */
        const val MAX_RETOLD = 40
        const val MAX_UNDOS = 20
        const val MAX_NOTE = 600
        val SHORT_NAME = Regex("\"([a-z]\\d+)\"")

        /** A task must not make more tasks, teach itself things or take back what the user did. */
        val NOT_ALONE = setOf("edit_task", "remember", "forget", "undo_last_change", "switch_drive")
        const val MAX_RESULT = 24_000
        const val MAX_CHARS = 400_000
        val RETRY_WAITS_MS = listOf(3_000L, 10_000L)
    }
}
