package com.drdisagree.teledrive.domain.model

import kotlinx.serialization.SerializationException
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * The settings that make sense on another device. Accounts, keys, the app lock, encryption, folders
 * and anything that deletes files stay out, so a shared file never unlocks or removes anything.
 */
@Serializable
data class PortableSettings(
    val app: String = APP,
    val version: Int = VERSION,
    val theme: String? = null,
    val language: String? = null,
    val launcherIcon: String? = null,
    val themeColor: String? = null,
    val themeStyle: String? = null,
    val pureBlack: Boolean? = null,
    val colorfulDesign: Boolean? = null,
    val entranceAnimations: Boolean? = null,
    val startPage: String? = null,
    val liquidGlass: Boolean? = null,
    val liquidGlassBatterySaver: Boolean? = null,
    val viewMode: String? = null,
    val gridSize: Int? = null,
    val galleryViewMode: String? = null,
    val galleryGridSize: Int? = null,
    val albumGridSize: Int? = null,
    val layoutDensity: String? = null,
    val showHiddenFiles: Boolean? = null,
    val showArchivedFiles: Boolean? = null,
    val showRecentFiles: Boolean? = null,
    val linkPreviews: Boolean? = null,
    val sortField: String? = null,
    val sortDirection: String? = null,
    val gallerySortField: String? = null,
    val gallerySortDirection: String? = null,
    val albumSortField: String? = null,
    val albumSortDirection: String? = null,
    val collectionSortField: String? = null,
    val collectionSortDirection: String? = null,
    val backgroundPlayback: Boolean? = null,
    val resumePlayback: Boolean? = null,
    val streamBeforeDownload: Boolean? = null,
    val preferredAudioLanguage: String? = null,
    val preferredSubtitleLanguage: String? = null,
    val backupNotifications: Boolean? = null,
    val failureNotifications: Boolean? = null,
    val autoBackupEnabled: Boolean? = null,
    val instantBackupEnabled: Boolean? = null,
    val startWithComputer: Boolean? = null,
    val backupWifiOnly: Boolean? = null,
    val backupChargingOnly: Boolean? = null,
    val backupIntervalHours: Int? = null,
    val backupMaxFileSizeMb: Int? = null,
    val keepFolderStructure: Boolean? = null,
    val autoDownloadLimitMb: Int? = null,
    val autoDownloadWifiOnly: Boolean? = null,
    val maxCacheSizeMb: Int? = null,
    val trashAutoClearDays: Int? = null,
    val transferConcurrency: Int? = null,
    val uploadLimitKb: Int? = null,
    val downloadLimitKb: Int? = null,
    val freeHoursEnabled: Boolean? = null,
    val freeHoursStart: Int? = null,
    val freeHoursEnd: Int? = null,
    val backupInFreeHours: Boolean? = null,
    val slideshowSeconds: Int? = null,
    val transferRetryCount: Int? = null,
    val allowMeteredTransfers: Boolean? = null,
    val updateCheckEnabled: Boolean? = null,
    val showMemories: Boolean? = null,
    val smartSearch: Boolean? = null
) {
    fun applyTo(prefs: UserPreferences): UserPreferences = prefs.copy(
        theme = parse(theme, prefs.theme),
        language = language?.let(AppLanguage::fromCode) ?: prefs.language,
        launcherIcon = parse(launcherIcon, prefs.launcherIcon),
        themeColor = themeColor?.let { name -> ThemeColor.entries.firstOrNull { it.name == name } } ?: prefs.themeColor,
        themeStyle = parse(themeStyle, prefs.themeStyle),
        pureBlack = pureBlack ?: prefs.pureBlack,
        colorfulDesign = colorfulDesign ?: prefs.colorfulDesign,
        entranceAnimations = entranceAnimations ?: prefs.entranceAnimations,
        startPage = parse(startPage, prefs.startPage),
        liquidGlass = liquidGlass ?: prefs.liquidGlass,
        liquidGlassBatterySaver = liquidGlassBatterySaver ?: prefs.liquidGlassBatterySaver,
        viewMode = parse(viewMode, prefs.viewMode),
        gridSize = gridSize?.coerceIn(2, 6) ?: prefs.gridSize,
        galleryViewMode = parse(galleryViewMode, prefs.galleryViewMode),
        galleryGridSize = galleryGridSize?.coerceIn(2, 6) ?: prefs.galleryGridSize,
        albumGridSize = albumGridSize?.coerceIn(2, 6) ?: prefs.albumGridSize,
        layoutDensity = parse(layoutDensity, prefs.layoutDensity),
        showHiddenFiles = showHiddenFiles ?: prefs.showHiddenFiles,
        showArchivedFiles = showArchivedFiles ?: prefs.showArchivedFiles,
        showRecentFiles = showRecentFiles ?: prefs.showRecentFiles,
        linkPreviews = linkPreviews ?: prefs.linkPreviews,
        sortField = parse(sortField, prefs.sortField),
        sortDirection = parse(sortDirection, prefs.sortDirection),
        gallerySortField = parse(gallerySortField, prefs.gallerySortField),
        gallerySortDirection = parse(gallerySortDirection, prefs.gallerySortDirection),
        albumSortField = parse(albumSortField, prefs.albumSortField),
        albumSortDirection = parse(albumSortDirection, prefs.albumSortDirection),
        collectionSortField = parse(collectionSortField, prefs.collectionSortField),
        collectionSortDirection = parse(collectionSortDirection, prefs.collectionSortDirection),
        backgroundPlayback = backgroundPlayback ?: prefs.backgroundPlayback,
        resumePlayback = resumePlayback ?: prefs.resumePlayback,
        streamBeforeDownload = streamBeforeDownload ?: prefs.streamBeforeDownload,
        preferredAudioLanguage = preferredAudioLanguage ?: prefs.preferredAudioLanguage,
        preferredSubtitleLanguage = preferredSubtitleLanguage ?: prefs.preferredSubtitleLanguage,
        backupNotifications = backupNotifications ?: prefs.backupNotifications,
        failureNotifications = failureNotifications ?: prefs.failureNotifications,
        autoBackupEnabled = autoBackupEnabled ?: prefs.autoBackupEnabled,
        instantBackupEnabled = instantBackupEnabled ?: prefs.instantBackupEnabled,
        startWithComputer = startWithComputer ?: prefs.startWithComputer,
        backupWifiOnly = backupWifiOnly ?: prefs.backupWifiOnly,
        backupChargingOnly = backupChargingOnly ?: prefs.backupChargingOnly,
        backupIntervalHours = backupIntervalHours?.coerceIn(0, 720) ?: prefs.backupIntervalHours,
        backupMaxFileSizeMb = backupMaxFileSizeMb?.coerceIn(0, 1048576) ?: prefs.backupMaxFileSizeMb,
        keepFolderStructure = keepFolderStructure ?: prefs.keepFolderStructure,
        autoDownloadLimitMb = autoDownloadLimitMb ?: prefs.autoDownloadLimitMb,
        autoDownloadWifiOnly = autoDownloadWifiOnly ?: prefs.autoDownloadWifiOnly,
        maxCacheSizeMb = maxCacheSizeMb?.coerceIn(1, 1048576) ?: prefs.maxCacheSizeMb,
        trashAutoClearDays = trashAutoClearDays?.coerceIn(0, 3650) ?: prefs.trashAutoClearDays,
        uploadLimitKb = uploadLimitKb?.coerceIn(0, 1048576) ?: prefs.uploadLimitKb,
        downloadLimitKb = downloadLimitKb?.coerceIn(0, 1048576) ?: prefs.downloadLimitKb,
        freeHoursEnabled = freeHoursEnabled ?: prefs.freeHoursEnabled,
        freeHoursStart = freeHoursStart?.coerceIn(0, 23) ?: prefs.freeHoursStart,
        freeHoursEnd = freeHoursEnd?.coerceIn(0, 23) ?: prefs.freeHoursEnd,
        backupInFreeHours = backupInFreeHours ?: prefs.backupInFreeHours,
        slideshowSeconds = slideshowSeconds?.coerceIn(2, 60) ?: prefs.slideshowSeconds,
        transferConcurrency = transferConcurrency?.coerceIn(1, 6) ?: prefs.transferConcurrency,
        transferRetryCount = transferRetryCount?.coerceIn(0, 10) ?: prefs.transferRetryCount,
        allowMeteredTransfers = allowMeteredTransfers ?: prefs.allowMeteredTransfers,
        updateCheckEnabled = updateCheckEnabled ?: prefs.updateCheckEnabled,
        showMemories = showMemories ?: prefs.showMemories,
        smartSearch = smartSearch ?: prefs.smartSearch
    )

    fun encode(): String = json.encodeToString(serializer(), this)

    companion object {
        const val APP = "RayDrive"
        const val VERSION = 1

        private val json = Json {
            prettyPrint = true
            encodeDefaults = true
            explicitNulls = false
            ignoreUnknownKeys = true
        }

        fun of(prefs: UserPreferences) = PortableSettings(
            theme = prefs.theme.name,
            language = prefs.language.code,
            launcherIcon = prefs.launcherIcon.name,
            themeColor = prefs.themeColor?.name,
            themeStyle = prefs.themeStyle.name,
            pureBlack = prefs.pureBlack,
            colorfulDesign = prefs.colorfulDesign,
            entranceAnimations = prefs.entranceAnimations,
            startPage = prefs.startPage.name,
            liquidGlass = prefs.liquidGlass,
            liquidGlassBatterySaver = prefs.liquidGlassBatterySaver,
            viewMode = prefs.viewMode.name,
            gridSize = prefs.gridSize,
            galleryViewMode = prefs.galleryViewMode.name,
            galleryGridSize = prefs.galleryGridSize,
            albumGridSize = prefs.albumGridSize,
            layoutDensity = prefs.layoutDensity.name,
            showHiddenFiles = prefs.showHiddenFiles,
            showArchivedFiles = prefs.showArchivedFiles,
            showRecentFiles = prefs.showRecentFiles,
            linkPreviews = prefs.linkPreviews,
            sortField = prefs.sortField.name,
            sortDirection = prefs.sortDirection.name,
            gallerySortField = prefs.gallerySortField.name,
            gallerySortDirection = prefs.gallerySortDirection.name,
            albumSortField = prefs.albumSortField.name,
            albumSortDirection = prefs.albumSortDirection.name,
            collectionSortField = prefs.collectionSortField.name,
            collectionSortDirection = prefs.collectionSortDirection.name,
            backgroundPlayback = prefs.backgroundPlayback,
            resumePlayback = prefs.resumePlayback,
            streamBeforeDownload = prefs.streamBeforeDownload,
            preferredAudioLanguage = prefs.preferredAudioLanguage,
            preferredSubtitleLanguage = prefs.preferredSubtitleLanguage,
            backupNotifications = prefs.backupNotifications,
            failureNotifications = prefs.failureNotifications,
            autoBackupEnabled = prefs.autoBackupEnabled,
            instantBackupEnabled = prefs.instantBackupEnabled,
            startWithComputer = prefs.startWithComputer,
            backupWifiOnly = prefs.backupWifiOnly,
            backupChargingOnly = prefs.backupChargingOnly,
            backupIntervalHours = prefs.backupIntervalHours,
            backupMaxFileSizeMb = prefs.backupMaxFileSizeMb,
            keepFolderStructure = prefs.keepFolderStructure,
            autoDownloadLimitMb = prefs.autoDownloadLimitMb,
            autoDownloadWifiOnly = prefs.autoDownloadWifiOnly,
            maxCacheSizeMb = prefs.maxCacheSizeMb,
            trashAutoClearDays = prefs.trashAutoClearDays,
            transferConcurrency = prefs.transferConcurrency,
            uploadLimitKb = prefs.uploadLimitKb,
            downloadLimitKb = prefs.downloadLimitKb,
            freeHoursEnabled = prefs.freeHoursEnabled,
            freeHoursStart = prefs.freeHoursStart,
            freeHoursEnd = prefs.freeHoursEnd,
            backupInFreeHours = prefs.backupInFreeHours,
            slideshowSeconds = prefs.slideshowSeconds,
            transferRetryCount = prefs.transferRetryCount,
            allowMeteredTransfers = prefs.allowMeteredTransfers,
            updateCheckEnabled = prefs.updateCheckEnabled,
            showMemories = prefs.showMemories,
            smartSearch = prefs.smartSearch
        )

        /** Null when the text is not a settings file of this app. */
        fun decode(text: String): PortableSettings? = try {
            json.decodeFromString(serializer(), text)
                .takeIf { it.app == APP && text.contains("\"app\"") }
        } catch (_: SerializationException) {
            null
        } catch (_: IllegalArgumentException) {
            null
        }

        private inline fun <reified T : Enum<T>> parse(name: String?, fallback: T): T =
            enumValues<T>().firstOrNull { it.name == name } ?: fallback
    }
}
