package com.drdisagree.teledrive.presentation.tools

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.drdisagree.teledrive.domain.model.Reminder
import com.drdisagree.teledrive.domain.model.ReminderRepeat
import com.drdisagree.teledrive.presentation.applock.ChangePinDialog
import com.drdisagree.teledrive.presentation.applock.LockFolderDialog
import com.drdisagree.teledrive.presentation.applock.UnlockFolderDialog
import com.drdisagree.teledrive.presentation.automation.ReminderDialog
import com.drdisagree.teledrive.presentation.settings.RestoreAppDataDialog
import org.koin.compose.viewmodel.koinViewModel

/** Draws whichever tool dialog was asked for, above the screen that asked. */
@Composable
fun FileToolsHost(content: @Composable () -> Unit) {
    val viewModel = koinViewModel<FileToolsViewModel>()
    val state = remember { FileToolsState(viewModel::filesOf) }
    val tags by viewModel.allTags.collectAsStateWithLifecycle()
    val colors = remember(tags) { tags.associate { it.name.lowercase() to it.color } }
    val copy = rememberTextCopier()
    val readOnly by viewModel.readOnly.collectAsStateWithLifecycle()
    LaunchedEffect(readOnly) { state.readOnly = readOnly }
    val shared by viewModel.shared.collectAsStateWithLifecycle()
    LaunchedEffect(shared) { state.shared = shared }

    CompositionLocalProvider(LocalFileTools provides state, LocalTagColors provides colors) {
        content()
        when (val request = state.request) {
            null -> Unit
            is FileToolRequest.EditTags -> TagsDialog(request.fileIds, viewModel, state::close)
            is FileToolRequest.RenameMany -> RenameManyDialog(request.fileIds, viewModel, state::close)
            is FileToolRequest.AddToPlaylist -> AddToPlaylistDialog(request.fileIds, viewModel, state::close)
            is FileToolRequest.ShareLink -> ShareLinkDialog(request.fileId, viewModel, copy, state::close)
            is FileToolRequest.MergePdfs -> MakePdfDialog(request.fileIds, photos = false, viewModel, state::close)
            is FileToolRequest.PhotosToPdf -> MakePdfDialog(request.fileIds, photos = true, viewModel, state::close)
            is FileToolRequest.ArrangePdf -> ArrangePdfDialog(request.fileId, viewModel, state::close)
            is FileToolRequest.Remind -> ReminderDialog(
                Reminder("", request.fileId, "", "", 0, daysBefore = 7, ReminderRepeat.NEVER), koinViewModel(), state::close
            )

            is FileToolRequest.FromLink -> FromLinkDialog(request.folderId, state::close)
            is FileToolRequest.TidyScan -> TidyScanDialog(request.scan, request.folderId, state::go, state::close)
            is FileToolRequest.ShowOnTv -> ShowOnTvDialog(request.fileId, viewModel, state::close)
            is FileToolRequest.ShareAlbum -> ShareAlbumDialog(request.fileIds, request.name, state::close)
            is FileToolRequest.CopyToDrive -> CopyToDriveDialog(request.fileIds, state::close)
            is FileToolRequest.MakeTemporary -> TemporaryDialog(request.fileIds, state::close)
            is FileToolRequest.LockFolder -> LockFolderDialog(request.folderId, state::close)
            is FileToolRequest.UnlockFolder -> UnlockFolderDialog(request.folderId, state::close)
            FileToolRequest.ChangeFolderPin -> ChangePinDialog(state::close)
            is FileToolRequest.ProtectPdf -> ProtectPdfDialog(request.fileId, state::close)
            is FileToolRequest.Watermark -> WatermarkDialog(request.fileIds, request.photos, state::close)
            is FileToolRequest.CutVideo -> CutVideoDialog(request.fileId, request.soundOnly, state::close)
            is FileToolRequest.Collage -> CollageDialog(request.fileIds, state::close)
            is FileToolRequest.Comments -> CommentsDialog(request.fileId, state::close)
            is FileToolRequest.Unpack -> UnpackDialog(request.fileId, state::close)
            is FileToolRequest.WifiShare -> WifiShareDialog(request.fileIds, request.folderId, state::close)
            is FileToolRequest.Record -> RecorderDialog(request.folderId, state::go, state::close)
            FileToolRequest.RestoreAppData -> RestoreAppDataDialog(onDismiss = state::close)
            FileToolRequest.PickSleepTimer -> SleepTimerDialog(viewModel.sleepTimer, state::close)
        }
    }
}
