package com.drdisagree.teledrive.presentation.assistant

import androidx.compose.runtime.Composable
import com.drdisagree.teledrive.core.ai.AiAction
import com.drdisagree.teledrive.core.ai.AiActionKind
import com.drdisagree.teledrive.core.ai.AiException
import com.drdisagree.teledrive.core.ai.tools.AutomationTools
import com.drdisagree.teledrive.domain.model.AiProvider
import com.drdisagree.teledrive.domain.model.AssistantTask
import com.drdisagree.teledrive.domain.model.CloudProvider
import com.drdisagree.teledrive.presentation.cloud.titleRes
import com.drdisagree.teledrive.resources.Res
import com.drdisagree.teledrive.resources.ai_act_activity
import com.drdisagree.teledrive.resources.ai_act_back_up
import com.drdisagree.teledrive.resources.ai_act_browse
import com.drdisagree.teledrive.resources.ai_act_check_app
import com.drdisagree.teledrive.resources.ai_act_check_backup
import com.drdisagree.teledrive.resources.ai_act_check_storage
import com.drdisagree.teledrive.resources.ai_act_checklist
import com.drdisagree.teledrive.resources.ai_act_cloud_copy
import com.drdisagree.teledrive.resources.ai_act_collage
import com.drdisagree.teledrive.resources.ai_act_comment
import com.drdisagree.teledrive.resources.ai_act_copy
import com.drdisagree.teledrive.resources.ai_act_create_drive
import com.drdisagree.teledrive.resources.ai_act_create_folder
import com.drdisagree.teledrive.resources.ai_act_delete_forever
import com.drdisagree.teledrive.resources.ai_act_document
import com.drdisagree.teledrive.resources.ai_act_download
import com.drdisagree.teledrive.resources.ai_act_empty_trash
import com.drdisagree.teledrive.resources.ai_act_free_space
import com.drdisagree.teledrive.resources.ai_act_from_link
import com.drdisagree.teledrive.resources.ai_act_listen
import com.drdisagree.teledrive.resources.ai_act_mark
import com.drdisagree.teledrive.resources.ai_act_move
import com.drdisagree.teledrive.resources.ai_act_open
import com.drdisagree.teledrive.resources.ai_act_organize
import com.drdisagree.teledrive.resources.ai_act_pdf
import com.drdisagree.teledrive.resources.ai_act_people
import com.drdisagree.teledrive.resources.ai_act_phone
import com.drdisagree.teledrive.resources.ai_act_playlist
import com.drdisagree.teledrive.resources.ai_act_read_text
import com.drdisagree.teledrive.resources.ai_act_remember
import com.drdisagree.teledrive.resources.ai_act_remember_text
import com.drdisagree.teledrive.resources.ai_act_reminder
import com.drdisagree.teledrive.resources.ai_act_rename
import com.drdisagree.teledrive.resources.ai_act_restore
import com.drdisagree.teledrive.resources.ai_act_restore_version
import com.drdisagree.teledrive.resources.ai_act_rule
import com.drdisagree.teledrive.resources.ai_act_search
import com.drdisagree.teledrive.resources.ai_act_settings
import com.drdisagree.teledrive.resources.ai_act_share_link
import com.drdisagree.teledrive.resources.ai_act_smart_folder
import com.drdisagree.teledrive.resources.ai_act_switch_drive
import com.drdisagree.teledrive.resources.ai_act_sync
import com.drdisagree.teledrive.resources.ai_act_table
import com.drdisagree.teledrive.resources.ai_act_tag
import com.drdisagree.teledrive.resources.ai_act_task
import com.drdisagree.teledrive.resources.ai_act_temporary
import com.drdisagree.teledrive.resources.ai_act_transfers
import com.drdisagree.teledrive.resources.ai_act_trash
import com.drdisagree.teledrive.resources.ai_act_undo
import com.drdisagree.teledrive.resources.ai_act_unpack
import com.drdisagree.teledrive.resources.ai_act_unshare
import com.drdisagree.teledrive.resources.ai_act_video
import com.drdisagree.teledrive.resources.ai_act_view_photos
import com.drdisagree.teledrive.resources.ai_act_write_note
import com.drdisagree.teledrive.resources.ai_after_days
import com.drdisagree.teledrive.resources.ai_do_cancel
import com.drdisagree.teledrive.resources.ai_do_clear
import com.drdisagree.teledrive.resources.ai_do_pause
import com.drdisagree.teledrive.resources.ai_do_refresh
import com.drdisagree.teledrive.resources.ai_do_resume
import com.drdisagree.teledrive.resources.ai_do_retry
import com.drdisagree.teledrive.resources.ai_do_start
import com.drdisagree.teledrive.resources.ai_error_address
import com.drdisagree.teledrive.resources.ai_error_credit
import com.drdisagree.teledrive.resources.ai_error_key
import com.drdisagree.teledrive.resources.ai_error_long
import com.drdisagree.teledrive.resources.ai_error_model
import com.drdisagree.teledrive.resources.ai_error_network
import com.drdisagree.teledrive.resources.ai_error_other
import com.drdisagree.teledrive.resources.ai_error_rate
import com.drdisagree.teledrive.resources.ai_error_refused
import com.drdisagree.teledrive.resources.ai_mark_archived
import com.drdisagree.teledrive.resources.ai_mark_favorite
import com.drdisagree.teledrive.resources.ai_mark_hidden
import com.drdisagree.teledrive.resources.ai_mark_off
import com.drdisagree.teledrive.resources.ai_mark_offline
import com.drdisagree.teledrive.resources.ai_provider_claude
import com.drdisagree.teledrive.resources.ai_provider_custom
import com.drdisagree.teledrive.resources.ai_provider_gemini
import com.drdisagree.teledrive.resources.ai_provider_openai
import com.drdisagree.teledrive.resources.ai_provider_openrouter
import com.drdisagree.teledrive.resources.ai_removed
import com.drdisagree.teledrive.resources.ai_setup_needed
import com.drdisagree.teledrive.resources.ai_target_root
import com.drdisagree.teledrive.resources.autotasks_every_day
import com.drdisagree.teledrive.resources.autotasks_weekdays
import com.drdisagree.teledrive.resources.temporary_keep
import java.time.DayOfWeek
import java.time.format.TextStyle
import java.util.Locale
import kotlinx.coroutines.flow.mapNotNull
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource

