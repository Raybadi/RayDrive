package com.drdisagree.teledrive.core.media

import com.drdisagree.teledrive.core.common.SafeLog
import com.drdisagree.teledrive.core.files.FileFetcher
import com.drdisagree.teledrive.data.local.dao.PhotoPlaceDao
import com.drdisagree.teledrive.data.local.entity.PhotoPlaceEntity
import com.drdisagree.teledrive.data.mapper.toDomain
import com.drdisagree.teledrive.data.repository.ActiveChannel
import com.drdisagree.teledrive.domain.model.PhotoPlace
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapNotNull

/** Where photos were taken, read from the photos themselves and kept only on this device. */
@OptIn(ExperimentalCoroutinesApi::class)
class PhotoPlaces(
    private val dao: PhotoPlaceDao,
    private val fetcher: FileFetcher,
    private val activeChannel: ActiveChannel
) {

    fun observe(): Flow<List<PhotoPlace>> = activeChannel.observe().flatMapLatest(dao::observePlaces).map { rows ->
        rows.mapNotNull { row ->
            PhotoPlace(row.fileId, row.latitude ?: return@mapNotNull null, row.longitude ?: return@mapNotNull null)
        }
    }

    fun observeUnreadCount(): Flow<Int> = activeChannel.observe().flatMapLatest(dao::observeUnreadCount)

    /**
     * Reads photos that were not read before and reports how many are done. With [localOnly] nothing
     * is fetched; otherwise only the start of each photo is.
     */
    suspend fun read(localOnly: Boolean, onProgress: (Int) -> Unit = {}) {
        val chatId = activeChannel.id()
        val skipped = mutableListOf<String>()
        var done = 0
        while (skipped.size < MAX_SKIPPED) {
            val photos = dao.unread(chatId, localOnly, skipped, BATCH)
            if (photos.isEmpty()) return
            for (photo in photos) {
                currentCoroutineContext().ensureActive()
                val head = try {
                    fetcher.head(photo.toDomain(), ExifPlace.HEAD_BYTES)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    SafeLog.w(TAG, "A photo could not be read", e)
                    null
                }
                if (head == null) {
                    skipped += photo.id
                } else {
                    val place = ExifPlace.find(head)
                    dao.upsert(PhotoPlaceEntity(photo.id, place?.first, place?.second, System.currentTimeMillis()))
                }
                onProgress(++done)
            }
        }
    }

    private companion object {
        const val TAG = "PhotoPlaces"
        const val BATCH = 50

        /** Every skipped id goes into the next query. */
        const val MAX_SKIPPED = 400
    }
}
