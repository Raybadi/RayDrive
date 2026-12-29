package com.drdisagree.teledrive.core.files

import com.drdisagree.teledrive.domain.model.PortableSettings
import com.drdisagree.teledrive.domain.model.UserPreferences
import java.io.File
import java.time.LocalDate

class SettingsFile(
    private val downloadWriter: DownloadWriter,
    private val fileImporter: FileImporter
) {

    /** Returns where the file was saved, or null when the device refused it. */
    fun export(preferences: UserPreferences): String? = downloadWriter.write(
        fileName = "raydrive-settings-${LocalDate.now()}.json",
        mimeType = "application/json"
    ) { output ->
        output.write(PortableSettings.of(preferences).encode().encodeToByteArray())
    }

    fun read(reference: String): PortableSettings? {
        val imported = fileImporter.import(reference) ?: return null
        return try {
            File(imported.path)
                .takeIf { it.length() <= MAX_BYTES }
                ?.let { PortableSettings.decode(it.readText()) }
        } finally {
            fileImporter.discard(imported)
        }
    }

    private companion object {
        const val MAX_BYTES = 256 * 1024L
    }
}
