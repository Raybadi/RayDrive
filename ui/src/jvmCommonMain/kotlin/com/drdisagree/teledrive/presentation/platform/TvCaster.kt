package com.drdisagree.teledrive.presentation.platform

import androidx.compose.runtime.staticCompositionLocalOf
import com.drdisagree.teledrive.domain.model.DriveFile
import kotlinx.coroutines.flow.StateFlow

/** Shows photos and plays videos on a TV in the same network. */
interface TvCaster {

    data class Device(val id: String, val name: String)

    enum class Problem { NOT_READY, NO_NETWORK, NOT_ALLOWED, NOT_FETCHED, NOT_PLAYABLE }

    data class State(
        val devices: List<Device> = emptyList(),
        /** The TV that is connected, or is being connected while [connecting]. */
        val device: Device? = null,
        val connecting: Boolean = false,
        val fileId: String? = null,
        val fileName: String = "",
        val playing: Boolean = false,
        val loading: Boolean = false,
        val positionMs: Long = 0,
        /** Zero for a photo. */
        val durationMs: Long = 0,
        val problem: Problem? = null
    )

    val state: StateFlow<State>

    /** Asks for what the system wants before other devices may be reached. */
    fun prepare(onReady: () -> Unit)

    /** Finds TVs for as long as the returned handle is not closed. */
    fun look(): AutoCloseable

    fun connect(device: Device)

    fun show(file: DriveFile)

    fun togglePlay()

    fun seekTo(positionMs: Long)

    /** Ends the session and stops serving the file. */
    fun stop()
}

/** Null where there is no Google Cast. */
val LocalTvCaster = staticCompositionLocalOf<TvCaster?> { null }
