package com.drdisagree.teledrive.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.drdisagree.teledrive.data.local.entity.FaceEntity
import com.drdisagree.teledrive.data.local.entity.FaceScanEntity
import com.drdisagree.teledrive.data.local.entity.FileEntity
import com.drdisagree.teledrive.data.local.entity.PersonEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface FaceDao {

    /** Newest first, because those are the ones people look for. */
    @Query(
        """SELECT files.* FROM files
            WHERE files.chatId IS :chatId AND files.category = 'IMAGE' AND files.trashedAt IS NULL
              AND files.isHidden = 0 AND $FILES_NOT_LOCKED
              AND files.id NOT IN (SELECT fileId FROM face_scans) AND files.id NOT IN (:skip)
            ORDER BY files.createdAt DESC LIMIT :limit"""
    )
    suspend fun unscanned(chatId: Long?, skip: List<String>, limit: Int): List<FileEntity>

    @Query(
        """SELECT COUNT(*) FROM files
            WHERE files.chatId IS :chatId AND files.category = 'IMAGE' AND files.trashedAt IS NULL
              AND files.isHidden = 0 AND $FILES_NOT_LOCKED
              AND files.id NOT IN (SELECT fileId FROM face_scans)"""
    )
    fun observeWaiting(chatId: Long?): Flow<Int>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun scanned(row: FaceScanEntity)

    @Insert
    suspend fun add(face: FaceEntity): Long

    @Query("SELECT * FROM faces WHERE personId IS NOT NULL")
    suspend fun grouped(): List<FaceEntity>

    @Insert
    suspend fun addPerson(person: PersonEntity): Long

    @Query("UPDATE people SET name = :name WHERE id = :id")
    suspend fun rename(id: Long, name: String)

    @Query("UPDATE people SET isHidden = :hidden WHERE id = :id")
    suspend fun setHidden(id: Long, hidden: Boolean)

    @Query("UPDATE faces SET personId = :into WHERE personId = :from")
    suspend fun moveFaces(from: Long, into: Long)

    @Query("UPDATE faces SET personId = NULL WHERE personId = :personId AND fileId IN (:fileIds)")
    suspend fun takeOut(personId: Long, fileIds: List<String>)

    @Query("DELETE FROM people WHERE id = :id")
    suspend fun removePerson(id: Long)

    @Query(
        """SELECT people.id AS id, people.name AS name, people.isHidden AS isHidden,
                  COUNT(DISTINCT faces.fileId) AS photos, MAX(faces.id) AS coverFaceId
             FROM people JOIN faces ON faces.personId = people.id
             JOIN files ON files.id = faces.fileId
            WHERE files.chatId IS :chatId AND files.trashedAt IS NULL AND files.isHidden = 0 AND $FILES_NOT_LOCKED
            GROUP BY people.id ORDER BY people.name = '', photos DESC"""
    )
    fun observePeople(chatId: Long?): Flow<List<PersonRow>>

    @Query("SELECT * FROM faces WHERE id = :id")
    suspend fun face(id: Long): FaceEntity?

    @Query(
        """SELECT DISTINCT files.* FROM files JOIN faces ON faces.fileId = files.id
            WHERE faces.personId = :personId AND files.chatId IS :chatId AND files.trashedAt IS NULL
              AND files.isHidden = 0 AND $FILES_NOT_LOCKED
            ORDER BY files.createdAt DESC"""
    )
    fun observePhotos(personId: Long, chatId: Long?): Flow<List<FileEntity>>

    @Query("DELETE FROM faces WHERE fileId NOT IN (SELECT id FROM files)")
    suspend fun forgetGone()

    @Query("DELETE FROM faces")
    suspend fun clearFaces()

    @Query("DELETE FROM people")
    suspend fun clearPeople()

    @Query("DELETE FROM face_scans")
    suspend fun clearScans()
}

data class PersonRow(val id: Long, val name: String, val isHidden: Boolean, val photos: Int, val coverFaceId: Long)
