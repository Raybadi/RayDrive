package com.drdisagree.teledrive.core.media.queue

import com.drdisagree.teledrive.domain.model.DriveFile

/** The one player behind [AudioQueue]; each platform brings its own. */
interface AudioEngine {

    /** Starts [file] from the beginning and reports through [listener] until the next call. */
    suspend fun play(file: DriveFile, listener: Listener)

    fun resume()

    fun pause()

    fun seekTo(positionMs: Long)

    fun stop()

    interface Listener {
        fun onPlaying(playing: Boolean)
        fun onProgress(positionMs: Long, durationMs: Long)
        fun onEnded()
        fun onFailed()
    }
}
