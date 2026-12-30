package com.drdisagree.teledrive.domain.model


/** What the signed-in account, or a member, may do in a drive. */
enum class DriveRole {
    OWNER,

    /** Adds, changes and deletes files, but cannot invite people or delete the drive. */
    EDITOR,

    /** Opens and downloads only. */
    VIEWER;

    val canWrite: Boolean get() = this != VIEWER
}