val AiProvider.titleRes: StringResource
    get() = when (this) {
        AiProvider.CLAUDE -> Res.string.ai_provider_claude
        AiProvider.GEMINI -> Res.string.ai_provider_gemini
        AiProvider.OPENAI -> Res.string.ai_provider_openai
        AiProvider.OPENROUTER -> Res.string.ai_provider_openrouter
        AiProvider.CUSTOM -> Res.string.ai_provider_custom
    }

@Composable
internal fun AiException.Reason.label(detail: String? = null): String = when (this) {
    AiException.Reason.NOT_SET_UP -> stringResource(Res.string.ai_setup_needed)
    AiException.Reason.KEY_REFUSED -> stringResource(Res.string.ai_error_key)
    AiException.Reason.NO_CREDIT -> stringResource(Res.string.ai_error_credit)
    AiException.Reason.RATE_LIMITED -> stringResource(Res.string.ai_error_rate)
    AiException.Reason.MODEL_MISSING -> stringResource(Res.string.ai_error_model)
    AiException.Reason.UNSAFE_ADDRESS -> stringResource(Res.string.ai_error_address)
    AiException.Reason.NETWORK -> stringResource(Res.string.ai_error_network)
    AiException.Reason.REFUSED -> stringResource(Res.string.ai_error_refused)
    AiException.Reason.TOO_LONG -> stringResource(Res.string.ai_error_long)
    AiException.Reason.OTHER -> stringResource(Res.string.ai_error_other, detail.orEmpty())
}

