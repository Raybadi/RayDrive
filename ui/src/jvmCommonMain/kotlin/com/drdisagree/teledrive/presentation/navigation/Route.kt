package com.drdisagree.teledrive.presentation.navigation

import kotlinx.serialization.Serializable

sealed interface Route {

    @Serializable
    data object Onboarding : Route

    @Serializable
    data object Home : Route

    @Serializable
    data class Files(
        val folderId: String? = null,
        val focusFileId: String? = null
    ) : Route

    @Serializable
    data object Gallery : Route

    @Serializable
    data class GalleryAlbum(
        val folderId: String?,
        val title: String,
        val favorites: Boolean = false
    ) : Route

    @Serializable
    /**
     * The fields besides [fileId] reproduce the grid's list, so paging sideways keeps the order the
     * user saw.
     */
    data class Preview(
        val fileId: String,
        val folderId: String? = null,
        val filterByFolder: Boolean = false,
        val nameQuery: String? = null,
        val categories: String? = null,
        val favoritesOnly: Boolean = false,
        val availableOfflineOnly: Boolean = false,
        val hiddenOnly: Boolean = false,
        val archivedOnly: Boolean = false,
        val showHidden: Boolean = false,
        val showArchived: Boolean = false,
        val sortField: String? = null,
        val sortDescending: Boolean = false,
        val listKey: String? = null
    ) : Route

    @Serializable
    data object Transfers : Route

    @Serializable
    data class Search(
        val category: String? = null,
        val folderId: String? = null,
        val text: String? = null,
        val tag: String? = null
    ) : Route

    @Serializable
    data class Assistant(
        val prompt: String? = null,
        /** The file to ask about. */
        val fileId: String? = null,
        val chatId: String? = null,
        /** Starts listening at once. */
        val talk: Boolean = false
    ) : Route

    @Serializable
    data object Rules : Route

    @Serializable
    data object Reminders : Route

    @Serializable
    data object BackupCheck : Route

    @Serializable
    data object PhotoMap : Route

    @Serializable
    data object PhotoCleanup : Route

    @Serializable
    data object MonthlyReport : Route

    @Serializable
    data object Activity : Route

    @Serializable
    data object AssistantTasks : Route

    @Serializable
    data class MarkPdf(val fileId: String) : Route

    @Serializable
    data class Person(val id: Long) : Route

    @Serializable
    data object People : Route

    @Serializable
    data class Slideshow(val fileIds: List<String>, val startId: String? = null) : Route

    @Serializable
    data object FolderSync : Route

    @Serializable
    data class SignPdf(val fileId: String) : Route

    @Serializable
    data class PhotoEditor(val fileId: String) : Route

    @Serializable
    data object Playlists : Route

    /** No [id] stands for every audio file in the drive. */
    @Serializable
    data class Playlist(val id: String? = null) : Route

    @Serializable
    data object Trash : Route

    @Serializable
    data object Channels : Route

    @Serializable
    data class NoteEditor(
        val fileId: String? = null,
        val folderId: String? = null,
        val title: String? = null,
        val sharedText: String? = null,
        /** Starts as a list of tasks instead of plain text. */
        val checklist: Boolean = false
    ) : Route

    @Serializable
    data class Collection(val type: String) : Route

    @Serializable
    data object Settings : Route

    @Serializable
    data class SettingsSection(val section: String) : Route

    @Serializable
    data object StorageAnalysis : Route

    @Serializable
    data class CloudBrowser(val provider: String) : Route

    @Serializable
    data object Exclusions : Route

    @Serializable
    data object Proxy : Route
}
