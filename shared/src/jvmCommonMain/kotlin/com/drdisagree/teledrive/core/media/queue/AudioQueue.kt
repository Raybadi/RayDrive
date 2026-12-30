package com.drdisagree.teledrive.core.media.queue

import com.drdisagree.teledrive.domain.model.DriveFile
import kotlin.random.Random
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Plays a list one after another, and keeps going when the screen that started it is gone. */
class AudioQueue(
    private val engine: AudioEngine,
    sleepTimer: SleepTimer,
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default),
    private val random: Random = Random.Default
) {

    private val _state = MutableStateFlow(AudioQueueState())
    val state: StateFlow<AudioQueueState> = _state.asStateFlow()

    private var ordered: List<DriveFile> = emptyList()
    private var loading: Job? = null

    /** Stops a list of unplayable files from racing through itself for ever. */
    private var failuresInRow = 0

    init {
        sleepTimer.onEnd(::pause)
    }

    fun play(title: String, tracks: List<DriveFile>, startId: String? = null, shuffle: Boolean = _state.value.shuffle) {
        if (tracks.isEmpty()) return
        ordered = tracks
        val first = startId?.let { id -> tracks.firstOrNull { it.id == id } }
        val list = if (shuffle) shuffled(first) else tracks
        failuresInRow = 0
        _state.update {
            AudioQueueState(title = title, tracks = list, shuffle = shuffle, repeat = it.repeat)
        }
        open(first?.let(list::indexOf) ?: 0)
    }

    fun toggle() {
        val state = _state.value
        when {
            state.current == null -> Unit
            state.playing -> engine.pause()
            state.failed -> open(state.index)
            else -> engine.resume()
        }
    }

    fun pause() {
        if (_state.value.playing) engine.pause()
    }

    fun next() = step(1)

    /** Early in a track this goes back one; later it starts the track again. */
    fun previous() {
        if (_state.value.positionMs > RESTART_AFTER_MS || _state.value.index == 0) seekTo(0) else step(-1)
    }

    fun seekTo(positionMs: Long) {
        engine.seekTo(positionMs)
        _state.update { it.copy(positionMs = positionMs) }
    }

    fun setShuffle(on: Boolean) = _state.update { state ->
        val list = if (on) shuffled(state.current) else ordered
        state.copy(shuffle = on, tracks = list, index = state.current?.let { now -> list.indexOfFirst { it.id == now.id } } ?: -1)
    }

    fun setRepeat(on: Boolean) = _state.update { it.copy(repeat = on) }

    fun stop() {
        loading?.cancel()
        engine.stop()
        _state.value = AudioQueueState(shuffle = _state.value.shuffle, repeat = _state.value.repeat)
    }

    private fun shuffled(first: DriveFile?): List<DriveFile> =
        listOfNotNull(first) + ordered.filter { it.id != first?.id }.shuffled(random)

    private fun step(by: Int) {
        val state = _state.value
        if (state.tracks.isEmpty()) return
        val target = state.index + by
        when {
            target in state.tracks.indices -> open(target)
            state.repeat -> open(target.mod(state.tracks.size))
            else -> engine.pause()
        }
    }

    private fun open(index: Int) {
        val file = _state.value.tracks.getOrNull(index) ?: return
        loading?.cancel()
        _state.update {
            it.copy(index = index, positionMs = 0, durationMs = file.durationMs ?: 0, failed = false, playing = true)
        }
        loading = scope.launch {
            try {
                engine.play(file, Reports(file.id))
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                failed(file.id)
            }
        }
    }

    private fun failed(id: String) {
        if (_state.value.current?.id != id) return
        _state.update { it.copy(playing = false, failed = true) }
        failuresInRow++
        if (failuresInRow < MAX_FAILURES && _state.value.hasNext) next()
    }

    /** Late reports of a track that was left are ignored. */
    private inner class Reports(private val id: String) : AudioEngine.Listener {
        private val active: Boolean get() = _state.value.current?.id == id

        override fun onPlaying(playing: Boolean) {
            if (!active) return
            if (playing) failuresInRow = 0
            _state.update { it.copy(playing = playing) }
        }

        override fun onProgress(positionMs: Long, durationMs: Long) {
            if (active) _state.update {
                it.copy(positionMs = positionMs, durationMs = if (durationMs > 0) durationMs else it.durationMs)
            }
        }

        override fun onEnded() {
            if (!active) return
            _state.update { it.copy(playing = false) }
            val state = _state.value
            if (state.repeat && state.tracks.size == 1) open(0) else if (state.hasNext) next()
        }

        override fun onFailed() = failed(id)
    }

    private companion object {
        const val RESTART_AFTER_MS = 4_000L
        const val MAX_FAILURES = 3
    }
}
