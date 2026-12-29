package com.drdisagree.teledrive.core.search

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.drdisagree.teledrive.core.common.SafeLog
import com.drdisagree.teledrive.core.media.MediaSourceFactory
import com.drdisagree.teledrive.core.network.NetworkMonitor
import com.drdisagree.teledrive.domain.repository.FileTextRepository
import com.drdisagree.teledrive.domain.repository.SettingsRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext

/** Works through the photos in short turns, so it never holds the phone up for long. */
class PhotoTextWorker(
    appContext: Context,
    params: WorkerParameters,
    private val texts: FileTextRepository,
    private val settings: SettingsRepository,
    private val sources: MediaSourceFactory,
    private val network: NetworkMonitor
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result = withContext(Dispatchers.Default) {
        if (!settings.preferences.first().readPhotoText) return@withContext Result.success()
        val deadline = System.currentTimeMillis() + TURN_MS
        val skipped = mutableListOf<String>()
        PhotoTextReader(applicationContext, sources, network).use { reader ->
            while (System.currentTimeMillis() < deadline && skipped.size < MAX_SKIPPED) {
                val photos = texts.unreadPhotos(BATCH, skipped)
                if (photos.isEmpty()) break
                for (photo in photos) {
                    val text = try {
                        reader.read(photo)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        SafeLog.w(TAG, "A photo could not be read", e)
                        null
                    }
                    if (text == null) skipped += photo.id else texts.save(photo.id, text)
                    if (System.currentTimeMillis() >= deadline) break
                }
            }
        }
        Result.success()
    }

    companion object {
        const val UNIQUE_NAME = "photo_text"
        const val UNIQUE_NAME_NOW = "photo_text_now"
        private const val TAG = "PhotoText"
        private const val TURN_MS = 8 * 60_000L
        private const val BATCH = 20

        /** Every skipped id goes into the next query. */
        private const val MAX_SKIPPED = 400
    }
}
