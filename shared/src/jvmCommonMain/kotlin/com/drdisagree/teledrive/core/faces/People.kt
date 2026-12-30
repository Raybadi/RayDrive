package com.drdisagree.teledrive.core.faces

import com.drdisagree.teledrive.data.mapper.toDomain
import kotlinx.coroutines.flow.map
import com.drdisagree.teledrive.core.common.SafeLog
import com.drdisagree.teledrive.core.documents.PhotoCodec
import com.drdisagree.teledrive.core.files.AppStoragePaths
import com.drdisagree.teledrive.core.files.FileFetcher
import com.drdisagree.teledrive.core.media.RgbPhoto
import com.drdisagree.teledrive.data.local.dao.FaceDao
import com.drdisagree.teledrive.data.local.entity.FaceEntity
import com.drdisagree.teledrive.data.local.entity.FaceScanEntity
import com.drdisagree.teledrive.data.local.entity.PersonEntity
import com.drdisagree.teledrive.data.repository.ActiveChannel
import com.drdisagree.teledrive.domain.model.DriveFile
import com.drdisagree.teledrive.domain.model.Person
import com.drdisagree.teledrive.domain.repository.SettingsRepository
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * Who is in the photos. Everything about faces stays on this device: it is never uploaded, not part
 * of any backup, and gone as soon as the user turns it off.
 */
