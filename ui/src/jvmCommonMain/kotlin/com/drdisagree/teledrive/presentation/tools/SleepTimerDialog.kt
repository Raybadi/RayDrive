package com.drdisagree.teledrive.presentation.tools

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.drdisagree.teledrive.core.media.queue.SleepTimer
import com.drdisagree.teledrive.presentation.components.ChoiceDialog
import com.drdisagree.teledrive.resources.Res
import com.drdisagree.teledrive.resources.sleep_timer
import com.drdisagree.teledrive.resources.sleep_timer_left
import com.drdisagree.teledrive.resources.sleep_timer_minutes
import com.drdisagree.teledrive.resources.sleep_timer_off
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun SleepTimerDialog(timer: SleepTimer, onDismiss: () -> Unit) {
    val running = timer.endsAt.collectAsStateWithLifecycle().value != null
    ChoiceDialog(
        title = stringResource(Res.string.sleep_timer),
        options = listOf(0 to stringResource(Res.string.sleep_timer_off)) +
            MINUTES.map { it to stringResource(Res.string.sleep_timer_minutes, it) },
        selected = if (running) -1 else 0,
        onSelect = { minutes ->
            if (minutes == 0) timer.cancel() else timer.start(minutes)
            onDismiss()
        },
        onDismiss = onDismiss
    )
}

/** "Sleep timer" while off, or how long is left. */
@Composable
fun sleepTimerLabel(timer: SleepTimer): String {
    val endsAt by timer.endsAt.collectAsStateWithLifecycle()
    val end = endsAt ?: return stringResource(Res.string.sleep_timer)
    val left by produceState(minutesUntil(end), end) {
        while (true) {
            value = minutesUntil(end)
            delay(REFRESH_MS.milliseconds)
        }
    }
    return stringResource(Res.string.sleep_timer_left, left)
}

private fun minutesUntil(end: Long): Int =
    ((end - System.currentTimeMillis() + 59_999) / 60_000).toInt().coerceAtLeast(1)

private const val REFRESH_MS = 10_000L
private val MINUTES = listOf(5, 10, 15, 30, 45, 60, 90)
