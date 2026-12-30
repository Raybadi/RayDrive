package com.drdisagree.teledrive.core.ai


/** A place in the app the assistant can take the user to. */
sealed interface AiDestination {
    data object Home : AiDestination
    data object Gallery : AiDestination
    data object Transfers : AiDestination
    data object Trash : AiDestination
    data object Settings : AiDestination
    data object StorageAnalysis : AiDestination
    data object Drives : AiDestination
    data object Playlists : AiDestination
    data object Rules : AiDestination
    data object Reminders : AiDestination
    data object PhotoMap : AiDestination
    data object BackupCheck : AiDestination
    data object PhotoCleanup : AiDestination
    data object MonthlyReport : AiDestination
    data object Activity : AiDestination
    data object Tasks : AiDestination
    data object People : AiDestination
    data class Slideshow(val fileIds: List<String>) : AiDestination
    data class Folder(val folderId: String?) : AiDestination
    data class File(val fileId: String) : AiDestination
    data class Search(val text: String) : AiDestination
}
