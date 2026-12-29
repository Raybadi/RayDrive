package com.drdisagree.teledrive.presentation.scaffold

import androidx.compose.material.icons.filled.Search
import com.drdisagree.teledrive.core.ai.AiDestination
import com.drdisagree.teledrive.domain.repository.FileRepository
import com.drdisagree.teledrive.presentation.navigation.Route
import com.drdisagree.teledrive.presentation.preview.PreviewSequence

/** Where the assistant asked to go, turned into this app's screens. */
internal suspend fun AiDestination.route(files: FileRepository): Route = when (this) {
    AiDestination.Rules -> Route.Rules
    AiDestination.Reminders -> Route.Reminders
    AiDestination.PhotoMap -> Route.PhotoMap
    AiDestination.BackupCheck -> Route.BackupCheck
    AiDestination.PhotoCleanup -> Route.PhotoCleanup
    AiDestination.MonthlyReport -> Route.MonthlyReport
    AiDestination.Home -> Route.Home
    AiDestination.Gallery -> Route.Gallery
    AiDestination.Transfers -> Route.Transfers
    AiDestination.Trash -> Route.Trash
    AiDestination.Settings -> Route.Settings
    AiDestination.StorageAnalysis -> Route.StorageAnalysis
    AiDestination.Drives -> Route.Channels
    AiDestination.Playlists -> Route.Playlists
    is AiDestination.Folder -> Route.Files(folderId)
    is AiDestination.File -> PreviewSequence(
        folderId = files.getFile(fileId)?.folderId,
        filterByFolder = true
    ).routeFor(fileId)

    is AiDestination.Search -> Route.Search(text = text)
}
