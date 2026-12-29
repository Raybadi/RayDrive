package com.drdisagree.teledrive.core.media.queue

import java.util.concurrent.CopyOnWriteArraySet
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** One timer for every player, so it still stops the music after moving to another screen. */
class SleepTimer(
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default),
    private val now: () -> Long = System::currentTimeMillis
) {

    private val _endsAt = MutableStateFlow<Long?>(null)
    val endsAt: StateFlow<Long?> = _endsAt.asStateFlow()

    private val players = CopyOnWriteArraySet<() -> Unit>()
    private var job: Job? = null

    @Synchronized
    fun start(minutes: Int) {
        job?.cancel()
        val end = now() + minutes * MINUTE_MS
        _endsAt.value = end
        job = scope.launch {
            // Checked in short steps, because a long delay stands still while the device sleeps.
            while (true) {
                val left = end - now()
                if (left <= 0) break
                delay(minOf(left, STEP_MS).milliseconds)
            }
            _endsAt.value = null
            players.forEach { it() }
        }
    }

    @Synchronized
    fun cancel() {
        job?.cancel()
        _endsAt.value = null
    }

    /** [pause] runs on a background thread. */
    fun onEnd(pause: () -> Unit): AutoCloseable {
        players += pause
        return AutoCloseable { players -= pause }
    }

    private companion object {
        const val MINUTE_MS = 60_000L
        const val STEP_MS = 15_000L
    }
}
