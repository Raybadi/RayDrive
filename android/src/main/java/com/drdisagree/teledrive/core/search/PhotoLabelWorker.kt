package com.drdisagree.teledrive.core.search

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.drdisagree.teledrive.core.common.SafeLog
import com.drdisagree.teledrive.domain.repository.SettingsRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext

/** Works through the photos in short turns, so it never holds the phone up for long. */
class PhotoLabelWorker(
    appContext: Context,
    params: WorkerParameters,
    private val labels: PhotoLabels,
    private val settings: SettingsRepository
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result = withContext(Dispatchers.Default) {
        if (!settings.preferences.first().recognizePhotos) return@withContext Result.success()
        val deadline = System.currentTimeMillis() + TURN_MS
        val skipped = mutableListOf<String>()
        PhotoLabeler().use { labeler ->
            while (System.currentTimeMillis() < deadline && skipped.size < MAX_SKIPPED) {
                val photos = labels.unread(BATCH, skipped)
                if (photos.isEmpty()) break
                for (photo in photos) {
                    val seen = try {
                        labeler.read(photo)
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        SafeLog.w(TAG, "A photo could not be recognized", e)
                        null
                    }
                    if (seen == null) skipped += photo.id else labels.save(photo.id, seen)
                    if (System.currentTimeMillis() >= deadline) break
                }
            }
        }
        Result.success()
    }

    companion object {
        const val UNIQUE_NAME = "photo_labels"
        const val UNIQUE_NAME_NOW = "photo_labels_now"
        private const val TAG = "PhotoLabels"
        private const val TURN_MS = 8 * 60_000L
        private const val BATCH = 40

        /** Every skipped id goes into the next query. */
        private const val MAX_SKIPPED = 400
    }
}
