package com.drdisagree.teledrive.domain.model


/** Something the assistant does by itself at a time of day on some days of the week. */
data class AssistantTask(
    val id: String,
    val title: String,
    val prompt: String,
    val minuteOfDay: Int,
    /** ISO numbers from Monday 1 to Sunday 7; never empty. */
    val days: Set<Int>,
    val enabled: Boolean,
    val nextRunAt: Long,
    val lastRunAt: Long?,
    val chatId: String?
) {
    companion object {
        val EVERY_DAY = (1..7).toSet()
    }
}
