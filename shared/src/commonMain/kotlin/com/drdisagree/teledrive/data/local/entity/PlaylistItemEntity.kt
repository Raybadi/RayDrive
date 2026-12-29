package com.drdisagree.teledrive.data.local.entity

import androidx.room.Entity
import androidx.room.Index

@Entity(
    tableName = "playlist_items",
    primaryKeys = ["playlistId", "fileId"],
    indices = [Index("fileId")]
)
data class PlaylistItemEntity(
    val playlistId: String,
    val fileId: String,
    val position: Int
)
