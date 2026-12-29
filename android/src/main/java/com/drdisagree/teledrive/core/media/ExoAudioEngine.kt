package com.drdisagree.teledrive.core.media

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import com.drdisagree.teledrive.core.media.queue.AudioEngine
import com.drdisagree.teledrive.domain.model.DriveFile
import com.drdisagree.teledrive.presentation.common.resolve
import com.drdisagree.teledrive.presentation.preview.PreviewContent
import com.drdisagree.teledrive.presentation.preview.PreviewContentResolver
import java.io.File
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** ExoPlayer may only be touched on the main thread, so every call hops there. */
@OptIn(UnstableApi::class)
class ExoAudioEngine(
    private val context: Context,
    private val contents: PreviewContentResolver,
    private val streams: TelegramDataSourceFactory
) : AudioEngine {

    private val main = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var listener: AudioEngine.Listener? = null
    private var ticker: Job? = null

    /** Shared with the service that shows the media notification. */
    val player: ExoPlayer by lazy {
        ExoPlayer.Builder(
            context,
            DefaultRenderersFactory(context)
                .setExtensionRendererMode(DefaultRenderersFactory.EXTENSION_RENDERER_MODE_ON)
                .setEnableDecoderFallback(true)
        )
            .setAudioAttributes(
                AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MUSIC).build(),
                true
            )
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_NETWORK)
            .build()
            .also { created ->
                created.trackSelectionParameters = created.trackSelectionParameters.buildUpon()
                    .setTrackTypeDisabled(C.TRACK_TYPE_VIDEO, true)
                    .build()
                created.addListener(Events())
            }
    }

    override suspend fun play(file: DriveFile, listener: AudioEngine.Listener) {
        val content = contents.resolve(file).first { it !is PreviewContent.Loading }
        withContext(Dispatchers.Main) {
            this@ExoAudioEngine.listener = listener
            val metadata = MediaMetadata.Builder().setTitle(file.name.substringBeforeLast('.')).build()
            when (content) {
                is PreviewContent.LocalMedia -> player.setMediaItem(
                    MediaItem.Builder().setUri(Uri.fromFile(File(content.path))).setMediaMetadata(metadata).build()
                )

                is PreviewContent.StreamedMedia -> {
                    val factory = if (content.parts.isNotEmpty()) {
                        streams.createParted(content.parts, content.encrypted, content.chatId)
                    } else {
                        streams.create(content.remoteFileId)
                    }
                    player.setMediaSource(
                        ProgressiveMediaSource.Factory(factory).createMediaSource(
                            MediaItem.Builder().setUri("telegram://stream").setMediaMetadata(metadata).build()
                        )
                    )
                }

                else -> {
                    listener.onFailed()
                    return@withContext
                }
            }
            player.prepare()
            player.play()
            runCatching { context.startService(Intent(context, AudioPlaybackService::class.java)) }
        }
    }

    override fun resume() = onMain {
        if (player.playbackState == Player.STATE_ENDED) player.seekTo(0)
        if (player.playbackState == Player.STATE_IDLE) player.prepare()
        player.play()
    }

    override fun pause() = onMain { player.pause() }

    override fun seekTo(positionMs: Long) = onMain { player.seekTo(positionMs) }

    override fun stop() = onMain {
        listener = null
        player.stop()
        player.clearMediaItems()
        context.stopService(Intent(context, AudioPlaybackService::class.java))
    }

    private fun onMain(block: () -> Unit) {
        main.launch { block() }
    }

    private inner class Events : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            // Buffering also stops playback for a moment; only a real pause should show as one.
            if (isPlaying || !player.playWhenReady) listener?.onPlaying(isPlaying)
            ticker?.cancel()
            if (isPlaying) ticker = main.launch {
                while (true) {
                    listener?.onProgress(player.currentPosition, player.duration.coerceAtLeast(0))
                    delay(PROGRESS_STEP_MS.milliseconds)
                }
            }
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            if (playbackState == Player.STATE_ENDED) listener?.onEnded()
        }

        override fun onPlayerError(error: PlaybackException) {
            listener?.onFailed()
        }
    }

    private companion object {
        const val PROGRESS_STEP_MS = 500L
    }
}
