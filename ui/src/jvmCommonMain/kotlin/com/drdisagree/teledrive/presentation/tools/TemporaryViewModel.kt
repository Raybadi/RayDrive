package com.drdisagree.teledrive.presentation.tools

import kotlinx.coroutines.flow.flowOf
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.drdisagree.teledrive.core.automation.TemporaryFiles
import com.drdisagree.teledrive.presentation.common.UiText
import com.drdisagree.teledrive.presentation.common.UserNotices
import com.drdisagree.teledrive.resources.Res
import com.drdisagree.teledrive.resources.temporary_done
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch

class TemporaryViewModel(private val temporary: TemporaryFiles, private val notices: UserNotices) : ViewModel() {

    /** Only for a single file; several may well end on different days. */
    fun expiryOf(fileIds: List<String>): Flow<Long?> = fileIds.singleOrNull()?.let(temporary::observeOf) ?: flowOf(null)

    fun set(fileIds: List<String>, hours: Int) = viewModelScope.launch {
        temporary.set(fileIds, System.currentTimeMillis() + hours * HOUR_MS)
        notices.post(UiText.PluralResource(Res.plurals.temporary_done, fileIds.size, fileIds.size))
    }

    fun keep(fileIds: List<String>) = viewModelScope.launch { temporary.keep(fileIds) }

    private companion object {
        const val HOUR_MS = 60 * 60_000L
    }
}
