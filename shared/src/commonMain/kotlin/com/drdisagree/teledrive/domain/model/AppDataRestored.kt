package com.drdisagree.teledrive.domain.model


/** How many things came back; what was already on the device stays as it is. */
data class AppDataRestored(
    val smartFolders: Int = 0,
    val rules: Int = 0,
    val reminders: Int = 0,
    val playlists: Int = 0,
    val tags: Int = 0,
    val chats: Int = 0,
    val tasks: Int = 0,
    val memories: Int = 0
) {
    val total: Int get() = smartFolders + rules + reminders + playlists + tags + chats + tasks + memories
}
