package com.drdisagree.teledrive.domain.repository

import com.drdisagree.teledrive.domain.model.FileTag
import com.drdisagree.teledrive.domain.model.TagColor
import kotlinx.coroutines.flow.Flow

interface TagRepository {

    /** Every tag made here plus those that came with files from other devices. */
    fun observeTags(): Flow<List<FileTag>>

    /** Null when [name] has nothing usable in it. */
    suspend fun create(name: String, color: TagColor? = null): FileTag?

    suspend fun setColor(name: String, color: TagColor)

    suspend fun rename(name: String, newName: String)

    /** Takes the tag off every file; the files stay. */
    suspend fun delete(name: String)

    suspend fun addToFiles(fileIds: List<String>, tags: List<String>)

    suspend fun removeFromFiles(fileIds: List<String>, tags: List<String>)
}
