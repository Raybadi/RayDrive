package com.drdisagree.teledrive.presentation.tools

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.drdisagree.teledrive.core.common.AppResult
import com.drdisagree.teledrive.core.documents.ScanReader
import com.drdisagree.teledrive.core.files.GeneratedFiles
import com.drdisagree.teledrive.data.repository.FolderPathResolver
import com.drdisagree.teledrive.domain.model.DriveFolder
import com.drdisagree.teledrive.domain.model.Reminder
import com.drdisagree.teledrive.domain.model.ReminderRepeat
import com.drdisagree.teledrive.domain.model.ScanInsight
import com.drdisagree.teledrive.domain.repository.FileRepository
import com.drdisagree.teledrive.domain.repository.FileTextRepository
import com.drdisagree.teledrive.domain.repository.ReminderRepository
import com.drdisagree.teledrive.domain.repository.TagRepository
import com.drdisagree.teledrive.presentation.common.UiText
import com.drdisagree.teledrive.presentation.common.UserNotices
import com.drdisagree.teledrive.presentation.common.toUiText
import com.drdisagree.teledrive.presentation.platform.ScannedDocument
import com.drdisagree.teledrive.resources.Res
import com.drdisagree.teledrive.resources.scan_saved
import java.io.File
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class ScanViewModel(
    private val reader: ScanReader,
    private val generated: GeneratedFiles,
    private val files: FileRepository,
    private val paths: FolderPathResolver,
    private val texts: FileTextRepository,
    private val tags: TagRepository,
    private val reminders: ReminderRepository,
    private val notices: UserNotices
) : ViewModel() {

    fun read(scan: ScannedDocument): ScanInsight? = reader.read(scan.text)

    /** A folder the user already has for this kind of paper. */
    suspend fun folderFor(tag: String?): String? {
        if (tag == null) return null
        val found = files.searchFolders(tag, showHidden = false, showArchived = false).first()
        return found.minByOrNull { it.name.length }?.id
    }

    suspend fun pathOf(folderId: String): String = paths.pathOf(folderId)

    suspend fun childFolders(parentId: String?): List<DriveFolder> =
        files.observeFolders(parentId, showHidden = true, showArchived = true).first()

    suspend fun createFolderIn(parentId: String?, name: String): Boolean = when (val result = files.createFolder(parentId, name)) {
        is AppResult.Success -> true
        is AppResult.Failure -> {
            notices.post(result.error.toUiText())
            false
        }
    }

    fun save(
        scan: ScannedDocument,
        name: String,
        folderId: String?,
        tag: String?,
        dueAt: Long?,
        onSaved: (String) -> Unit
    ) {
        viewModelScope.launch {
            withContext(NonCancellable) {
                val saved = generated.save("${name.trim()}.pdf", folderId) { File(scan.path).copyTo(it, overwrite = true) }
                when (saved) {
                    is AppResult.Failure -> notices.post(saved.error.toUiText())
                    is AppResult.Success -> {
                        val id = saved.value.id
                        if (scan.text.isNotBlank()) texts.save(id, scan.text)
                        if (tag != null) tags.addToFiles(listOf(id), listOf(tag))
                        if (dueAt != null) {
                            reminders.save(Reminder("", id, saved.value.name, "", dueAt, DAYS_BEFORE, ReminderRepeat.NEVER))
                        }
                        discard(scan)
                        notices.post(UiText.Resource(Res.string.scan_saved, saved.value.name))
                        onSaved(id)
                    }
                }
            }
        }
    }

    fun discard(scan: ScannedDocument) {
        File(scan.path).delete()
    }

    private companion object {
        const val DAYS_BEFORE = 7
    }
}
