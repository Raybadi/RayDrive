package com.drdisagree.teledrive.core.ai

import com.drdisagree.teledrive.data.local.dao.AssistantChatDao
import com.drdisagree.teledrive.data.local.entity.AssistantChatEntity
import kotlinx.coroutines.flow.mapNotNull
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json

/** Conversations on this device. Old ones make room for new ones unless they are pinned. */
class ChatStore(private val dao: AssistantChatDao, private val photos: ChatPhotos) {

    data class Chat(
        val id: String,
        val title: String,
        val pinned: Boolean,
        val updatedAt: Long,
        val items: List<ChatItem>
    )

    suspend fun load(): List<Chat> = dao.all().map { row ->
        val items = runCatching { json.decodeFromString(serializer, row.items) }.getOrDefault(emptyList())
        Chat(row.id, row.title, row.pinned, row.updatedAt, items.map(::settled))
    }

    /** What was still going on when the app closed did not finish, and its undo is gone. */
    private fun settled(item: ChatItem): ChatItem = when {
        item !is ChatItem.Step -> item
        item.status == StepStatus.RUNNING || item.status == StepStatus.WAITING ->
            item.copy(status = StepStatus.FAILED, canUndo = false)

        else -> item.copy(canUndo = false)
    }

    suspend fun save(chat: Chat) = dao.upsert(
        AssistantChatEntity(
            id = chat.id,
            title = chat.title,
            pinned = chat.pinned,
            updatedAt = chat.updatedAt,
            items = json.encodeToString(serializer, chat.items.takeLast(MAX_ITEMS))
        )
    )

    suspend fun delete(id: String) = dao.delete(id)

    suspend fun clear() = dao.clear()

    /** Returns the ones that stay, with the pictures of the others removed. */
    suspend fun prune(chats: List<Chat>): List<Chat> {
        val spare = chats.filterNot { it.pinned }.sortedByDescending { it.updatedAt }.drop(MAX_CHATS)
        spare.forEach { dao.delete(it.id) }
        val kept = chats - spare.toSet()
        photos.keepOnly(kept.flatMap { it.items }.mapNotNull { (it as? ChatItem.Question)?.photo }.toSet())
        return kept
    }

    private companion object {
        const val MAX_CHATS = 30
        const val MAX_ITEMS = 200
        val serializer = ListSerializer(ChatItem.serializer())
        val json = Json { ignoreUnknownKeys = true }
    }
}
