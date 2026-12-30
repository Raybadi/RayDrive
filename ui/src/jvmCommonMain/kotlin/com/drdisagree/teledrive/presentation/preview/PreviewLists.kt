package com.drdisagree.teledrive.presentation.preview

import com.drdisagree.teledrive.domain.model.FileQuerySpec
import java.util.UUID

/**
 * Lists a route cannot describe, such as what the assistant found. They live as long as the app; a
 * preview restored later simply shows its one file.
 */
class PreviewLists {

    private val lists = object : LinkedHashMap<String, FileQuerySpec>() {
        override fun removeEldestEntry(eldest: Map.Entry<String, FileQuerySpec>): Boolean = size > KEPT
    }
    private val idLists = object : LinkedHashMap<String, List<String>>() {
        override fun removeEldestEntry(eldest: Map.Entry<String, List<String>>): Boolean = size > KEPT
    }

    @Synchronized
    fun keep(spec: FileQuerySpec): PreviewSequence {
        val key = lists.entries.firstOrNull { it.value == spec }?.key ?: newKey().also { lists[it] = spec }
        return PreviewSequence(listKey = key)
    }

    @Synchronized
    fun keep(ids: List<String>): PreviewSequence {
        val key = idLists.entries.firstOrNull { it.value == ids }?.key ?: newKey().also { idLists[it] = ids }
        return PreviewSequence(listKey = key)
    }

    @Synchronized
    fun specOf(key: String): FileQuerySpec? = lists[key]

    @Synchronized
    fun idsOf(key: String): List<String>? = idLists[key]

    private fun newKey(): String = UUID.randomUUID().toString()

    private companion object {
        const val KEPT = 20
    }
}
