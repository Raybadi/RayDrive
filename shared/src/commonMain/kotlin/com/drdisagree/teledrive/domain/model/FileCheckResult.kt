package com.drdisagree.teledrive.domain.model


enum class FileCheckResult {
    HEALTHY,

    /** Gone or unreadable in Telegram, and sent again from the copy on this device. */
    REPAIRED,

    /** Gone or unreadable in Telegram with nothing here to replace it. */
    LOST
}
