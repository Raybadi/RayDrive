package com.drdisagree.teledrive.core.media.queue

import com.drdisagree.teledrive.domain.model.DriveFile

data class AudioQueueState(
    val title: String = "",
    val tracks: List<DriveFile> = emptyList(),
    val index: Int = -1,
    val playing: Boolean = false,
    val positionMs: Long = 0,
    val durationMs: Long = 0,
    val shuffle: Boolean = false,
    val repeat: Boolean = false,
    val failed: Boolean = false
) {
    val current: DriveFile? get() = tracks.getOrNull(index)
    val hasNext: Boolean get() = tracks.size > 1 && (repeat || index < tracks.lastIndex)
}
