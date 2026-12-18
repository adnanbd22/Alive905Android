package au.com.alive905.radio.cast

import android.content.Context
import androidx.core.content.ContextCompat
import androidx.core.net.toUri
import androidx.mediarouter.media.MediaRouteSelector
import androidx.mediarouter.media.MediaRouter
import au.com.alive905.radio.security.SecurityPolicy
import com.google.android.gms.cast.MediaInfo
import com.google.android.gms.cast.MediaLoadRequestData
import com.google.android.gms.cast.MediaMetadata
import com.google.android.gms.cast.MediaSeekOptions
import com.google.android.gms.cast.MediaStatus
import com.google.android.gms.cast.framework.CastContext
import com.google.android.gms.cast.framework.CastSession
import com.google.android.gms.cast.framework.SessionManagerListener
import com.google.android.gms.cast.framework.media.RemoteMediaClient
import com.google.android.gms.common.images.WebImage
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.util.concurrent.atomic.AtomicBoolean

data class CastDeviceItem(
    val routeId: String,
    val name: String,
    val description: String,
    val isSelected: Boolean
)

data class CastUiState(
    val isAvailable: Boolean = false,
    val devices: List<CastDeviceItem> = emptyList(),
    val isConnected: Boolean = false,
    val connectedDeviceName: String? = null,
    val isRemotePlaying: Boolean = false,
    val isRemoteBuffering: Boolean = false,
    val isCastingLive: Boolean = false,
    val nowCastingTitle: String? = null,
    val nowCastingSubtitle: String? = null,
    val volume: Float = 0.7f
)

/**
 * Pure-Compose-friendly Chromecast / Google Cast controller powered by MediaRouter + CastContext.
 * Supports live & on-demand handoff, remote play/pause, live track metadata sync, and volume control.
 * Safely degrades on devices without Google Play Services (zero crashes).
 */
