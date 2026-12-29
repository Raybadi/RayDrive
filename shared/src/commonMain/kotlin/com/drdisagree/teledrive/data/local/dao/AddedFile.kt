package com.drdisagree.teledrive.data.local.dao

import com.drdisagree.teledrive.domain.model.BackupState
import com.drdisagree.teledrive.domain.model.FileCategory

/** The little a report needs of every file. */
data class AddedFile(val addedAt: Long, val sizeBytes: Long, val category: FileCategory, val backupState: BackupState)
