package com.drdisagree.teledrive.core.faces

import kotlinx.coroutines.flow.map
import com.drdisagree.teledrive.core.common.SafeLog
import com.drdisagree.teledrive.domain.repository.SettingsRepository
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch

/** Looks for faces a little at a time while the app runs, on computers where nothing else does. */
class PeopleRunner(private val people: People, private val settings: SettingsRepository) {

    @OptIn(ExperimentalCoroutinesApi::class)
    fun start(scope: CoroutineScope) {
        scope.launch {
            settings.preferences.map { it.groupFaces }.distinctUntilChanged().collectLatest { on ->
                while (on) {
                    val more = runCatching { people.look(TURN_MS) }.getOrElse {
                        if (it is CancellationException) throw it
                        SafeLog.w("People", "Looking for faces stopped", it)
                        false
                    }
                    delay(if (more) REST_MS.milliseconds else IDLE_MS.milliseconds)
                }
            }
        }
    }

    private companion object {
        const val TURN_MS = 60_000L
        const val REST_MS = 5_000L
        const val IDLE_MS = 5 * 60_000L
    }
}
