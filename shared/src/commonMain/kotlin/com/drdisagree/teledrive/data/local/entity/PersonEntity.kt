package com.drdisagree.teledrive.data.local.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "people")
data class PersonEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    /** Empty until the user names the group. */
    val name: String,
    val isHidden: Boolean,
    val createdAt: Long
)
