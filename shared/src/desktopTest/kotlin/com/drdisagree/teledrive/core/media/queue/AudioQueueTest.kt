package com.drdisagree.teledrive.core.media.queue

import com.drdisagree.teledrive.domain.model.BackupState
import com.drdisagree.teledrive.domain.model.DriveFile
import com.drdisagree.teledrive.domain.model.FileCategory
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AudioQueueTest {

    private class Engine : AudioEngine {
        val played = mutableListOf<String>()
        val bad = mutableSetOf<String>()
        var listener: AudioEngine.Listener? = null
        var paused = 0
        override suspend fun play(file: DriveFile, listener: AudioEngine.Listener) {
            played += file.id
            this.listener = listener
            if (file.id in bad) listener.onFailed() else listener.onPlaying(true)
        }
        override fun resume() { listener?.onPlaying(true) }
        override fun pause() { paused++; listener?.onPlaying(false) }
        override fun seekTo(positionMs: Long) = Unit
        override fun stop() = Unit
    }

    private val scope = CoroutineScope(Dispatchers.Unconfined)
    private val engine = Engine()
    private val timer = SleepTimer(scope)
    private val queue = AudioQueue(engine, timer, scope)
    private val tracks = listOf("a", "b", "c").map { id ->
        DriveFile(
            id = id, folderId = null, name = id, sizeBytes = 1, mimeType = "audio/mpeg", category = FileCategory.AUDIO,
            localPath = null, contentHash = null, chatId = null, messageId = null, remoteFileId = null,
            remoteUniqueId = null, backupState = BackupState.NONE, isHidden = false, isArchived = false,
            isFavorite = false, isEncrypted = false, width = null, height = null, durationMs = null,
            trashedAt = null, createdAt = 0, modifiedAt = 0, addedAt = 0
        )
    }

    @Test
    fun `tracks follow each other and the last one ends the list`() {
        queue.play("x", tracks, "b")
        engine.listener!!.onEnded()
        engine.listener!!.onEnded()
        assertEquals(listOf("b", "c"), engine.played)
        assertFalse(queue.state.value.playing)
    }

    @Test
    fun `repeat starts over`() {
        queue.setRepeat(true)
        queue.play("x", tracks, "c")
        engine.listener!!.onEnded()
        assertEquals(listOf("c", "a"), engine.played)
    }

    @Test
    fun `shuffle keeps the current track and turning it off restores the order`() {
        queue.play("x", tracks, "b")
        queue.setShuffle(true)
        assertEquals("b", queue.state.value.current!!.id)
        assertEquals(setOf("a", "b", "c"), queue.state.value.tracks.map { it.id }.toSet())
        queue.setShuffle(false)
        assertEquals(1, queue.state.value.index)
        assertEquals(listOf("b"), engine.played)
    }

    @Test
    fun `a list where nothing plays gives up`() {
        engine.bad += listOf("a", "b", "c")
        queue.setRepeat(true)
        queue.play("x", tracks)
        assertEquals(3, engine.played.size)
        assertTrue(queue.state.value.failed)
    }

    @Test
    fun `one bad track is skipped and late reports are ignored`() {
        engine.bad += "a"
        queue.play("x", tracks)
        assertEquals(listOf("a", "b"), engine.played)
        val old = engine.listener!!
        queue.next()
        old.onEnded()
        assertEquals("c", queue.state.value.current!!.id)
    }

    @Test
    fun `the sleep timer pauses the music and clears itself`() {
        var clock = 0L
        val quick = SleepTimer(scope) { clock.also { clock += 120_000 } }
        val other = AudioQueue(engine, quick, scope)
        other.play("x", tracks)
        quick.start(1)
        assertEquals(1, engine.paused)
        assertNull(quick.endsAt.value)
    }
}
