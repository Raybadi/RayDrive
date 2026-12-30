package com.drdisagree.teledrive.core.transfer

import com.drdisagree.teledrive.core.common.SafeLog
import com.drdisagree.teledrive.domain.repository.ProxyRepository
import com.drdisagree.teledrive.domain.repository.SettingsRepository
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.launch

/** Keeps the speed limit in step with the settings and the clock, and wakes backups when their hours begin. */
class TransferPace(
    private val settings: SettingsRepository,
    private val proxies: ProxyRepository,
    private val transfers: TransferScheduler
) {

    private data class Pace(val upload: Int, val download: Int, val ownProxy: Boolean, val free: Boolean)

    fun start(scope: CoroutineScope) {
        scope.launch {
            var last: Pace? = null
            combine(settings.preferences, minutes()) { prefs, minute ->
                Pace(
                    FreeHours.uploadLimit(prefs, minute),
                    FreeHours.downloadLimit(prefs, minute),
                    prefs.proxyEnabled,
                    FreeHours.isNow(prefs, minute)
                )
            }.distinctUntilChanged().collect { pace ->
                val before = last
                last = pace
                val limited = pace.upload > 0 || pace.download > 0
                val wasLimited = before != null && (before.upload > 0 || before.download > 0)
                // Signing in applies the first one; without a limit there is nothing to change either.
                if (before != null && (limited || wasLimited)) {
                    runCatching { proxies.applySpeedLimit() }.onFailure { SafeLog.w(TAG, "Speed limit not applied", it) }
                }
                if (pace.free && before?.free == false) transfers.kick(settings.preferences.first().allowMeteredTransfers)
            }
        }
    }

    private fun minutes() = flow {
        while (true) {
            emit(minuteOfDay())
            delay(MINUTE_MS.milliseconds)
        }
    }

    private companion object {
        const val TAG = "TransferPace"
        const val MINUTE_MS = 30_000L
    }
}
