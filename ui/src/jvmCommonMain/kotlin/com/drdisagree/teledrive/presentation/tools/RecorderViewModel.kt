package com.drdisagree.teledrive.presentation.tools

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.drdisagree.teledrive.core.common.AppResult
import com.drdisagree.teledrive.core.files.GeneratedFiles
import com.drdisagree.teledrive.presentation.common.UiText
import com.drdisagree.teledrive.presentation.common.UserNotices
import com.drdisagree.teledrive.presentation.common.toUiText
import com.drdisagree.teledrive.resources.Res
import com.drdisagree.teledrive.resources.record_saved
import com.drdisagree.teledrive.resources.recording_summary
import java.io.File
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class RecorderViewModel(private val generated: GeneratedFiles, private val notices: UserNotices) : ViewModel() {

    /** [onSaved] gets the id, so a summary can be offered. */
    fun save(recording: File, name: String, folderId: String?, onSaved: (String) -> Unit) = viewModelScope.launch {
        val result = withContext(NonCancellable) {
            try {
                generated.save("$name.${recording.extension}", folderId) { target -> recording.copyTo(target, overwrite = true) }
            } finally {
                recording.delete()
            }
        }
        when (result) {
            is AppResult.Success -> {
                val saved = result.value
                notices.offer(UiText.Resource(Res.string.record_saved, saved.name), UiText.Resource(Res.string.recording_summary)) { onSaved(saved.id) }
            }
            is AppResult.Failure -> notices.post(result.error.toUiText())
        }
    }
}
