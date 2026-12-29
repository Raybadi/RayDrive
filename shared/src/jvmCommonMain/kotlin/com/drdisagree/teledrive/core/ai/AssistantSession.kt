package com.drdisagree.teledrive.core.ai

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
import java.util.concurrent.atomic.AtomicLong
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * One conversation, kept while the app runs so leaving the screen does not stop the work. Whether an
 * action needs a yes is decided here and never by the model.
 */
class AssistantSession(
    private val accounts: AiAccountStore,
    private val clients: AiClients,
    appTools: List<AppTool>,
    private val ids: IdBook,
    private val settings: SettingsRepository,
    private val channels: ChannelRepository,
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
) {

    private val _state = MutableStateFlow(AssistantState())
    val state: StateFlow<AssistantState> = _state.asStateFlow()

    private val _destinations = MutableSharedFlow<AiDestination>(extraBufferCapacity = 4)
    val destinations: SharedFlow<AiDestination> = _destinations.asSharedFlow()

    private val tools = (appTools + undoTool()).associateBy { it.spec.name }
    private val turns = mutableListOf<AiTurn>()
    private val undos = LinkedHashMap<Long, suspend () -> Unit>()
    private val nextId = AtomicLong(1)
    private var job: Job? = null
    private var approval: CompletableDeferred<Boolean>? = null

    fun send(text: String) {
        val clean = text.trim()
        if (clean.isEmpty() || _state.value.busy) return
        add(ChatItem.Question(nextId.getAndIncrement(), clean))
        start { turns += AiTurn.User(clean) }
    }

    /** Goes on after a problem without asking again. */
    fun retry() {
        if (_state.value.busy || turns.isEmpty()) return
        _state.update { state -> state.copy(items = state.items.filterNot { it is ChatItem.Problem }) }
        start {}
    }

    fun stop() {
        job?.cancel()
    }

    fun answerApproval(approved: Boolean) {
        approval?.complete(approved)
    }

    fun clear() {
        val previous = job
        previous?.cancel()
        job = scope.launch {
            previous?.join()
            turns.clear()
            synchronized(notes) { notes.clear() }
            undos.clear()
            ids.clear()
            _state.value = AssistantState()
        }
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

    private fun actionOf(stepId: Long): String =
        (_state.value.items.firstOrNull { it.id == stepId } as? ChatItem.Step)?.action?.let { action ->
            "${action.kind.name.lowercase()} ${action.names.joinToString()}"
        }.orEmpty()

    private fun start(before: () -> Unit) {
        val previous = job
        _state.update { it.copy(busy = true) }
        job = scope.launch {
            previous?.join()
            try {
                forgetPictures()
                before()
                attachNotes()
                converse()
            } catch (e: CancellationException) {
                throw e
            } catch (e: AiException) {
                add(ChatItem.Problem(nextId.getAndIncrement(), e.reason, e.message))
            } catch (e: Exception) {
                SafeLog.w(TAG, "The assistant stopped", e)
                add(ChatItem.Problem(nextId.getAndIncrement(), Reason.OTHER, e.message))
            } finally {
                withContext(NonCancellable) { settle() }
            }
        }
    }

    private fun attachNotes() = synchronized(notes) {
        val last = turns.lastOrNull() as? AiTurn.User
        if (notes.isNotEmpty() && last != null) {
            turns[turns.lastIndex] = AiTurn.User(notes.joinToString("\n", "[", "]\n") + last.text)
            notes.clear()
        }
    }

    private suspend fun converse() {
        val account = accounts.get() ?: throw AiException(Reason.NOT_SET_UP)
        val client = clients.of(account)
        val specs = tools.values.map { it.spec }
        repeat(MAX_ROUNDS) {
            trim()
            val drive = channels.observeChannels().first().firstOrNull { it.isActive }?.displayName
                ?: DriveChannel.displayNameOf("")
            val answer = withRetries { client.complete(AssistantPrompt.system(ZonedDateTime.now(), drive), turns.toList(), specs) }
            val reply = answer.reply
            if (reply.text.isEmpty() && reply.calls.isEmpty()) throw AiException(Reason.OTHER, "Empty answer")
            turns += answer
            if (reply.text.isNotEmpty()) add(ChatItem.Answer(nextId.getAndIncrement(), reply.text))
            if (reply.calls.isEmpty()) return
            runCalls(reply.calls)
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
    private suspend fun runCalls(calls: List<AiToolCall>) {
        val results = mutableListOf<AiToolResult>()
        try {
            for (call in calls) results += run(call)
        } finally {
            val answered = results.map { it.callId }.toSet()
            calls.filter { it.id !in answered }.forEach {
                results += AiToolResult(it.id, "The user stopped this before it ran or finished.", failed = true)
            }
            turns += AiTurn.Results(results)
        }
    }

    private suspend fun run(call: AiToolCall): AiToolResult {
        var stepId: Long? = null
        return try {
            val tool = tools[call.name] ?: throw ToolException("There is no tool \"${call.name}\".")
            val prepared = tool.prepare(ToolArgs(call.arguments))
            val id = nextId.getAndIncrement().also { stepId = it }
            if (!allowed(id, prepared)) {
                return AiToolResult(call.id, "The user declined this. Do not retry it or work around it.", failed = true)
            }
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
            if (output.files.isNotEmpty()) add(ChatItem.Files(nextId.getAndIncrement(), output.files))
            output.open?.let { _destinations.tryEmit(it) }
            AiToolResult(call.id, output.text.capped(), images = output.images)
        } catch (e: CancellationException) {
            stepId?.let { id -> change(id) { it.copy(status = StepStatus.FAILED) } }
            throw e
        } catch (e: ToolException) {
            stepId?.let { id -> change(id) { it.copy(status = StepStatus.FAILED) } }
            AiToolResult(call.id, e.message.orEmpty(), failed = true)
        } catch (e: Exception) {
            SafeLog.w(TAG, "Tool ${call.name} failed", e)
            stepId?.let { id -> change(id) { it.copy(status = StepStatus.FAILED) } }
            AiToolResult(call.id, "It failed unexpectedly.", failed = true)
        }
    }

    private suspend fun allowed(id: Long, prepared: Prepared): Boolean {
        val prefs = settings.preferences.first()
        val ask = prepared.risk.needsApproval(prefs.aiAutoApply, prefs.aiReadContents, prepared.action.count)
        add(ChatItem.Step(id, prepared.action, if (ask) StepStatus.WAITING else StepStatus.RUNNING))
        if (!ask) return true
        val decision = CompletableDeferred<Boolean>().also { approval = it }
        val approved = try {
            decision.await()
        } finally {
            approval = null
        }
        change(id) { it.copy(status = if (approved) StepStatus.RUNNING else StepStatus.DECLINED) }
        return approved
    }

    private fun undoTool() = tool(
        "undo_last_change", "Undo the latest change you made that can still be undone."
    ) {
        val stepId = synchronized(undos) { undos.keys.lastOrNull() } ?: throw ToolException("Nothing can be undone.")
        val step = _state.value.items.first { it.id == stepId } as ChatItem.Step
        Prepared(AiAction(AiActionKind.UNDO, names = step.action.names), AiRisk.CHANGE) {
            val revert = synchronized(undos) { undos.remove(stepId) } ?: throw ToolException("Already undone.")
            revert()
            change(stepId) { it.copy(status = StepStatus.UNDONE, canUndo = false) }
            ToolOutput("Undone.")
        }
    }

    private fun settle() {
        _state.update { state ->
            state.copy(
                busy = false,
                items = state.items.map { item ->
                    if (item is ChatItem.Step && (item.status == StepStatus.WAITING || item.status == StepStatus.RUNNING)) {
                        item.copy(status = StepStatus.FAILED)
                    } else {
                        item
                    }
                }
            )
        }
    }

    /** Pictures cost the most and are of no use once their question is answered. */
    private fun forgetPictures() {
        turns.replaceAll { turn ->
            if (turn is AiTurn.Results && turn.results.any { it.images.isNotEmpty() }) {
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

    private fun add(item: ChatItem) = _state.update { it.copy(items = it.items + item) }

    private fun change(id: Long, edit: (ChatItem.Step) -> ChatItem.Step) = _state.update { state ->
        state.copy(items = state.items.map { if (it.id == id && it is ChatItem.Step) edit(it) else it })
    }

    private companion object {
        const val TAG = "Assistant"
        const val MAX_ROUNDS = 40
        const val MAX_UNDOS = 20
        const val MAX_RESULT = 24_000
        const val MAX_CHARS = 400_000
        val RETRY_WAITS_MS = listOf(3_000L, 10_000L)
    }
}
