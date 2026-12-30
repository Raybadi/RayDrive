package com.drdisagree.teledrive.core.media

import android.content.Intent
import androidx.annotation.OptIn
import androidx.compose.runtime.State
import androidx.media3.common.ForwardingSimpleBasePlayer
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import com.drdisagree.teledrive.core.common.AppNotifications
import com.drdisagree.teledrive.core.media.queue.AudioQueue
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import org.koin.android.ext.android.inject

/** Keeps a playlist playing with the screen off and puts its controls in the notification shade. */
@OptIn(UnstableApi::class)
class AudioPlaybackService : MediaSessionService() {

    private val engine: ExoAudioEngine by inject()
    private val queue: AudioQueue by inject()
    private val notifications: AppNotifications by inject()
    private var session: MediaSession? = null

    override fun onCreate() {
        super.onCreate()
        val created = MediaSession.Builder(this, QueueControls(engine.player, queue))
            .setSessionActivity(notifications.screenIntent(AppNotifications.DESTINATION_PLAYLISTS, REQUEST_OPEN))
            .build()
        session = created
        addSession(created)
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = session

    override fun onTaskRemoved(rootIntent: Intent?) {
        if (!engine.player.playWhenReady) stopSelf()
    }

    override fun onDestroy() {
        session?.release()
        session = null
        super.onDestroy()
    }

    /** The player holds one track at a time, so next and previous go to the queue. */
    private class QueueControls(player: Player, private val queue: AudioQueue) : ForwardingSimpleBasePlayer(player) {

        override fun getState(): State {
            val state = super.getState()
            return state.buildUpon()
                .setAvailableCommands(
                    state.availableCommands.buildUpon()
                        .add(Player.COMMAND_SEEK_TO_NEXT)
                        .add(Player.COMMAND_SEEK_TO_PREVIOUS)
                        .build()
                )
                .build()
        }

        override fun handleSeek(mediaItemIndex: Int, positionMs: Long, seekCommand: Int): ListenableFuture<*> {
            when (seekCommand) {
                Player.COMMAND_SEEK_TO_NEXT, Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM -> queue.next()
                Player.COMMAND_SEEK_TO_PREVIOUS, Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM -> queue.previous()
                else -> return super.handleSeek(mediaItemIndex, positionMs, seekCommand)
            }
            return Futures.immediateVoidFuture()
        }
    }

    private companion object {
        const val REQUEST_OPEN = 21
    }
}
