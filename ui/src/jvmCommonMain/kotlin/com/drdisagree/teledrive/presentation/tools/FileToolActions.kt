package com.drdisagree.teledrive.presentation.tools

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Comment
import androidx.compose.material.icons.automirrored.filled.DriveFileMove
import androidx.compose.material.icons.automirrored.filled.Label
import androidx.compose.material.icons.automirrored.filled.PlaylistAdd
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.BorderColor
import androidx.compose.material.icons.filled.BrandingWatermark
import androidx.compose.material.icons.filled.Cast
import androidx.compose.material.icons.filled.ContentCut
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.Draw
import androidx.compose.material.icons.filled.DriveFileRenameOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FolderZip
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.Handyman
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.NotificationAdd
import androidx.compose.material.icons.filled.Password
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Slideshow
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import com.drdisagree.teledrive.core.ai.Transcriber
import com.drdisagree.teledrive.core.files.MimeTypes
import com.drdisagree.teledrive.core.media.VideoCutter
import com.drdisagree.teledrive.domain.model.DriveFile
import com.drdisagree.teledrive.domain.model.FileCategory
import com.drdisagree.teledrive.presentation.components.MenuAction
import com.drdisagree.teledrive.presentation.navigation.Route
import com.drdisagree.teledrive.presentation.photoedit.MAX_COLLAGE
import com.drdisagree.teledrive.presentation.platform.LocalTvCaster
import com.drdisagree.teledrive.resources.Res
import com.drdisagree.teledrive.resources.ai_open
import com.drdisagree.teledrive.resources.album_menu
import com.drdisagree.teledrive.resources.collage_title
import com.drdisagree.teledrive.resources.comments_title
import com.drdisagree.teledrive.resources.copy_drive_title
import com.drdisagree.teledrive.resources.cut_sound_title
import com.drdisagree.teledrive.resources.cut_title
import com.drdisagree.teledrive.resources.edit_photo
import com.drdisagree.teledrive.resources.mark_title
import com.drdisagree.teledrive.resources.pdf_arrange
import com.drdisagree.teledrive.resources.pdf_from_photos
import com.drdisagree.teledrive.resources.pdf_merge
import com.drdisagree.teledrive.resources.pdf_password_menu
import com.drdisagree.teledrive.resources.recording_prompt
import com.drdisagree.teledrive.resources.recording_summary
import com.drdisagree.teledrive.resources.reminder_set
import com.drdisagree.teledrive.resources.share_link
import com.drdisagree.teledrive.resources.sign_title
import com.drdisagree.teledrive.resources.slideshow_title
import com.drdisagree.teledrive.resources.tags_title
import com.drdisagree.teledrive.resources.temporary_title
import com.drdisagree.teledrive.resources.tool_add_playlist
import com.drdisagree.teledrive.resources.tool_more
import com.drdisagree.teledrive.resources.tool_rename_many
import com.drdisagree.teledrive.resources.tv_show
import com.drdisagree.teledrive.resources.unpack_title
import com.drdisagree.teledrive.resources.watermark_title
import com.drdisagree.teledrive.resources.wifi_send
import org.jetbrains.compose.resources.stringResource

/** Menu entries for the selected files; [onUsed] clears the selection. */
@Composable
fun fileToolActions(fileIds: Collection<String>, playable: Boolean = true, onUsed: () -> Unit): List<MenuAction> {
    val tools = LocalFileTools.current
    fun open(request: FileToolRequest) {
        tools.open(request)
        onUsed()
    }
    val ids = fileIds.toList()
    return buildList {
        add(
            MenuAction(stringResource(Res.string.tags_title), Icons.AutoMirrored.Filled.Label) {
                open(FileToolRequest.EditTags(ids))
            }
        )
        if (ids.size > 1) add(
            MenuAction(stringResource(Res.string.tool_rename_many), Icons.Filled.DriveFileRenameOutline) {
                open(FileToolRequest.RenameMany(ids))
            }
        )
        if (playable) add(
            MenuAction(stringResource(Res.string.tool_add_playlist), Icons.AutoMirrored.Filled.PlaylistAdd) {
                open(FileToolRequest.AddToPlaylist(ids))
            }
        )
        if (ids.size == 1) add(
            MenuAction(stringResource(Res.string.share_link), Icons.Filled.Link) {
                open(FileToolRequest.ShareLink(ids.single()))
            }
        )
    }
}

/** The [specialActions] as one menu entry; null when there are none for these files. */
@Composable
fun toolsMenu(fileIds: Collection<String>, onUsed: () -> Unit): MenuAction? =
    specialActions(fileIds.toList(), onUsed).takeIf { it.isNotEmpty() }
        ?.let { MenuAction(stringResource(Res.string.tool_more), Icons.Filled.Handyman, children = it) }

