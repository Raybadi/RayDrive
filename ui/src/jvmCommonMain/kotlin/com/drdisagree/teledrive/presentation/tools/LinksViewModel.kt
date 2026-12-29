package com.drdisagree.teledrive.presentation.tools

import androidx.lifecycle.ViewModel
import com.drdisagree.teledrive.core.files.LinkDownloads
import com.drdisagree.teledrive.domain.model.LinkDownload
import kotlinx.coroutines.flow.StateFlow

class LinksViewModel(private val links: LinkDownloads) : ViewModel() {

    val running: StateFlow<List<LinkDownload>> = links.running

    fun start(link: String, folderId: String?) = links.start(link, folderId)

    fun cancel(id: String) = links.cancel(id)
}
