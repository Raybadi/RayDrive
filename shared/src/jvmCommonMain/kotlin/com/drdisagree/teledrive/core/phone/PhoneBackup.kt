package com.drdisagree.teledrive.core.phone

import com.drdisagree.teledrive.core.common.AppResult
import com.drdisagree.teledrive.core.common.SafeLog
import com.drdisagree.teledrive.core.files.AppStoragePaths
import com.drdisagree.teledrive.core.files.FileFetcher
import com.drdisagree.teledrive.core.files.GeneratedFiles
import com.drdisagree.teledrive.core.files.Hashing
import com.drdisagree.teledrive.domain.model.DriveFile
import com.drdisagree.teledrive.domain.repository.ChannelRepository
import com.drdisagree.teledrive.domain.repository.FileRepository
import com.drdisagree.teledrive.domain.repository.SettingsRepository
import java.io.File
import java.util.Locale
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first

/** Keeps the contacts and calendars of the phone as two files in the drive, with their history. */
class PhoneBackup(
    private val phone: PhoneData,
    private val files: FileRepository,
    private val generated: GeneratedFiles,
    private val fetcher: FileFetcher,
    private val channels: ChannelRepository,
    private val settings: SettingsRepository,
    private val paths: AppStoragePaths,
    private val now: () -> Long = System::currentTimeMillis
) {

    enum class Outcome { SAVED, NOTHING_NEW, NOTHING_THERE, NOT_ALLOWED, SHARED_DRIVE, FAILED }

    /** File names follow the language of the phone, but a file saved in the other one is still found. */
    private class Name(val english: String, val indonesian: String) {
        val here get() = if (Locale.getDefault().language in setOf("in", "id")) indonesian else english
        val all get() = listOf(here, english, indonesian).distinct()
    }

    suspend fun save(): Outcome {
        val drive = channels.observeChannels().first().firstOrNull { it.isActive } ?: return Outcome.FAILED
        // Other people's numbers are not for everyone in a shared drive.
        if (drive.isShared) return Outcome.SHARED_DRIVE
        val prefs = settings.preferences.first()
        val wantsContacts = prefs.phoneBackupContacts && phone.canReadContacts()
        val wantsCalendar = prefs.phoneBackupCalendar && phone.canReadCalendar()
        if (!wantsContacts && !wantsCalendar) return Outcome.NOT_ALLOWED
        return try {
            val texts = listOfNotNull(
                if (wantsContacts) phone.contacts()?.let { CONTACTS to it } else null,
                if (wantsCalendar) phone.events().takeIf { it.isNotEmpty() }?.let { CALENDAR to CalendarFile.write(it) } else null
            )
            if (texts.isEmpty()) return Outcome.NOTHING_THERE
            val results = texts.map { (name, text) -> put(name, text) }
            if (results.any { it == null }) return Outcome.FAILED
            settings.update { it.copy(phoneBackupAt = now()) }
            if (results.any { it == true }) Outcome.SAVED else Outcome.NOTHING_NEW
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            SafeLog.w(TAG, "The phone data was not saved", e)
            Outcome.FAILED
        }
    }

    suspend fun saveIfDue() {
        val prefs = settings.preferences.first()
        if (prefs.phoneBackupDays <= 0 || now() - prefs.phoneBackupAt < prefs.phoneBackupDays * DAY_MS) return
        save()
    }

    /** True when something changed, false when the drive already has it, null when it failed. */
    private suspend fun put(name: Name, text: String): Boolean? {
        val bytes = text.encodeToByteArray()
        val existing = find(name)
        if (existing != null) {
            if (existing.contentHash != null && existing.contentHash == Hashing.sha256(bytes.inputStream())) return false
            return true.takeIf { generated.replace(existing) { it.writeBytes(bytes) } is AppResult.Success }
        }
        val folder = files.resolveImportFolder(FOLDER.here, null) ?: return null
        return true.takeIf { generated.save(name.here, folder) { it.writeBytes(bytes) } is AppResult.Success }
    }

    private suspend fun find(name: Name): DriveFile? {
        val folders = files.observeFolders(null, showHidden = true, showArchived = true).first().filter { it.name in FOLDER.all }
        return folders.firstNotNullOfOrNull { folder ->
            name.all.firstNotNullOfOrNull { wanted -> files.fileIdsNamed(folder.id, wanted).firstOrNull()?.let { files.getFile(it) } }
        }?.takeIf { !it.isTrashed }
    }

    suspend fun hasContacts(): Boolean = find(CONTACTS) != null

    suspend fun hasCalendar(): Boolean = find(CALENDAR) != null

    suspend fun restoreContacts(): Boolean {
        val file = find(CONTACTS) ?: return false
        return fetcher.withFile(file) { content ->
            val copy = File(File(paths.cacheDir, "restore").apply { mkdirs() }, "contacts.vcf")
            content.copyTo(copy, overwrite = true)
            phone.openContacts(copy)
        } != null
    }

    /** How many events were added; null when that did not work. */
    suspend fun restoreCalendar(): Int? {
        val file = find(CALENDAR) ?: return null
        return fetcher.withFile(file) { phone.addEvents(CalendarFile.read(it.readText())) }
    }

    private companion object {
        const val TAG = "PhoneBackup"
        const val DAY_MS = 24 * 60 * 60 * 1000L
        val FOLDER = Name("Phone backup", "Cadangan HP")
        val CONTACTS = Name("Contacts.vcf", "Kontak.vcf")
        val CALENDAR = Name("Calendar.ics", "Kalender.ics")
    }
}