internal val AiActionKind.titleRes: StringResource
    get() = when (this) {
        AiActionKind.SEARCH -> Res.string.ai_act_search
        AiActionKind.BROWSE -> Res.string.ai_act_browse
        AiActionKind.READ_TEXT -> Res.string.ai_act_read_text
        AiActionKind.LISTEN -> Res.string.ai_act_listen
        AiActionKind.FROM_LINK -> Res.string.ai_act_from_link
        AiActionKind.ACTIVITY -> Res.string.ai_act_activity
        AiActionKind.TEMPORARY -> Res.string.ai_act_temporary
        AiActionKind.UNPACK -> Res.string.ai_act_unpack
        AiActionKind.VIEW_PHOTOS -> Res.string.ai_act_view_photos
        AiActionKind.CHECK_STORAGE -> Res.string.ai_act_check_storage
        AiActionKind.CHECK_APP -> Res.string.ai_act_check_app
        AiActionKind.CREATE_FOLDER -> Res.string.ai_act_create_folder
        AiActionKind.RENAME -> Res.string.ai_act_rename
        AiActionKind.MOVE -> Res.string.ai_act_move
        AiActionKind.COPY -> Res.string.ai_act_copy
        AiActionKind.ORGANIZE -> Res.string.ai_act_organize
        AiActionKind.MARK -> Res.string.ai_act_mark
        AiActionKind.TAG -> Res.string.ai_act_tag
        AiActionKind.WRITE_NOTE -> Res.string.ai_act_write_note
        AiActionKind.PLAYLIST -> Res.string.ai_act_playlist
        AiActionKind.RESTORE -> Res.string.ai_act_restore
        AiActionKind.RESTORE_VERSION -> Res.string.ai_act_restore_version
        AiActionKind.TRASH -> Res.string.ai_act_trash
        AiActionKind.DELETE_FOREVER -> Res.string.ai_act_delete_forever
        AiActionKind.EMPTY_TRASH -> Res.string.ai_act_empty_trash
        AiActionKind.BACK_UP -> Res.string.ai_act_back_up
        AiActionKind.TRANSFERS -> Res.string.ai_act_transfers
        AiActionKind.DOWNLOAD -> Res.string.ai_act_download
        AiActionKind.FREE_SPACE -> Res.string.ai_act_free_space
        AiActionKind.SETTINGS -> Res.string.ai_act_settings
        AiActionKind.SHARE_LINK -> Res.string.ai_act_share_link
        AiActionKind.UNSHARE -> Res.string.ai_act_unshare
        AiActionKind.CLOUD_COPY -> Res.string.ai_act_cloud_copy
        AiActionKind.SWITCH_DRIVE -> Res.string.ai_act_switch_drive
        AiActionKind.CREATE_DRIVE -> Res.string.ai_act_create_drive
        AiActionKind.REMEMBER_TEXT -> Res.string.ai_act_remember_text
        AiActionKind.SMART_FOLDER -> Res.string.ai_act_smart_folder
        AiActionKind.RULE -> Res.string.ai_act_rule
        AiActionKind.REMINDER -> Res.string.ai_act_reminder
        AiActionKind.CHECK_BACKUP -> Res.string.ai_act_check_backup
        AiActionKind.PDF -> Res.string.ai_act_pdf
        AiActionKind.OPEN -> Res.string.ai_act_open
        AiActionKind.UNDO -> Res.string.ai_act_undo
        AiActionKind.TABLE -> Res.string.ai_act_table
        AiActionKind.DOCUMENT -> Res.string.ai_act_document
        AiActionKind.CHECKLIST -> Res.string.ai_act_checklist
        AiActionKind.VIDEO -> Res.string.ai_act_video
        AiActionKind.COLLAGE -> Res.string.ai_act_collage
        AiActionKind.REMEMBER -> Res.string.ai_act_remember
        AiActionKind.TASK -> Res.string.ai_act_task
        AiActionKind.PEOPLE -> Res.string.ai_act_people
        AiActionKind.COMMENT -> Res.string.ai_act_comment
        AiActionKind.PHONE -> Res.string.ai_act_phone
        AiActionKind.SYNC -> Res.string.ai_act_sync
    }

