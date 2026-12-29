package com.drdisagree.teledrive.core.ai

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

data class AssistantState(
    /** Null while a new conversation has not started yet. */
    val chatId: String? = null,
    val items: List<ChatItem> = emptyList(),
    val chats: List<ChatSummary> = emptyList(),
    /** The conversation being answered; only one is at a time. */
    val busyChat: String? = null
) {
    val busy: Boolean get() = busyChat != null

    val answeringHere: Boolean get() = busy && busyChat == chatId

    val waiting: ChatItem.Step? get() = items.lastOrNull { it is ChatItem.Step && it.status == StepStatus.WAITING } as? ChatItem.Step
}

data class ChatSummary(val id: String, val title: String, val pinned: Boolean, val updatedAt: Long, val messages: Int)

@Serializable
sealed interface ChatItem {
    val id: Long

    @Serializable
    @SerialName("question")
    data class Question(
        override val id: Long,
        val text: String,
        /** Name of the kept picture, see [ChatPhotos]. */
        val photo: String? = null,
        val fileId: String? = null,
        val fileName: String? = null
    ) : ChatItem

    /** [by] is the model that wrote it. */
    @Serializable
    @SerialName("answer")
    data class Answer(override val id: Long, val text: String, val by: String? = null, val at: Long = 0) : ChatItem

    @Serializable
    @SerialName("step")
    data class Step(
        override val id: Long,
        val action: AiAction,
        val status: StepStatus,
        val canUndo: Boolean = false
    ) : ChatItem

    @Serializable
    @SerialName("files")
    data class Files(override val id: Long, val fileIds: List<String>) : ChatItem

    @Serializable
    @SerialName("problem")
    data class Problem(override val id: Long, val reason: AiException.Reason, val detail: String?) : ChatItem
}

@Serializable
enum class StepStatus { RUNNING, WAITING, DONE, FAILED, DECLINED, UNDONE }
