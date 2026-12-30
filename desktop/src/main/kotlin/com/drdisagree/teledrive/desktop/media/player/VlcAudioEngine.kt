package com.drdisagree.teledrive.desktop.media.player

import com.drdisagree.teledrive.core.media.LocalStreamServer
import com.drdisagree.teledrive.core.media.MediaSourceFactory
import com.drdisagree.teledrive.core.media.queue.AudioEngine
import com.drdisagree.teledrive.domain.model.DriveFile
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import uk.co.caprica.vlcj.player.base.MediaPlayer
import uk.co.caprica.vlcj.player.base.MediaPlayerEventAdapter

/** Files that are not on this computer play straight from Telegram through the local stream server. */
class VlcAudioEngine(
    private val sources: MediaSourceFactory,
    private val server: LocalStreamServer
) : AudioEngine {

    private var player: MediaPlayer? = null

    override suspend fun play(file: DriveFile, listener: AudioEngine.Listener) = withContext(Dispatchers.IO) {
        release()
        val factory = VlcPlayback.factory
        val address = file.localPath?.takeIf { File(it).isFile }
            ?: sources.sourceFor(file)?.let { server.serve(file.name, file.mimeType, it) }
        if (factory == null || address == null) {
            listener.onFailed()
            return@withContext
        }
        val started = factory.mediaPlayers().newMediaPlayer()
        player = started
        started.events().addMediaPlayerEventListener(object : MediaPlayerEventAdapter() {
            override fun playing(mediaPlayer: MediaPlayer) = listener.onPlaying(true)
            override fun paused(mediaPlayer: MediaPlayer) = listener.onPlaying(false)
            override fun finished(mediaPlayer: MediaPlayer) = listener.onEnded()
            override fun error(mediaPlayer: MediaPlayer) = listener.onFailed()
            override fun timeChanged(mediaPlayer: MediaPlayer, newTime: Long) =
                listener.onProgress(newTime, mediaPlayer.status().length())
        })
        if (!started.media().play(address, ":no-video")) listener.onFailed()
    }

    override fun resume() {
        player?.controls()?.play()
    }

    override fun pause() {
        player?.controls()?.setPause(true)
    }

    override fun seekTo(positionMs: Long) {
        player?.controls()?.setTime(positionMs)
    }

    override fun stop() = release()

    private fun release() {
        player?.let(VlcPlayback::releaseInBackground)
        player = null
    }
}
