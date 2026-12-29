package com.drdisagree.teledrive.core.media

import com.drdisagree.teledrive.core.common.SafeLog
import com.drdisagree.teledrive.core.files.AppStoragePaths
import java.io.File
import java.net.HttpURLConnection
import java.net.URI
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext

/**
 * Pieces of the OpenStreetMap map, kept on disk so the same area is not asked for again. The rules
 * of the tile servers want few connections at a time and an app that says who it is.
 */
class MapTiles(private val paths: AppStoragePaths) {

    data class Tile(val zoom: Int, val x: Int, val y: Int)

    private val gate = Semaphore(CONNECTIONS)

    suspend fun load(tile: Tile): ByteArray? = withContext(Dispatchers.IO) {
        val kept = File(folder(), "${tile.zoom}-${tile.x}-${tile.y}.png")
        val age = System.currentTimeMillis() - kept.lastModified()
        if (kept.isFile && age < KEEP_MS) return@withContext kept.readBytes()
        val fresh = gate.withPermit {
            currentCoroutineContext().ensureActive()
            runCatching { fetch(tile) }.onFailure { SafeLog.w(TAG, "A map tile could not be fetched", it) }.getOrNull()
        }
        if (fresh != null) kept.writeBytes(fresh)
        fresh ?: kept.takeIf { it.isFile }?.readBytes()
    }

    /** Drops the oldest pieces once there are too many. */
    suspend fun trim() = withContext(Dispatchers.IO) {
        val all = folder().listFiles().orEmpty()
        if (all.size > MAX_KEPT) all.sortedBy { it.lastModified() }.take(all.size - MAX_KEPT).forEach { it.delete() }
    }

    private fun folder(): File = File(paths.cacheDir, "map").apply { mkdirs() }

    private fun fetch(tile: Tile): ByteArray? {
        val url = URI("https://tile.openstreetmap.org/${tile.zoom}/${tile.x}/${tile.y}.png").toURL()
        val connection = url.openConnection() as HttpURLConnection
        return try {
            connection.connectTimeout = TIMEOUT_MS
            connection.readTimeout = TIMEOUT_MS
            connection.setRequestProperty("User-Agent", "RayDrive (+https://github.com/Raybadi/RayDrive)")
            if (connection.responseCode == HttpURLConnection.HTTP_OK) connection.inputStream.use { it.readBytes() } else null
        } finally {
            connection.disconnect()
        }
    }

    private companion object {
        const val TAG = "MapTiles"
        const val CONNECTIONS = 2
        const val KEEP_MS = 30L * 24 * 60 * 60 * 1000
        const val MAX_KEPT = 3_000
        const val TIMEOUT_MS = 15_000
    }
}
