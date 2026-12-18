package au.com.alive905.radio.player

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.media.audiofx.LoudnessEnhancer
import android.content.pm.ServiceInfo
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import androidx.annotation.OptIn
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.edit
import androidx.core.net.toUri
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.ForwardingPlayer
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Metadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.AudioTrackAudioOutputProvider
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.upstream.CmcdConfiguration
import androidx.media3.extractor.metadata.icy.IcyInfo
import androidx.media3.extractor.metadata.id3.TextInformationFrame
import androidx.media3.session.CommandButton
import androidx.media3.session.DefaultMediaNotificationProvider
import androidx.media3.session.LibraryResult
import androidx.media3.session.MediaLibraryService
import androidx.media3.session.MediaNotification
import androidx.media3.session.MediaSession
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionError
import androidx.media3.session.SessionResult
import au.com.alive905.radio.MainActivity
import au.com.alive905.radio.R
import au.com.alive905.radio.data.MetaRadioRepository
import au.com.alive905.radio.data.RadioEndpoints
import au.com.alive905.radio.data.ScheduleMatcher
import au.com.alive905.radio.data.PrivateEpisodeDownloadManager
import au.com.alive905.radio.security.PermissionGuard
import au.com.alive905.radio.security.SecurityPolicy
import au.com.alive905.radio.ui.RadioPreferencesStore
import au.com.alive905.radio.tile.Alive905TileService
import au.com.alive905.radio.widget.Alive905GlanceWidget
import com.google.common.collect.ImmutableList
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.concurrent.CopyOnWriteArraySet
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import kotlin.time.Duration.Companion.milliseconds

@OptIn(UnstableApi::class)
class RadioPlaybackService : MediaLibraryService() {

    companion object {
        const val ACTION_STOP_STREAM = "au.com.alive905.radio.ACTION_STOP_STREAM"
        const val ACTION_TOGGLE_LIVE_FROM_TILE = "au.com.alive905.radio.ACTION_TOGGLE_LIVE_FROM_TILE"
        const val ACTION_START_WAKE_UP_ALARM = "au.com.alive905.radio.ACTION_START_WAKE_UP_ALARM"
        const val ACTION_SET_AUDIO_ENHANCEMENTS = "au.com.alive905.radio.ACTION_SET_AUDIO_ENHANCEMENTS"
        const val ACTION_SET_SCRUBBING_MODE = "au.com.alive905.radio.ACTION_SET_SCRUBBING_MODE"
        const val ACTION_JUMP_TO_LIVE_EDGE = "au.com.alive905.radio.ACTION_JUMP_TO_LIVE_EDGE"
        const val EXTRA_STARTED_AS_FOREGROUND = "au.com.alive905.radio.EXTRA_STARTED_AS_FOREGROUND"
        const val EXTRA_VOICE_BOOST = "extra_voice_boost"
        const val EXTRA_TRIM_SILENCE = "extra_trim_silence"
        const val EXTRA_SCRUBBING_ENABLED = "extra_scrubbing_enabled"

        private const val RESUMPTION_PREFS = "alive905_playback_resumption"
        private const val KEY_RESUME_IS_LIVE = "resume_is_live"
        private const val KEY_RESUME_URI = "resume_uri"
        private const val KEY_RESUME_TITLE = "resume_title"
        private const val KEY_RESUME_ARTIST = "resume_artist"
        private const val KEY_RESUME_ARTWORK = "resume_artwork"
        private const val KEY_RESUME_POS_MS = "resume_pos_ms"

        private const val BOOTSTRAP_NOTIFICATION_ID = 1001
        private const val BOOTSTRAP_CHANNEL_ID = "default_channel_id"

        private const val MEDIA_ID_ROOT = "alive905_root"
        private const val MEDIA_ID_LIVE_STREAM = "alive905_live_aac"
        private const val MEDIA_ID_FOLDER_FAVOURITES = "alive905_folder_favourites"
        private const val MEDIA_ID_FOLDER_ON_DEMAND = "alive905_folder_ondemand"
        private const val MEDIA_ID_CLIP_PREFIX = "alive905_clip:"
        private const val MEDIA_ID_FAV_PREFIX = "alive905_fav:"
        private const val MEDIA_ID_SHOW_PREFIX = "alive905_show:"
        private const val TILE_METADATA_POLL_MS = 15_000L
        private const val MAX_AUTO_RECONNECT_ATTEMPTS = 4
    }

    private var mediaLibrarySession: MediaLibrarySession? = null
    private var exoPlayerInstance: ExoPlayer? = null
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val mainHandler = Handler(Looper.getMainLooper())
    private var audioConfirmJob: Job? = null
    private var reconnectJob: Job? = null
    private var tileMetadataPollJob: Job? = null
    private var wakeUpFadeJob: Job? = null
    private var loudnessEnhancer: LoudnessEnhancer? = null
    private var attachedAudioSessionId: Int = C.AUDIO_SESSION_ID_UNSET
    private val voiceBoostEnabled = AtomicBoolean(false)
    private val trimSilenceEnabled = AtomicBoolean(false)

    private val isLiveStreamDesired = AtomicBoolean(false)
    private val isPreparingLiveFromTile = AtomicBoolean(false)
    private val needsReconnectOnNetwork = AtomicBoolean(false)
    private val reconnectAttempts = AtomicInteger(0)

    private var connectivityManager: ConnectivityManager? = null
    private var networkCallback: ConnectivityManager.NetworkCallback? = null

