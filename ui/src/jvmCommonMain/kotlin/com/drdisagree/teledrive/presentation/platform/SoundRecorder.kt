package com.drdisagree.teledrive.presentation.platform

import androidx.compose.runtime.staticCompositionLocalOf
import java.io.File
import kotlinx.coroutines.flow.StateFlow

/** Records the microphone into a file; null in [LocalSoundRecorder] where there is no way to. */
interface SoundRecorder {

    enum class Problem { NOT_ALLOWED, FAILED }

    data class State(
        val recording: Boolean = false,
        val paused: Boolean = false,
        val elapsedMs: Long = 0,
        /** How loud it is right now, from 0 to 1. */
        val level: Float = 0f,
        val problem: Problem? = null
    )

    val state: StateFlow<State>

    /** Without the dot. */
    val extension: String

    /** Asks for the microphone first when it has to. */
    fun start()

    fun pause()

    fun resume()

    /** What was recorded; the caller takes care of the file from here on. */
    suspend fun stop(): File?

    fun discard()
}

val LocalSoundRecorder = staticCompositionLocalOf<SoundRecorder?> { null }
