package com.drdisagree.teledrive.desktop.cloud

import com.drdisagree.teledrive.core.cloud.CloudSyncEngine
import com.drdisagree.teledrive.core.cloud.CloudSyncResult
import com.drdisagree.teledrive.core.cloud.CloudWorkScheduler
import com.drdisagree.teledrive.core.common.SafeLog
import com.drdisagree.teledrive.core.dispatchers.DispatcherProvider
import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/** The engine arrives lazily, because it depends on the transfer queue that kicks this. */
class DesktopCloudWorkScheduler(
    private val engine: Lazy<CloudSyncEngine>,
    dispatchers: DispatcherProvider
) : CloudWorkScheduler {

    private val requests = Channel<Unit>(Channel.CONFLATED)

    init {
        CoroutineScope(SupervisorJob() + dispatchers.io).launch {
            requests.receive()
            while (true) {
                val wait = pauseAfter(runOnce())
                if (wait == null) requests.receive() else withTimeoutOrNull(wait) { requests.receive() }
            }
        }
    }

    override fun kick() {
        requests.trySend(Unit)
    }

    private suspend fun runOnce(): CloudSyncResult = try {
        if (engine.value.hasWork()) engine.value.run() else CloudSyncResult.DONE
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        SafeLog.w(TAG, "Cloud work stopped", e)
        CloudSyncResult.RETRY
    }

    private fun pauseAfter(result: CloudSyncResult): Duration? = when (result) {
        CloudSyncResult.DONE -> null
        CloudSyncResult.RETRY -> 30.seconds
        CloudSyncResult.HELD -> 5.minutes
    }

    private companion object {
        const val TAG = "CloudWork"
    }
}
