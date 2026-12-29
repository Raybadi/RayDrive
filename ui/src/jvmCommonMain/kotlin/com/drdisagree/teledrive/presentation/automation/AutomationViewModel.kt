package com.drdisagree.teledrive.presentation.automation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.drdisagree.teledrive.core.common.AppResult
import com.drdisagree.teledrive.core.search.SmartQueryParser
import com.drdisagree.teledrive.data.repository.FolderPathResolver
import com.drdisagree.teledrive.domain.model.DriveFolder
import com.drdisagree.teledrive.domain.model.FileRule
import com.drdisagree.teledrive.domain.model.FileTag
import com.drdisagree.teledrive.domain.model.Reminder
import com.drdisagree.teledrive.domain.repository.FileRepository
import com.drdisagree.teledrive.domain.repository.FileRuleRepository
import com.drdisagree.teledrive.domain.repository.ReminderRepository
import com.drdisagree.teledrive.domain.repository.TagRepository
import com.drdisagree.teledrive.presentation.common.UiText
import com.drdisagree.teledrive.presentation.common.UserNotices
import com.drdisagree.teledrive.presentation.common.toUiText
import com.drdisagree.teledrive.resources.Res
import com.drdisagree.teledrive.resources.reminder_saved
import com.drdisagree.teledrive.resources.rules_applied
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class AutomationViewModel(
    private val rules: FileRuleRepository,
    private val reminders: ReminderRepository,
    private val files: FileRepository,
    private val paths: FolderPathResolver,
    private val notices: UserNotices,
    tags: TagRepository
) : ViewModel() {

    /** Null until they are read. */
    val allRules: StateFlow<List<FileRule>?> = rules.observeRules()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val allReminders: StateFlow<List<Reminder>?> = reminders.observeReminders()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val allTags: StateFlow<List<FileTag>> = tags.observeTags()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val parser = SmartQueryParser()

    /** The parts of [condition] that are more than plain words. */
    fun readAs(condition: String): List<String> = parser.parse(condition).understood.map { it.text }

    suspend fun matching(condition: String): Int = rules.matches(condition).size

    suspend fun pathOf(folderId: String): String = paths.pathOf(folderId)

    suspend fun childFolders(parentId: String?): List<DriveFolder> =
        files.observeFolders(parentId, showHidden = true, showArchived = true).first()

    suspend fun createFolderIn(parentId: String?, name: String): Boolean =
        when (val result = files.createFolder(parentId, name)) {
            is AppResult.Success -> true
            is AppResult.Failure -> {
                notices.post(result.error.toUiText())
                false
            }
        }

    fun save(rule: FileRule, existingToo: Boolean) = finish {
        val saved = rules.save(rule)
        if (existingToo) notices.post(UiText.Resource(Res.string.rules_applied, rules.applyToAll(saved.id)))
    }

    fun runNow(rule: FileRule) = finish {
        notices.post(UiText.Resource(Res.string.rules_applied, rules.applyToAll(rule.id)))
    }

    fun deleteRule(id: String) = finish { rules.delete(id) }

    fun save(reminder: Reminder) = finish {
        reminders.save(reminder)
        notices.post(UiText.Resource(Res.string.reminder_saved))
    }

    fun complete(id: String) = finish { reminders.complete(id) }

    fun deleteReminder(id: String) = finish { reminders.delete(id) }

    suspend fun fileName(fileId: String): String = files.getFile(fileId)?.name.orEmpty()

    /** Leaving the screen must not stop half way through. */
    private fun finish(block: suspend () -> Unit) {
        viewModelScope.launch { withContext(NonCancellable) { block() } }
    }
}
