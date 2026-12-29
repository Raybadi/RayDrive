package com.drdisagree.teledrive.domain.repository

import com.drdisagree.teledrive.domain.model.DriveFile
import com.drdisagree.teledrive.domain.model.FileRule
import kotlinx.coroutines.flow.Flow

interface FileRuleRepository {

    /** Rules of the open drive, in the order they run. */
    fun observeRules(): Flow<List<FileRule>>

    /** An empty [FileRule.id] makes a new one, which looks at files added from now on. */
    suspend fun save(rule: FileRule): FileRule

    suspend fun delete(id: String)

    /** Files in the drive right now that [condition] fits; empty when it is not specific enough. */
    suspend fun matches(condition: String): List<DriveFile>

    /** Also handles files that were there before the rule; returns how many were changed. */
    suspend fun applyToAll(id: String): Int
}
