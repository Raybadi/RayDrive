package com.drdisagree.teledrive.core.telegram

import com.drdisagree.teledrive.domain.model.DriveComment

/**
 * What people of a shared drive say about a file. Only editors can post in the drive's channel, so
 * the talk happens in a private group next to it. Its link stands in the channel's description,
 * where only members can read it, and a tag in every message tells which file it is about.
 */
interface DriveComments {

    suspend fun isOn(chatId: Long): Boolean

    /** Only the owner can. */
    suspend fun turnOn(chatId: Long, driveName: String)

    suspend fun of(chatId: Long, fileId: String): List<DriveComment>

    suspend fun add(chatId: Long, fileId: String, fileName: String, text: String): DriveComment

    suspend fun remove(chatId: Long, commentId: Long)

    companion object {
        const val LINK_MARKER = "#teledrive-comments "
        const val MAX_LENGTH = 3_000
        private val LINK = Regex("$LINK_MARKER(https://\\S+)")

        fun linkIn(description: String): String? = LINK.find(description)?.groupValues?.get(1)

        fun withLink(description: String, link: String): String {
            val rest = LINK.replace(description, "").trim()
            return if (rest.isEmpty()) LINK_MARKER + link else "$rest\n$LINK_MARKER$link"
        }

        /** Short, the same on every device, and nothing Telegram's search would stumble over. */
        fun tagOf(fileId: String): String {
            var hash = -0x340d631b7bdddcdbL
            fileId.encodeToByteArray().forEach { hash = (hash xor (it.toLong() and 0xff)) * 0x100000001b3L }
            return "#rd" + hash.toULong().toString(16).padStart(16, '0')
        }

        fun compose(fileId: String, fileName: String, text: String): String =
            "${text.trim().take(MAX_LENGTH)}\n\n$fileName ${tagOf(fileId)}"

        /** Null when [message] is about something else. */
        fun textFor(fileId: String, message: String): String? =
            message.takeIf { it.trimEnd().endsWith(tagOf(fileId)) }?.substringBeforeLast("\n\n", "")?.trim()?.ifEmpty { null }
    }
}
