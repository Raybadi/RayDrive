package com.drdisagree.teledrive.core.ai

import kotlinx.serialization.Serializable

/** What one tool call does, in a form the app can word for the user before and after it runs. */
@Serializable
data class AiAction(
    val kind: AiActionKind,
    val count: Int? = null,
    /** A few of the names it touches. */
    val names: List<String> = emptyList(),
    val target: String? = null
)

@Serializable
enum class AiActionKind {
    SEARCH,
    BROWSE,
    READ_TEXT,
    LISTEN,
    FROM_LINK,
    VIEW_PHOTOS,
    CHECK_STORAGE,
    CHECK_APP,
    CREATE_FOLDER,
    RENAME,
    MOVE,
    COPY,
    ORGANIZE,
    MARK,
    TAG,
    WRITE_NOTE,
    PLAYLIST,
    RESTORE,
    RESTORE_VERSION,
    TRASH,
    DELETE_FOREVER,
    EMPTY_TRASH,
    BACK_UP,
    TRANSFERS,
    DOWNLOAD,
    FREE_SPACE,
    SETTINGS,
    SHARE_LINK,
    UNSHARE,
    CLOUD_COPY,
    SWITCH_DRIVE,
    CREATE_DRIVE,
    REMEMBER_TEXT,
    SMART_FOLDER,
    RULE,
    REMINDER,
    CHECK_BACKUP,
    PDF,
    OPEN,
    UNDO,
    ACTIVITY,
    TEMPORARY,
    UNPACK,
    TABLE,
    DOCUMENT,
    CHECKLIST,
    VIDEO,
    COLLAGE,
    REMEMBER,
    TASK,
    PEOPLE,
    COMMENT,
    PHONE,
    SYNC
}
