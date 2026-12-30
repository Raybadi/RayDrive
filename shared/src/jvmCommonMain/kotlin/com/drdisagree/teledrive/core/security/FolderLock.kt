package com.drdisagree.teledrive.core.security

import com.drdisagree.teledrive.core.files.AppStoragePaths
import com.drdisagree.teledrive.data.local.dao.FolderDao
import com.drdisagree.teledrive.data.local.dao.LockedFolderDao
import com.drdisagree.teledrive.data.local.entity.LockedFolderEntity
import java.io.File
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec
import kotlin.io.encoding.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json

/**
 * Folders that only open with a PIN of their own. The lock belongs to this device: the files stay where
 * they are in the drive, and the PIN never leaves the phone or computer.
 */
class FolderLock(
    private val dao: LockedFolderDao,
    private val folders: FolderDao,
    private val paths: AppStoragePaths,
    private val now: () -> Long = System::currentTimeMillis
) {

    @Serializable
    private data class Pin(
        val salt: String,
        val hash: String,
        val wrong: Int = 0,
        /** No try counts before this moment. */
        val waitUntil: Long = 0
    )

    sealed interface Attempt {
        data object Right : Attempt
        data class Wrong(val triesLeft: Int) : Attempt
        data class Wait(val seconds: Int) : Attempt
    }

    /** Next to the keys, so signing out takes it along. */
    private val file get() = File(File(paths.filesDir, "keys"), "folder-lock.json")
    private val mutex = Mutex()
    private val _open = MutableStateFlow(false)

    /** True from the right PIN until the user leaves the locked folders or the app. */
    val open: StateFlow<Boolean> = _open.asStateFlow()

    fun observeIds(): Flow<Set<String>> = dao.observeIds().map { it.toSet() }.distinctUntilChanged()

    suspend fun hasPin(): Boolean = read() != null

    suspend fun setPin(pin: String) = mutex.withLock {
        val salt = ByteArray(SALT_BYTES).also(SecureRandom()::nextBytes)
        write(Pin(Base64.encode(salt), Base64.encode(hash(pin, salt))))
        _open.value = true
    }

    suspend fun tryPin(pin: String): Attempt = mutex.withLock {
        val saved = read() ?: return@withLock Attempt.Right.also { _open.value = true }
        val left = saved.waitUntil - now()
        if (left > 0) return@withLock Attempt.Wait((left / 1000 + 1).toInt())
        if (MessageDigest.isEqual(hash(pin, Base64.decode(saved.salt)), Base64.decode(saved.hash))) {
            if (saved.wrong > 0) write(saved.copy(wrong = 0, waitUntil = 0))
            _open.value = true
            return@withLock Attempt.Right
        }
        val wrong = saved.wrong + 1
        val wait = waitAfter(wrong)
        write(saved.copy(wrong = wrong, waitUntil = if (wait > 0) now() + wait * 1000L else 0))
        if (wait > 0) Attempt.Wait(wait) else Attempt.Wrong(FREE_TRIES - wrong)
    }

    /** For when the phone itself just recognised its owner. */
    fun openForOwner() {
        _open.value = true
    }

    private val _interrupted = MutableSharedFlow<Unit>(extraBufferCapacity = 1)

    /** The app went away while locked folders were open, so whatever shows a file of theirs has to go too. */
    val interrupted: SharedFlow<Unit> = _interrupted.asSharedFlow()

    fun close() {
        _open.value = false
    }

    fun onAppStopped() {
        if (!_open.value) return
        _open.value = false
        _interrupted.tryEmit(Unit)
    }

    /** Only while open, so whoever finds the phone cannot take the locks off. */
    suspend fun forgetPin() {
        if (!_open.value) return
        withContext(Dispatchers.IO) { file.delete() }
    }

    suspend fun lock(folderId: String) = dao.add(LockedFolderEntity(folderId, now()))

    suspend fun unlock(folderId: String) {
        if (_open.value) dao.remove(folderId)
    }

    /** Whether [folderId] is locked, or stands inside or holds something locked, and the PIN was not given. */
    suspend fun isClosed(folderId: String): Boolean {
        if (_open.value) return false
        val locked = dao.treeIds().toSet()
        if (locked.isEmpty()) return false
        if (folderId in locked) return true
        return locked.any { isUnder(it, folderId) }
    }

    /** Whether [folderId] can only be reached through a lock, open or not. */
    suspend fun covers(folderId: String?): Boolean = folderId != null && folderId in dao.treeIds()

    private suspend fun isUnder(id: String, ancestor: String): Boolean {
        var at = folders.byId(id)?.parentId
        var guard = 0
        while (at != null && guard++ < MAX_DEPTH) {
            if (at == ancestor) return true
            at = folders.byId(at)?.parentId
        }
        return false
    }

    private fun waitAfter(wrong: Int): Int =
        if (wrong < FREE_TRIES) 0 else (FIRST_WAIT_SECONDS shl (wrong - FREE_TRIES).coerceAtMost(MAX_DOUBLINGS))

    private suspend fun hash(pin: String, salt: ByteArray): ByteArray = withContext(Dispatchers.Default) {
        val spec = PBEKeySpec(pin.toCharArray(), salt, ROUNDS, HASH_BITS)
        try {
            SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
        }
    }

    private suspend fun read(): Pin? = withContext(Dispatchers.IO) {
        if (!file.exists()) null else Json.decodeFromString(Pin.serializer(), file.readText())
    }

    private suspend fun write(pin: Pin) = withContext(Dispatchers.IO) {
        file.parentFile?.mkdirs()
        file.writeText(Json.encodeToString(Pin.serializer(), pin))
    }

    companion object {
        const val MIN_PIN = 4
        const val MAX_PIN = 12
        private const val FREE_TRIES = 5
        private const val FIRST_WAIT_SECONDS = 30
        private const val MAX_DOUBLINGS = 7
        private const val SALT_BYTES = 16
        private const val HASH_BITS = 256
        private const val ROUNDS = 210_000
        private const val MAX_DEPTH = 64
    }
}
