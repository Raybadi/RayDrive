package com.drdisagree.teledrive.core.sync

import kotlinx.coroutines.flow.map
import com.drdisagree.teledrive.core.common.SafeLog
import com.drdisagree.teledrive.data.local.dao.FolderDao
import com.drdisagree.teledrive.data.local.dao.SyncPairDao
import com.drdisagree.teledrive.domain.repository.SettingsRepository
import com.drdisagree.teledrive.domain.repository.SyncRepository
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.launch

/** Runs the synced folders when something changes on either side, and now and then to be sure. */
class SyncRunner(
    private val sync: FolderSync,
    private val pairs: SyncPairDao,
    private val folders: FolderDao,
    private val settings: SettingsRepository,
    private val drive: SyncRepository,
    /** Emits when something in one of these folders of the computer changed. */
    private val watch: (Set<String>) -> Flow<Unit>
) {

    @OptIn(ExperimentalCoroutinesApi::class, FlowPreview::class)
    fun start(scope: CoroutineScope) {
        scope.launch {
            combine(settings.preferences.map { it.storageChatId }.distinctUntilChanged(), pairs.observeAll()) { chatId, all ->
                chatId to all.filter { it.enabled && it.chatId == chatId }.map { it.id to it.localPath }.toSet()
            }.distinctUntilChanged().flatMapLatest { (chatId, active) ->
                if (chatId == null || active.isEmpty()) return@flatMapLatest emptyFlow()
                merge(
                    watch(active.map { it.second }.toSet()),
                    folders.observeContentChanges(chatId).map { },
                    flow {
                        while (true) {
                            emit(Unit)
                            delay(EVERY_MS.milliseconds)
                        }
                    }
                ).debounce(QUIET_MS.milliseconds)
            }.collect {
                // While the list of files is still being fetched, files only look as if they were gone.
                drive.syncing.first { busy -> !busy }
                runCatching { sync.runAll() }.onFailure {
                    if (it is CancellationException) throw it
                    SafeLog.w(TAG, "Folders were not synced", it)
                }
            }
        }
    }

    private companion object {
        const val TAG = "SyncRunner"
        const val QUIET_MS = 4_000L
        const val EVERY_MS = 10 * 60 * 1000L
    }
}
