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
    data class ShareAlbum(val fileIds: List<String>, val name: String = "") : FileToolRequest
    data class CopyToDrive(val fileIds: List<String>) : FileToolRequest
    data class MakeTemporary(val fileIds: List<String>) : FileToolRequest
    data class LockFolder(val folderId: String) : FileToolRequest
    data class UnlockFolder(val folderId: String) : FileToolRequest
    data object ChangeFolderPin : FileToolRequest
    data class WifiShare(val fileIds: List<String>, val folderId: String? = null) : FileToolRequest
    data class Record(val folderId: String?) : FileToolRequest
    data class ProtectPdf(val fileId: String) : FileToolRequest
    data class Watermark(val fileIds: List<String>, val photos: Boolean) : FileToolRequest
    data class CutVideo(val fileId: String, val soundOnly: Boolean) : FileToolRequest
    data class Collage(val fileIds: List<String>) : FileToolRequest
    data class Comments(val fileId: String) : FileToolRequest
    data class Unpack(val fileId: String) : FileToolRequest
}
