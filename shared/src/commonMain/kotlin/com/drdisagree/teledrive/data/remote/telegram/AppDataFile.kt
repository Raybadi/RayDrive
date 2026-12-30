package com.drdisagree.teledrive.data.remote.telegram

import com.drdisagree.teledrive.domain.model.PortableSettings
import kotlinx.serialization.Serializable

/** What the user set up in the app. Keys, accounts and the login never belong in here. */
@Serializable
data class AppDataFile(
    val app: String = PortableSettings.APP,
    val version: Int = VERSION,
    val savedAt: Long = 0,
    val device: String = "",
    val settings: PortableSettings? = null,
    val questions: List<String> = emptyList(),
    val smartFolders: List<SmartFolder> = emptyList(),
    val rules: List<Rule> = emptyList(),
    val reminders: List<Reminder> = emptyList(),
    val playlists: List<Playlist> = emptyList(),
    val tags: List<Tag> = emptyList(),
    val chats: List<Chat> = emptyList(),
    val tasks: List<Task> = emptyList(),
    val memories: List<String> = emptyList()
) {

    val isEmpty: Boolean
        get() = smartFolders.isEmpty() && rules.isEmpty() && reminders.isEmpty() && playlists.isEmpty() &&
                tags.isEmpty() && chats.isEmpty() && questions.isEmpty() && tasks.isEmpty() && memories.isEmpty()

    @Serializable
    data class SmartFolder(
        val id: String, val name: String, val query: String, val category: String? = null, val tag: String? = null, val createdAt: Long
    )

    @Serializable
    data class Rule(
        val id: String, val condition: String, val folderId: String? = null, val tags: String = "",
        val favorite: Boolean = false, val enabled: Boolean = true, val createdAt: Long
    )

    @Serializable
    data class Reminder(
        val id: String, val fileId: String, val note: String, val dueAt: Long, val daysBefore: Int, val repeats: String,
        val notifiedFor: Long? = null, val createdAt: Long
    )

    @Serializable
    data class Playlist(val id: String, val name: String, val createdAt: Long, val files: List<String> = emptyList())

    @Serializable
    data class Tag(val name: String, val color: Int, val createdAt: Long)

    @Serializable
    data class Chat(val id: String, val title: String, val pinned: Boolean, val updatedAt: Long, val items: String)

    @Serializable
    data class Task(
        val id: String, val title: String, val prompt: String, val minuteOfDay: Int, val days: String, val createdAt: Long
    )

    companion object {
        const val VERSION = 1
        const val FILE_NAME = "raydrive.appdata.bin"
        const val MARKER = "#raydrive-appdata"
    }
}