/** What only makes sense for some kinds of file: photos, PDFs, or a single file. */
@Composable
internal fun specialActions(ids: List<String>, onUsed: () -> Unit): List<MenuAction> {
    val tools = LocalFileTools.current
    val files by produceState(emptyList<DriveFile>(), ids) { value = tools.filesOf(ids) }
    if (files.isEmpty()) return emptyList()
    val pdfs = files.all { it.extension.equals("pdf", ignoreCase = true) }
    val photos = files.all { it.category == FileCategory.IMAGE && it.extension.lowercase() !in NOT_EDITABLE }
    val sole = files.singleOrNull()
    fun open(request: FileToolRequest) {
        tools.open(request)
        onUsed()
    }

    fun go(route: Route) {
        tools.go(route)
        onUsed()
    }
    return buildList {
        if (sole != null) {
            add(MenuAction(stringResource(Res.string.ai_open), Icons.Filled.AutoAwesome) { go(Route.Assistant(fileId = sole.id)) })
        }
        if (sole != null && sole.category == FileCategory.AUDIO && Transcriber.canRead(sole)) {
            val ask = stringResource(Res.string.recording_prompt)
            add(MenuAction(stringResource(Res.string.recording_summary), Icons.Filled.GraphicEq) { go(Route.Assistant(ask, sole.id)) })
        }
        if (sole != null && LocalTvCaster.current != null && sole.category in ON_TV) {
            add(MenuAction(stringResource(Res.string.tv_show), Icons.Filled.Cast) { open(FileToolRequest.ShowOnTv(sole.id)) })
        }
        if (sole != null && photos) {
            add(MenuAction(stringResource(Res.string.edit_photo), Icons.Filled.Edit) { go(Route.PhotoEditor(sole.id)) })
        }
        if (photos) {
            add(MenuAction(stringResource(Res.string.pdf_from_photos), Icons.Filled.PictureAsPdf) { open(FileToolRequest.PhotosToPdf(ids)) })
        }
        if (photos && ids.size in 2..MAX_COLLAGE) {
            add(MenuAction(stringResource(Res.string.collage_title), Icons.Filled.Dashboard) { open(FileToolRequest.Collage(ids)) })
        }
        if (photos) {
            add(MenuAction(stringResource(Res.string.slideshow_title), Icons.Filled.Slideshow) {
                go(Route.Slideshow(ids.take(MAX_SLIDES), ids.singleOrNull()))
            })
        }
        if (sole != null && VideoCutter.canCut(sole)) {
            add(MenuAction(stringResource(Res.string.cut_title), Icons.Filled.ContentCut) { open(FileToolRequest.CutVideo(sole.id, soundOnly = false)) })
            add(MenuAction(stringResource(Res.string.cut_sound_title), Icons.Filled.MusicNote) { open(FileToolRequest.CutVideo(sole.id, soundOnly = true)) })
        }
        if (pdfs && sole != null) {
            add(MenuAction(stringResource(Res.string.pdf_arrange), Icons.Filled.ContentCut) { open(FileToolRequest.ArrangePdf(sole.id)) })
            add(MenuAction(stringResource(Res.string.mark_title), Icons.Filled.BorderColor) { go(Route.MarkPdf(sole.id)) })
            add(MenuAction(stringResource(Res.string.sign_title), Icons.Filled.Draw) { go(Route.SignPdf(sole.id)) })
            add(MenuAction(stringResource(Res.string.pdf_password_menu), Icons.Filled.Password) { open(FileToolRequest.ProtectPdf(sole.id)) })
        }
        if (pdfs || photos) {
            add(MenuAction(stringResource(Res.string.watermark_title), Icons.Filled.BrandingWatermark) { open(FileToolRequest.Watermark(ids, photos)) })
        }
        if (sole != null && MimeTypes.isArchive(sole.mimeType)) {
            add(MenuAction(stringResource(Res.string.unpack_title), Icons.Filled.FolderZip) { open(FileToolRequest.Unpack(sole.id)) })
        }
        if (pdfs && sole == null) {
            add(MenuAction(stringResource(Res.string.pdf_merge), Icons.Filled.PictureAsPdf) { open(FileToolRequest.MergePdfs(ids)) })
        }
        if (sole != null && tools.shared) {
            add(MenuAction(stringResource(Res.string.comments_title), Icons.AutoMirrored.Filled.Comment) { open(FileToolRequest.Comments(sole.id)) })
        }
        add(MenuAction(stringResource(Res.string.wifi_send), Icons.Filled.Wifi) { open(FileToolRequest.WifiShare(ids, files.first().folderId)) })
        add(MenuAction(stringResource(Res.string.temporary_title), Icons.Filled.Timer) { open(FileToolRequest.MakeTemporary(ids)) })
        add(MenuAction(stringResource(Res.string.album_menu), Icons.Filled.Group) { open(FileToolRequest.ShareAlbum(ids)) })
        add(MenuAction(stringResource(Res.string.copy_drive_title), Icons.AutoMirrored.Filled.DriveFileMove) { open(FileToolRequest.CopyToDrive(ids)) })
        if (sole != null) {
            add(MenuAction(stringResource(Res.string.reminder_set), Icons.Filled.NotificationAdd) { open(FileToolRequest.Remind(sole.id)) })
        }
    }
}

private val ON_TV = setOf(FileCategory.IMAGE, FileCategory.VIDEO, FileCategory.AUDIO)
private const val MAX_SLIDES = 500
private val NOT_EDITABLE = setOf("svg", "gif")
