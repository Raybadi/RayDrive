package com.drdisagree.teledrive.core.ai

enum class AiRisk {
    /** Only looks at names, sizes and dates. */
    NONE,

    /** Sends what is inside a file to the AI provider. */
    READS_CONTENT,

    /** Can be undone from the chat. */
    CHANGE,

    /** Deletes, makes something public, leaves the drive or cannot be undone. Always asks. */
    CONFIRM;

    fun needsApproval(autoApply: Boolean, mayReadContent: Boolean, count: Int?): Boolean = when (this) {
        NONE -> false
        READS_CONTENT -> !mayReadContent
        CHANGE -> !autoApply || (count ?: 0) > BULK
        CONFIRM -> true
    }

    private companion object {
        const val BULK = 200
    }
}
