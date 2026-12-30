package com.drdisagree.teledrive.core.ai.tools

import com.drdisagree.teledrive.core.settings.SettingsChanges
import com.drdisagree.teledrive.core.ai.AiAction
import com.drdisagree.teledrive.core.ai.AiActionKind
import com.drdisagree.teledrive.core.ai.AiDestination
import com.drdisagree.teledrive.core.ai.AiRisk
import com.drdisagree.teledrive.core.cloud.CloudDrives
import com.drdisagree.teledrive.core.cloud.CloudClients
import com.drdisagree.teledrive.core.cloud.CloudException
import com.drdisagree.teledrive.core.common.AppResult
import com.drdisagree.teledrive.domain.model.BackupTrigger
import com.drdisagree.teledrive.domain.model.CloudProvider
import com.drdisagree.teledrive.domain.model.PortableSettings
import com.drdisagree.teledrive.domain.model.TransferSection
import com.drdisagree.teledrive.domain.repository.BackupRepository
import com.drdisagree.teledrive.domain.repository.ChannelRepository
import com.drdisagree.teledrive.domain.repository.FileRepository
import com.drdisagree.teledrive.domain.repository.SettingsRepository
import com.drdisagree.teledrive.domain.repository.SyncRepository
import com.drdisagree.teledrive.domain.repository.TransferRepository
import kotlinx.coroutines.flow.first
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put

