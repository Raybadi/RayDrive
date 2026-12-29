package com.drdisagree.teledrive.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.drdisagree.teledrive.data.local.entity.FileRuleEntity
import com.drdisagree.teledrive.data.local.entity.ReminderEntity
import com.drdisagree.teledrive.data.local.entity.SmartFolderEntity
import kotlinx.coroutines.flow.Flow

/** Smart folders, rules and reminders: what the app does with files on its own. */
@Dao
interface AutomationDao {

    @Query("SELECT * FROM smart_folders ORDER BY name COLLATE NOCASE ASC")
    fun observeSmartFolders(): Flow<List<SmartFolderEntity>>

    @Query("SELECT * FROM smart_folders WHERE id = :id")
    suspend fun smartFolder(id: String): SmartFolderEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(folder: SmartFolderEntity)

    @Query("DELETE FROM smart_folders WHERE id = :id")
    suspend fun deleteSmartFolder(id: String)

    @Query("SELECT * FROM file_rules WHERE chatId IS :chatId ORDER BY createdAt ASC")
    fun observeRules(chatId: Long?): Flow<List<FileRuleEntity>>

    @Query("SELECT * FROM file_rules WHERE id = :id")
    suspend fun rule(id: String): FileRuleEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(rule: FileRuleEntity)

    @Query("UPDATE file_rules SET handledThrough = :through WHERE id = :id AND handledThrough < :through")
    suspend fun setHandledThrough(id: String, through: Long)

    @Query("DELETE FROM file_rules WHERE id = :id")
    suspend fun deleteRule(id: String)

    @Query("SELECT MAX(addedAt) FROM files WHERE chatId IS :chatId AND trashedAt IS NULL")
    fun observeNewestFile(chatId: Long?): Flow<Long?>

    @Query(
        """SELECT reminders.*, files.name AS fileName FROM reminders
             JOIN files ON files.id = reminders.fileId AND files.trashedAt IS NULL
            ORDER BY reminders.dueAt ASC"""
    )
    fun observeReminders(): Flow<List<ReminderRow>>

    @Query("SELECT * FROM reminders WHERE id = :id")
    suspend fun reminder(id: String): ReminderEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(reminder: ReminderEntity)

    @Query("DELETE FROM reminders WHERE id = :id")
    suspend fun deleteReminder(id: String)

    @Query("DELETE FROM reminders WHERE fileId IN (:fileIds)")
    suspend fun forgetFiles(fileIds: List<String>)
}
