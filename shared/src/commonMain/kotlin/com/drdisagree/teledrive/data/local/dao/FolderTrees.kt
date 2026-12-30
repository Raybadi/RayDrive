package com.drdisagree.teledrive.data.local.dao

/** Locked folders count as hidden everywhere except in the list they stand in. */
internal const val HIDDEN_TREE = "hidden_folders(id) AS (" +
        "SELECT id FROM folders WHERE isHidden = 1 " +
        "UNION SELECT folderId FROM locked_folders " +
        "UNION SELECT folders.id FROM folders JOIN hidden_folders ON folders.parentId = hidden_folders.id)"

internal const val ARCHIVED_TREE = "archived_folders(id) AS (" +
        "SELECT id FROM folders WHERE isArchived = 1 " +
        "UNION SELECT folders.id FROM folders JOIN archived_folders ON folders.parentId = archived_folders.id)"

/** Every folder that only opens with the PIN, with all below it. */
internal const val LOCKED_IDS = "(WITH RECURSIVE locked(id) AS (" +
        "SELECT folderId FROM locked_folders " +
        "UNION SELECT folders.id FROM folders JOIN locked ON folders.parentId = locked.id) SELECT id FROM locked)"

internal const val FILES_NOT_LOCKED = "(files.folderId IS NULL OR files.folderId NOT IN $LOCKED_IDS)"
