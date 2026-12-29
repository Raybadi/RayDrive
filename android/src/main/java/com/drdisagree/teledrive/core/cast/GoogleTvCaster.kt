package com.drdisagree.teledrive.core.cast

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import androidx.compose.runtime.State
import androidx.mediarouter.media.MediaRouter
import com.drdisagree.teledrive.core.common.SafeLog
import com.drdisagree.teledrive.core.documents.PhotoCodec
import com.drdisagree.teledrive.core.files.FileFetcher
import com.drdisagree.teledrive.core.media.LocalStreamServer
import com.drdisagree.teledrive.core.media.MediaByteSource
import com.drdisagree.teledrive.core.media.MediaSourceFactory
import com.drdisagree.teledrive.core.media.StreamingService
import com.drdisagree.teledrive.domain.model.DriveFile
import com.drdisagree.teledrive.domain.model.FileCategory
import com.drdisagree.teledrive.presentation.platform.TvCaster
import com.drdisagree.teledrive.presentation.platform.rememberTvCaster
import com.google.android.gms.cast.MediaError
import com.google.android.gms.cast.MediaInfo
import com.google.android.gms.cast.MediaLoadRequestData
import com.google.android.gms.cast.MediaMetadata
import com.google.android.gms.cast.MediaSeekOptions
import com.google.android.gms.cast.framework.CastContext
import com.google.android.gms.cast.framework.CastSession
import com.google.android.gms.cast.framework.SessionManagerListener
import com.google.android.gms.cast.framework.media.RemoteMediaClient
import java.net.Inet4Address
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.asExecutor
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Plays files on a Chromecast. The TV fetches them from this phone over the home network, through an
 * address nobody can guess, and only for as long as something is shown.
 */
