package com.drdisagree.teledrive.core.ai

import com.drdisagree.teledrive.domain.model.FileQuerySpec
import com.drdisagree.teledrive.domain.model.TransferSection
import com.drdisagree.teledrive.domain.model.TrashItem
import com.drdisagree.teledrive.domain.repository.FileRepository
import com.drdisagree.teledrive.domain.repository.ReminderRepository
import com.drdisagree.teledrive.domain.repository.SettingsRepository
import com.drdisagree.teledrive.domain.repository.TransferRepository
import com.drdisagree.teledrive.domain.repository.TrashRepository
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map

/** Finds what the assistant could help with now, all on this device and without asking any AI. */
class AssistantHints(
    private val settings: SettingsRepository,
    private val transfers: TransferRepository,
    private val files: FileRepository,
    private val reminders: ReminderRepository,
    private val trash: TrashRepository,
    private val session: AssistantSession,
    private val tasks: AssistantTasks
) {

    sealed interface Hint {
        /** Scheduled tasks put steps aside in this chat. */
        data class Held(val chatId: String, val count: Int) : Hint
        data class FailedTransfers(val count: Int) : Hint
        data class LooseFiles(val count: Int) : Hint
        data class DueSoon(val count: Int) : Hint
        data class FullTrash(val bytes: Long) : Hint

        /** Nothing is scheduled yet, which few people know is possible. */
        data object TryTasks : Hint
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    fun observe(): Flow<List<Hint>> = settings.preferences.map { it.aiSuggestions to it.storageChatId }.distinctUntilChanged()
        .flatMapLatest { (on, chatId) ->
            val held = session.state.map { state -> state.chats.filter { it.held > 0 }.map { Hint.Held(it.id, it.held) } }.distinctUntilChanged()
            if (!on) return@flatMapLatest held
            val found = combine(
                transfers.observeSectionCount(TransferSection.FAILED, chatId),
                files.observeFiles(FileQuerySpec(folderId = null, filterByFolder = true)).map { it.size }.distinctUntilChanged(),
                reminders.observeReminders(),
                trash.observeTrash().map { items -> items.sumOf { if (it is TrashItem.File) it.file.sizeBytes else 0L } },
                tasks.observe()
            ) { failed, loose, due, trashed, scheduled ->
                val soon = System.currentTimeMillis() + SOON_MS
                listOfNotNull(
                    Hint.FailedTransfers(failed).takeIf { failed > 0 },
                    due.count { it.dueAt <= soon }.takeIf { it > 0 }?.let(Hint::DueSoon),
                    Hint.LooseFiles(loose).takeIf { loose >= MANY_LOOSE },
                    Hint.FullTrash(trashed).takeIf { trashed >= FULL_TRASH },
                    Hint.TryTasks.takeIf { scheduled.isEmpty() }
                )
            }
            combine(held, found) { first, rest -> first + rest.take(MOST) }
        }

    private companion object {
        const val SOON_MS = 7 * 24 * 60 * 60 * 1000L
        const val MANY_LOOSE = 25
        const val FULL_TRASH = 500L * 1024 * 1024
        const val MOST = 3
    }
}
