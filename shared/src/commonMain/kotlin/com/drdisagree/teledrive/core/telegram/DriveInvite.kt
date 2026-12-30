package com.drdisagree.teledrive.core.telegram


/** Invite links as people paste them, often in the middle of a message. */
object DriveInvite {

    private val link = Regex("""(?:https?://)?(?:www\.)?(?:t\.me|telegram\.me|telegram\.dog)/(?:\+|joinchat/)([A-Za-z0-9_-]{8,64})""")
    private val app = Regex("""tg://join\?invite=([A-Za-z0-9_-]{8,64})""")

    fun linkIn(text: String): String? =
        (link.find(text) ?: app.find(text))?.let { "https://t.me/+${it.groupValues[1]}" }
}
