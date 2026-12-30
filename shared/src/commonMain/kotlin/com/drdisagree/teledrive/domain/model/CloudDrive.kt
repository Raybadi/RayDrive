package com.drdisagree.teledrive.domain.model

enum class CloudProvider {
    GOOGLE_DRIVE,
    ONEDRIVE;

    /** Microsoft treats installed apps as public clients, so only Google hands out a secret. */
    val needsClientSecret: Boolean get() = this == GOOGLE_DRIVE

    companion object {
        fun of(name: String?): CloudProvider? = entries.firstOrNull { it.name == name }
    }
}

data class CloudAccount(
    val provider: CloudProvider,
    val name: String,
    val signInExpired: Boolean = false
)

data class CloudQuota(val usedBytes: Long, val totalBytes: Long?)

/**
 * [exportMimeType] is set for Google documents, which only exist as an export. [downloadable] is
 * false for entries with no file behind them, such as forms and shortcuts.
 */
data class CloudEntry(
    val id: String,
    val name: String,
    val isFolder: Boolean,
    val sizeBytes: Long?,
    val mimeType: String,
    val modifiedAt: Long?,
    val exportMimeType: String? = null,
    val downloadable: Boolean = true
)

data class CloudPage(val entries: List<CloudEntry>, val nextPage: String?)

enum class CloudJobKind { IMPORT, DOWNLOAD, UPLOAD, TRANSFER, MIRROR, SHARE }

data class CloudProgress(
    val provider: CloudProvider,
    val kind: CloudJobKind,
    val name: String,
    val doneBytes: Long,
    val totalBytes: Long
) {
    val fraction: Float
        get() = if (totalBytes <= 0) 0f else (doneBytes.toFloat() / totalBytes).coerceIn(0f, 1f)
}

/** Anyone holding [url] can open the file until the link is taken back. */
data class CloudLink(val url: String, val permissionId: String)

data class SharedLink(val provider: CloudProvider, val url: String, val createdAt: Long)

data class CloudJobCounts(val waiting: Int, val failed: Int)

data class CloudMirrorCounts(val copied: Int, val eligible: Int)
