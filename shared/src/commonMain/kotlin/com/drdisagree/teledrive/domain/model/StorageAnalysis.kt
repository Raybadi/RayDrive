package com.drdisagree.teledrive.domain.model

/** Counts everything inside the folder, subfolders included. */
data class FolderUsage(
    val folder: DriveFolder,
    val path: String,
    val totalBytes: Long,
    val fileCount: Int
)

/**
 * [exact] means the contents are proven identical; otherwise only the name and size match, because
 * at least one copy has no stored checksum.
 */
data class DuplicateGroup(
    val keep: DriveFile,
    val copies: List<DriveFile>,
    val exact: Boolean
) {
    val reclaimableBytes: Long get() = copies.sumOf { it.sizeBytes }
}
