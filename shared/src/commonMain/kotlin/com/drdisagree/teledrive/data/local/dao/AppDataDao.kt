package com.drdisagree.teledrive.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.drdisagree.teledrive.data.local.entity.AssistantChatEntity
import com.drdisagree.teledrive.data.local.entity.AssistantMemoryEntity
import com.drdisagree.teledrive.data.local.entity.AssistantTaskEntity
import com.drdisagree.teledrive.data.local.entity.FileRuleEntity
import com.drdisagree.teledrive.data.local.entity.PlaylistEntity
import com.drdisagree.teledrive.data.local.entity.PlaylistItemEntity
import com.drdisagree.teledrive.data.local.entity.ReminderEntity
import com.drdisagree.teledrive.data.local.entity.SmartFolderEntity
import com.drdisagree.teledrive.data.local.entity.TagEntity

/** Everything the user set up for one drive, for its backup. */
@Dao
interface AppDataDao {

    @Query("SELECT * FROM smart_folders ORDER BY id")
    suspend fun smartFolders(): List<SmartFolderEntity>

    @Query("SELECT * FROM file_rules WHERE chatId IS :chatId ORDER BY id")
    suspend fun rules(chatId: Long?): List<FileRuleEntity>

    /** File ids belong to one drive, so reminders of other drives stay out. */
    @Query("SELECT reminders.* FROM reminders JOIN files ON files.id = reminders.fileId WHERE files.chatId IS :chatId ORDER BY reminders.id")
    suspend fun reminders(chatId: Long?): List<ReminderEntity>

    @Query("SELECT * FROM playlists ORDER BY id")
    suspend fun playlists(): List<PlaylistEntity>

    @Query(
        """SELECT playlist_items.* FROM playlist_items JOIN files ON files.id = playlist_items.fileId
            WHERE files.chatId IS :chatId ORDER BY playlist_items.playlistId, playlist_items.position"""
    )
    suspend fun playlistItems(chatId: Long?): List<PlaylistItemEntity>

    @Query("SELECT * FROM tags ORDER BY name")
    suspend fun tags(): List<TagEntity>

    @Query("SELECT * FROM assistant_chats ORDER BY id")
    suspend fun chats(): List<AssistantChatEntity>

    @Query("SELECT * FROM assistant_tasks ORDER BY id")
    suspend fun tasks(): List<AssistantTaskEntity>

    @Query("SELECT * FROM assistant_memories ORDER BY id")
    suspend fun memories(): List<AssistantMemoryEntity>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun addTasks(rows: List<AssistantTaskEntity>): List<Long>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun addMemories(rows: List<AssistantMemoryEntity>): List<Long>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun addSmartFolders(rows: List<SmartFolderEntity>): List<Long>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun addRules(rows: List<FileRuleEntity>): List<Long>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun addReminders(rows: List<ReminderEntity>): List<Long>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun addPlaylists(rows: List<PlaylistEntity>): List<Long>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun addPlaylistItems(rows: List<PlaylistItemEntity>)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun addTags(rows: List<TagEntity>): List<Long>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun addChats(rows: List<AssistantChatEntity>): List<Long>
}
