package com.drdisagree.teledrive.presentation.assistant

import androidx.compose.runtime.Composable
import com.drdisagree.teledrive.core.ai.AiActionKind
import com.drdisagree.teledrive.core.ai.AiException
import com.drdisagree.teledrive.domain.model.AiProvider
import com.drdisagree.teledrive.resources.Res
import com.drdisagree.teledrive.resources.ai_act_back_up
import com.drdisagree.teledrive.resources.ai_act_browse
import com.drdisagree.teledrive.resources.ai_act_check_app
import com.drdisagree.teledrive.resources.ai_act_check_storage
import com.drdisagree.teledrive.resources.ai_act_cloud_copy
import com.drdisagree.teledrive.resources.ai_act_copy
import com.drdisagree.teledrive.resources.ai_act_create_drive
import com.drdisagree.teledrive.resources.ai_act_create_folder
import com.drdisagree.teledrive.resources.ai_act_delete_forever
import com.drdisagree.teledrive.resources.ai_act_download
import com.drdisagree.teledrive.resources.ai_act_empty_trash
import com.drdisagree.teledrive.resources.ai_act_free_space
import com.drdisagree.teledrive.resources.ai_act_mark
import com.drdisagree.teledrive.resources.ai_act_move
import com.drdisagree.teledrive.resources.ai_act_open
import com.drdisagree.teledrive.resources.ai_act_organize
import com.drdisagree.teledrive.resources.ai_act_playlist
import com.drdisagree.teledrive.resources.ai_act_read_text
import com.drdisagree.teledrive.resources.ai_act_remember_text
import com.drdisagree.teledrive.resources.ai_act_rename
import com.drdisagree.teledrive.resources.ai_act_restore
import com.drdisagree.teledrive.resources.ai_act_restore_version
import com.drdisagree.teledrive.resources.ai_act_search
import com.drdisagree.teledrive.resources.ai_act_settings
import com.drdisagree.teledrive.resources.ai_act_share_link
import com.drdisagree.teledrive.resources.ai_act_switch_drive
import com.drdisagree.teledrive.resources.ai_act_tag
import com.drdisagree.teledrive.resources.ai_act_transfers
import com.drdisagree.teledrive.resources.ai_act_trash
import com.drdisagree.teledrive.resources.ai_act_undo
import com.drdisagree.teledrive.resources.ai_act_unshare
import com.drdisagree.teledrive.resources.ai_act_view_photos
import com.drdisagree.teledrive.resources.ai_act_write_note
import com.drdisagree.teledrive.resources.ai_error_address
import com.drdisagree.teledrive.resources.ai_error_credit
import com.drdisagree.teledrive.resources.ai_error_key
import com.drdisagree.teledrive.resources.ai_error_long
import com.drdisagree.teledrive.resources.ai_error_model
import com.drdisagree.teledrive.resources.ai_error_network
import com.drdisagree.teledrive.resources.ai_error_other
import com.drdisagree.teledrive.resources.ai_error_rate
import com.drdisagree.teledrive.resources.ai_error_refused
import com.drdisagree.teledrive.resources.ai_provider_claude
import com.drdisagree.teledrive.resources.ai_provider_custom
import com.drdisagree.teledrive.resources.ai_provider_gemini
import com.drdisagree.teledrive.resources.ai_provider_openai
import com.drdisagree.teledrive.resources.ai_provider_openrouter
import com.drdisagree.teledrive.resources.ai_setup_needed
import org.jetbrains.compose.resources.StringResource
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
        AiActionKind.OPEN -> Res.string.ai_act_open
        AiActionKind.UNDO -> Res.string.ai_act_undo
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
