package com.drdisagree.teledrive.presentation.tools

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.drdisagree.teledrive.core.lan.SharePage
import com.drdisagree.teledrive.core.lan.WifiShare
import com.drdisagree.teledrive.domain.repository.FileRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class WifiShareViewModel(private val share: WifiShare, private val files: FileRepository) : ViewModel() {

    val state: StateFlow<WifiShare.State> = share.state
    private var starting: Job? = null

    fun start(fileIds: List<String>, folderId: String?, uploads: Boolean, words: SharePage.Words) {
        starting?.cancel()
        starting = viewModelScope.launch {
            val chosen = files.getFiles(fileIds)
            withContext(Dispatchers.IO) { share.start(chosen, folderId, uploads, words) }
        }
    }

    fun takeFiles(allowed: Boolean) = share.takeFiles(allowed)

    /** Also drops a start that is still on its way, so closing quickly never leaves something shared. */
    fun stop() {
        starting?.cancel()
        share.stop()
    }

    override fun onCleared() = stop()
}