class CastController(
    context: Context,
    private val onSessionConnected: () -> Unit,
    private val onSessionDisconnected: () -> Unit,
    private val onRemoteMediaEnded: () -> Unit = {}
) {
    private val appContext = context.applicationContext
    private val _state = MutableStateFlow(CastUiState())
    val state: StateFlow<CastUiState> = _state.asStateFlow()

    private var castContext: CastContext? = null
    private var mediaRouter: MediaRouter? = null
    private var routeSelector: MediaRouteSelector? = null
    private var currentSession: CastSession? = null
    private var attachedRemoteClient: RemoteMediaClient? = null
    private var lastSyncedLiveSignature: String? = null
    private val isReleased = AtomicBoolean(false)
    private val isDiscoveryWanted = AtomicBoolean(true)
    private val hasDispatchedEndForCurrentMedia = AtomicBoolean(false)
    private val hasLoadedMediaInCurrentSession = AtomicBoolean(false)

    private val remoteClientCallback = object : RemoteMediaClient.Callback() {
        override fun onStatusUpdated() = syncRemotePlaybackState()
        override fun onMetadataUpdated() = syncRemotePlaybackState()
    }

    private val routeCallback = object : MediaRouter.Callback() {
        override fun onRouteAdded(router: MediaRouter, route: MediaRouter.RouteInfo) = refreshRoutes()
        override fun onRouteRemoved(router: MediaRouter, route: MediaRouter.RouteInfo) = refreshRoutes()
        override fun onRouteChanged(router: MediaRouter, route: MediaRouter.RouteInfo) = refreshRoutes()
        override fun onRouteSelected(router: MediaRouter, route: MediaRouter.RouteInfo, reason: Int) = refreshRoutes()
        override fun onRouteUnselected(router: MediaRouter, route: MediaRouter.RouteInfo, reason: Int) = refreshRoutes()
    }

    private val sessionListener = object : SessionManagerListener<CastSession> {
        override fun onSessionStarting(session: CastSession) {}
        override fun onSessionStarted(session: CastSession, sessionId: String) {
            attachSession(session)
            onSessionConnected()
        }
        override fun onSessionStartFailed(session: CastSession, error: Int) {
            detachSession()
        }
        override fun onSessionEnding(session: CastSession) {}
        override fun onSessionEnded(session: CastSession, error: Int) {
            detachSession()
            onSessionDisconnected()
        }
        override fun onSessionResuming(session: CastSession, sessionId: String) {}
        override fun onSessionResumed(session: CastSession, wasSuspended: Boolean) {
            attachSession(session)
        }
        override fun onSessionResumeFailed(session: CastSession, error: Int) {
            detachSession()
        }
        override fun onSessionSuspended(session: CastSession, reason: Int) {}
    }

    init {
        try {
            val mainExecutor = ContextCompat.getMainExecutor(appContext)
            CastContext.getSharedInstance(appContext, mainExecutor)
                .addOnSuccessListener { ctx ->
                    if (isReleased.get()) return@addOnSuccessListener
                    castContext = ctx
                    val selector = ctx.mergedSelector
                    routeSelector = selector
                    ctx.sessionManager.addSessionManagerListener(sessionListener, CastSession::class.java)
                    val active = ctx.sessionManager.currentCastSession
                    if (active != null && active.isConnected) {
                        attachSession(active)
                    } else {
                        detachSession()
                    }

                    if (selector != null) {
                        val router = MediaRouter.getInstance(appContext)
                        mediaRouter = router
                        if (isDiscoveryWanted.get()) {
                            router.addCallback(
                                selector,
                                routeCallback,
                                MediaRouter.CALLBACK_FLAG_REQUEST_DISCOVERY
                            )
                        }
                        _state.update { it.copy(isAvailable = true) }
                        refreshRoutes()
                    }
                }
        } catch (_: Throwable) {
            // Gracefully disable Cast on devices without Google Play Services
        }
    }

    private fun attachSession(session: CastSession) {
        detachRemoteCallback()
        currentSession = session
        session.remoteMediaClient?.let { client ->
            attachedRemoteClient = client
            client.registerCallback(remoteClientCallback)
        }
        updateSessionState(session, connected = true)
        syncRemotePlaybackState()
    }

    private fun detachSession() {
        detachRemoteCallback()
        currentSession = null
        lastSyncedLiveSignature = null
        hasDispatchedEndForCurrentMedia.set(false)
        hasLoadedMediaInCurrentSession.set(false)
        updateSessionState(null, connected = false)
    }

    private fun detachRemoteCallback() {
        try {
            attachedRemoteClient?.unregisterCallback(remoteClientCallback)
        } catch (_: Throwable) {
        }
        attachedRemoteClient = null
    }

    private fun syncRemotePlaybackState() {
        val client = currentSession?.remoteMediaClient ?: attachedRemoteClient ?: return
        val status = client.mediaStatus
        val playerState = status?.playerState ?: MediaStatus.PLAYER_STATE_UNKNOWN
        val idleReason = status?.idleReason ?: MediaStatus.IDLE_REASON_NONE
        val isPlaying = playerState == MediaStatus.PLAYER_STATE_PLAYING
        val isBuffering = playerState == MediaStatus.PLAYER_STATE_BUFFERING ||
            playerState == MediaStatus.PLAYER_STATE_LOADING
        if (isPlaying) {
            hasDispatchedEndForCurrentMedia.set(false)
        }
        val meta = client.mediaInfo?.metadata
        val title = meta?.getString(MediaMetadata.KEY_TITLE)?.takeIf { it.isNotBlank() }
        val subtitle = meta?.getString(MediaMetadata.KEY_ARTIST)?.takeIf { it.isNotBlank() }
        _state.update { prev ->
            prev.copy(
                isRemotePlaying = isPlaying,
                isRemoteBuffering = isBuffering,
                nowCastingTitle = title ?: prev.nowCastingTitle,
                nowCastingSubtitle = subtitle ?: prev.nowCastingSubtitle
            )
        }
        if (hasLoadedMediaInCurrentSession.get() &&
            !_state.value.isCastingLive &&
            playerState == MediaStatus.PLAYER_STATE_IDLE &&
            idleReason == MediaStatus.IDLE_REASON_FINISHED &&
            hasDispatchedEndForCurrentMedia.compareAndSet(false, true)
        ) {
            onRemoteMediaEnded()
        }
    }

    private fun refreshRoutes() {
        val router = mediaRouter ?: return
        val selector = routeSelector ?: return
        val found = router.routes
            .filter { route ->
                !route.isDefault &&
                    !route.isBluetooth &&
                    route.isEnabled &&
                    route.matchesSelector(selector)
            }
            .map { route ->
                CastDeviceItem(
                    routeId = route.id,
                    name = route.name.ifBlank { "Cast Device" },
                    description = route.description.orEmpty(),
                    isSelected = route.isSelected
                )
            }
            .distinctBy { it.routeId }

        _state.update { it.copy(devices = found) }
    }

    private fun updateSessionState(session: CastSession?, connected: Boolean) {
        val deviceName = session?.castDevice?.friendlyName
        val vol = runCatching { session?.volume?.toFloat() }.getOrNull()?.coerceIn(0f, 1f)
            ?: _state.value.volume
        _state.update {
            it.copy(
                isConnected = connected,
                connectedDeviceName = if (connected) deviceName else null,
                isRemotePlaying = connected && it.isRemotePlaying,
                isRemoteBuffering = connected && it.isRemoteBuffering,
                isCastingLive = connected && it.isCastingLive,
                nowCastingTitle = if (connected) it.nowCastingTitle else null,
                nowCastingSubtitle = if (connected) it.nowCastingSubtitle else null,
                volume = vol
            )
        }
        refreshRoutes()
    }

    fun selectDevice(routeId: String) {
        val router = mediaRouter ?: return
        val target = router.routes.firstOrNull { it.id == routeId } ?: return
        try {
            target.select()
        } catch (_: Throwable) {
        }
    }

    fun togglePlayPause() {
        val client = currentSession?.remoteMediaClient ?: attachedRemoteClient ?: return
        try {
            if (client.isPlaying) {
                client.pause()
            } else {
                client.play()
            }
        } catch (_: Throwable) {
        }
    }

    fun seekBy(deltaMs: Long) {
        if (_state.value.isCastingLive) return
        val client = currentSession?.remoteMediaClient ?: attachedRemoteClient ?: return
        try {
            val currentPos = client.approximateStreamPosition.coerceAtLeast(0L)
            val duration = client.streamDuration
            val rawTarget = (currentPos + deltaMs).coerceAtLeast(0L)
            val target = if (duration > 0L) rawTarget.coerceAtMost(duration) else rawTarget
            val options = MediaSeekOptions.Builder()
                .setPosition(target)
                .build()
            client.seek(options)
        } catch (_: Throwable) {
        }
    }

    fun disconnect() {
        try {
            castContext?.sessionManager?.endCurrentSession(true)
            mediaRouter?.unselect(MediaRouter.UNSELECT_REASON_STOPPED)
        } catch (_: Throwable) {
        }
        detachSession()
    }

    fun setVolume(volume: Float) {
        val clamped = volume.coerceIn(0f, 1f)
        _state.update { it.copy(volume = clamped) }
        try {
            currentSession?.volume = clamped.toDouble()
        } catch (_: Throwable) {
        }
    }

    fun castAudio(
        url: String,
        title: String,
        subtitle: String,
        artworkUrl: String?,
        isLive: Boolean,
        startPositionMs: Long = 0L
    ): Boolean {
        val session = currentSession ?: castContext?.sessionManager?.currentCastSession ?: return false
        if (!session.isConnected) return false
        val safeUrl = SecurityPolicy.upgradeToSafeHttpsUrl(url) ?: return false

        val cleanTitle = title.ifBlank { "Alive 90.5FM" }
        val cleanSubtitle = subtitle.ifBlank { "Your Sound, Your Community" }

        val metadata = MediaMetadata(MediaMetadata.MEDIA_TYPE_MUSIC_TRACK).apply {
            putString(MediaMetadata.KEY_TITLE, cleanTitle)
            putString(MediaMetadata.KEY_ARTIST, cleanSubtitle)
            SecurityPolicy.upgradeToSafeHttpsUrl(artworkUrl)?.let { art ->
                try {
                    addImage(WebImage(art.toUri()))
                } catch (_: Throwable) {
                }
            }
        }

        val mediaInfo = MediaInfo.Builder(safeUrl)
            .setStreamType(if (isLive) MediaInfo.STREAM_TYPE_LIVE else MediaInfo.STREAM_TYPE_BUFFERED)
            .setContentType(if (isLive) "audio/aac" else "audio/mpeg")
            .setMetadata(metadata)
            .build()

        val loadRequest = MediaLoadRequestData.Builder()
            .setMediaInfo(mediaInfo)
            .setAutoplay(true)
            .apply {
                if (!isLive && startPositionMs > 0L) {
                    setCurrentTime(startPositionMs)
                }
            }
            .build()

        val remoteClient = session.remoteMediaClient ?: return false
        return try {
            hasDispatchedEndForCurrentMedia.set(false)
            hasLoadedMediaInCurrentSession.set(true)
            remoteClient.load(loadRequest)
            if (isLive) {
                lastSyncedLiveSignature = "$cleanTitle|$cleanSubtitle|${artworkUrl.orEmpty()}"
            }
            _state.update {
                it.copy(
                    isCastingLive = isLive,
                    isRemotePlaying = true,
                    isRemoteBuffering = true,
                    nowCastingTitle = cleanTitle,
                    nowCastingSubtitle = cleanSubtitle
                )
            }
            true
        } catch (_: Throwable) {
            false
        }
    }

    /**
     * Updates the active Cast session's displayed show/track metadata cleanly without calling
     * `remoteMediaClient.load()`, which would force the Chromecast receiver to reload the AAC
     * stream and cause a 1-2 second audio dropout between songs.
     */
    fun syncLiveMetadataIfCasting(
        title: String,
        subtitle: String
    ) {
        val current = _state.value
        if (!current.isConnected || !current.isCastingLive) return
        val cleanTitle = title.ifBlank { "Alive 90.5FM" }
        val cleanSubtitle = subtitle.ifBlank { "Your Sound, Your Community" }
        val sig = "$cleanTitle|$cleanSubtitle"
        if (sig == lastSyncedLiveSignature) return
        lastSyncedLiveSignature = sig
        _state.update {
            it.copy(
                nowCastingTitle = cleanTitle,
                nowCastingSubtitle = cleanSubtitle
            )
        }
    }

    fun stopRemotePlayback() {
        try {
            currentSession?.remoteMediaClient?.stop()
        } catch (_: Throwable) {
        }
    }

    fun setDiscoveryActive(active: Boolean) {
        isDiscoveryWanted.set(active)
        if (isReleased.get()) return
        val router = mediaRouter ?: return
        val selector = routeSelector ?: return
        try {
            router.removeCallback(routeCallback)
            if (active) {
                router.addCallback(
                    selector,
                    routeCallback,
                    MediaRouter.CALLBACK_FLAG_REQUEST_DISCOVERY
                )
                refreshRoutes()
            }
        } catch (_: Throwable) {
        }
    }

    fun release() {
        isReleased.set(true)
        isDiscoveryWanted.set(false)
        detachRemoteCallback()
        try {
            mediaRouter?.removeCallback(routeCallback)
            castContext?.sessionManager?.removeSessionManagerListener(sessionListener, CastSession::class.java)
        } catch (_: Throwable) {
        }
    }
}