class People(
    private val dao: FaceDao,
    private val models: FaceModels,
    private val fetcher: FileFetcher,
    private val codec: PhotoCodec,
    private val settings: SettingsRepository,
    private val activeChannel: ActiveChannel,
    private val paths: AppStoragePaths,
    private val now: () -> Long = System::currentTimeMillis
) {

    private val folder get() = File(paths.filesDir, "faces")
    private val working = Mutex()

    private val _busy = MutableStateFlow(false)
    val busy: StateFlow<Boolean> = _busy.asStateFlow()

    /** People in at least a few photos; a face seen once is mostly a passer-by. */
    @OptIn(ExperimentalCoroutinesApi::class)
    fun observe(): Flow<List<Person>> = activeChannel.observe().flatMapLatest { dao.observePeople(it) }
        .map { rows -> rows.filter { it.photos >= FEW || it.name.isNotEmpty() }.map { Person(it.id, it.name, it.photos, it.isHidden) } }

    @OptIn(ExperimentalCoroutinesApi::class)
    fun observeWaiting(): Flow<Int> = activeChannel.observe().flatMapLatest { dao.observeWaiting(it) }

    @OptIn(ExperimentalCoroutinesApi::class)
    fun observePhotos(personId: Long): Flow<List<DriveFile>> =
        activeChannel.observe().flatMapLatest { dao.observePhotos(personId, it) }.map { rows -> rows.map { it.toDomain() } }

    /** A small picture of the face, in a format every image reader knows. */
    fun portrait(personId: Long): ByteArray? = File(folder, "$personId.bmp").takeIf { it.isFile }?.readBytes()

    /** Fetches what is needed, once. */
    suspend fun prepare(onProgress: (Float) -> Unit) {
        if (!models.isReady()) models.fetch(onProgress)
    }

    /** For turning it off: nothing about any face stays. */
    suspend fun forget() {
        working.withLock {
            dao.clearFaces()
            dao.clearPeople()
            dao.clearScans()
            folder.deleteRecursively()
            models.remove()
        }
    }

    /** Giving the name of someone who is already there joins the two. */
    suspend fun rename(personId: Long, name: String) {
        val clean = name.trim().take(MAX_NAME)
        val same = observe().first().firstOrNull { it.id != personId && clean.isNotEmpty() && it.name.equals(clean, ignoreCase = true) }
        if (same != null) join(personId, same.id) else dao.rename(personId, clean)
    }

    private suspend fun join(from: Long, into: Long) = working.withLock {
        dao.moveFaces(from, into)
        dao.removePerson(from)
        File(folder, "$from.bmp").delete()
    }

    suspend fun setHidden(personId: Long, hidden: Boolean) = dao.setHidden(personId, hidden)

    suspend fun takeOut(personId: Long, fileIds: List<String>) = working.withLock { dao.takeOut(personId, fileIds) }

    /** Works for about [forMs] and returns true while there is more to look at. */
    suspend fun look(forMs: Long): Boolean {
        if (!settings.preferences.first().groupFaces || !models.isReady() || !working.tryLock()) return false
        _busy.value = true
        try {
            return withContext(Dispatchers.Default) { lookAt(now() + forMs) }
        } finally {
            _busy.value = false
            working.unlock()
        }
    }

    private suspend fun lookAt(deadline: Long): Boolean {
        dao.forgetGone()
        val skipped = mutableListOf<String>()
        var photos = dao.unscanned(activeChannel.id(), skipped, BATCH)
        if (photos.isEmpty()) return false
        val finder = models.open()
        val groups = FaceGroups(dao.grouped().map { it.personId!! to numbers(it.print) })
        while (photos.isNotEmpty() && skipped.size < MAX_SKIPPED) {
            for (photo in photos) {
                currentCoroutineContext().ensureActive()
                if (now() >= deadline || !settings.preferences.first().groupFaces) return true
                val seen = try {
                    fetcher.withFile(photo.toDomain(), MAX_BYTES) { file -> codec.rgb(file, PHOTO_SIDE)?.let { it to finder.find(it) } }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    SafeLog.w(TAG, "A photo could not be searched for faces", e)
                    null
                }
                if (seen == null) skipped += photo.id else keep(photo.id, seen.first, seen.second, finder, groups)
            }
            photos = dao.unscanned(activeChannel.id(), skipped, BATCH)
        }
        return false
    }

    private suspend fun keep(fileId: String, photo: RgbPhoto, faces: List<FoundFace>, finder: FaceFinder, groups: FaceGroups) {
        // Tiny faces in the background look alike and would only mix people up.
        val clear = faces.filter { minOf(it.width, it.height) >= MIN_SIDE }.sortedByDescending { it.width }.take(MAX_FACES)
        val taken = HashSet<Long>()
        for (face in clear) {
            val print = finder.print(photo, face)
            // Nobody is in the same photo twice.
            val known = groups.find(print)?.takeIf { it !in taken }
            val person = known ?: dao.addPerson(PersonEntity(name = "", isHidden = false, createdAt = now())).also { savePortrait(it, photo, face) }
            taken += person
            groups.add(person, print)
            dao.add(
                FaceEntity(
                    fileId = fileId,
                    left = face.left / photo.width, top = face.top / photo.height,
                    right = face.right / photo.width, bottom = face.bottom / photo.height,
                    print = bytes(print), personId = person
                )
            )
        }
        dao.scanned(FaceScanEntity(fileId, now()))
    }

    private fun savePortrait(personId: Long, photo: RgbPhoto, face: FoundFace) {
        val side = maxOf(face.width, face.height) * PORTRAIT_ROOM
        val left = (face.left + face.right) / 2 - side / 2
        val top = (face.top + face.bottom) / 2 - side / 2
        runCatching {
            folder.mkdirs()
            File(folder, "$personId.bmp").writeBytes(
                bitmap(PORTRAIT) { x, y ->
                    val column = (left + side * x / PORTRAIT).toInt().coerceIn(0, photo.width - 1)
                    val row = (top + side * y / PORTRAIT).toInt().coerceIn(0, photo.height - 1)
                    photo.pixels[row * photo.width + column]
                }
            )
        }
    }

    companion object {
        private const val TAG = "People"
        private const val FEW = 3
        private const val BATCH = 40
        private const val MAX_SKIPPED = 400
        private const val MAX_BYTES = 60L * 1024 * 1024
        private const val PHOTO_SIDE = 1_600
        private const val MIN_SIDE = 40f
        private const val MAX_FACES = 12
        private const val MAX_NAME = 60
        private const val PORTRAIT = 160
        private const val PORTRAIT_ROOM = 1.5f

        internal fun bytes(numbers: FloatArray): ByteArray =
            ByteBuffer.allocate(numbers.size * 4).order(ByteOrder.LITTLE_ENDIAN).also { it.asFloatBuffer().put(numbers) }.array()

        internal fun numbers(bytes: ByteArray): FloatArray =
            FloatArray(bytes.size / 4).also { ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN).asFloatBuffer().get(it) }

        /** The simplest picture file there is: 24-bit, rows from the bottom up. */
        internal fun bitmap(side: Int, color: (x: Int, y: Int) -> Int): ByteArray {
            val row = (side * 3 + 3) / 4 * 4
            val out = ByteBuffer.allocate(HEADER + row * side).order(ByteOrder.LITTLE_ENDIAN)
            out.put('B'.code.toByte()).put('M'.code.toByte()).putInt(HEADER + row * side).putInt(0).putInt(HEADER)
            out.putInt(40).putInt(side).putInt(side).putShort(1).putShort(24).putInt(0).putInt(row * side)
            repeat(4) { out.putInt(0) }
            for (y in side - 1 downTo 0) {
                for (x in 0 until side) color(x, y).let { out.put(it.toByte()).put((it shr 8).toByte()).put((it shr 16).toByte()) }
                repeat(row - side * 3) { out.put(0) }
            }
            return out.array()
        }

        private const val HEADER = 54
    }
}