    @OptIn(UnstableApi::class)
    override fun onCreate() {
        super.onCreate()
        try {
            val prefsStore = RadioPreferencesStore(this)
            voiceBoostEnabled.set(prefsStore.loadVoiceBoostEnabled())
            trimSilenceEnabled.set(prefsStore.loadTrimSilenceEnabled())
            val lowDataMode = prefsStore.loadLowDataStreamModeEnabled()

            val baseNotificationProvider = DefaultMediaNotificationProvider.Builder(this)
                .build()
                .apply { setSmallIcon(R.drawable.ic_stat_alive905) }

            setMediaNotificationProvider(object : MediaNotification.Provider {
                override fun getNotificationChannelInfo(): MediaNotification.Provider.NotificationChannelInfo {
                    return baseNotificationProvider.notificationChannelInfo
                }

                override fun createNotification(
                    mediaSession: MediaSession,
                    customLayout: ImmutableList<CommandButton>,
                    actionFactory: MediaNotification.ActionFactory,
                    onDoneChanged: MediaNotification.Provider.Callback
                ): MediaNotification {
                    return baseNotificationProvider.createNotification(
                        mediaSession,
                        customLayout,
                        actionFactory,
                        onDoneChanged
                    )
                }

                override fun handleCustomCommand(
                    session: MediaSession,
                    action: String,
                    extras: Bundle
                ): Boolean {
                    return baseNotificationProvider.handleCustomCommand(session, action, extras)
                }
            })
            val audioAttributes = AudioAttributes.Builder()
                .setUsage(C.USAGE_MEDIA)
                .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
                .build()

            val httpDataSourceFactory = DefaultHttpDataSource.Factory()
                .setAllowCrossProtocolRedirects(false)
                .setUserAgent("Alive905AndroidApp/1.0")
                .setDefaultRequestProperties(mapOf("Icy-MetaData" to "1"))
                .setConnectTimeoutMs(15_000)
                .setReadTimeoutMs(15_000)

            val dataSourceFactory = DefaultDataSource.Factory(this, httpDataSourceFactory)
            val cmcdEnabled = prefsStore.loadCmcdTelemetryEnabled()
            val mediaSourceFactory = DefaultMediaSourceFactory(this)
                .setDataSourceFactory(dataSourceFactory).apply {
                    if (cmcdEnabled) {
                        try {
                            setCmcdConfigurationFactory(CmcdConfiguration.Factory.DEFAULT)
                        } catch (_: Throwable) {
                        }
                    }
                }

            val renderersFactory = object : DefaultRenderersFactory(this) {
                override fun buildAudioSink(
                    context: Context,
                    enableFloatOutput: Boolean,
                    enableAudioOutputPlaybackParams: Boolean
                ): AudioSink {
                    val audioOutputProvider = AudioTrackAudioOutputProvider.Builder(context)
                        .build()
                    return DefaultAudioSink.Builder(context)
                        .setAudioOutputProvider(audioOutputProvider)
                        .setEnableFloatOutput(enableFloatOutput)
                        .build()
                }
            }

            val loadControl = DefaultLoadControl.Builder()
                .setBufferDurationsMs(
                    /* minBufferMs = */ if (lowDataMode) 30_000 else 15_000,
                    /* maxBufferMs = */ if (lowDataMode) 90_000 else 45_000,
                    /* bufferForPlaybackMs = */ if (lowDataMode) 4_000 else 2_500,
                    /* bufferForPlaybackAfterRebufferMs = */ if (lowDataMode) 8_000 else 4_000
                )
                .setPrioritizeTimeOverSizeThresholds(true)
                .build()

            val exoPlayer = ExoPlayer.Builder(this, renderersFactory)
                .setMediaSourceFactory(mediaSourceFactory)
                .setLoadControl(loadControl)
                .setAudioAttributes(audioAttributes, /* handleAudioFocus = */ true)
                .setHandleAudioBecomingNoisy(true)
                .setWakeMode(C.WAKE_MODE_NETWORK)
                .build().apply {
                    try {
                        val offloadPrefs = androidx.media3.common.TrackSelectionParameters.AudioOffloadPreferences.Builder()
                            .setAudioOffloadMode(
                                androidx.media3.common.TrackSelectionParameters.AudioOffloadPreferences.AUDIO_OFFLOAD_MODE_ENABLED
                            )
                            .build()
                        trackSelectionParameters = trackSelectionParameters
                            .buildUpon()
                            .setAudioOffloadPreferences(offloadPrefs)
                            .build()
                    } catch (_: Throwable) {
                    }
                }
            exoPlayerInstance = exoPlayer

            fun refreshTile() {
                Alive905TileService.requestTileUpdate(this@RadioPlaybackService)
                Alive905GlanceWidget.requestWidgetUpdate(this@RadioPlaybackService)
            }

            fun publishPlayerDiagnosticState(errorDetail: String? = null) {
                val stateLabel = when (exoPlayer.playbackState) {
                    Player.STATE_IDLE -> "IDLE"
                    Player.STATE_BUFFERING -> "BUFFERING"
                    Player.STATE_READY -> if (exoPlayer.isPlaying) "PLAYING" else "PAUSED"
                    Player.STATE_ENDED -> "ENDED"
                    else -> "UNKNOWN"
                }
                val currentUri = exoPlayer.currentMediaItem?.localConfiguration?.uri?.toString().orEmpty()
                val sourceLabel = when {
                    isLiveStreamDesired.get() || currentUri == RadioEndpoints.STREAM_URL -> "Live AAC Stream"
                    currentUri.startsWith("file://") -> "On-Demand (Offline Private)"
                    currentUri.isNotBlank() -> "On-Demand (HTTPS Stream)"
                    else -> "No Active Media"
                }
                val reconnectTag = if (LiveStreamMetadataBus.isReconnecting.value) " • Reconnecting" else ""
                LiveStreamMetadataBus.updatePlayerDiagnosticState("$stateLabel • $sourceLabel$reconnectTag")
                if (errorDetail != null) {
                    LiveStreamMetadataBus.updateLastPlayerError(errorDetail)
                } else if (exoPlayer.playbackState == Player.STATE_READY && exoPlayer.isPlaying) {
                    LiveStreamMetadataBus.updateLastPlayerError(null)
                }
            }

            fun confirmRealAudioStreaming() {
                if (!isLiveStreamDesired.get()) return
                if (LiveStreamMetadataBus.isAudioActivelyStreaming.value) return
                audioConfirmJob?.cancel()
                audioConfirmJob = serviceScope.launch {
                    val initialPos = exoPlayer.currentPosition
                    var elapsedChecks = 0
                    while (isActive && isLiveStreamDesired.get() && exoPlayer.isPlaying && exoPlayer.playbackState == Player.STATE_READY) {
                        if (exoPlayer.currentPosition > initialPos || elapsedChecks >= 8) {
                            LiveStreamMetadataBus.setAudioActivelyStreaming(true)
                            LiveStreamMetadataBus.setReconnecting(false)
                            needsReconnectOnNetwork.set(false)
                            reconnectAttempts.set(0)
                            refreshTile()
                            return@launch
                        }
                        elapsedChecks++
                        delay(75.milliseconds)
                    }
                }
            }

            fun scheduleLiveReconnect(delayMs: Long) {
                if (!isLiveStreamDesired.get()) return
                reconnectJob?.cancel()
                LiveStreamMetadataBus.setReconnecting(true)
                refreshTile()
                reconnectJob = serviceScope.launch {
                    delay(delayMs.milliseconds)
                    if (!isActive || !isLiveStreamDesired.get()) {
                        LiveStreamMetadataBus.setReconnecting(false)
                        refreshTile()
                        return@launch
                    }
                    if (!hasValidatedInternet()) {
                        needsReconnectOnNetwork.set(true)
                        return@launch
                    }
                    try {
                        val liveItem = buildLiveRadioMediaItem()
                        exoPlayer.stop()
                        exoPlayer.setMediaItem(liveItem)
                        exoPlayer.setPlaybackSpeed(1.0f)
                        exoPlayer.volume = 1.0f
                        exoPlayer.playWhenReady = true
                        exoPlayer.prepare()
                    } catch (ce: CancellationException) {
                        throw ce
                    } catch (_: Throwable) {
                        needsReconnectOnNetwork.set(true)
                    }
                }
            }

            exoPlayer.addListener(object : Player.Listener {
                override fun onAudioSessionIdChanged(audioSessionId: Int) {
                    applyOnDemandAudioEffects(exoPlayer, !isLiveStreamDesired.get())
                }

                override fun onIsPlayingChanged(isPlaying: Boolean) {
                    publishPlayerDiagnosticState()
                    if (isPlaying) {
                        persistResumptionSnapshot(exoPlayer)
                    }
                    if (isPlaying && exoPlayer.playbackState == Player.STATE_READY) {
                        confirmRealAudioStreaming()
                        refreshTile()
                    } else if (!exoPlayer.playWhenReady) {
                        audioConfirmJob?.cancel()
                        LiveStreamMetadataBus.setAudioConnecting(false)
                        LiveStreamMetadataBus.setAudioActivelyStreaming(false)
                        LiveStreamMetadataBus.setReconnecting(false)
                        refreshTile()
                    }
                }

                override fun onPlaybackSuppressionReasonChanged(playbackSuppressionReason: Int) {
                    publishPlayerDiagnosticState()
                    if (playbackSuppressionReason == Player.PLAYBACK_SUPPRESSION_REASON_UNSUITABLE_AUDIO_OUTPUT) {
                        exoPlayer.playWhenReady = false
                        isLiveStreamDesired.set(false)
                        LiveStreamMetadataBus.setReconnecting(false)
                        LiveStreamMetadataBus.updateLastPlayerError("Playback paused: connect headphones or select an audio output device")
                        refreshTile()
                        return
                    }
                    if (playbackSuppressionReason == Player.PLAYBACK_SUPPRESSION_REASON_TRANSIENT_AUDIO_FOCUS_LOSS) {
                        // Transient interruption (e.g. call or nav prompt): preserve live intent without triggering reconnect banner
                        reconnectJob?.cancel()
                        LiveStreamMetadataBus.setReconnecting(false)
                    } else if (playbackSuppressionReason == Player.PLAYBACK_SUPPRESSION_REASON_NONE &&
                        isLiveStreamDesired.get() &&
                        exoPlayer.playWhenReady
                    ) {
                        // Focus restored: reconnect if stream socket dropped during a long call,
                        // otherwise snap cleanly back to the live broadcast edge
                        LiveStreamMetadataBus.setReconnecting(false)
                        if (exoPlayer.playbackState == Player.STATE_IDLE || exoPlayer.playerError != null) {
                            reconnectAttempts.set(0)
                            scheduleLiveReconnect(300L)
                        } else if (exoPlayer.playbackState == Player.STATE_READY || exoPlayer.playbackState == Player.STATE_BUFFERING) {
                            try {
                                exoPlayer.seekToDefaultPosition()
                            } catch (_: Throwable) {
                            }
                        }
                    }
                }

                override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
                    if (isPreparingLiveFromTile.get()) return
                    if (!playWhenReady) {
                        if (exoPlayer.playbackSuppressionReason == Player.PLAYBACK_SUPPRESSION_REASON_TRANSIENT_AUDIO_FOCUS_LOSS) {
                            LiveStreamMetadataBus.setReconnecting(false)
                            return
                        }
                        isLiveStreamDesired.set(false)
                        needsReconnectOnNetwork.set(false)
                        reconnectJob?.cancel()
                        audioConfirmJob?.cancel()
                        tileMetadataPollJob?.cancel()
                        LiveStreamMetadataBus.setAudioConnecting(false)
                        LiveStreamMetadataBus.setAudioActivelyStreaming(false)
                        LiveStreamMetadataBus.setReconnecting(false)
                        refreshTile()
                    }
                }

                override fun onPlaybackStateChanged(playbackState: Int) {
                    publishPlayerDiagnosticState()
                    if (isPreparingLiveFromTile.get()) return
                    if (playbackState == Player.STATE_READY && exoPlayer.isPlaying) {
                        confirmRealAudioStreaming()
                    } else if (playbackState == Player.STATE_BUFFERING && isLiveStreamDesired.get() && exoPlayer.playWhenReady) {
                        if (!LiveStreamMetadataBus.isAudioActivelyStreaming.value) {
                            LiveStreamMetadataBus.setAudioConnecting(true)
                            refreshTile()
                        }
                    } else if (playbackState == Player.STATE_IDLE || playbackState == Player.STATE_ENDED) {
                        audioConfirmJob?.cancel()
                        LiveStreamMetadataBus.setAudioConnecting(false)
                        LiveStreamMetadataBus.setAudioActivelyStreaming(false)
                        refreshTile()
                    }
                }

                override fun onPlayerError(error: PlaybackException) {
                    val errDetail = buildString {
                        append(error.errorCodeName)
                        error.message?.takeIf { it.isNotBlank() }?.let { append(" — ").append(it) }
                    }
                    publishPlayerDiagnosticState(errorDetail = errDetail)
                    audioConfirmJob?.cancel()
                    LiveStreamMetadataBus.setAudioConnecting(false)
                    LiveStreamMetadataBus.setAudioActivelyStreaming(false)
                    if (isLiveStreamDesired.get()) {
                        if (exoPlayer.playbackSuppressionReason == Player.PLAYBACK_SUPPRESSION_REASON_TRANSIENT_AUDIO_FOCUS_LOSS) {
                            // Do not spin reconnect loops while audio focus is transiently held
                            LiveStreamMetadataBus.setReconnecting(false)
                            refreshTile()
                            return
                        }
                        needsReconnectOnNetwork.set(true)
                        val attempt = reconnectAttempts.incrementAndGet()
                        if (attempt <= MAX_AUTO_RECONNECT_ATTEMPTS && hasValidatedInternet()) {
                            val backoffMs = (1_500L * (1L shl (attempt - 1))).coerceAtMost(10_000L)
                            scheduleLiveReconnect(backoffMs)
                            return
                        } else {
                            // Keep waiting for NetworkCallback.onAvailable() if offline
                            LiveStreamMetadataBus.setReconnecting(!hasValidatedInternet())
                        }
                    }
                    refreshTile()
                }

                override fun onMetadata(metadata: Metadata) {
                    var id3Title = ""
                    var id3Artist = ""
                    for (i in 0 until metadata.length()) {
                        when (val entry = metadata.get(i)) {
                            is IcyInfo -> {
                                val title = entry.title?.trim().orEmpty()
                                if (title.isNotEmpty()) {
                                    LiveStreamMetadataBus.emitIcyTitle(title)
                                }
                            }
                            is TextInformationFrame -> {
                                val value = entry.values.firstOrNull()?.trim().orEmpty()
                                when (entry.id) {
                                    "TIT2" -> if (value.isNotEmpty()) id3Title = value
                                    "TPE1" -> if (value.isNotEmpty()) id3Artist = value
                                }
                            }
                        }
                    }
                    if (id3Title.isNotEmpty()) {
                        LiveStreamMetadataBus.emitIcyTitle(id3Title, artistHint = id3Artist)
                    }
                }
            })

            // Register ConnectivityManager.NetworkCallback for automatic Wi-Fi <-> 4G/5G reconnect
            registerNetworkReconnectCallback {
                mainHandler.post {
                    if (isLiveStreamDesired.get() &&
                        (needsReconnectOnNetwork.get() ||
                            exoPlayer.playbackState == Player.STATE_IDLE ||
                            exoPlayer.playerError != null)
                    ) {
                        reconnectAttempts.set(0)
                        scheduleLiveReconnect(700L)
                    }
                }
            }

            val sessionListeners = CopyOnWriteArraySet<Player.Listener>()
            var overrideMetadata: MediaMetadata? = LiveStreamMetadataBus.displayMetadata.value

            val forwardingPlayer = object : ForwardingPlayer(exoPlayer) {
                override fun addListener(listener: Player.Listener) {
                    sessionListeners.add(listener)
                    super.addListener(listener)
                }

                override fun removeListener(listener: Player.Listener) {
                    sessionListeners.remove(listener)
                    super.removeListener(listener)
                }

                override fun getMediaMetadata(): MediaMetadata {
                    val custom = overrideMetadata ?: return super.getMediaMetadata()
                    val streamReady = LiveStreamMetadataBus.isAudioActivelyStreaming.value ||
                        (exoPlayer.isPlaying && exoPlayer.playbackState == STATE_READY)
                    return if (!isLiveStreamDesired.get() || streamReady) {
                        custom
                    } else {
                        super.getMediaMetadata()
                    }
                }

                override fun isPlaying(): Boolean {
                    if (isLiveStreamDesired.get()) {
                        return LiveStreamMetadataBus.isAudioActivelyStreaming.value &&
                            super.isPlaying() &&
                            exoPlayer.playbackState == STATE_READY
                    }
                    return super.isPlaying()
                }

                private fun prepareValidatedItems(mediaItems: List<MediaItem>): List<MediaItem> {
                    val allowed = mediaItems.filter { item ->
                        val uri = item.localConfiguration?.uri?.toString()
                        SecurityPolicy.isAllowedMediaUri(uri, this@RadioPlaybackService)
                    }
                    if (allowed.isEmpty()) {
                        if (mediaItems.isNotEmpty()) {
                            SecurityPolicy.logDebugWarning("Alive905Svc", "Blocked disallowed media URI")
                        }
                        return emptyList()
                    }
                    val first = allowed.first()
                    val isLive = allowed.any { it.localConfiguration?.uri?.toString() == RadioEndpoints.STREAM_URL }
                    isLiveStreamDesired.set(isLive)
                    needsReconnectOnNetwork.set(false)
                    reconnectAttempts.set(0)
                    reconnectJob?.cancel()
                    wakeUpFadeJob?.cancel()
                    LiveStreamMetadataBus.setReconnecting(false)
                    applyOnDemandAudioEffects(exoPlayer, isOnDemand = !isLive)
                    persistResumptionItem(first, isLive = isLive, positionMs = 0L)
                    return allowed
                }

                override fun setMediaItem(mediaItem: MediaItem) {
                    val allowed = prepareValidatedItems(listOf(mediaItem))
                    if (allowed.isNotEmpty()) {
                        super.setMediaItem(allowed.first())
                    }
                }

                override fun setMediaItem(mediaItem: MediaItem, startPositionMs: Long) {
                    val allowed = prepareValidatedItems(listOf(mediaItem))
                    if (allowed.isNotEmpty()) {
                        super.setMediaItem(allowed.first(), startPositionMs)
                    }
                }

                override fun setMediaItem(mediaItem: MediaItem, resetPosition: Boolean) {
                    val allowed = prepareValidatedItems(listOf(mediaItem))
                    if (allowed.isNotEmpty()) {
                        super.setMediaItem(allowed.first(), resetPosition)
                    }
                }

                override fun setMediaItems(mediaItems: MutableList<MediaItem>) {
                    val allowed = prepareValidatedItems(mediaItems)
                    if (allowed.isNotEmpty()) {
                        super.setMediaItems(allowed.toMutableList())
                    }
                }

                override fun setMediaItems(mediaItems: MutableList<MediaItem>, resetPosition: Boolean) {
                    val allowed = prepareValidatedItems(mediaItems)
                    if (allowed.isNotEmpty()) {
                        super.setMediaItems(allowed.toMutableList(), resetPosition)
                    }
                }

                override fun setMediaItems(
                    mediaItems: MutableList<MediaItem>,
                    startIndex: Int,
                    startPositionMs: Long
                ) {
                    val allowed = prepareValidatedItems(mediaItems)
                    if (allowed.isNotEmpty()) {
                        val safeIdx = startIndex.coerceIn(0, allowed.lastIndex)
                        super.setMediaItems(allowed.toMutableList(), safeIdx, startPositionMs)
                    }
                }

                override fun addMediaItem(mediaItem: MediaItem) {
                    val uri = mediaItem.localConfiguration?.uri?.toString()
                    if (SecurityPolicy.isAllowedMediaUri(uri, this@RadioPlaybackService)) {
                        super.addMediaItem(mediaItem)
                    } else {
                        SecurityPolicy.logDebugWarning("Alive905Svc", "Blocked disallowed media URI")
                    }
                }

                override fun addMediaItem(index: Int, mediaItem: MediaItem) {
                    val uri = mediaItem.localConfiguration?.uri?.toString()
                    if (SecurityPolicy.isAllowedMediaUri(uri, this@RadioPlaybackService)) {
                        super.addMediaItem(index, mediaItem)
                    } else {
                        SecurityPolicy.logDebugWarning("Alive905Svc", "Blocked disallowed media URI")
                    }
                }

                override fun addMediaItems(mediaItems: MutableList<MediaItem>) {
                    val allowed = mediaItems.filter { item ->
                        SecurityPolicy.isAllowedMediaUri(
                            item.localConfiguration?.uri?.toString(),
                            this@RadioPlaybackService
                        )
                    }
                    if (allowed.isNotEmpty()) {
                        super.addMediaItems(allowed.toMutableList())
                    } else if (mediaItems.isNotEmpty()) {
                        SecurityPolicy.logDebugWarning("Alive905Svc", "Blocked disallowed media URI")
                    }
                }

                override fun addMediaItems(index: Int, mediaItems: MutableList<MediaItem>) {
                    val allowed = mediaItems.filter { item ->
                        SecurityPolicy.isAllowedMediaUri(
                            item.localConfiguration?.uri?.toString(),
                            this@RadioPlaybackService
                        )
                    }
                    if (allowed.isNotEmpty()) {
                        super.addMediaItems(index, allowed.toMutableList())
                    } else if (mediaItems.isNotEmpty()) {
                        SecurityPolicy.logDebugWarning("Alive905Svc", "Blocked disallowed media URI")
                    }
                }

                override fun play() {
                    if (isLiveStreamDesired.get()) {
                        // Snap back to live broadcast edge after transient pauses (phone calls, navigation, Bluetooth)
                        seekToDefaultPosition()
                    }
                    super.play()
                }

                override fun stop() {
                    isLiveStreamDesired.set(false)
                    needsReconnectOnNetwork.set(false)
                    reconnectJob?.cancel()
                    audioConfirmJob?.cancel()
                    tileMetadataPollJob?.cancel()
                    wakeUpFadeJob?.cancel()
                    LiveStreamMetadataBus.setReconnecting(false)
                    super.stop()
                }
            }

            serviceScope.launch {
                LiveStreamMetadataBus.isAppHandlingLiveMetadata.collectLatest { appHandling ->
                    if (appHandling) {
                        tileMetadataPollJob?.cancel()
                        tileMetadataPollJob = null
                    }
                }
            }

            fun notifySessionListenersOfMetadata(meta: MediaMetadata?) {
                val target = meta ?: return
                mainHandler.post {
                    sessionListeners.forEach { listener ->
                        try {
                            listener.onMediaMetadataChanged(target)
                        } catch (_: Throwable) {
                        }
                    }
                }
            }

            serviceScope.launch {
                LiveStreamMetadataBus.displayMetadata.collectLatest { updated ->
                    overrideMetadata = updated
                    val streamReady = LiveStreamMetadataBus.isAudioActivelyStreaming.value ||
                        (exoPlayer.isPlaying && exoPlayer.playbackState == Player.STATE_READY)
                    if (updated != null && (!isLiveStreamDesired.get() || streamReady)) {
                        notifySessionListenersOfMetadata(updated)
                    }
                    if (updated != null) {
                        mainHandler.post { refreshTile() }
                    }
                }
            }

            serviceScope.launch {
                LiveStreamMetadataBus.isAudioActivelyStreaming.collectLatest { streaming ->
                    if (streaming && isLiveStreamDesired.get()) {
                        val metaToPublish = overrideMetadata
                            ?: LiveStreamMetadataBus.displayMetadata.value
                            ?: buildLiveRadioMediaItem().mediaMetadata
                        notifySessionListenersOfMetadata(metaToPublish)
                        mainHandler.post {
                            sessionListeners.forEach { listener ->
                                try {
                                    listener.onIsPlayingChanged(true)
                                } catch (_: Throwable) {
                                }
                            }
                        }
                    }
                }
            }

            val launchIntent = Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
            val sessionActivityIntent = PendingIntent.getActivity(
                this,
                0,
                launchIntent,
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            )

            // Custom Lock-Screen & Notification Stop Action + internal Audio Enhancement / Scrubbing commands
            val stopSessionCommand = SessionCommand(ACTION_STOP_STREAM, Bundle.EMPTY)
            val audioEnhanceCommand = SessionCommand(ACTION_SET_AUDIO_ENHANCEMENTS, Bundle.EMPTY)
            val scrubbingModeCommand = SessionCommand(ACTION_SET_SCRUBBING_MODE, Bundle.EMPTY)
            val jumpToLiveCommand = SessionCommand(ACTION_JUMP_TO_LIVE_EDGE, Bundle.EMPTY)
            val stopButton = CommandButton.Builder(CommandButton.ICON_STOP)
                .setDisplayName("Stop")
                .setSessionCommand(stopSessionCommand)
                .build()

            val libraryCallback = object : MediaLibrarySession.Callback {

                override fun onConnect(
                    session: MediaSession,
                    controller: MediaSession.ControllerInfo
                ): MediaSession.ConnectionResult {
                    val cmdBuilder = MediaSession.ConnectionResult.DEFAULT_SESSION_AND_LIBRARY_COMMANDS
                        .buildUpon()
                        .add(stopSessionCommand)
                    if (controller.packageName == packageName) {
                        cmdBuilder
                            .add(audioEnhanceCommand)
                            .add(scrubbingModeCommand)
                            .add(jumpToLiveCommand)
                    }
                    val sessionCommands = cmdBuilder.build()
                    // External controllers (Android Auto, Bluetooth, Lock Screen) can browse & play
                    // items resolved through our whitelisted onAddMediaItems, plus play/pause/stop/seek
                    val playerCommands = MediaSession.ConnectionResult.DEFAULT_PLAYER_COMMANDS
                    @Suppress("DEPRECATION")
                    return MediaSession.ConnectionResult.AcceptedResultBuilder(session)
                        .setAvailableSessionCommands(sessionCommands)
                        .setAvailablePlayerCommands(playerCommands)
                        .setMediaButtonPreferences(listOf(stopButton))
                        .build()
                }

                override fun onCustomCommand(
                    session: MediaSession,
                    controller: MediaSession.ControllerInfo,
                    customCommand: SessionCommand,
                    args: Bundle
                ): ListenableFuture<SessionResult> {
                    when (customCommand.customAction) {
                        ACTION_STOP_STREAM -> {
                            stopPlaybackCleanly()
                            return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
                        }
                        ACTION_SET_AUDIO_ENHANCEMENTS -> {
                            if (controller.packageName == packageName) {
                                voiceBoostEnabled.set(args.getBoolean(EXTRA_VOICE_BOOST, voiceBoostEnabled.get()))
                                trimSilenceEnabled.set(args.getBoolean(EXTRA_TRIM_SILENCE, trimSilenceEnabled.get()))
                                exoPlayerInstance?.let { p ->
                                    applyOnDemandAudioEffects(p, isOnDemand = !isLiveStreamDesired.get())
                                }
                            }
                            return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
                        }
                        ACTION_SET_SCRUBBING_MODE -> {
                            if (controller.packageName == packageName) {
                                val enabled = args.getBoolean(EXTRA_SCRUBBING_ENABLED, false)
                                try {
                                    exoPlayerInstance?.isScrubbingModeEnabled = enabled
                                } catch (_: Throwable) {
                                }
                            }
                            return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
                        }
                        ACTION_JUMP_TO_LIVE_EDGE -> {
                            if (controller.packageName == packageName && isLiveStreamDesired.get()) {
                                try {
                                    exoPlayerInstance?.seekToDefaultPosition()
                                    exoPlayerInstance?.play()
                                    LiveStreamMetadataBus.setReconnecting(false)
                                } catch (_: Throwable) {
                                }
                            }
                            return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
                        }



                    }
                    return super.onCustomCommand(session, controller, customCommand, args)
                }

                @OptIn(UnstableApi::class)
                override fun onPlaybackResumption(
                    mediaSession: MediaSession,
                    controller: MediaSession.ControllerInfo,
                    isForPlayback: Boolean
                ): ListenableFuture<MediaSession.MediaItemsWithStartPosition> {
                    if (isForPlayback && !PermissionGuard.hasNotificationPermission(this@RadioPlaybackService)) {
                        return Futures.immediateFailedFuture(SecurityException("Notification permission required"))
                    }
                    val restored = buildResumptionItems()
                    val isLive = isLiveStreamDesired.get()
                    exoPlayerInstance?.let { p ->
                        applyOnDemandAudioEffects(p, isOnDemand = !isLive)
                        if (isLive) {
                            p.setPlaybackSpeed(1.0f)
                            p.volume = 1.0f
                        }
                    }
                    return Futures.immediateFuture(restored)
                }

                override fun onGetLibraryRoot(
                    session: MediaLibrarySession,
                    browser: MediaSession.ControllerInfo,
                    params: LibraryParams?
                ): ListenableFuture<LibraryResult<MediaItem>> {
                    val rootItem = MediaItem.Builder()
                        .setMediaId(MEDIA_ID_ROOT)
                        .setMediaMetadata(
                            MediaMetadata.Builder()
                                .setTitle("Alive 90.5FM")
                                .setIsBrowsable(true)
                                .setIsPlayable(false)
                                .setMediaType(MediaMetadata.MEDIA_TYPE_FOLDER_MIXED)
                                .build()
                        )
                        .build()
                    return Futures.immediateFuture(LibraryResult.ofItem(rootItem, params))
                }

                override fun onGetChildren(
                    session: MediaLibrarySession,
                    browser: MediaSession.ControllerInfo,
                    parentId: String,
                    page: Int,
                    pageSize: Int,
                    params: LibraryParams?
                ): ListenableFuture<LibraryResult<ImmutableList<MediaItem>>> {
                    val items = when (parentId) {
                        MEDIA_ID_ROOT -> buildRootChildren()
                        MEDIA_ID_FOLDER_FAVOURITES -> buildFavouriteShowItems()
                        MEDIA_ID_FOLDER_ON_DEMAND -> buildOnDemandClipItems()
                        else -> emptyList()
                    }
                    return Futures.immediateFuture(
                        LibraryResult.ofItemList(ImmutableList.copyOf(items), params)
                    )
                }

                override fun onGetItem(
                    session: MediaLibrarySession,
                    browser: MediaSession.ControllerInfo,
                    mediaId: String
                ): ListenableFuture<LibraryResult<MediaItem>> {
                    val resolved = resolveTrustedLibraryItem(mediaId)
                    return Futures.immediateFuture(
                        resolved?.let { LibraryResult.ofItem(it, null) }
                            ?: LibraryResult.ofError(SessionError.ERROR_BAD_VALUE)
                    )
                }

                override fun onSearch(
                    session: MediaLibrarySession,
                    browser: MediaSession.ControllerInfo,
                    query: String,
                    params: LibraryParams?
                ): ListenableFuture<LibraryResult<Void>> {
                    val count = searchLibraryItems(query).size
                    session.notifySearchResultChanged(browser, query, count, params)
                    return Futures.immediateFuture(LibraryResult.ofVoid(params))
                }

                override fun onGetSearchResult(
                    session: MediaLibrarySession,
                    browser: MediaSession.ControllerInfo,
                    query: String,
                    page: Int,
                    pageSize: Int,
                    params: LibraryParams?
                ): ListenableFuture<LibraryResult<ImmutableList<MediaItem>>> {
                    val all = searchLibraryItems(query)
                    val from = (page * pageSize).coerceAtLeast(0)
                    val slice = if (from >= all.size) {
                        emptyList()
                    } else {
                        all.subList(from, (from + pageSize).coerceAtMost(all.size))
                    }
                    return Futures.immediateFuture(
                        LibraryResult.ofItemList(ImmutableList.copyOf(slice), params)
                    )
                }

                override fun onAddMediaItems(
                    mediaSession: MediaSession,
                    controller: MediaSession.ControllerInfo,
                    mediaItems: MutableList<MediaItem>
                ): ListenableFuture<MutableList<MediaItem>> {
                    val resolved = mediaItems.mapNotNull { item ->
                        if (controller.packageName == packageName) {
                            val uri = item.localConfiguration?.uri?.toString()
                            if (SecurityPolicy.isAllowedMediaUri(uri, this@RadioPlaybackService)) item else resolveTrustedLibraryItem(item.mediaId)
                        } else {
                            resolveTrustedLibraryItem(item.mediaId)
                        }
                    }.toMutableList()
                    val isLive = resolved.any { it.localConfiguration?.uri?.toString() == RadioEndpoints.STREAM_URL }
                    isLiveStreamDesired.set(isLive)
                    wakeUpFadeJob?.cancel()
                    LiveStreamMetadataBus.setReconnecting(false)
                    exoPlayerInstance?.let { p ->
                        applyOnDemandAudioEffects(p, isOnDemand = !isLive)
                        if (isLive) {
                            p.setPlaybackSpeed(1.0f)
                            p.volume = 1.0f
                        }
                    }
                    return Futures.immediateFuture(resolved)
                }

                @Deprecated("Deprecated in Java")
                @Suppress("DEPRECATION")
                override fun onPlaybackResumption(
                    mediaSession: MediaSession,
                    controller: MediaSession.ControllerInfo
                ): ListenableFuture<MediaSession.MediaItemsWithStartPosition> =
                    onPlaybackResumption(mediaSession, controller, isForPlayback = true)
            }

            mediaLibrarySession = MediaLibrarySession.Builder(this, forwardingPlayer, libraryCallback)
                .setSessionActivity(sessionActivityIntent)
                .setMediaButtonPreferences(listOf(stopButton))
                .build()
        } catch (t: Throwable) {
            SecurityPolicy.logDebugError("Alive905Svc", "Failed initializing RadioPlaybackService", t)
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_TOGGLE_LIVE_FROM_TILE -> {
                val startedAsForeground = intent.getBooleanExtra(EXTRA_STARTED_AS_FOREGROUND, false)
                if (startedAsForeground) {
                    promoteToForegroundForBootstrap()
                }
                toggleLiveFromTile(startedAsForeground = startedAsForeground)
                return START_NOT_STICKY
            }
            ACTION_START_WAKE_UP_ALARM -> {
                promoteToForegroundForBootstrap()
                startWakeUpRadioAlarm()
                return START_NOT_STICKY
            }
            ACTION_STOP_STREAM -> {
                stopPlaybackCleanly()
                stopSelf()
                return START_NOT_STICKY
            }
        }
        return super.onStartCommand(intent, flags, startId)
    }

    private fun promoteToForegroundForBootstrap() {
        try {
            val nm = getSystemService(NotificationManager::class.java)
            if (nm != null && nm.getNotificationChannel(BOOTSTRAP_CHANNEL_ID) == null) {
                val channel = NotificationChannel(
                    BOOTSTRAP_CHANNEL_ID,
                    getString(R.string.app_name),
                    NotificationManager.IMPORTANCE_LOW
                ).apply {
                    setShowBadge(false)
                }
                nm.createNotificationChannel(channel)
            }

            val openIntent = Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
            val openPi = PendingIntent.getActivity(
                this,
                0,
                openIntent,
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
            )

            val notification = NotificationCompat.Builder(this, BOOTSTRAP_CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_stat_alive905)
                .setContentTitle(getString(R.string.app_name))
                .setContentText(getString(R.string.notification_connecting))
                .setContentIntent(openPi)
                .setSilent(true)
                .setOngoing(true)
                .setCategory(NotificationCompat.CATEGORY_TRANSPORT)
                .build()

            val fgsType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
            } else {
                0
            }
            ServiceCompat.startForeground(this, BOOTSTRAP_NOTIFICATION_ID, notification, fgsType)
        } catch (t: Throwable) {
            SecurityPolicy.logDebugError("Alive905Svc", "Bootstrap foreground notification skipped", t)
        }
    }

    private fun toggleLiveFromTile(startedAsForeground: Boolean = false) {
        val player = exoPlayerInstance
        if (player == null) {
            if (startedAsForeground) {
                try {
                    ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
                } catch (_: Throwable) {
                }
                stopSelf()
            }
            return
        }
        val isLiveCurrentlyActive = isLiveStreamDesired.get() &&
            (player.isPlaying || player.playbackState == Player.STATE_BUFFERING || player.playWhenReady || needsReconnectOnNetwork.get())
        if (isLiveCurrentlyActive) {
            stopPlaybackCleanly()
        } else {
            if (!PermissionGuard.hasNotificationPermission(this)) {
                if (startedAsForeground) {
                    try {
                        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
                    } catch (_: Throwable) {
                    }
                    stopSelf()
                }
                return
            }
            val liveItem = buildLiveRadioMediaItem()
            isPreparingLiveFromTile.set(true)
            isLiveStreamDesired.set(true)
            needsReconnectOnNetwork.set(false)
            reconnectAttempts.set(0)
            applyOnDemandAudioEffects(player, isOnDemand = false)
            LiveStreamMetadataBus.setReconnecting(false)
            LiveStreamMetadataBus.setAudioConnecting(true)
            LiveStreamMetadataBus.updateDisplayMetadata(null)
            Alive905GlanceWidget.requestWidgetUpdate(this)
            try {
                player.stop()
                player.clearMediaItems()
                player.setMediaItem(liveItem)
                player.setPlaybackSpeed(1.0f)
                player.volume = 1.0f
                player.playWhenReady = true
                player.prepare()
            } finally {
                isPreparingLiveFromTile.set(false)
            }

            // Fetch live show/song metadata immediately and keep polling every 15s
            // while Quick Settings Tile playback runs without MainActivity open.
            startTileMetadataPolling()
        }
    }

    private fun startTileMetadataPolling() {
        tileMetadataPollJob?.cancel()
        tileMetadataPollJob = serviceScope.launch(Dispatchers.IO) {
            val repo = MetaRadioRepository()
            while (isActive && isLiveStreamDesired.get() && !LiveStreamMetadataBus.isAppHandlingLiveMetadata.value) {
                try {
                    repo.fetchStationNow().onSuccess { nowData ->
                        val rawSong = nowData.nowTrack
                        val activeSong = if (rawSong != null && repo.needsAlbumArtLookup(rawSong)) {
                            repo.enrichLiveTrack(rawSong)
                        } else {
                            rawSong
                        }
                        val show = nowData.currentProgram
                        val showName = show?.name?.trim().orEmpty()
                        if (showName.isNotEmpty()) {
                            LiveStreamMetadataBus.updateCurrentShowName(showName)
                        }
                        val songLine = activeSong?.let { song ->
                            val t = song.title.trim()
                            val a = song.artist.trim()
                            when {
                                t.isNotEmpty() && a.isNotEmpty() -> "$t — $a"
                                t.isNotEmpty() -> t
                                a.isNotEmpty() -> a
                                else -> ""
                            }
                        }.orEmpty()
                        val presenterLabel = show?.presenter?.trim()?.takeIf { it.isNotEmpty() }?.let { "with $it" }
                        val title = showName.ifBlank {
                            songLine.ifBlank { "Alive 90.5FM Live" }
                        }
                        val artist = when {
                            showName.isNotBlank() && songLine.isNotEmpty() -> songLine
                            showName.isNotBlank() && presenterLabel != null -> presenterLabel
                            showName.isNotBlank() -> "Your Sound, Your Community"
                            presenterLabel != null -> presenterLabel
                            else -> "Your Sound, Your Community"
                        }
                        val artUrl = activeSong?.artworkUrl ?: show?.imageUrl
                        val builder = MediaMetadata.Builder()
                            .setTitle(title)
                            .setArtist(artist)
                            .setStation("Alive 90.5FM")
                        if (showName.isNotEmpty()) {
                            builder.setSubtitle(showName)
                        }
                        val albumOrShow = activeSong?.album?.takeIf { it.isNotBlank() }
                            ?: showName.takeIf { it.isNotBlank() }
                        if (albumOrShow != null) {
                            builder.setAlbumTitle(albumOrShow)
                        }
                        SecurityPolicy.upgradeToSafeHttpsUrl(artUrl)?.let { safeArt ->
                            try {
                                builder.setArtworkUri(safeArt.toUri())
                            } catch (_: Throwable) {
                            }
                        }
                        LiveStreamMetadataBus.updateDisplayMetadata(builder.build())
                        Alive905TileService.requestTileUpdate(this@RadioPlaybackService)
                        Alive905GlanceWidget.requestWidgetUpdate(this@RadioPlaybackService)
                    }
                } catch (ce: CancellationException) {
                    throw ce
                } catch (_: Throwable) {
                }
                delay(TILE_METADATA_POLL_MS.milliseconds)
            }
        }
    }

    private fun searchLibraryItems(rawQuery: String): List<MediaItem> {
        val normQuery = ScheduleMatcher.normalizeTitle(rawQuery)
        if (normQuery.isEmpty() || normQuery.contains("alive") || normQuery.contains("905") || normQuery.contains("live")) {
            return listOf(buildLiveRadioMediaItem())
        }
        val matches = mutableListOf<MediaItem>()

        // 1. Matching cached On-Demand clips
        LiveStreamMetadataBus.cachedOnDemandClips.value
            .filter { entry ->
                val clipNorm = ScheduleMatcher.normalizeTitle(entry.clip.displayTitleForShow(entry.showName))
                val showNorm = ScheduleMatcher.normalizeTitle(entry.showName)
                clipNorm.contains(normQuery) || showNorm.contains(normQuery)
            }
            .take(8)
            .forEach { entry ->
                val safeUrl = SecurityPolicy.upgradeToSafeHttpsUrl(entry.clip.audioUrl)
                if (safeUrl != null && SecurityPolicy.isAllowedMediaUri(safeUrl)) {
                    val metaBuilder = MediaMetadata.Builder()
                        .setTitle(entry.clip.displayTitleForShow(entry.showName))
                        .setArtist(entry.showName)
                        .setStation("Alive 90.5FM On Demand")
                        .setIsBrowsable(false)
                        .setIsPlayable(true)
                        .setMediaType(MediaMetadata.MEDIA_TYPE_PODCAST_EPISODE)
                    SecurityPolicy.upgradeToSafeHttpsUrl(entry.clip.imageUrl)?.let { img ->
                        try {
                            metaBuilder.setArtworkUri(img.toUri())
                        } catch (_: Throwable) {
                        }
                    }
                    matches.add(
                        MediaItem.Builder()
                            .setMediaId("$MEDIA_ID_CLIP_PREFIX${entry.clip.id}")
                            .setUri(safeUrl)
                            .setMediaMetadata(metaBuilder.build())
                            .build()
                    )
                }
            }

        // 2. Matching catalog / favourite shows
        val catalogPool = (LiveStreamMetadataBus.allProgramsCatalog.value + LiveStreamMetadataBus.favouriteShows.value)
            .distinctBy { it.id }
        catalogPool
            .filter { show ->
                ScheduleMatcher.normalizeTitle(show.name).contains(normQuery) ||
                    show.presenters.any { ScheduleMatcher.normalizeTitle(it.name).contains(normQuery) }
            }
            .take(6)
            .forEach { show ->
                val slotText = show.scheduleSlots.firstOrNull()?.formattedLabel().orEmpty()
                val metaBuilder = MediaMetadata.Builder()
                    .setTitle(show.name)
                    .setArtist(slotText.ifBlank { show.showType.ifBlank { "Alive 90.5FM" } })
                    .setStation("Alive 90.5FM")
                    .setIsBrowsable(false)
                    .setIsPlayable(true)
                    .setMediaType(MediaMetadata.MEDIA_TYPE_RADIO_STATION)
                SecurityPolicy.upgradeToSafeHttpsUrl(show.imageUrl)?.let { img ->
                    try {
                        metaBuilder.setArtworkUri(img.toUri())
                    } catch (_: Throwable) {
                    }
                }
                matches.add(
                    MediaItem.Builder()
                        .setMediaId("$MEDIA_ID_SHOW_PREFIX${show.id}")
                        .setUri(RadioEndpoints.STREAM_URL)
                        .setMediaMetadata(metaBuilder.build())
                        .build()
                )
            }

        return matches.ifEmpty { listOf(buildLiveRadioMediaItem()) }
    }

    private fun stopPlaybackCleanly() {
        isLiveStreamDesired.set(false)
        needsReconnectOnNetwork.set(false)
        reconnectJob?.cancel()
        audioConfirmJob?.cancel()
        tileMetadataPollJob?.cancel()
        wakeUpFadeJob?.cancel()
        LiveStreamMetadataBus.setReconnecting(false)
        LiveStreamMetadataBus.setAudioConnecting(false)
        LiveStreamMetadataBus.setAudioActivelyStreaming(false)
        LiveStreamMetadataBus.updatePlayerDiagnosticState("IDLE • Stopped")
        LiveStreamMetadataBus.clearLastPlayerError()
        LiveStreamMetadataBus.clearIcy()
        LiveStreamMetadataBus.updateDisplayMetadata(null)
        exoPlayerInstance?.let { player ->
            player.volume = 1.0f
            player.playWhenReady = false
            player.stop()
            player.clearMediaItems()
        }
        try {
            ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
            getSystemService(NotificationManager::class.java)?.cancel(BOOTSTRAP_NOTIFICATION_ID)
        } catch (_: Throwable) {
        }
        PrivateEpisodeDownloadManager.cleanupTemporaryPlaybackFiles(cacheDir)
        LiveStreamMetadataBus.notifyExternalStop()
        Alive905TileService.requestTileUpdate(this)
        Alive905GlanceWidget.requestWidgetUpdate(this)
    }

    private fun buildLiveRadioMediaItem(): MediaItem {
        val currentMeta = LiveStreamMetadataBus.displayMetadata.value
        val showName = LiveStreamMetadataBus.currentShowName.value?.takeIf { it.isNotBlank() }
        val rawMetaTitle = currentMeta?.title?.toString()?.trim()?.takeIf { it.isNotEmpty() }
        val rawMetaArtist = currentMeta?.artist?.toString()?.trim()?.takeIf { it.isNotEmpty() }
        val title = showName
            ?: rawMetaTitle
            ?: "Alive 90.5FM Live"
        val artist = when {
            showName != null && rawMetaTitle != null && !rawMetaTitle.equals(showName, ignoreCase = true) -> rawMetaTitle
            rawMetaArtist != null -> rawMetaArtist
            else -> "Your Sound, Your Community"
        }
        val metaBuilder = MediaMetadata.Builder()
            .setTitle(title)
            .setArtist(artist)
            .setStation("Alive 90.5FM")
            .setIsBrowsable(false)
            .setIsPlayable(true)
            .setMediaType(MediaMetadata.MEDIA_TYPE_RADIO_STATION)
        if (showName != null) {
            metaBuilder.setSubtitle(showName)
        }
        currentMeta?.artworkUri?.let { metaBuilder.setArtworkUri(it) }
        return MediaItem.Builder()
            .setMediaId(MEDIA_ID_LIVE_STREAM)
            .setUri(RadioEndpoints.STREAM_URL)
            .setMediaMetadata(metaBuilder.build())
            .build()
    }

    private fun buildRootChildren(): List<MediaItem> = listOf(
        buildLiveRadioMediaItem(),
        MediaItem.Builder()
            .setMediaId(MEDIA_ID_FOLDER_FAVOURITES)
            .setMediaMetadata(
                MediaMetadata.Builder()
                    .setTitle("Favourite Shows")
                    .setSubtitle("Your starred Alive 90.5FM programs")
                    .setIsBrowsable(true)
                    .setIsPlayable(false)
                    .setMediaType(MediaMetadata.MEDIA_TYPE_FOLDER_RADIO_STATIONS)
                    .build()
            )
            .build(),
        MediaItem.Builder()
            .setMediaId(MEDIA_ID_FOLDER_ON_DEMAND)
            .setMediaMetadata(
                MediaMetadata.Builder()
                    .setTitle("Latest On-Demand")
                    .setSubtitle("Recent Alive 90.5FM episodes")
                    .setIsBrowsable(true)
                    .setIsPlayable(false)
                    .setMediaType(MediaMetadata.MEDIA_TYPE_FOLDER_PODCASTS)
                    .build()
            )
            .build()
    )

    private fun buildFavouriteShowItems(): List<MediaItem> {
        val favs = LiveStreamMetadataBus.favouriteShows.value
        if (favs.isEmpty()) return listOf(buildLiveRadioMediaItem())
        return favs.map { show ->
            val slotText = show.scheduleSlots.firstOrNull()?.formattedLabel().orEmpty()
            val metaBuilder = MediaMetadata.Builder()
                .setTitle(show.name)
                .setArtist(slotText.ifBlank { show.showType.ifBlank { "Alive 90.5FM" } })
                .setStation("Alive 90.5FM")
                .setIsBrowsable(false)
                .setIsPlayable(true)
                .setMediaType(MediaMetadata.MEDIA_TYPE_RADIO_STATION)
            SecurityPolicy.upgradeToSafeHttpsUrl(show.imageUrl)?.let { img ->
                try {
                    metaBuilder.setArtworkUri(img.toUri())
                } catch (_: Throwable) {
                }
            }
            MediaItem.Builder()
                .setMediaId("$MEDIA_ID_FAV_PREFIX${show.id}")
                .setUri(RadioEndpoints.STREAM_URL)
                .setMediaMetadata(metaBuilder.build())
                .build()
        }
    }

    private fun buildOnDemandClipItems(): List<MediaItem> {
        val entries = LiveStreamMetadataBus.cachedOnDemandClips.value
        return entries.mapNotNull { entry ->
            val safeUrl = SecurityPolicy.upgradeToSafeHttpsUrl(entry.clip.audioUrl) ?: return@mapNotNull null
            if (!SecurityPolicy.isAllowedMediaUri(safeUrl)) return@mapNotNull null
            val metaBuilder = MediaMetadata.Builder()
                .setTitle(entry.clip.displayTitleForShow(entry.showName))
                .setArtist(entry.showName)
                .setStation("Alive 90.5FM On Demand")
                .setIsBrowsable(false)
                .setIsPlayable(true)
                .setMediaType(MediaMetadata.MEDIA_TYPE_PODCAST_EPISODE)
            SecurityPolicy.upgradeToSafeHttpsUrl(entry.clip.imageUrl)?.let { img ->
                try {
                    metaBuilder.setArtworkUri(img.toUri())
                } catch (_: Throwable) {
                }
            }
            MediaItem.Builder()
                .setMediaId("$MEDIA_ID_CLIP_PREFIX${entry.clip.id}")
                .setUri(safeUrl)
                .setMediaMetadata(metaBuilder.build())
                .build()
        }
    }

    private fun resolveTrustedLibraryItem(mediaId: String): MediaItem? {
        return when {
            mediaId == MEDIA_ID_LIVE_STREAM || mediaId.startsWith(MEDIA_ID_FAV_PREFIX) || mediaId.startsWith(MEDIA_ID_SHOW_PREFIX) -> {
                buildLiveRadioMediaItem()
            }
            mediaId.startsWith(MEDIA_ID_CLIP_PREFIX) -> {
                val clipId = mediaId.removePrefix(MEDIA_ID_CLIP_PREFIX)
                val entry = LiveStreamMetadataBus.cachedOnDemandClips.value
                    .firstOrNull { it.clip.id == clipId }
                    ?: return null
                val safeUrl = SecurityPolicy.upgradeToSafeHttpsUrl(entry.clip.audioUrl) ?: return null
                if (!SecurityPolicy.isAllowedMediaUri(safeUrl)) return null
                val clipMetaBuilder = MediaMetadata.Builder()
                    .setTitle(entry.clip.displayTitleForShow(entry.showName))
                    .setArtist(entry.showName)
                    .setStation("Alive 90.5FM On Demand")
                    .setIsBrowsable(false)
                    .setIsPlayable(true)
                    .setMediaType(MediaMetadata.MEDIA_TYPE_PODCAST_EPISODE)
                SecurityPolicy.upgradeToSafeHttpsUrl(entry.clip.imageUrl)?.let { img ->
                    try {
                        clipMetaBuilder.setArtworkUri(img.toUri())
                    } catch (_: Throwable) {
                    }
                }
                MediaItem.Builder()
                    .setMediaId(mediaId)
                    .setUri(safeUrl)
                    .setMediaMetadata(clipMetaBuilder.build())
                    .build()
            }
            else -> null
        }
    }

    private fun registerNetworkReconnectCallback(onNetworkRestored: () -> Unit) {
        try {
            val cm = getSystemService(CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return
            connectivityManager = cm
            val cb = object : ConnectivityManager.NetworkCallback() {
                override fun onAvailable(network: Network) {
                    onNetworkRestored()
                }

                override fun onLost(network: Network) {
                    if (isLiveStreamDesired.get()) {
                        needsReconnectOnNetwork.set(true)
                    }
                }
            }
            networkCallback = cb
            cm.registerDefaultNetworkCallback(cb)
        } catch (_: Throwable) {
        }
    }

    private fun hasValidatedInternet(): Boolean {
        return try {
            val cm = connectivityManager ?: (getSystemService(CONNECTIVITY_SERVICE) as? ConnectivityManager)
            val active = cm?.activeNetwork ?: return false
            val caps = cm.getNetworkCapabilities(active) ?: return false
            caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
        } catch (_: Throwable) {
            true
        }
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaLibrarySession? {
        return runCatching { mediaLibrarySession }.getOrNull()
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        val player = mediaLibrarySession?.player
        if (player == null || !player.playWhenReady) {
            stopSelf()
        }
    }

    override fun onDestroy() {
        try {
            networkCallback?.let { connectivityManager?.unregisterNetworkCallback(it) }
        } catch (_: Throwable) {
        }
        networkCallback = null
        mainHandler.removeCallbacksAndMessages(null)
        reconnectJob?.cancel()
        audioConfirmJob?.cancel()
        tileMetadataPollJob?.cancel()
        wakeUpFadeJob?.cancel()
        releaseLoudnessEnhancer()
        LiveStreamMetadataBus.setReconnecting(false)
        LiveStreamMetadataBus.setAudioConnecting(false)
        LiveStreamMetadataBus.setAudioActivelyStreaming(false)
        Alive905TileService.requestTileUpdate(this)
        Alive905GlanceWidget.requestWidgetUpdate(this)
        serviceScope.cancel()
        mediaLibrarySession?.run {
            player.release()
            release()
            mediaLibrarySession = null
        }
        PrivateEpisodeDownloadManager.cleanupTemporaryPlaybackFiles(cacheDir)
        exoPlayerInstance = null
        super.onDestroy()
    }

    @OptIn(UnstableApi::class)
    private fun applyOnDemandAudioEffects(player: ExoPlayer, isOnDemand: Boolean) {
        try {
            player.skipSilenceEnabled = isOnDemand && trimSilenceEnabled.get()
        } catch (_: Throwable) {
        }
        try {
            val shouldBoost = isOnDemand && voiceBoostEnabled.get()
            if (!shouldBoost) {
                loudnessEnhancer?.enabled = false
                releaseLoudnessEnhancer()
                return
            }
            val sessionId = player.audioSessionId
            if (sessionId == C.AUDIO_SESSION_ID_UNSET || sessionId <= 0) {
                loudnessEnhancer?.enabled = false
                return
            }
            if (loudnessEnhancer == null || attachedAudioSessionId != sessionId) {
                releaseLoudnessEnhancer()
                loudnessEnhancer = LoudnessEnhancer(sessionId)
                attachedAudioSessionId = sessionId
            }
            loudnessEnhancer?.setTargetGain(650)
            loudnessEnhancer?.enabled = true
        } catch (_: Throwable) {
        }
    }

    private fun releaseLoudnessEnhancer() {
        try {
            loudnessEnhancer?.release()
        } catch (_: Throwable) {
        }
        loudnessEnhancer = null
        attachedAudioSessionId = C.AUDIO_SESSION_ID_UNSET
    }

    private fun startWakeUpRadioAlarm() {
        val player = exoPlayerInstance
        if (player == null || !PermissionGuard.hasNotificationPermission(this)) {
            try {
                ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
            } catch (_: Throwable) {
            }
            stopSelf()
            return
        }
        val liveItem = buildLiveRadioMediaItem()
        isPreparingLiveFromTile.set(true)
        isLiveStreamDesired.set(true)
        needsReconnectOnNetwork.set(false)
        reconnectAttempts.set(0)
        wakeUpFadeJob?.cancel()
        applyOnDemandAudioEffects(player, isOnDemand = false)
        LiveStreamMetadataBus.setReconnecting(false)
        LiveStreamMetadataBus.setAudioConnecting(true)
        LiveStreamMetadataBus.updateDisplayMetadata(liveItem.mediaMetadata)
        Alive905GlanceWidget.requestWidgetUpdate(this)
        try {
            player.stop()
            player.clearMediaItems()
            player.setMediaItem(liveItem)
            player.setPlaybackSpeed(1.0f)
            player.volume = 0.08f
            player.playWhenReady = true
            player.prepare()
        } finally {
            isPreparingLiveFromTile.set(false)
        }
        persistResumptionItem(liveItem, isLive = true, positionMs = 0L)
        startTileMetadataPolling()
        Alive905TileService.requestTileUpdate(this)

        wakeUpFadeJob = serviceScope.launch {
            val steps = 24
            for (step in 1..steps) {
                delay(500L.milliseconds)
                if (!isActive || !isLiveStreamDesired.get()) break
                val targetVol = (0.08f + (0.92f * step / steps.toFloat())).coerceIn(0.08f, 1.0f)
                exoPlayerInstance?.volume = targetVol
            }
        }
    }

    private fun persistResumptionSnapshot(player: ExoPlayer) {
        val item = player.currentMediaItem ?: return
        val uri = item.localConfiguration?.uri?.toString().orEmpty()
        if (uri.isBlank()) return
        val isLive = uri == RadioEndpoints.STREAM_URL
        val pos = if (isLive) 0L else player.currentPosition.coerceAtLeast(0L)
        persistResumptionItem(item, isLive = isLive, positionMs = pos)
    }

    private fun persistResumptionItem(item: MediaItem, isLive: Boolean, positionMs: Long) {
        val uri = item.localConfiguration?.uri?.toString().orEmpty()
        if (uri.isBlank() || uri.startsWith("file://")) {
            if (!isLive) return
        }
        val meta = item.mediaMetadata
        getSharedPreferences(RESUMPTION_PREFS, MODE_PRIVATE).edit {
            putBoolean(KEY_RESUME_IS_LIVE, isLive)
            putString(KEY_RESUME_URI, uri)
            putString(KEY_RESUME_TITLE, meta.title?.toString().orEmpty())
            putString(KEY_RESUME_ARTIST, meta.artist?.toString().orEmpty())
            putString(KEY_RESUME_ARTWORK, meta.artworkUri?.toString().orEmpty())
            putLong(KEY_RESUME_POS_MS, positionMs)
        }
    }

    @OptIn(UnstableApi::class)
    private fun buildResumptionItems(): MediaSession.MediaItemsWithStartPosition {
        val prefs = getSharedPreferences(RESUMPTION_PREFS, MODE_PRIVATE)
        val wasLive = prefs.getBoolean(KEY_RESUME_IS_LIVE, true)
        val savedUri = prefs.getString(KEY_RESUME_URI, null)?.trim().orEmpty()
        val savedPos = prefs.getLong(KEY_RESUME_POS_MS, 0L).coerceAtLeast(0L)

        if (!wasLive && SecurityPolicy.isAllowedMediaUri(savedUri)) {
            val title = prefs.getString(KEY_RESUME_TITLE, null).orEmpty().ifBlank { "Alive 90.5FM On Demand" }
            val artist = prefs.getString(KEY_RESUME_ARTIST, null).orEmpty().ifBlank { "Alive 90.5FM" }
            val art = prefs.getString(KEY_RESUME_ARTWORK, null).orEmpty()
            val metaBuilder = MediaMetadata.Builder()
                .setTitle(title)
                .setArtist(artist)
                .setStation("Alive 90.5FM On Demand")
                .setIsBrowsable(false)
                .setIsPlayable(true)
            SecurityPolicy.upgradeToSafeHttpsUrl(art)?.let { safeArt ->
                try {
                    metaBuilder.setArtworkUri(safeArt.toUri())
                } catch (_: Throwable) {
                }
            }
            val item = MediaItem.Builder()
                .setUri(savedUri)
                .setMediaMetadata(metaBuilder.build())
                .build()
            isLiveStreamDesired.set(false)
            return MediaSession.MediaItemsWithStartPosition(listOf(item), 0, savedPos)
        }

        isLiveStreamDesired.set(true)
        return MediaSession.MediaItemsWithStartPosition(listOf(buildLiveRadioMediaItem()), 0, C.TIME_UNSET)
    }
}
