package com.drdisagree.teledrive.presentation.cloud

import androidx.compose.ui.semantics.selected
import com.drdisagree.teledrive.core.cloud.CloudException
import com.drdisagree.teledrive.domain.model.CloudEntry
import com.drdisagree.teledrive.domain.model.CloudProvider

data class CloudFolder(val id: String?, val name: String)

data class CloudBrowserUiState(
    val provider: CloudProvider,
    val path: List<CloudFolder> = emptyList(),
    val entries: List<CloudEntry> = emptyList(),
    val nextPage: String? = null,
    val loading: Boolean = true,
    val loadingMore: Boolean = false,
    val preparing: Boolean = false,
    val problem: CloudException.Reason? = null,
    val selection: Set<String> = emptySet()
) {
    val folderId: String? get() = path.lastOrNull()?.id

    val selected: List<CloudEntry> get() = entries.filter { it.id in selection }
}
