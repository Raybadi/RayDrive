package com.drdisagree.teledrive.core.ai

data class AssistantState(
    val items: List<ChatItem> = emptyList(),
    val busy: Boolean = false
) {
    val waiting: ChatItem.Step? get() = items.lastOrNull { it is ChatItem.Step && it.status == StepStatus.WAITING } as? ChatItem.Step
}

sealed interface ChatItem {
    val id: Long

    data class Question(override val id: Long, val text: String) : ChatItem

    data class Answer(override val id: Long, val text: String) : ChatItem

    data class Step(
        override val id: Long,
        val action: AiAction,
        val status: StepStatus,
        val canUndo: Boolean = false
    ) : ChatItem

    data class Files(override val id: Long, val fileIds: List<String>) : ChatItem

    data class Problem(override val id: Long, val reason: AiException.Reason, val detail: String?) : ChatItem
}

enum class StepStatus { RUNNING, WAITING, DONE, FAILED, DECLINED, UNDONE }
