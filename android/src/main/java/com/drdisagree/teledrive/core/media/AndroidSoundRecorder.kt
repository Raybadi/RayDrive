package com.drdisagree.teledrive.core.media

import kotlinx.coroutines.flow.update
import android.content.Context
import android.media.MediaRecorder
import android.os.Build
import android.os.SystemClock
import androidx.compose.runtime.State
import com.drdisagree.teledrive.core.common.SafeLog
import com.drdisagree.teledrive.core.files.AppStoragePaths
import com.drdisagree.teledrive.presentation.platform.SoundRecorder
import java.io.File
import java.util.UUID
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** Records to M4A. [RecordingService] keeps it alive while another app is open or the screen is off. */
class AndroidSoundRecorder(private val context: Context, private val paths: AppStoragePaths) : SoundRecorder {

    private val _state = MutableStateFlow(SoundRecorder.State())
    override val state: StateFlow<SoundRecorder.State> = _state.asStateFlow()
    override val extension = "m4a"

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var recorder: MediaRecorder? = null
    private var target: File? = null
    private var meter: Job? = null

    /** The screen that shows this has asked for the microphone, see [rememberSoundRecorder]. */
    override fun start() {
        if (recorder != null) return
        val file = File(paths.cacheDir.apply { mkdirs() }, "recording-${UUID.randomUUID()}.m4a")
        val made = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) MediaRecorder(context) else @Suppress("DEPRECATION") MediaRecorder()
        try {
            RecordingService.start(context)
            made.setAudioSource(MediaRecorder.AudioSource.MIC)
            made.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            made.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            made.setAudioChannels(1)
            made.setAudioSamplingRate(SAMPLE_RATE)
            made.setAudioEncodingBitRate(BIT_RATE)
            made.setOutputFile(file.absolutePath)
            made.prepare()
            made.start()
        } catch (e: Exception) {
            SafeLog.w(TAG, "The recording could not start", e)
            made.release()
            file.delete()
            RecordingService.stop(context)
            _state.value = SoundRecorder.State(problem = SoundRecorder.Problem.FAILED)
            return
        }
        recorder = made
        target = file
        _state.value = SoundRecorder.State(recording = true)
        meter = scope.launch {
            var before = SystemClock.elapsedRealtime()
            while (true) {
                delay(METER_MS)
                val now = SystemClock.elapsedRealtime()
                if (_state.value.recording) {
                    val level = (made.maxAmplitude / LOUD).coerceIn(0f, 1f)
                    _state.update { it.copy(elapsedMs = it.elapsedMs + now - before, level = level) }
                }
                before = now
            }
        }
    }

    fun refused() {
        _state.value = SoundRecorder.State(problem = SoundRecorder.Problem.NOT_ALLOWED)
    }

    override fun pause() {
        recorder?.pause() ?: return
        _state.update { it.copy(recording = false, paused = true, level = 0f) }
    }

    override fun resume() {
        recorder?.resume() ?: return
        _state.update { it.copy(recording = true, paused = false) }
    }

    override suspend fun stop(): File? = end()

    override fun discard() {
        end()?.delete()
    }

    private fun end(): File? {
        val ended = recorder ?: return null.also { _state.value = SoundRecorder.State() }
        meter?.cancel()
        recorder = null
        // Fails when it ends in the very moment it began, and then there is nothing to keep.
        val worked = runCatching { ended.stop() }.isSuccess
        ended.release()
        RecordingService.stop(context)
        _state.value = SoundRecorder.State()
        return target?.takeIf { worked || !it.delete() }
    }

    private companion object {
        const val TAG = "SoundRecorder"
        const val SAMPLE_RATE = 44_100
        const val BIT_RATE = 96_000
        const val METER_MS = 100L
        const val LOUD = 14_000f
    }
}
