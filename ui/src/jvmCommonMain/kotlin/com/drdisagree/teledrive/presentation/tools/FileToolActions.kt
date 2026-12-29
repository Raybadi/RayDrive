package com.drdisagree.teledrive.presentation.tools

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Label
import androidx.compose.material.icons.automirrored.filled.PlaylistAdd
import androidx.compose.material.icons.filled.DriveFileRenameOutline
import androidx.compose.material.icons.filled.Link
import androidx.compose.runtime.Composable
import com.drdisagree.teledrive.presentation.components.MenuAction
import com.drdisagree.teledrive.resources.Res
import com.drdisagree.teledrive.resources.share_link
import com.drdisagree.teledrive.resources.tags_title
import com.drdisagree.teledrive.resources.tool_add_playlist
import com.drdisagree.teledrive.resources.tool_rename_many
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
