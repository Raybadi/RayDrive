package com.drdisagree.teledrive.desktop.media

import kotlinx.coroutines.flow.update
import androidx.compose.runtime.State
import com.drdisagree.teledrive.core.common.SafeLog
import com.drdisagree.teledrive.core.files.AppStoragePaths
import com.drdisagree.teledrive.presentation.platform.SoundRecorder
import java.io.File
import java.io.OutputStream
import java.util.UUID
import javax.sound.sampled.AudioFileFormat
import javax.sound.sampled.AudioFormat
import javax.sound.sampled.AudioInputStream
import javax.sound.sampled.AudioSystem
import javax.sound.sampled.LineUnavailableException
import javax.sound.sampled.TargetDataLine
import kotlin.math.sqrt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Records through Java Sound into a WAV file, which every player and the assistant understand. */
class DesktopSoundRecorder(private val paths: AppStoragePaths) : SoundRecorder {

    private val _state = MutableStateFlow(SoundRecorder.State())
    override val state: StateFlow<SoundRecorder.State> = _state.asStateFlow()
    override val extension = "wav"

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var line: TargetDataLine? = null
    private var raw: File? = null
    private var job: Job? = null

    override fun start() {
        if (job?.isActive == true) return
        _state.value = SoundRecorder.State(recording = true)
        job = scope.launch {
            val target = File(paths.cacheDir.apply { mkdirs() }, "recording-${UUID.randomUUID()}.pcm")
            raw = target
            try {
                val opened = AudioSystem.getTargetDataLine(FORMAT)
                opened.open(FORMAT)
                line = opened
                opened.start()
                target.outputStream().buffered().use { write(opened, it) }
            } catch (e: LineUnavailableException) {
                failed(e)
            } catch (e: IllegalArgumentException) {
                // Java Sound says it this way when there is no microphone at all.
                failed(e)
            }
        }
    }

    private fun failed(e: Exception) {
        SafeLog.w(TAG, "The microphone could not be opened", e)
        raw?.delete()
        _state.value = SoundRecorder.State(problem = SoundRecorder.Problem.FAILED)
    }

    private fun write(from: TargetDataLine, output: OutputStream) {
        val buffer = ByteArray(FORMAT.sampleRate.toInt() * FORMAT.frameSize / 10)
        var bytes = 0L
        while (from.isOpen) {
            val read = from.read(buffer, 0, buffer.size)
            if (read <= 0) {
                if (!_state.value.paused) break
                Thread.sleep(PAUSE_STEP_MS)
                continue
            }
            output.write(buffer, 0, read)
            bytes += read
            val elapsed = bytes * 1000 / (FORMAT.sampleRate.toLong() * FORMAT.frameSize)
            _state.update { it.copy(elapsedMs = elapsed, level = loudness(buffer, read)) }
        }
    }

    private fun loudness(buffer: ByteArray, count: Int): Float {
        var sum = 0.0
        for (at in 0 until count - 1 step 2) {
            val sample = (buffer[at + 1].toInt() shl 8) or (buffer[at].toInt() and 0xff)
            sum += sample.toDouble() * sample
        }
        return (sqrt(sum / (count / 2).coerceAtLeast(1)) / FULL_VOICE).toFloat().coerceIn(0f, 1f)
    }

    override fun pause() {
        _state.update { it.copy(recording = false, paused = true, level = 0f) }
        line?.stop()
    }

    override fun resume() {
        _state.update { it.copy(recording = true, paused = false) }
        line?.start()
    }

    override suspend fun stop(): File? = withContext(Dispatchers.IO) {
        end()
        job?.join()
        val sound = raw?.takeIf { it.length() > 0 }
        _state.value = SoundRecorder.State()
        if (sound == null) return@withContext null
        val target = File(sound.parentFile, sound.nameWithoutExtension + ".wav")
        sound.inputStream().buffered().use {
            AudioSystem.write(AudioInputStream(it, FORMAT, sound.length() / FORMAT.frameSize), AudioFileFormat.Type.WAVE, target)
        }
        sound.delete()
        target
    }

    private fun end() {
        _state.update { it.copy(recording = false, paused = false) }
        line?.run {
            stop()
            close()
        }
        line = null
    }

    override fun discard() {
        end()
        val leftover = raw
        scope.launch {
            job?.join()
            leftover?.delete()
        }
        _state.value = SoundRecorder.State()
    }

    private companion object {
        const val TAG = "SoundRecorder"
        const val PAUSE_STEP_MS = 60L
        const val FULL_VOICE = 9_000.0
        val FORMAT = AudioFormat(44_100f, 16, 1, true, false)
    }
}
