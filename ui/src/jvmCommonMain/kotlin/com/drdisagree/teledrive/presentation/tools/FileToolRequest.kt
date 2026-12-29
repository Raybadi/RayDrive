package com.drdisagree.teledrive.presentation.tools

import com.drdisagree.teledrive.presentation.platform.ScannedDocument

/** A dialog that works the same from every file list. */
sealed interface FileToolRequest {
    data class EditTags(val fileIds: List<String>) : FileToolRequest
    data class RenameMany(val fileIds: List<String>) : FileToolRequest
    data class AddToPlaylist(val fileIds: List<String>) : FileToolRequest
    data class ShareLink(val fileId: String) : FileToolRequest
    data class MergePdfs(val fileIds: List<String>) : FileToolRequest
    data class PhotosToPdf(val fileIds: List<String>) : FileToolRequest
    data class ArrangePdf(val fileId: String) : FileToolRequest
    data class Remind(val fileId: String) : FileToolRequest
    data object PickSleepTimer : FileToolRequest
    data class FromLink(val folderId: String?) : FileToolRequest
    data class TidyScan(val scan: ScannedDocument, val folderId: String?) : FileToolRequest
    data class ShowOnTv(val fileId: String) : FileToolRequest
    data object RestoreAppData : FileToolRequest
}