/** Deleting, or handing something to others. */
internal val AiActionKind.serious: Boolean
    get() = this in setOf(
        AiActionKind.TRASH,
        AiActionKind.DELETE_FOREVER,
        AiActionKind.EMPTY_TRASH,
        AiActionKind.FREE_SPACE,
        AiActionKind.SHARE_LINK
    )

/** How the tools name the top level of the drive. */
private const val TOP = "/"

private val Words = mapOf(
    "start" to Res.string.ai_do_start,
    "pause" to Res.string.ai_do_pause,
    "pause_all" to Res.string.ai_do_pause,
    "resume" to Res.string.ai_do_resume,
    "resume_all" to Res.string.ai_do_resume,
    "cancel" to Res.string.ai_do_cancel,
    "cancel_all" to Res.string.ai_do_cancel,
    "refresh" to Res.string.ai_do_refresh,
    "retry_failed" to Res.string.ai_do_retry,
    "clear_finished" to Res.string.ai_do_clear,
    "favorite" to Res.string.ai_mark_favorite,
    "archived" to Res.string.ai_mark_archived,
    "hidden" to Res.string.ai_mark_hidden,
    "offline" to Res.string.ai_mark_offline
)

/** The tools speak in fixed words; this is what a person should read instead. */
@Composable
internal fun AiAction.targetLabel(): String? {
    val raw = target ?: return null
    CloudProvider.entries.firstOrNull { it.name == raw }?.let { return stringResource(it.titleRes) }
    return when (kind) {
        AiActionKind.MARK -> Words[raw.removePrefix("-")]?.let { word ->
            if (raw.startsWith("-")) stringResource(Res.string.ai_mark_off, stringResource(word)) else stringResource(word)
        }

        AiActionKind.TEMPORARY -> raw.toIntOrNull()?.let { days ->
            if (days == 0) stringResource(Res.string.temporary_keep) else pluralStringResource(Res.plurals.ai_after_days, days, days)
        }

        AiActionKind.BACK_UP, AiActionKind.TRANSFERS -> Words[raw]?.let { stringResource(it) }
        AiActionKind.TASK -> if (raw == AutomationTools.REMOVED) stringResource(Res.string.ai_removed) else whenLabel(raw)
        AiActionKind.SMART_FOLDER, AiActionKind.RULE, AiActionKind.REMINDER, AiActionKind.REMEMBER ->
            if (raw == AutomationTools.REMOVED) stringResource(Res.string.ai_removed) else raw.ifEmpty { null }

        else -> if (raw == TOP) stringResource(Res.string.ai_target_root) else raw
    }
}

/** Whether the target is a place things go to, and not a value. */
internal val AiActionKind.goesSomewhere: Boolean
    get() = this in setOf(
        AiActionKind.MOVE,
        AiActionKind.COPY,
        AiActionKind.ORGANIZE,
        AiActionKind.CLOUD_COPY,
        AiActionKind.FROM_LINK,
        AiActionKind.SHARE_LINK
    )

/** The tool writes "15@07:30" for Mondays and Fridays at half past seven. */
@Composable
private fun whenLabel(raw: String): String {
    val days = raw.substringBefore('@').mapNotNull { it.digitToIntOrNull() }.toSet()
    val (hour, minute) = raw.substringAfter('@').split(':').map { it.toIntOrNull() ?: 0 }
    return taskTimeLabel(days, hour * 60 + minute)
}

@Composable
internal fun taskTimeLabel(days: Set<Int>, minuteOfDay: Int): String {
    val time = "%02d.%02d".format(minuteOfDay / 60, minuteOfDay % 60)
    val which = when (days) {
        AssistantTask.EVERY_DAY -> stringResource(Res.string.autotasks_every_day)
        setOf(1, 2, 3, 4, 5) -> stringResource(Res.string.autotasks_weekdays)
        else -> days.sorted().joinToString { dayLabel(it) }
    }
    return "$which · $time"
}

/** [day] counts from Monday 1 to Sunday 7. */
internal fun dayLabel(day: Int): String = DayOfWeek.of(day).getDisplayName(TextStyle.SHORT, Locale.getDefault())