class GoogleTvCaster(
    private val context: Context,
    private val sources: MediaSourceFactory,
    private val fetcher: FileFetcher,
    private val codec: PhotoCodec,
    private val server: LocalStreamServer
) : TvCaster {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val _state = MutableStateFlow(TvCaster.State())
    override val state: StateFlow<TvCaster.State> = _state.asStateFlow()

    private val router by lazy { MediaRouter.getInstance(context) }
    private var cast: CastContext? = null
    private var client: RemoteMediaClient? = null
    private var showing: Job? = null

    private val found = object : MediaRouter.Callback() {
        override fun onRouteAdded(router: MediaRouter, route: MediaRouter.RouteInfo) = listDevices()
        override fun onRouteChanged(router: MediaRouter, route: MediaRouter.RouteInfo) = listDevices()
        override fun onRouteRemoved(router: MediaRouter, route: MediaRouter.RouteInfo) = listDevices()
    }

    private val progress = RemoteMediaClient.ProgressListener { position, duration ->
        _state.update { it.copy(positionMs = position, durationMs = duration.coerceAtLeast(0)) }
    }

    private val playback = object : RemoteMediaClient.Callback() {
        override fun onStatusUpdated() {
            val remote = client ?: return
            _state.update {
                it.copy(
                    playing = remote.isPlaying,
                    loading = remote.isBuffering || remote.isLoadingNextItem,
                    positionMs = remote.approximateStreamPosition,
                    durationMs = remote.streamDuration.coerceAtLeast(0)
                )
            }
        }

        override fun onMediaError(error: MediaError) {
            _state.update { it.copy(loading = false, problem = TvCaster.Problem.NOT_PLAYABLE) }
        }
    }

    private val sessions = object : SessionManagerListener<CastSession> {
        override fun onSessionStarting(session: CastSession) = Unit
        override fun onSessionStarted(session: CastSession, sessionId: String) = connected(session)
        override fun onSessionResumed(session: CastSession, wasSuspended: Boolean) = connected(session)
        override fun onSessionStartFailed(session: CastSession, error: Int) = disconnected()
        override fun onSessionResumeFailed(session: CastSession, error: Int) = disconnected()
        override fun onSessionEnded(session: CastSession, error: Int) = disconnected()
        override fun onSessionEnding(session: CastSession) = Unit
        override fun onSessionResuming(session: CastSession, sessionId: String) = Unit
        override fun onSessionSuspended(session: CastSession, reason: Int) = Unit
    }

    /** The screen that shows this asks for permissions, see [rememberTvCaster]. */
    override fun prepare(onReady: () -> Unit) = onReady()

    override fun look(): AutoCloseable {
        _state.update { it.copy(problem = null) }
        if (cast == null) {
            CastContext.getSharedInstance(context, Dispatchers.IO.asExecutor())
                .addOnSuccessListener { ready ->
                    if (cast == null) {
                        cast = ready
                        ready.sessionManager.addSessionManagerListener(sessions, CastSession::class.java)
                        ready.sessionManager.currentCastSession?.let(::connected)
                    }
                    search()
                }
                .addOnFailureListener { problem(TvCaster.Problem.NOT_READY) }
        } else {
            search()
        }
        return AutoCloseable { router.removeCallback(found) }
    }

    private fun search() {
        val selector = cast?.mergedSelector ?: return
        router.addCallback(
            selector, found, MediaRouter.CALLBACK_FLAG_REQUEST_DISCOVERY or MediaRouter.CALLBACK_FLAG_PERFORM_ACTIVE_SCAN
        )
        listDevices()
    }

    private fun routes(): List<MediaRouter.RouteInfo> {
        val selector = cast?.mergedSelector ?: return emptyList()
        return router.routes.filter { it.isEnabled && !it.isDefaultOrBluetooth && it.matchesSelector(selector) }
    }

    private fun listDevices() {
        val devices = routes().map { TvCaster.Device(it.id, it.name) }
        _state.update { it.copy(devices = devices) }
    }

    override fun connect(device: TvCaster.Device) {
        val route = routes().firstOrNull { it.id == device.id } ?: return listDevices()
        _state.update { it.copy(device = device, connecting = true, problem = null) }
        // The Cast library follows the chosen route and starts the session.
        router.selectRoute(route)
    }

    private fun connected(session: CastSession) {
        client?.unregisterCallback(playback)
        client?.removeProgressListener(progress)
        client = session.remoteMediaClient?.also {
            it.registerCallback(playback)
            it.addProgressListener(progress, PROGRESS_MS)
        }
        val name = session.castDevice?.friendlyName.orEmpty()
        _state.update {
            it.copy(device = it.device?.copy(name = name.ifEmpty { it.device!!.name }) ?: TvCaster.Device("", name), connecting = false)
        }
    }

    private fun disconnected() {
        showing?.cancel()
        client?.unregisterCallback(playback)
        client?.removeProgressListener(progress)
        client = null
        server.stopHosted()
        _state.update { TvCaster.State(devices = it.devices) }
    }

    override fun show(file: DriveFile) {
        val remote = client ?: return
        showing?.cancel()
        _state.update {
            it.copy(fileId = file.id, fileName = file.name, loading = true, playing = false, positionMs = 0, durationMs = 0, problem = null)
        }
        showing = scope.launch {
            val host = homeAddress() ?: return@launch problem(TvCaster.Problem.NO_NETWORK)
            val photo = file.category == FileCategory.IMAGE
            val source = try {
                if (photo) photoSource(file) else sources.sourceFor(file)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                SafeLog.w(TAG, "The file for the TV could not be opened", e)
                null
            } ?: return@launch problem(TvCaster.Problem.NOT_FETCHED)
            val type = if (photo) "image/jpeg" else file.mimeType
            val url = withContext(Dispatchers.IO) {
                server.stopHosted()
                server.serve(if (photo) "photo.jpg" else "media.${file.extension}", type, source, host)
            }
            StreamingService.start(context, file.name)
            val kind = when (file.category) {
                FileCategory.IMAGE -> MediaMetadata.MEDIA_TYPE_PHOTO
                FileCategory.AUDIO -> MediaMetadata.MEDIA_TYPE_MUSIC_TRACK
                else -> MediaMetadata.MEDIA_TYPE_MOVIE
            }
            val info = MediaInfo.Builder(url)
                .setStreamType(if (photo) MediaInfo.STREAM_TYPE_NONE else MediaInfo.STREAM_TYPE_BUFFERED)
                .setContentType(type)
                .setMetadata(MediaMetadata(kind).apply { putString(MediaMetadata.KEY_TITLE, file.name) })
                .build()
            remote.load(MediaLoadRequestData.Builder().setMediaInfo(info).setAutoplay(true).build())
                .setResultCallback { result ->
                    if (_state.value.fileId != file.id) return@setResultCallback
                    if (result.status.isSuccess) _state.update { it.copy(loading = false) } else problem(TvCaster.Problem.NOT_PLAYABLE)
                }
        }
    }

    /** TVs cannot show HEIC, and a full-size photo is more than their screen has room for. */
    private suspend fun photoSource(file: DriveFile): MediaByteSource? {
        val jpeg = fetcher.withFile(file) { withContext(Dispatchers.IO) { codec.jpeg(it, TV_PIXELS) } } ?: return null
        return object : MediaByteSource {
            override suspend fun size(): Long = jpeg.bytes.size.toLong()

            override suspend fun read(position: Long, count: Int): ByteArray {
                val start = position.toInt().coerceIn(0, jpeg.bytes.size)
                return jpeg.bytes.copyOfRange(start, minOf(start + count, jpeg.bytes.size))
            }

            override fun close() = Unit
        }
    }

    /** This phone's own address on the Wi-Fi or cable; null on mobile data. */
    private fun homeAddress(): String? {
        val manager = context.getSystemService(ConnectivityManager::class.java)
        val network = manager.activeNetwork ?: return null
        val capabilities = manager.getNetworkCapabilities(network) ?: return null
        val home = capabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
                capabilities.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
        if (!home) return null
        return manager.getLinkProperties(network)?.linkAddresses.orEmpty().map { it.address }
            .firstOrNull { it is Inet4Address && it.isSiteLocalAddress }?.hostAddress
    }

    private fun problem(problem: TvCaster.Problem) = _state.update { it.copy(problem = problem, loading = false, connecting = false) }

    /** What [rememberTvCaster] found out about the permission. */
    fun refused() = problem(TvCaster.Problem.NOT_ALLOWED)

    override fun togglePlay() {
        client?.togglePlayback()
    }

    override fun seekTo(positionMs: Long) {
        client?.seek(MediaSeekOptions.Builder().setPosition(positionMs).build())
    }

    override fun stop() {
        router.unselect(MediaRouter.UNSELECT_REASON_STOPPED)
        cast?.sessionManager?.endCurrentSession(true)
        disconnected()
    }

    private companion object {
        const val TAG = "TvCaster"
        const val PROGRESS_MS = 1_000L
        const val TV_PIXELS = 1920
    }
}
