package com.drdisagree.teledrive.core.ai

import com.drdisagree.teledrive.data.local.dao.AssistantMemoryDao
import com.drdisagree.teledrive.data.local.entity.AssistantMemoryEntity
import com.drdisagree.teledrive.domain.model.AssistantMemory
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/** What the user wants the assistant to remember. Only on this device, and sent along with every question. */
class AssistantMemories(private val dao: AssistantMemoryDao) {

    fun observe(): Flow<List<AssistantMemory>> = dao.observe().map { rows -> rows.map { it.toDomain() } }

    suspend fun all(): List<AssistantMemory> = dao.all().map { it.toDomain() }

    /** Null when there is no room for more. */
    suspend fun add(text: String): AssistantMemory? {
        val clean = text.replace(SPACES, " ").trim().take(MAX_LENGTH)
        val known = all()
        known.firstOrNull { it.text.equals(clean, ignoreCase = true) }?.let { return it }
        if (clean.isEmpty() || known.size >= MAX_COUNT) return null
        return AssistantMemory(dao.add(AssistantMemoryEntity(text = clean, createdAt = System.currentTimeMillis())), clean)
    }

    suspend fun remove(id: Long) = dao.remove(id)

    suspend fun clear() = dao.clear()

    private fun AssistantMemoryEntity.toDomain() = AssistantMemory(id, text)

    companion object {
        const val MAX_LENGTH = 300
        const val MAX_COUNT = 50
        private val SPACES = Regex("\\s+")
    }
}