/** Backups, transfers, drives, connected clouds, settings and moving around the app. */
class AppControlTools(
    private val files: FileRepository,
    private val transfers: TransferRepository,
    private val backups: BackupRepository,
    private val channels: ChannelRepository,
    private val sync: SyncRepository,
    private val settings: SettingsRepository,
    private val settingsChanges: SettingsChanges,
    private val clouds: CloudDrives,
    private val cloudClients: CloudClients,
    private val select: FileSelector
) {

    private val ids get() = select.ids

    fun all(): List<AppTool> = listOf(
        appStatus(), backup(), controlTransfers(), download(), freeSpace(), listDrives(), switchDrive(),
        createDrive(), getSettings(), changeSettings(), listCloud(), copyFromCloud(), shareLink(), unshare(), open()
    )

    private fun AppResult<*>.orFail() {
        if (this is AppResult.Failure) throw ToolException("It did not work: $error")
    }

    private fun appStatus() = tool(
        "app_status", "The current drive, backup and transfer state, and connected cloud accounts."
    ) {
        Prepared(AiAction(AiActionKind.CHECK_APP)) {
            val drive = channels.observeChannels().first().firstOrNull { it.isActive }
            val session = backups.observeActiveSession().first()
            val prefs = settings.preferences.first()
            val counts = TransferSection.entries.associateWith { transfers.observeSectionCount(it, drive?.chatId).first() }
            val failed = transfers.observeSection(TransferSection.FAILED, FAILED_SHOWN, drive?.chatId).first()
            val accounts = CloudProvider.entries.mapNotNull { clouds.observeAccount(it).first() }
            ToolOutput(buildJsonObject {
                put("drive", drive?.displayName)
                put("files", drive?.remoteFileCount)
                put("stored_mb", drive?.let { FileSelector.megabytes(it.storedBytes) })
                put("last_backup", backups.observeLastBackupAt(drive?.chatId).first()?.let(FileSelector::day))
                put("automatic_backup", prefs.autoBackupEnabled)
                put("running_backup", session?.let { "${it.status.name.lowercase()} ${it.completedFiles}/${it.totalFiles}" })
                counts.forEach { (section, count) -> put("transfers_${section.name.lowercase()}", count) }
                put("failures", buildJsonArray {
                    failed.forEach { task ->
                        add(buildJsonObject {
                            put("name", task.displayName)
                            put("error", task.errorMessage)
                        })
                    }
                })
                put("clouds", buildJsonArray {
                    accounts.forEach { account ->
                        add(buildJsonObject {
                            put("provider", account.provider.name.lowercase())
                            put("sign_in_expired", account.signInExpired)
                            put("second_backup", account.provider.name in prefs.cloudMirrorProviders)
                        })
                    }
                })
            }.toString())
        }
    }

    private fun backup() = tool(
        "control_backup", "Start, pause, resume or cancel a backup, or fetch what other devices changed.",
        { choice("action", "What to do", listOf("start", "pause", "resume", "cancel", "refresh"), need = true) }
    ) { args ->
        val action = args.need("action")
        Prepared(AiAction(AiActionKind.BACK_UP, target = action), if (action == "refresh") AiRisk.NONE else AiRisk.CHANGE) {
            if (action == "refresh") {
                sync.incrementalSync().orFail()
                return@Prepared ToolOutput("Up to date.")
            }
            if (action == "start") {
                val pending = transfers.enqueuePendingUploads()
                val started = backups.startBackup(BackupTrigger.MANUAL)
                started.orFail()
                val queued = pending.getOrNull()?.queued ?: 0
                return@Prepared ToolOutput(
                    if (started.getOrNull() == null && queued == 0) "Nothing new to back up." else "Backup started."
                )
            }
            val session = backups.observeActiveSession().first() ?: throw ToolException("No backup is running.")
            when (action) {
                "pause" -> backups.pauseBackup(session.id)
                "resume" -> backups.resumeBackup(session.id)
                "cancel" -> backups.cancelBackup(session.id)
                else -> throw ToolException("Unknown action.")
            }
            ToolOutput("Done.")
        }
    }

    private fun controlTransfers() = tool(
        "control_transfers", "Act on every upload and download of this drive at once.",
        {
            choice(
                "action", "What to do",
                listOf("pause_all", "resume_all", "retry_failed", "clear_finished", "cancel_all"), need = true
            )
        }
    ) { args ->
        val action = args.need("action")
        Prepared(
            AiAction(AiActionKind.TRANSFERS, target = action),
            if (action == "cancel_all") AiRisk.CONFIRM else AiRisk.CHANGE
        ) {
            val chatId = settings.preferences.first().storageChatId
            when (action) {
                "pause_all" -> transfers.pauseAll(chatId)
                "resume_all" -> transfers.resumeAll(chatId)
                "retry_failed" -> transfers.retryFailed(chatId)
                "clear_finished" -> transfers.clearFinished(chatId)
                "cancel_all" -> transfers.cancelAll(chatId)
                else -> throw ToolException("Unknown action.")
            }
            ToolOutput("Done.")
        }
    }

    private fun download() = tool(
        "download_files", "Download files from the drive to this device.", { selection() }
    ) { args ->
        val chosen = select.chosen(args).filter { it.hasRemoteCopy && !it.hasLocalCopy }
        if (chosen.isEmpty()) throw ToolException("They are already on this device.")
        Prepared(
            AiAction(AiActionKind.DOWNLOAD, chosen.size, chosen.take(SAMPLE).map { it.name }), AiRisk.CHANGE
        ) {
            chosen.forEach { transfers.enqueueDownload(it.id) }
            ToolOutput("Queued ${chosen.size} downloads.", undo = { transfers.cancelForFiles(chosen.map { it.id }) })
        }
    }

    private fun freeSpace() = tool(
        "free_up_device_space",
        "Remove the copies on this device of files that are safely in Telegram. The files stay in the drive."
    ) {
        val bytes = files.observeReclaimableBytes().first()
        if (bytes == 0L) throw ToolException("Nothing on this device can be freed.")
        Prepared(
            AiAction(AiActionKind.FREE_SPACE, target = "${FileSelector.megabytes(bytes)} MB"), AiRisk.CONFIRM
        ) {
            val result = files.freeUpSpace()
            result.orFail()
            val cleanup = result.getOrNull()!!
            if (cleanup.consentRequest != null) {
                throw ToolException("Android needs the user's own confirmation: Settings > Storage > Free up space.")
            }
            ToolOutput("Removed ${cleanup.deletedCount} copies.")
        }
    }

    private fun listDrives() = tool("list_drives", "The user's drives. Each is a private Telegram channel.") {
        Prepared(AiAction(AiActionKind.CHECK_APP)) {
            ToolOutput(buildJsonArray {
                channels.observeChannels().first().forEach { drive ->
                    add(buildJsonObject {
                        put("name", drive.displayName)
                        put("active", drive.isActive)
                        put("files", drive.remoteFileCount)
                        put("mb", FileSelector.megabytes(drive.storedBytes))
                    })
                }
            }.toString())
        }
    }

    private fun switchDrive() = tool(
        "switch_drive", "Open another drive. Ids from the previous drive stop working.",
        { text("name", "Drive name from list_drives", need = true) }
    ) { args ->
        val drive = channels.observeChannels().first()
            .firstOrNull { it.displayName.equals(args.need("name"), ignoreCase = true) }
            ?: throw ToolException("No such drive.")
        Prepared(AiAction(AiActionKind.SWITCH_DRIVE, names = listOf(drive.displayName)), AiRisk.CONFIRM) {
            channels.switchTo(drive.chatId).orFail()
            ids.clear()
            ToolOutput("Now in ${drive.displayName}.")
        }
    }

    private fun createDrive() = tool(
        "create_drive", "Create another drive, which makes a new private Telegram channel.",
        { text("name", "Name", need = true) }
    ) { args ->
        val name = args.need("name")
        Prepared(AiAction(AiActionKind.CREATE_DRIVE, names = listOf(name)), AiRisk.CONFIRM) {
            channels.create(name).orFail()
            ToolOutput("Created.")
        }
    }

    private suspend fun settingsJson(): JsonObject =
        Json.parseToJsonElement(PortableSettings.of(settings.preferences.first()).encode()).jsonObject

    private fun getSettings() = tool(
        "get_settings",
        "Settings that can be changed here with their current values. Security, encryption, accounts and backup folders are not included."
    ) {
        Prepared(AiAction(AiActionKind.CHECK_APP)) {
            ToolOutput(JsonObject(settingsJson() - OWN_FIELDS).toString())
        }
    }

    private fun changeSettings() = tool(
        "change_settings",
        "Change settings by the names from get_settings. Enum values are upper case: theme SYSTEM, LIGHT, DARK; " +
                "startPage HOME, FILES, GALLERY; viewMode GRID, LIST; language is a code such as id or en; uploadLimitKb and downloadLimitKb are kilobytes per second with 0 for " +
                "no limit; freeHoursStart and freeHoursEnd are hours in which the limits rest.",
        { child("changes", "Setting names with their new values", need = true, fill = {}) }
    ) { args ->
        val changes = args.raw("changes")?.filterKeys { it !in OWN_FIELDS }.orEmpty()
        val current = settingsJson()
        val known = PortableSettings.serializer().descriptor.let { type ->
            (0 until type.elementsCount).map(type::getElementName).toSet()
        }
        val unknown = changes.keys - known
        if (changes.isEmpty() || unknown.isNotEmpty()) throw ToolException("Unknown settings: $unknown. Call get_settings.")
        val wanted = PortableSettings.decode(JsonObject(current + changes).toString())
            ?: throw ToolException("Wrong kind of value.")
        val before = PortableSettings.of(settings.preferences.first())
        val after = PortableSettings.of(wanted.applyTo(settings.preferences.first()))
        if (after == before) throw ToolException("Nothing would change; check the values.")
        // A shorter trash period deletes files sooner.
        val risk = if ("trashAutoClearDays" in changes) AiRisk.CONFIRM else AiRisk.CHANGE
        Prepared(
            AiAction(AiActionKind.SETTINGS, names = changes.map { (key, value) -> "$key: ${value.toString().trim('"')}" }), risk
        ) {
            settingsChanges.update(wanted::applyTo)
            ToolOutput("Changed.", undo = {
                settingsChanges.update { prefs ->
                    val reset = Json.parseToJsonElement(before.encode()).jsonObject.filterKeys { it in changes }
                    val now = Json.parseToJsonElement(PortableSettings.of(prefs).encode()).jsonObject
                    PortableSettings.decode(JsonObject(now + reset).toString())?.applyTo(prefs) ?: prefs
                }
            })
        }
    }

    private fun provider(args: ToolArgs, key: String = "provider"): CloudProvider =
        CloudProvider.entries.firstOrNull { it.name.equals(args.need(key), ignoreCase = true) }
            ?: throw ToolException("Unknown provider.")

    private suspend fun connected(provider: CloudProvider): CloudProvider {
        val account = clouds.observeAccount(provider).first()
        if (account == null || account.signInExpired) {
            throw ToolException("Not signed in there. The user can connect it in Settings > Google Drive and OneDrive.")
        }
        return provider
    }

    private inline fun <T> cloud(block: () -> T): T = try {
        block()
    } catch (e: CloudException) {
        throw ToolException("The cloud service refused: ${e.reason}")
    }

    private fun listCloud() = tool(
        "list_cloud_folder", "List a folder in the user's Google Drive or OneDrive.",
        {
            choice("provider", "Which service", PROVIDERS, need = true)
            text("folder_id", "Id from an earlier listing; leave out for the top")
        }
    ) { args ->
        val provider = connected(provider(args))
        val folder = args.text("folder_id")?.let(ids::cloudEntry)
        Prepared(AiAction(AiActionKind.BROWSE, target = provider.name)) {
            val page = cloud { cloudClients[provider].list(folder?.second?.id) }
            ToolOutput(buildJsonObject {
                put("more", page.nextPage != null)
                put("entries", JsonArray(page.entries.map { entry ->
                    buildJsonObject {
                        put("id", ids.cloudEntry(provider, entry))
                        put("name", entry.name)
                        put("folder", entry.isFolder)
                        entry.sizeBytes?.let { put("mb", FileSelector.megabytes(it)) }
                    }
                }))
            }.toString())
        }
    }

    private fun copyFromCloud() = tool(
        "copy_from_cloud",
        "Copy files or folders from Google Drive or OneDrive: into this drive, or straight to the other service.",
        {
            texts("entry_ids", "Ids from list_cloud_folder, all from the same service", need = true)
            choice("to", "Where to", listOf("this_drive") + PROVIDERS, need = true)
            text("to_folder_id", "Folder in this drive; default the top")
        }
    ) { args ->
        val picked = args.texts("entry_ids").map(ids::cloudEntry)
        val from = picked.map { it.first }.distinct().singleOrNull() ?: throw ToolException("Pick from one service.")
        val entries = picked.map { it.second }
        val to = args.need("to")
        val other = CloudProvider.entries.firstOrNull { it.name.equals(to, ignoreCase = true) }?.let { connected(it) }
        if (other == from) throw ToolException("They are already there.")
        val folderId = args.text("to_folder_id")?.let(ids::folderId)
        Prepared(
            AiAction(AiActionKind.CLOUD_COPY, entries.size, entries.take(SAMPLE).map { it.name }, other?.name ?: select.pathOf(folderId)),
            AiRisk.CONFIRM
        ) {
            val count = cloud {
                if (other != null) clouds.transfer(from, entries, other, null) else clouds.import(from, entries, folderId)
            }
            ToolOutput("Queued $count files; they copy in the background.")
        }
    }

    private fun shareLink() = tool(
        "create_share_link",
        "Make a public link to one file through the user's Google Drive or OneDrive. Anyone with the link can open the file.",
        {
            text("file_id", "File id", need = true)
            choice("provider", "Which service", PROVIDERS, need = true)
        }
    ) { args ->
        val file = files.getFile(ids.fileId(args.need("file_id")))?.takeIf { !it.isHidden }
            ?: throw ToolException("That file is gone.")
        if (file.isEncrypted) throw ToolException("Encrypted files are only shared by the user, from the file's own menu.")
        val provider = connected(provider(args))
        Prepared(AiAction(AiActionKind.SHARE_LINK, 1, listOf(file.name), provider.name), AiRisk.CONFIRM) {
            val url = cloud { clouds.shareLink(file.id, provider) }
            ToolOutput("Public link: $url", undo = { clouds.unshare(file.id, provider) })
        }
    }

    private fun unshare() = tool(
        "remove_share_link", "Take back the public link of a file.",
        {
            text("file_id", "File id", need = true)
            choice("provider", "Which service", PROVIDERS, need = true)
        }
    ) { args ->
        val file = files.getFile(ids.fileId(args.need("file_id"))) ?: throw ToolException("That file is gone.")
        val provider = provider(args)
        Prepared(AiAction(AiActionKind.UNSHARE, 1, listOf(file.name), provider.name), AiRisk.CHANGE) {
            cloud { clouds.unshare(file.id, provider) }
            ToolOutput("The link no longer works.")
        }
    }

    private fun open() = tool(
        "open_in_app", "Take the user to a screen, folder or file.",
        {
            choice("screen", "Where to", SCREENS, need = true)
            text("id", "File or folder id for file and folder")
            text("text", "What to search for, for search")
        }
    ) { args ->
        val destination = when (val screen = args.need("screen")) {
            "home" -> AiDestination.Home
            "gallery" -> AiDestination.Gallery
            "transfers" -> AiDestination.Transfers
            "trash" -> AiDestination.Trash
            "settings" -> AiDestination.Settings
            "storage_analysis" -> AiDestination.StorageAnalysis
            "drives" -> AiDestination.Drives
            "playlists" -> AiDestination.Playlists
            "rules" -> AiDestination.Rules
            "reminders" -> AiDestination.Reminders
            "photo_map" -> AiDestination.PhotoMap
            "backup_check" -> AiDestination.BackupCheck
            "activity" -> AiDestination.Activity
            "photo_cleanup" -> AiDestination.PhotoCleanup
            "assistant_tasks" -> AiDestination.Tasks
            "people" -> AiDestination.People
            "monthly_report" -> AiDestination.MonthlyReport
            "folder" -> AiDestination.Folder(ids.folderId(args.need("id")))
            "file" -> AiDestination.File(ids.fileId(args.need("id")))
            "search" -> AiDestination.Search(args.text("text").orEmpty())
            else -> throw ToolException("Unknown screen \"$screen\".")
        }
        Prepared(AiAction(AiActionKind.OPEN, target = args.need("screen"))) {
            ToolOutput("Opened.", open = destination)
        }
    }

    private companion object {
        const val SAMPLE = 5
        const val FAILED_SHOWN = 10
        val OWN_FIELDS = setOf("app", "version")
        val PROVIDERS = CloudProvider.entries.map { it.name.lowercase() }
        val SCREENS = listOf(
            "home", "gallery", "transfers", "trash", "settings", "storage_analysis", "drives", "playlists",
            "rules", "reminders", "photo_map", "backup_check", "photo_cleanup", "monthly_report", "activity",
            "assistant_tasks", "people",
            "folder", "file", "search"
        )
    }
}
