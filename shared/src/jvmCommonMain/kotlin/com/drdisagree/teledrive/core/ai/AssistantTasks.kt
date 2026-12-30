package com.drdisagree.teledrive.core.ai

import com.drdisagree.teledrive.data.local.dao.AssistantTaskDao
import com.drdisagree.teledrive.data.local.entity.AssistantTaskEntity
import com.drdisagree.teledrive.domain.model.AssistantTask
import java.time.Instant
import java.time.ZoneId
import java.util.UUID
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapNotNull
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** What the assistant does by itself, and when. */
class AssistantTasks(
    private val dao: AssistantTaskDao,
    private val alarm: TaskAlarm,
    private val zone: () -> ZoneId = ZoneId::systemDefault,
    private val now: () -> Long = System::currentTimeMillis,
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default),
    private val run: suspend (title: String, prompt: String, chatId: String?) -> AssistantSession.TaskOutcome
) {

    data class Result(val task: AssistantTask, val outcome: AssistantSession.TaskOutcome)

    private val _results = MutableSharedFlow<Result>(extraBufferCapacity = 8)

    /** Finished runs, for telling the user. */
    val results: SharedFlow<Result> = _results.asSharedFlow()

    private val _running = MutableStateFlow<String?>(null)
    val running: StateFlow<String?> = _running.asStateFlow()

    private val turn = Mutex()

    fun observe(): Flow<List<AssistantTask>> = dao.observe().map { rows -> rows.map { it.toDomain() } }

    suspend fun save(id: String?, title: String, prompt: String, minuteOfDay: Int, days: Set<Int>, enabled: Boolean = true): AssistantTask {
        val before = id?.let { dao.byId(it) }
        val minute = minuteOfDay.coerceIn(0, MINUTES - 1)
        val on = days.filter { it in 1..7 }.toSet().ifEmpty { AssistantTask.EVERY_DAY }
        val text = prompt.trim().take(MAX_PROMPT)
        val row = AssistantTaskEntity(
            id = before?.id ?: id ?: UUID.randomUUID().toString(),
            title = title.trim().ifEmpty { text.lineSequence().first() }.take(MAX_TITLE),
            prompt = text,
            minuteOfDay = minute,
            days = on.sorted().joinToString(","),
            enabled = enabled,
            nextRunAt = nextRun(minute, on, now()),
            lastRunAt = before?.lastRunAt,
            chatId = before?.chatId,
            createdAt = before?.createdAt ?: now()
        )
        dao.put(row)
        plan()
        return row.toDomain()
    }

    suspend fun byId(id: String): AssistantTask? = dao.byId(id)?.toDomain()

    suspend fun setEnabled(id: String, enabled: Boolean) {
        val task = byId(id) ?: return
        save(id, task.title, task.prompt, task.minuteOfDay, task.days, enabled)
    }

    suspend fun remove(id: String) {
        dao.remove(id)
        plan()
    }

    suspend fun clear() {
        dao.clear()
        plan()
    }

    /** Goes on even when the screen that asked for it is left. */
    fun runNow(id: String) {
        scope.launch { turn.withLock { dao.byId(id)?.let { carryOut(it) } } }
    }

    /** Does what is due, once each however long the device was off, and sets the alarm for the next one. */
    suspend fun runDue() {
        turn.withLock { dao.due(now()).forEach { row -> dao.byId(row.id)?.takeIf { it.enabled }?.let { carryOut(it) } } }
        plan()
    }

    private suspend fun carryOut(row: AssistantTaskEntity) {
        // Before the work, so that something that brings the app down does not do so over and over.
        val next = nextRun(row.minuteOfDay, daysOf(row), now())
        dao.put(row.copy(nextRunAt = next))
        _running.value = row.id
        val outcome = try {
            run(row.title, row.prompt, row.chatId)
        } finally {
            _running.value = null
        }
        // Changed or removed by the user in the meantime?
        val current = dao.byId(row.id) ?: return
        val offline = outcome.problem == AiException.Reason.NETWORK
        val done = current.copy(
            lastRunAt = if (offline) current.lastRunAt else now(),
            chatId = outcome.chatId,
            nextRunAt = if (offline) minOf(current.nextRunAt, now() + LATER_MS) else current.nextRunAt
        )
        dao.put(done)
        if (!offline) _results.emit(Result(done.toDomain(), outcome))
    }

    /** While a task runs the alarm is left alone, because setting it anew could end the run. */
    suspend fun plan() {
        if (_running.value == null) alarm.setFor(dao.observeNext().first())
    }

    /** The first such time after [after], by the clock on the wall also when that is set forward or back. */
    private fun nextRun(minuteOfDay: Int, days: Set<Int>, after: Long): Long {
        val today = Instant.ofEpochMilli(after).atZone(zone()).toLocalDate()
        return (0L..7L).map { today.plusDays(it) }.filter { it.dayOfWeek.value in days }
            .map { it.atTime(minuteOfDay / 60, minuteOfDay % 60).atZone(zone()).toInstant().toEpochMilli() }
            .first { it > after }
    }

    private fun daysOf(row: AssistantTaskEntity): Set<Int> =
        row.days.split(',').mapNotNull { it.trim().toIntOrNull() }.toSet().ifEmpty { AssistantTask.EVERY_DAY }

    private fun AssistantTaskEntity.toDomain() =
        AssistantTask(id, title, prompt, minuteOfDay, daysOf(this), enabled, nextRunAt, lastRunAt, chatId)

    companion object {
        const val MAX_PROMPT = 2_000
        private const val MAX_TITLE = 60
        private const val MINUTES = 24 * 60
        private const val LATER_MS = 30 * 60 * 1000L
    }
}
