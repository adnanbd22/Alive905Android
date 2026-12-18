package au.com.alive905.radio.ui

import android.app.Application
import android.content.ComponentName
import android.os.Bundle
import androidx.media3.common.C
import android.os.Looper
import android.os.Handler
import android.os.Build
import android.media.AudioManager
import android.media.AudioDeviceInfo
import android.media.AudioDeviceCallback
import android.content.Context
import androidx.core.net.toUri
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionToken
import au.com.alive905.radio.cast.CastController
import au.com.alive905.radio.data.BroadcastMode
import au.com.alive905.radio.data.MetaRadioRepository
import android.net.Uri
import au.com.alive905.radio.data.OmnyClipInfo
import au.com.alive905.radio.data.OnDemandEpisodeNavigator
import au.com.alive905.radio.data.PrivateEpisodeDownloadManager
import au.com.alive905.radio.data.QueuedEpisodeItem
import au.com.alive905.radio.data.RadioEndpoints
import au.com.alive905.radio.data.ScheduleMatcher
import au.com.alive905.radio.data.StationCacheStorage
import au.com.alive905.radio.data.StationNowData
import au.com.alive905.radio.data.TrackInfo
import au.com.alive905.radio.player.LiveStreamMetadataBus
import au.com.alive905.radio.player.RadioPlaybackService
import au.com.alive905.radio.security.PermissionGuard
import au.com.alive905.radio.security.SecurityPolicy
import au.com.alive905.radio.tile.Alive905TileService
import au.com.alive905.radio.widget.Alive905GlanceWidget
import com.google.common.util.concurrent.ListenableFuture
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.guava.await
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong
import java.util.concurrent.atomic.AtomicReference
import kotlin.random.Random
import kotlin.time.Duration.Companion.milliseconds

/**
 * Coordinates Media3 MediaController playback, live/on-demand mutual exclusion, hands-free
 * next-episode autoplay, sleep timer with fade-out, real-time stationnow & ICY polling,
 * iTunes album art enrichment, and Chromecast handoff.
 */
internal class PlaybackSessionController(
    private val application: Application,
    private val repository: MetaRadioRepository,
    private val cacheStorage: StationCacheStorage,
    private val prefsStore: RadioPreferencesStore,
    private val catalogSync: CatalogSyncManager,
    private val episodeDownloadManager: PrivateEpisodeDownloadManager,
    private val _uiState: MutableStateFlow<RadioUiState>,
    private val scope: CoroutineScope
) {
    companion object {
        private const val FOREGROUND_POLL_MS = 14_000L
        private const val BACKGROUND_PLAYING_POLL_MS = 30_000L
        private const val POLL_JITTER_MAX_MS = 500L
        private const val MAX_ERROR_BACKOFF_MS = 12_000L
        private const val POLL_REQUEST_TIMEOUT_MS = 9_000L
        private const val STARTUP_METADATA_TIMEOUT_MS = 3_000L
        private const val MAX_RECENT_TRACKS = 25

        /**
         * Normalizes a saved on-demand resume offset. Returns null when the clip is at the
         * very start (<= 3s) or within the closing tail guard (last 15s for normal episodes,
         * or last 10% clamped to 4s to 15s for short clips <= 2 minutes) so finished clips
         * restart cleanly from 0:00 instead of dropping listeners into closing credits.
         */
        fun normalizeSavedResumePositionMs(
            positionMs: Long,
            durationMs: Long,
            minResumeMs: Long = 3_000L
        ): Long? {
            if (positionMs <= minResumeMs) return null
            if (durationMs <= 0L) return positionMs
            val tailGuardMs = if (durationMs <= 120_000L) {
                (durationMs * 0.10f).toLong().coerceIn(4_000L, 15_000L)
            } else {
                15_000L
            }
            return if (durationMs - positionMs <= tailGuardMs) null else positionMs
        }
    }

    private val castController = CastController(
        context = application,
        onSessionConnected = { onCastSessionConnected() },
        onSessionDisconnected = { onCastSessionDisconnected() },
        onRemoteMediaEnded = { onCastEpisodeFinished() }
    )

    private var controllerFuture: ListenableFuture<MediaController>? = null
    private var mediaController: MediaController? = null
    private var stationNowPollingJob: Job? = null
    private var startPlaybackJob: Job? = null
    private var albumArtLookupJob: Job? = null
    private val recentArtSemaphore = Semaphore(permits = 2)
    private val inFlightRecentArtKeys = ConcurrentHashMap.newKeySet<String>()
    private val recentArtJobs = ConcurrentHashMap<String, Job>()
    private var onDemandTickerJob: Job? = null
    private var onDemandPrepareJob: Job? = null
    private var sleepTimerJob: Job? = null
    private var listeningStatsJob: Job? = null
    private var pendingOnDemandSeekMs: Long = 0L

    private val activeAudioMode = AtomicReference(ActiveAudioMode.NONE)
    private val isScrubbingOnDemand = AtomicBoolean(false)
    private val pendingStartLiveAfterConnect = AtomicBoolean(false)
    private val pendingClipAfterConnect = AtomicReference<Triple<OmnyClipInfo, String, String>?>(null)
    private val isForeground = AtomicBoolean(true)
    private val isStreamingRequested = AtomicBoolean(false)
    private val isPreparingNewStream = AtomicBoolean(false)
    private val hasAudioConfirmedForSession = AtomicBoolean(false)
    private var liveEdgeMonitorJob: Job? = null
    private val hasFreshMetadataForSession = AtomicBoolean(false)
    private val needsImmediatePostStartPoll = AtomicBoolean(false)
    private val stationNowRequestSeq = AtomicLong(0L)
    private val lastAppliedStationNowSeq = AtomicLong(0L)
    private var lastNotificationSignature: String? = null
    private var lastPublishedTileShowName: String? = null
    private var lastArtLookupKey: String? = null
    private var audioManager: AudioManager? = null
    private var bluetoothAudioCallback: AudioDeviceCallback? = null
    private val wasPausedByBluetoothDisconnect = AtomicBoolean(false)
    private val lastBluetoothDisconnectEpochMs = AtomicLong(0L)
    private val lastBluetoothDisconnectMode = AtomicReference<ActiveAudioMode?>(null)
    private val lastNoisyPauseEpochMs = AtomicLong(0L)
    private val lastNoisyPauseMode = AtomicReference<ActiveAudioMode?>(null)

    fun start() {
        connectController()
        observeAudioStreamingConfirmation()
        observeReconnectionAndExternalStop()
        observeCastState()
        observeRealTimeIcyMetadata()
        startListeningStatsTracker()
        startLiveEdgeMonitor()
        registerBluetoothAudioObserver()
    }

    fun release() {
        LiveStreamMetadataBus.setAppHandlingLiveMetadata(false)
        unregisterBluetoothAudioObserver()
        liveEdgeMonitorJob?.cancel()
        listeningStatsJob?.cancel()
        sleepTimerJob?.cancel()
        onDemandTickerJob?.cancel()
        onDemandPrepareJob?.cancel()
        episodeDownloadManager.cleanupTemporaryPlaybackFiles()
        startPlaybackJob?.cancel()
        albumArtLookupJob?.cancel()
        recentArtJobs.values.forEach { it.cancel() }
        recentArtJobs.clear()
        inFlightRecentArtKeys.clear()
        stationNowPollingJob?.cancel()
        castController.release()
        mediaController?.removeListener(playerListener)
        controllerFuture?.let { MediaController.releaseFuture(it) }
    }

    private val playerListener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            val mode = activeAudioMode.get() ?: ActiveAudioMode.NONE
            when (mode) {
                ActiveAudioMode.LIVE_RADIO -> {
                    _uiState.update { prev ->
                        prev.copy(isPlaying = isPlaying)
                    }
                    if (isPlaying &&
                        isStreamingRequested.get() &&
                        mediaController?.playbackState == Player.STATE_READY &&
                        LiveStreamMetadataBus.isAudioActivelyStreaming.value
                    ) {
                        hasAudioConfirmedForSession.set(true)
                        tryRevealLiveSession()
                    }
                }
                ActiveAudioMode.ON_DEMAND -> {
                    _uiState.update { prev ->
                        prev.copy(
                            isOnDemandPlaying = isPlaying,
                            isPlaying = false
                        )
                    }
                    if (isPlaying) {
                        startOnDemandPositionTicker()
                    } else {
                        stopOnDemandPositionTicker()
                    }
                }
                ActiveAudioMode.NONE -> {
                    val controller = mediaController
                    val currentUri = controller?.currentMediaItem?.localConfiguration?.uri?.toString().orEmpty()
                    if (isPlaying && currentUri == RadioEndpoints.STREAM_URL) {
                        adoptActiveLiveStreamSession()
                    } else {
                        _uiState.update { it.copy(isPlaying = false, isOnDemandPlaying = false) }
                    }
                }
            }
        }

        override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
            if (isPreparingNewStream.get()) return
            val mode = activeAudioMode.get() ?: ActiveAudioMode.NONE
            when (mode) {
                ActiveAudioMode.LIVE_RADIO -> {
                    val suppressedTransiently = mediaController?.playbackSuppressionReason ==
                        Player.PLAYBACK_SUPPRESSION_REASON_TRANSIENT_AUDIO_FOCUS_LOSS
                    if (!playWhenReady &&
                        !suppressedTransiently &&
                        (isStreamingRequested.get() || _uiState.value.isSessionActive || _uiState.value.isStartingPlayback)
                    ) {
                        val isNoisy = reason == Player.PLAY_WHEN_READY_CHANGE_REASON_AUDIO_BECOMING_NOISY
                        if (isNoisy && _uiState.value.resumeOnBluetoothReconnect) {
                            lastNoisyPauseEpochMs.set(System.currentTimeMillis())
                            lastNoisyPauseMode.set(ActiveAudioMode.LIVE_RADIO)
                        }
                        stopLiveRadioPlayback(preserveBluetoothResume = isNoisy)
                    }
                }
                ActiveAudioMode.ON_DEMAND -> {
                    if (!playWhenReady) {
                        if (reason == Player.PLAY_WHEN_READY_CHANGE_REASON_AUDIO_BECOMING_NOISY &&
                            _uiState.value.resumeOnBluetoothReconnect
                        ) {
                            lastNoisyPauseEpochMs.set(System.currentTimeMillis())
                            lastNoisyPauseMode.set(ActiveAudioMode.ON_DEMAND)
                        } else if (reason == Player.PLAY_WHEN_READY_CHANGE_REASON_USER_REQUEST) {
                            clearBluetoothResumePending()
                        }
                        stopOnDemandPositionTicker()
                        if (!isScrubbingOnDemand.get()) {
                            val snap = _uiState.value
                            snap.activeOnDemandClip?.let { activeClip ->
                                val pos = mediaController?.currentPosition?.coerceAtLeast(0L) ?: snap.onDemandPositionMs
                                val dur = mediaController?.duration?.takeIf { it > 0L } ?: snap.onDemandDurationMs
                                persistClipPosition(activeClip.id, pos, dur)
                                saveContinueListening(
                                    clip = activeClip,
                                    showId = snap.activeOnDemandShowId.orEmpty(),
                                    showName = snap.activeOnDemandShowName.orEmpty(),
                                    positionMs = pos,
                                    durationMs = dur
                                )
                            }
                        }
                        _uiState.update { it.copy(isOnDemandPlaying = false, isOnDemandBuffering = false) }
                    }
                }
                ActiveAudioMode.NONE -> Unit
            }
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            val buffering = playbackState == Player.STATE_BUFFERING
            val mode = activeAudioMode.get() ?: ActiveAudioMode.NONE
            when (mode) {
                ActiveAudioMode.LIVE_RADIO -> {
                    _uiState.update { prev ->
                        prev.copy(
                            isBuffering = buffering,
                            streamError = if (playbackState == Player.STATE_READY) null else prev.streamError
                        )
                    }
                    if ((playbackState == Player.STATE_IDLE || playbackState == Player.STATE_ENDED) &&
                        !isPreparingNewStream.get() &&
                        !LiveStreamMetadataBus.isReconnecting.value &&
                        mediaController?.playWhenReady != true
                    ) {
                        resetLiveRadioToIdleState()
                    }
                }
                ActiveAudioMode.ON_DEMAND -> {
                    val controller = mediaController
                    if (playbackState == Player.STATE_READY && pendingOnDemandSeekMs > 0L && controller != null) {
                        val target = pendingOnDemandSeekMs
                        pendingOnDemandSeekMs = 0L
                        controller.seekTo(target)
                    }
                    val dur = (controller?.duration ?: 0L).takeIf { it > 0L } ?: _uiState.value.onDemandDurationMs
                    val pos = (controller?.currentPosition ?: 0L).coerceAtLeast(0L)
                    _uiState.update { prev ->
                        prev.copy(
                            isOnDemandBuffering = buffering,
                            onDemandDurationMs = dur,
                            onDemandPositionMs = pos,
                            onDemandError = if (playbackState == Player.STATE_READY) null else prev.onDemandError
                        )
                    }
                    if (playbackState == Player.STATE_ENDED) {
                        stopOnDemandPositionTicker()
                        val snap = _uiState.value
                        val finishedClip = snap.activeOnDemandClip
                        val activeShowId = snap.activeOnDemandShowId.orEmpty()
                        val activeShowName = snap.activeOnDemandShowName.orEmpty()
                        recordCompletedEpisodeStat(finishedClip?.id)
                        finishedClip?.id?.let { clipId ->
                            clearSavedClipPosition(clipId)
                            if (snap.autoDeletePlayedDownloads && episodeDownloadManager.isDownloaded(clipId)) {
                                scope.launch { episodeDownloadManager.deleteDownload(clipId) }
                            }
                        }

                        if (snap.stopAtEndOfEpisode) {
                            cancelSleepTimer()
                            if (snap.castState.isConnected) {
                                castController.stopRemotePlayback()
                            }
                            LiveStreamMetadataBus.updateDisplayMetadata(null)
                            _uiState.update { prev ->
                                prev.copy(
                                    isOnDemandPlaying = false,
                                    isOnDemandBuffering = false,
                                    onDemandPositionMs = 0L
                                )
                            }
                            controller?.seekTo(0L)
                            controller?.pause()
                            return
                        }

                        val offlineNow = snap.isOffline
                        val currentQueue = snap.onDemandQueue
                        val nextQueued = currentQueue.firstOrNull { item ->
                            item.clip.id != finishedClip?.id &&
                                (!offlineNow || episodeDownloadManager.isDownloaded(item.clip.id))
                        }
                        if (nextQueued != null) {
                            val remainingQueue = currentQueue.filterNot { it.clip.id == nextQueued.clip.id }
                            prefsStore.saveOnDemandQueue(remainingQueue)
                            _uiState.update { it.copy(onDemandQueue = remainingQueue) }
                            playOrToggleOnDemandClip(nextQueued.clip, nextQueued.showId, nextQueued.showName)
                        } else {
                            val nextTarget = finishedClip?.let { fc ->
                                OnDemandEpisodeNavigator.resolveAdjacent(
                                    activeClip = fc,
                                    activeShowId = activeShowId,
                                    activeShowName = activeShowName,
                                    showClips = snap.omnyClipsByShowId[activeShowId]?.clips.orEmpty(),
                                    reverseOrder = snap.reverseEpisodesOrder,
                                    isOffline = offlineNow,
                                    downloadedEpisodes = snap.downloadedEpisodes,
                                    onDemandQueue = emptyList()
                                ).next
                            }

                            if (nextTarget != null) {
                                playOrToggleOnDemandClip(nextTarget.clip, nextTarget.showId, nextTarget.showName)
                            } else {
                                _uiState.update { prev ->
                                    prev.copy(
                                        isOnDemandPlaying = false,
                                        isOnDemandBuffering = false,
                                        onDemandPositionMs = 0L
                                    )
                                }
                                controller?.seekTo(0L)
                                controller?.pause()
                            }
                        }
                    }
                }
                ActiveAudioMode.NONE -> {
                    val controller = mediaController
                    val currentUri = controller?.currentMediaItem?.localConfiguration?.uri?.toString().orEmpty()
                    if (playbackState == Player.STATE_READY &&
                        controller?.isPlaying == true &&
                        currentUri == RadioEndpoints.STREAM_URL
                    ) {
                        adoptActiveLiveStreamSession()
                    }
                }
            }
        }

        override fun onPlayerError(error: PlaybackException) {
            when (activeAudioMode.get()) {
                ActiveAudioMode.ON_DEMAND -> {
                    stopOnDemandPositionTicker()
                    activeAudioMode.set(ActiveAudioMode.NONE)
                    _uiState.update {
                        it.copy(
                            isOnDemandPlaying = false,
                            isOnDemandBuffering = false,
                            onDemandError = "Unable to play this clip. Tap to retry."
                        )
                    }
                }
                else -> {
                    if (isStreamingRequested.get() && LiveStreamMetadataBus.isReconnecting.value) {
                        // Service NetworkCallback is automatically recovering from a Wi-Fi <-> 4G/5G handoff
                        _uiState.update {
                            it.copy(
                                isPlaying = false,
                                isBuffering = true,
                                isReconnecting = true,
                                streamError = null
                            )
                        }
                        return
                    }
                    activeAudioMode.set(ActiveAudioMode.NONE)
                    isStreamingRequested.set(false)
                    isPreparingNewStream.set(false)
                    hasAudioConfirmedForSession.set(false)
                    hasFreshMetadataForSession.set(false)
                    startPlaybackJob?.cancel()
                    stopStationNowPolling()
                    LiveStreamMetadataBus.setAudioConnecting(false)
                    LiveStreamMetadataBus.setAudioActivelyStreaming(false)
                    Alive905GlanceWidget.requestWidgetUpdate(application)
                    _uiState.update {
                        it.copy(
                            isPlaying = false,
                            isBuffering = false,
                            isStartingPlayback = false,
                            isReconnecting = false,
                            isSessionActive = false,
                            streamError = "Unable to connect to live stream. Tap play to retry."
                        )
                    }
                }
            }
        }
    }

    private fun persistClipPosition(clipId: String, positionMs: Long, durationMs: Long = 0L) {
        if (clipId.isBlank()) return
        val normalized = normalizeSavedResumePositionMs(positionMs, durationMs)
        if (normalized == null) {
            clearSavedClipPosition(clipId)
            return
        }
        val updated = LinkedHashMap(_uiState.value.savedClipPositionsMs)
        updated.remove(clipId)
        updated[clipId] = normalized
        while (updated.size > 100) {
            val oldest = updated.keys.firstOrNull() ?: break
            updated.remove(oldest)
        }
        prefsStore.saveClipPositions(updated)
        _uiState.update { it.copy(savedClipPositionsMs = updated) }
    }

    private fun clearSavedClipPosition(clipId: String) {
        if (clipId.isBlank() || !_uiState.value.savedClipPositionsMs.containsKey(clipId)) return
        val updated = LinkedHashMap(_uiState.value.savedClipPositionsMs)
        updated.remove(clipId)
        prefsStore.saveClipPositions(updated)
        if (_uiState.value.continueListening?.clip?.id == clipId) {
            prefsStore.clearContinueListening()
            _uiState.update { it.copy(savedClipPositionsMs = updated, continueListening = null) }
        } else {
            _uiState.update { it.copy(savedClipPositionsMs = updated) }
        }
    }

    private fun saveContinueListening(
        clip: OmnyClipInfo,
        showId: String,
        showName: String,
        positionMs: Long,
        durationMs: Long
    ) {
        val normalized = normalizeSavedResumePositionMs(positionMs, durationMs)
        if (normalized == null) {
            if (_uiState.value.continueListening?.clip?.id == clip.id) {
                prefsStore.clearContinueListening()
                _uiState.update { it.copy(continueListening = null) }
            }
            return
        }
        val entry = ContinueListeningEntry(
            clip = clip,
            showId = showId,
            showName = showName,
            positionMs = normalized,
            durationMs = durationMs
        )
        prefsStore.saveContinueListening(entry)
        _uiState.update { it.copy(continueListening = entry) }
    }

    fun dismissContinueListening() {
        prefsStore.clearContinueListening()
        _uiState.update { it.copy(continueListening = null) }
    }

    fun resumeContinueListening() {
        val entry = _uiState.value.continueListening ?: return
        playOrToggleOnDemandClip(
            clip = entry.clip,
            showId = entry.showId,
            showName = entry.showName
        )
    }

    private fun observeCastState() {
        scope.launch {
            castController.state.collectLatest { castUi ->
                _uiState.update { it.copy(castState = castUi) }
            }
        }
    }

    fun selectCastDevice(routeId: String) {
        castController.selectDevice(routeId)
    }

    fun toggleCastPlayPause() {
        castController.togglePlayPause()
    }

    fun seekCastBy(deltaMs: Long) {
        castController.seekBy(deltaMs)
    }

    fun disconnectCast() {
        castController.disconnect()
    }

    fun setCastVolume(volume: Float) {
        castController.setVolume(volume)
    }

    private fun onCastSessionConnected() {
        val state = _uiState.value
        val activeClip = state.activeOnDemandClip
        if (activeAudioMode.get() == ActiveAudioMode.ON_DEMAND && activeClip != null) {
            val posMs = mediaController?.currentPosition?.coerceAtLeast(0L) ?: state.onDemandPositionMs
            val showName = state.activeOnDemandShowName.orEmpty()
            val casted = castController.castAudio(
                url = activeClip.audioUrl,
                title = activeClip.displayTitleForShow(showName),
                subtitle = showName.ifBlank { "Alive 90.5FM On Demand" },
                artworkUrl = activeClip.imageUrl,
                isLive = false,
                startPositionMs = posMs
            )
            if (casted) {
                mediaController?.pause()
            }
        } else {
            val now = state.stationNow
            val song = state.activeSong
            val show = now?.currentProgram
            val title = song?.title ?: show?.name ?: "Alive 90.5FM Live"
            val subtitle = song?.artist?.ifBlank { show?.name ?: "Alive 90.5FM" }
                ?: show?.presenter?.takeIf { it.isNotBlank() }?.let { "with $it" }
                ?: "Your Sound, Your Community"
            val art = song?.artworkUrl ?: show?.imageUrl
            val casted = castController.castAudio(
                url = RadioEndpoints.STREAM_URL,
                title = title,
                subtitle = subtitle,
                artworkUrl = art,
                isLive = true
            )
            if (casted) {
                if (activeAudioMode.get() == ActiveAudioMode.LIVE_RADIO) {
                    stopLiveRadioPlayback()
                }
                ensureStationNowPollingStarted(restartImmediately = false)
            }
        }
    }

    private fun onCastSessionDisconnected() {
        castController.stopRemotePlayback()
        if (activeAudioMode.get() != ActiveAudioMode.LIVE_RADIO) {
            stopStationNowPolling()
        }
    }

    private fun onCastEpisodeFinished() {
        recordCompletedEpisodeStat(_uiState.value.activeOnDemandClip?.id)
        val snap = _uiState.value
        val finishedId = snap.activeOnDemandClip?.id
        if (!finishedId.isNullOrBlank()) {
            clearSavedClipPosition(finishedId)
            if (snap.autoDeletePlayedDownloads && episodeDownloadManager.isDownloaded(finishedId)) {
                scope.launch { episodeDownloadManager.deleteDownload(finishedId) }
            }
        }
        val currentQueue = snap.onDemandQueue
        val nextQueued = currentQueue.firstOrNull { it.clip.id != finishedId } ?: return
        val remainingQueue = currentQueue.filterNot { it.clip.id == nextQueued.clip.id }
        val casted = castController.castAudio(
            url = nextQueued.clip.audioUrl,
            title = nextQueued.clip.displayTitleForShow(nextQueued.showName),
            subtitle = nextQueued.showName.ifBlank { "Alive 90.5FM On Demand" },
            artworkUrl = nextQueued.clip.imageUrl,
            isLive = false,
            startPositionMs = 0L
        )
        if (casted) {
            prefsStore.saveOnDemandQueue(remainingQueue)
            _uiState.update { prev ->
                prev.copy(
                    onDemandQueue = remainingQueue,
                    activeOnDemandClip = nextQueued.clip,
                    activeOnDemandShowId = nextQueued.showId,
                    activeOnDemandShowName = nextQueued.showName
                )
            }
        }
    }

    private fun startListeningStatsTracker() {
        listeningStatsJob?.cancel()
        listeningStatsJob = scope.launch {
            while (isActive) {
                delay(15_000L.milliseconds)
                val snap = _uiState.value
                val isLivePlaying = (activeAudioMode.get() == ActiveAudioMode.LIVE_RADIO && snap.isPlaying) ||
                    (snap.castState.isConnected && snap.castState.isCastingLive && snap.castState.isRemotePlaying)
                val isOnDemandPlaying = (activeAudioMode.get() == ActiveAudioMode.ON_DEMAND && snap.isOnDemandPlaying) ||
                    (snap.castState.isConnected && !snap.castState.isCastingLive && snap.castState.isRemotePlaying)
                if (!isLivePlaying && !isOnDemandPlaying) continue

                val showName = if (isLivePlaying) {
                    snap.stationNow?.currentProgram?.name?.trim()?.takeIf { it.isNotBlank() }
                        ?: ScheduleMatcher.findScheduledOnAirShow(snap.guideByDay)?.name?.trim().orEmpty()
                } else {
                    snap.activeOnDemandShowName?.trim().orEmpty()
                }
                val prevStats = snap.listeningStats
                val updatedShows = if (showName.isNotBlank()) {
                    val m = prevStats.showListeningSeconds.toMutableMap()
                    m[showName] = (m[showName] ?: 0L) + 15L
                    m
                } else {
                    prevStats.showListeningSeconds
                }
                val addLive = if (isLivePlaying) 15L else 0L
                val addOnDemand = if (!isLivePlaying) 15L else 0L
                val nextStats = prevStats.copy(
                    totalListeningSeconds = prevStats.totalListeningSeconds + 15L,
                    liveListeningSeconds = prevStats.liveListeningSeconds + addLive,
                    onDemandListeningSeconds = prevStats.onDemandListeningSeconds + addOnDemand,
                    showListeningSeconds = updatedShows
                )
                prefsStore.saveListeningStats(nextStats)
                _uiState.update { it.copy(listeningStats = nextStats) }
            }
        }
    }

    private fun recordCompletedEpisodeStat(clipId: String? = null) {
        val prevStats = _uiState.value.listeningStats
        val nextStats = prevStats.copy(completedEpisodesCount = prevStats.completedEpisodesCount + 1)
        prefsStore.saveListeningStats(nextStats)
        val cleanId = clipId?.trim().orEmpty()
        val updatedCompleted = if (cleanId.isNotEmpty()) {
            (_uiState.value.completedClipIds + cleanId).toList().takeLast(250).toSet()
        } else {
            _uiState.value.completedClipIds
        }
        if (cleanId.isNotEmpty()) {
            prefsStore.saveCompletedClipIds(updatedCompleted)
        }
        _uiState.update {
            it.copy(
                listeningStats = nextStats,
                completedClipIds = updatedCompleted
            )
        }
    }

    private fun startLiveEdgeMonitor() {
        liveEdgeMonitorJob?.cancel()
        liveEdgeMonitorJob = scope.launch {
            while (isActive) {
                delay(1_000L.milliseconds)
                val isLiveActive = activeAudioMode.get() == ActiveAudioMode.LIVE_RADIO &&
                    isStreamingRequested.get() &&
                    _uiState.value.isSessionActive
                val behind = if (isLiveActive) {
                    val ctrl = mediaController
                    val bufferingOrReconnecting = _uiState.value.isBuffering || _uiState.value.isReconnecting
                    val lagMs = if (ctrl != null && ctrl.isCurrentMediaItemLive) {
                        val liveOffset = ctrl.currentLiveOffset
                        if (liveOffset != C.TIME_UNSET && liveOffset > 4_000L) liveOffset else 0L
                    } else {
                        0L
                    }
                    bufferingOrReconnecting || lagMs > 4_000L
                } else {
                    false
                }
                if (_uiState.value.isBehindLiveEdge != behind) {
                    _uiState.update { it.copy(isBehindLiveEdge = behind) }
                }
            }
        }
    }

    fun jumpToLiveEdge() {
        if (activeAudioMode.get() != ActiveAudioMode.LIVE_RADIO) return
        try {
            mediaController?.sendCustomCommand(
                SessionCommand(RadioPlaybackService.ACTION_JUMP_TO_LIVE_EDGE, Bundle.EMPTY),
                Bundle.EMPTY
            )
            mediaController?.seekToDefaultPosition()
            mediaController?.play()
        } catch (_: Throwable) {
        }
        _uiState.update {
            it.copy(
                isBehindLiveEdge = false,
                streamError = null
            )
        }
    }

    private fun computeEpisodeRemainingMs(): Long? {
        val snap = _uiState.value
        val ctrl = mediaController
        val durMs = (ctrl?.duration ?: 0L).takeIf { it > 0L } ?: snap.onDemandDurationMs
        if (durMs <= 0L) return null
        val posMs = (ctrl?.currentPosition ?: snap.onDemandPositionMs).coerceAtLeast(0L)
        val leftMs = (durMs - posMs).coerceAtLeast(0L)
        val speed = (ctrl?.playbackParameters?.speed ?: snap.onDemandPlaybackSpeed).coerceIn(0.5f, 2.5f)
        return (leftMs / speed).toLong()
    }

    private fun computeEpisodeRemainingSeconds(): Long? =
        computeEpisodeRemainingMs()?.let { (it / 1_000L).coerceAtLeast(1L) }

    private fun startTimedSleepCountdown(totalSeconds: Long, label: String, savedCustomMinutes: Int? = null) {
        val safeSeconds = totalSeconds.coerceAtLeast(1L)
        sleepTimerJob?.cancel()
        mediaController?.volume = 1.0f
        _uiState.update { prev ->
            prev.copy(
                customSleepMinutes = savedCustomMinutes ?: prev.customSleepMinutes,
                sleepTimerRemainingSec = safeSeconds,
                sleepTimerLabel = label,
                stopAtEndOfEpisode = false
            )
        }
        sleepTimerJob = scope.launch {
            var remaining = safeSeconds
            while (isActive && remaining > 0L) {
                delay(1_000L.milliseconds)
                remaining--
                if (remaining in 1L..5L) {
                    // Gentle 5-second linear fade-out before stopping
                    mediaController?.volume = (remaining.toFloat() / 5f).coerceIn(0.08f, 1f)
                }
                _uiState.update { it.copy(sleepTimerRemainingSec = remaining) }
            }
            if (isActive) {
                when (activeAudioMode.get() ?: ActiveAudioMode.NONE) {
                    ActiveAudioMode.LIVE_RADIO -> stopLiveRadioPlayback()
                    ActiveAudioMode.ON_DEMAND -> stopOnDemandPlayback()
                    ActiveAudioMode.NONE -> Unit
                }
                if (_uiState.value.castState.isConnected) {
                    castController.stopRemotePlayback()
                }
                mediaController?.volume = 1.0f
                if (_uiState.value.bedtimeModeEnabled) {
                    prefsStore.saveBedtimeModeEnabled(false)
                }
                _uiState.update {
                    it.copy(
                        sleepTimerRemainingSec = null,
                        sleepTimerLabel = null,
                        stopAtEndOfEpisode = false,
                        bedtimeModeEnabled = false
                    )
                }
            }
        }
    }

    fun setSleepTimer(option: SleepTimerOption) {
        if (option == SleepTimerOption.END_OF_EPISODE) {
            if (activeAudioMode.get() != ActiveAudioMode.ON_DEMAND || _uiState.value.activeOnDemandClip == null) {
                cancelSleepTimer()
                return
            }
            sleepTimerJob?.cancel()
            mediaController?.volume = 1.0f
            _uiState.update {
                it.copy(
                    stopAtEndOfEpisode = true,
                    sleepTimerLabel = option.label,
                    sleepTimerRemainingSec = computeEpisodeRemainingSeconds()
                )
            }
            sleepTimerJob = scope.launch {
                while (isActive && _uiState.value.stopAtEndOfEpisode && activeAudioMode.get() == ActiveAudioMode.ON_DEMAND) {
                    val leftMs = computeEpisodeRemainingMs()
                    val ctrl = mediaController
                    if (ctrl != null && ctrl.isPlaying && leftMs != null && leftMs in 1L..5_000L) {
                        ctrl.volume = (leftMs.toFloat() / 5_000f).coerceIn(0.08f, 1f)
                    } else if (ctrl != null && ctrl.volume != 1.0f) {
                        ctrl.volume = 1.0f
                    }
                    _uiState.update {
                        it.copy(sleepTimerRemainingSec = leftMs?.let { ms -> (ms / 1_000L).coerceAtLeast(1L) })
                    }
                    delay(1_000L.milliseconds)
                }
            }
            return
        }
        val totalSeconds = when (option) {
            SleepTimerOption.END_OF_SHOW -> {
                val endTime = _uiState.value.stationNow?.currentProgram?.endTime.orEmpty()
                ScheduleMatcher.secondsUntilSydneyTime(endTime) ?: (60L * 60L)
            }
            else -> (option.minutes ?: 30) * 60L
        }
        startTimedSleepCountdown(totalSeconds = totalSeconds, label = option.label)
    }

    fun cancelSleepTimer() {
        sleepTimerJob?.cancel()
        sleepTimerJob = null
        mediaController?.volume = 1.0f
        if (_uiState.value.bedtimeModeEnabled) {
            prefsStore.saveBedtimeModeEnabled(false)
        }
        _uiState.update {
            it.copy(
                sleepTimerRemainingSec = null,
                sleepTimerLabel = null,
                stopAtEndOfEpisode = false,
                bedtimeModeEnabled = false
            )
        }
    }

    fun setCustomSleepTimer(minutes: Int) {
        val safeMins = minutes.coerceIn(1, 240)
        prefsStore.saveCustomSleepMinutes(safeMins)
        startTimedSleepCountdown(
            totalSeconds = safeMins * 60L,
            label = "Custom (${safeMins}m)",
            savedCustomMinutes = safeMins
        )
    }

    private fun isBluetoothAudioOutput(device: AudioDeviceInfo): Boolean {
        val type = device.type
        val isClassicBluetooth = type == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP ||
            type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO
        val isLeAudio = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
            (type == AudioDeviceInfo.TYPE_BLE_HEADSET || type == AudioDeviceInfo.TYPE_BLE_SPEAKER)
        return device.isSink && (isClassicBluetooth || isLeAudio)
    }

    private fun clearBluetoothResumePending() {
        wasPausedByBluetoothDisconnect.set(false)
        lastBluetoothDisconnectMode.set(null)
        lastBluetoothDisconnectEpochMs.set(0L)
        lastNoisyPauseEpochMs.set(0L)
        lastNoisyPauseMode.set(null)
    }

    private fun registerBluetoothAudioObserver() {
        try {
            val am = application.getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return
            audioManager = am
            val callback = object : AudioDeviceCallback() {
                override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>) {
                    if (!_uiState.value.resumeOnBluetoothReconnect) return
                    if (removedDevices.none(::isBluetoothAudioOutput)) return
                    val now = System.currentTimeMillis()
                    val snap = _uiState.value
                    val currentMode = activeAudioMode.get() ?: ActiveAudioMode.NONE
                    val isActivelyPlaying = snap.isPlaying || snap.isOnDemandPlaying || mediaController?.isPlaying == true
                    val recentNoisyMode = if (now - lastNoisyPauseEpochMs.get() in 0L..3_000L) {
                        lastNoisyPauseMode.get()
                    } else {
                        null
                    }
                    val targetMode = when {
                        isActivelyPlaying && currentMode != ActiveAudioMode.NONE -> currentMode
                        recentNoisyMode != null && recentNoisyMode != ActiveAudioMode.NONE -> recentNoisyMode
                        else -> null
                    }
                    if (targetMode != null) {
                        wasPausedByBluetoothDisconnect.set(true)
                        lastBluetoothDisconnectMode.set(targetMode)
                        lastBluetoothDisconnectEpochMs.set(now)
                    }
                }

                override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>) {
                    if (!wasPausedByBluetoothDisconnect.get()) return
                    if (addedDevices.none(::isBluetoothAudioOutput)) return
                    val elapsedMs = System.currentTimeMillis() - lastBluetoothDisconnectEpochMs.get()
                    val maxWindowMs = 30L * 60_000L
                    if (elapsedMs in 0L..maxWindowMs &&
                        _uiState.value.resumeOnBluetoothReconnect &&
                        PermissionGuard.hasNotificationPermission(application)
                    ) {
                        resumeOnBluetoothReconnectIfEnabled()
                    } else if (elapsedMs > maxWindowMs || !_uiState.value.resumeOnBluetoothReconnect) {
                        clearBluetoothResumePending()
                    }
                }
            }
            bluetoothAudioCallback = callback
            am.registerAudioDeviceCallback(callback, Handler(Looper.getMainLooper()))
        } catch (_: Throwable) {
        }
    }

    private fun unregisterBluetoothAudioObserver() {
        try {
            bluetoothAudioCallback?.let { audioManager?.unregisterAudioDeviceCallback(it) }
        } catch (_: Throwable) {
        }
        bluetoothAudioCallback = null
        audioManager = null
    }

    private fun resumeOnBluetoothReconnectIfEnabled() {
        val snap = _uiState.value
        val targetMode = lastBluetoothDisconnectMode.getAndSet(null) ?: activeAudioMode.get()
        wasPausedByBluetoothDisconnect.set(false)
        if (!snap.resumeOnBluetoothReconnect) return
        if (targetMode == ActiveAudioMode.ON_DEMAND && !snap.isOnDemandPlaying && snap.activeOnDemandClip != null) {
            mediaController?.let { controller ->
                controller.playWhenReady = true
                controller.play()
            }
        } else if (targetMode == ActiveAudioMode.LIVE_RADIO && !snap.isPlaying && !snap.isStartingPlayback) {
            startPlaybackIfNotPlaying()
        }
    }

    private fun observeReconnectionAndExternalStop() {
        scope.launch {
            LiveStreamMetadataBus.isReconnecting.collectLatest { reconnecting ->
                _uiState.update { prev ->
                    val playerStillBuffering = activeAudioMode.get() == ActiveAudioMode.LIVE_RADIO &&
                        mediaController?.playbackState == Player.STATE_BUFFERING
                    prev.copy(
                        isReconnecting = reconnecting,
                        isBuffering = reconnecting || playerStillBuffering
                    )
                }
            }
        }
        scope.launch {
            var lastSeen = LiveStreamMetadataBus.externalStopEventMs.value
            LiveStreamMetadataBus.externalStopEventMs.collectLatest { ts ->
                if (ts > lastSeen) {
                    lastSeen = ts
                    if (activeAudioMode.get() == ActiveAudioMode.ON_DEMAND) {
                        val snap = _uiState.value
                        snap.activeOnDemandClip?.let { clip ->
                            val pos = snap.onDemandPositionMs.coerceAtLeast(0L)
                            val dur = snap.onDemandDurationMs.coerceAtLeast(0L)
                            persistClipPosition(clip.id, pos, dur)
                            saveContinueListening(
                                clip = clip,
                                showId = snap.activeOnDemandShowId.orEmpty(),
                                showName = snap.activeOnDemandShowName.orEmpty(),
                                positionMs = pos,
                                durationMs = dur
                            )
                        }
                        activeAudioMode.set(ActiveAudioMode.NONE)
                    }
                    clearBluetoothResumePending()
                    cancelSleepTimer()
                    resetLiveRadioToIdleState()
                    clearOnDemandStateOnly()
                }
            }
        }
    }

    fun onAppForegrounded() {
        isForeground.set(true)
        castController.setDiscoveryActive(true)
        val castLive = _uiState.value.castState.isConnected && _uiState.value.castState.isCastingLive
        if (activeAudioMode.get() == ActiveAudioMode.LIVE_RADIO) {
            val controller = mediaController
            if (controller != null) {
                val transientlySuppressed = controller.playbackSuppressionReason ==
                        Player.PLAYBACK_SUPPRESSION_REASON_TRANSIENT_AUDIO_FOCUS_LOSS
                val actuallyActive = controller.playWhenReady &&
                        (controller.isPlaying || controller.playbackState == Player.STATE_BUFFERING || controller.playbackState == Player.STATE_READY || transientlySuppressed)
                if (!actuallyActive && !isPreparingNewStream.get() && !LiveStreamMetadataBus.isReconnecting.value) {
                    resetLiveRadioToIdleState()
                    return
                }
            }
            if (isStreamingRequested.get() || _uiState.value.isSessionActive || castLive) {
                ensureStationNowPollingStarted(restartImmediately = true)
            }
        } else if (activeAudioMode.get() == ActiveAudioMode.ON_DEMAND && _uiState.value.isOnDemandPlaying) {
            startOnDemandPositionTicker()
        } else {
            val controller = mediaController
            val currentUri = controller?.currentMediaItem?.localConfiguration?.uri?.toString().orEmpty()
            val liveActive = controller != null &&
                    currentUri == RadioEndpoints.STREAM_URL &&
                    controller.playWhenReady &&
                    (controller.isPlaying || controller.playbackState == Player.STATE_BUFFERING || controller.playbackState == Player.STATE_READY)
            if (liveActive) {
                adoptActiveLiveStreamSession()
            } else if (castLive) {
                ensureStationNowPollingStarted(restartImmediately = true)
            } else {
                // Keep current show metadata fresh in background even while idle (for Guide & Quick Settings Tile)
                scope.launch {
                    fetchStationNowOnce()
                }
            }
        }
    }

    fun onNetworkRestored() {
        val castLive = _uiState.value.castState.isConnected && _uiState.value.castState.isCastingLive
        val liveActive = (isStreamingRequested.get() && activeAudioMode.get() == ActiveAudioMode.LIVE_RADIO) ||
                _uiState.value.isSessionActive ||
                castLive
        if (liveActive) {
            ensureStationNowPollingStarted(restartImmediately = true)
        } else {
            scope.launch {
                fetchStationNowOnce()
            }
        }
    }

    fun onAppBackgrounded() {
        isForeground.set(false)
        castController.setDiscoveryActive(false)
        if (activeAudioMode.get() == ActiveAudioMode.ON_DEMAND && !isScrubbingOnDemand.get()) {
            val snap = _uiState.value
            snap.activeOnDemandClip?.let { clip ->
                val pos = mediaController?.currentPosition?.coerceAtLeast(0L) ?: snap.onDemandPositionMs
                val dur = mediaController?.duration?.takeIf { it > 0L } ?: snap.onDemandDurationMs
                persistClipPosition(clip.id, pos, dur)
                saveContinueListening(
                    clip = clip,
                    showId = snap.activeOnDemandShowId.orEmpty(),
                    showName = snap.activeOnDemandShowName.orEmpty(),
                    positionMs = pos,
                    durationMs = dur
                )
            }
        }
        stopOnDemandPositionTicker()
    }

    private fun connectController() {
        scope.launch {
            try {
                val app = application
                val token = SessionToken(app, ComponentName(app, RadioPlaybackService::class.java))
                val future = MediaController.Builder(app, token).buildAsync()
                controllerFuture = future
                val controller = future.await()
                mediaController = controller
                controller.addListener(playerListener)
                pushAudioEnhancements(
                    voiceBoost = _uiState.value.voiceBoostEnabled,
                    trimSilence = _uiState.value.trimSilenceEnabled
                )
                val currentUri = controller.currentMediaItem?.localConfiguration?.uri?.toString().orEmpty()
                val pendingClip = pendingClipAfterConnect.getAndSet(null)
                val shouldStartLive = pendingStartLiveAfterConnect.getAndSet(false)
                val liveRunning = currentUri == RadioEndpoints.STREAM_URL &&
                        controller.playWhenReady &&
                        (controller.isPlaying || controller.playbackState == Player.STATE_READY || controller.playbackState == Player.STATE_BUFFERING)
                when {
                    pendingClip != null -> {
                        playOrToggleOnDemandClip(pendingClip.first, pendingClip.second, pendingClip.third)
                    }
                    shouldStartLive -> {
                        if (liveRunning) {
                            adoptActiveLiveStreamSession()
                        } else if (PermissionGuard.hasNotificationPermission(application)) {
                            startLiveRadioPlayback()
                        }
                    }
                    liveRunning -> {
                        adoptActiveLiveStreamSession()
                    }
                    !controller.isPlaying -> {
                        resetLiveRadioToIdleState()
                    }
                }
            } catch (_: Throwable) {
                SecurityPolicy.logDebugWarning("Alive905VM", "MediaController connection skipped/retried")
            }
        }
    }

    private fun observeAudioStreamingConfirmation() {
        scope.launch {
            LiveStreamMetadataBus.isAudioActivelyStreaming.collectLatest { activelyStreaming ->
                if (activeAudioMode.get() != ActiveAudioMode.LIVE_RADIO) return@collectLatest
                if (activelyStreaming && isStreamingRequested.get()) {
                    hasAudioConfirmedForSession.set(true)
                    tryRevealLiveSession()
                } else if (!activelyStreaming &&
                    !isPreparingNewStream.get() &&
                    mediaController?.playWhenReady == false &&
                    (_uiState.value.isSessionActive || _uiState.value.isStartingPlayback)
                ) {
                    resetLiveRadioToIdleState()
                }
            }
        }
    }

    private fun adoptActiveLiveStreamSession() {
        val controller = mediaController
        val isReadyPlaying = controller?.isPlaying == true && controller.playbackState == Player.STATE_READY
        activeAudioMode.set(ActiveAudioMode.LIVE_RADIO)
        isStreamingRequested.set(true)
        hasAudioConfirmedForSession.set(true)
        hasFreshMetadataForSession.set(true)
        _uiState.update {
            it.copy(
                isPlaying = isReadyPlaying,
                isBuffering = !isReadyPlaying,
                isStartingPlayback = false,
                isSessionActive = true,
                streamError = null
            )
        }
        ensureStationNowPollingStarted(restartImmediately = true)
    }

    private fun observeRealTimeIcyMetadata() {
        scope.launch {
            LiveStreamMetadataBus.icyEvents.collectLatest { event ->
                if (event == null || activeAudioMode.get() != ActiveAudioMode.LIVE_RADIO || !isStreamingRequested.get()) {
                    return@collectLatest
                }
                // Trigger immediate + staggered cache-busted stationnow refreshes to catch both
                // Now Playing and Recently Played transitions right as MetaRadio publishes them.
                fetchStationNowOnce()
                delay(2_500L.milliseconds)
                if (activeAudioMode.get() == ActiveAudioMode.LIVE_RADIO && isStreamingRequested.get()) {
                    fetchStationNowOnce()
                }
                delay(3_500L.milliseconds)
                if (activeAudioMode.get() == ActiveAudioMode.LIVE_RADIO && isStreamingRequested.get()) {
                    fetchStationNowOnce()
                }
            }
        }
    }


    // =====================================
    // LIVE RADIO PLAYBACK (MUTUALLY EXCLUSIVE WITH ON-DEMAND)
    // =====================================
    fun togglePlayback() {
        val controller = mediaController
        if (controller == null) {
            if (PermissionGuard.hasNotificationPermission(application)) {
                pendingClipAfterConnect.set(null)
                pendingStartLiveAfterConnect.set(true)
            }
            return
        }
        if (activeAudioMode.get() == ActiveAudioMode.LIVE_RADIO &&
            (isStreamingRequested.get() ||
                    controller.isPlaying ||
                    controller.playbackState == Player.STATE_BUFFERING ||
                    _uiState.value.isStartingPlayback ||
                    _uiState.value.isSessionActive)
        ) {
            stopLiveRadioPlayback()
        } else {
            if (!PermissionGuard.hasNotificationPermission(application)) return
            startLiveRadioPlayback()
        }
    }

    fun startPlaybackIfNotPlaying() {
        if (!PermissionGuard.hasNotificationPermission(application)) return
        val controller = mediaController
        if (controller == null) {
            pendingClipAfterConnect.set(null)
            pendingStartLiveAfterConnect.set(true)
            return
        }
        if (activeAudioMode.get() != ActiveAudioMode.LIVE_RADIO ||
            (!isStreamingRequested.get() &&
                    !controller.isPlaying &&
                    controller.playbackState != Player.STATE_BUFFERING &&
                    !_uiState.value.isStartingPlayback)
        ) {
            startLiveRadioPlayback()
        }
    }

    fun stopLiveRadioPlayback(preserveBluetoothResume: Boolean = false) {
        if (!preserveBluetoothResume) {
            clearBluetoothResumePending()
        }
        if (activeAudioMode.get() == ActiveAudioMode.LIVE_RADIO) {
            activeAudioMode.set(ActiveAudioMode.NONE)
        }
        isStreamingRequested.set(false)
        isPreparingNewStream.set(false)
        hasAudioConfirmedForSession.set(false)
        hasFreshMetadataForSession.set(false)
        startPlaybackJob?.cancel()
        startPlaybackJob = null
        stopStationNowPolling()
        LiveStreamMetadataBus.setAudioConnecting(false)
        LiveStreamMetadataBus.setAudioActivelyStreaming(false)
        LiveStreamMetadataBus.clearLastPlayerError()
        Alive905GlanceWidget.requestWidgetUpdate(application)
        LiveStreamMetadataBus.clearIcy()
        lastNotificationSignature = null
        LiveStreamMetadataBus.updateDisplayMetadata(null)
        mediaController?.let { controller ->
            controller.playWhenReady = false
            controller.stop()
            controller.clearMediaItems()
        }
        _uiState.update {
            it.copy(
                isPlaying = false,
                isBuffering = false,
                isStartingPlayback = false,
                isSessionActive = false,
                streamError = null
            )
        }
    }

    private fun resetLiveRadioToIdleState() {
        if (activeAudioMode.get() == ActiveAudioMode.LIVE_RADIO) {
            activeAudioMode.set(ActiveAudioMode.NONE)
        }
        isStreamingRequested.set(false)
        isPreparingNewStream.set(false)
        hasAudioConfirmedForSession.set(false)
        hasFreshMetadataForSession.set(false)
        startPlaybackJob?.cancel()
        startPlaybackJob = null
        stopStationNowPolling()
        lastNotificationSignature = null
        LiveStreamMetadataBus.setAudioConnecting(false)
        LiveStreamMetadataBus.setAudioActivelyStreaming(false)
        Alive905GlanceWidget.requestWidgetUpdate(application)
        _uiState.update {
            it.copy(
                isPlaying = false,
                isBuffering = false,
                isStartingPlayback = false,
                isSessionActive = false
            )
        }
    }

    /**
     * Stops any playing Omny on-demand clip, then starts connecting the live AAC audio stream
     * and fetching fresh `stationnow` metadata in parallel, keeping the Listen screen on the
     * Alive 90.5FM logo until ExoPlayer confirms real audio has started streaming.
     */
    fun retryLiveStreamNow() {
        LiveStreamMetadataBus.clearLastPlayerError()
        _uiState.update { it.copy(streamError = null) }
        if (!PermissionGuard.hasNotificationPermission(application)) return
        if (mediaController == null) {
            pendingClipAfterConnect.set(null)
            pendingStartLiveAfterConnect.set(true)
            return
        }
        startLiveRadioPlayback()
    }

    private fun startLiveRadioPlayback() {
        val controller = mediaController ?: return
        clearBluetoothResumePending()
        if (_uiState.value.stopAtEndOfEpisode) {
            cancelSleepTimer()
        }

        // Mutual exclusion: persist active On-Demand progress before stopping clip
        if (activeAudioMode.get() == ActiveAudioMode.ON_DEMAND) {
            val snap = _uiState.value
            snap.activeOnDemandClip?.let { activeClip ->
                val pos = controller.currentPosition.coerceAtLeast(0L)
                val dur = controller.duration.takeIf { it > 0L } ?: snap.onDemandDurationMs
                persistClipPosition(activeClip.id, pos, dur)
                saveContinueListening(
                    clip = activeClip,
                    showId = snap.activeOnDemandShowId.orEmpty(),
                    showName = snap.activeOnDemandShowName.orEmpty(),
                    positionMs = pos,
                    durationMs = dur
                )
            }
        }
        clearOnDemandStateOnly()

        activeAudioMode.set(ActiveAudioMode.LIVE_RADIO)
        isStreamingRequested.set(true)
        isPreparingNewStream.set(true)
        hasAudioConfirmedForSession.set(false)
        hasFreshMetadataForSession.set(false)
        startPlaybackJob?.cancel()
        stopStationNowPolling()
        LiveStreamMetadataBus.setAudioActivelyStreaming(false)
        LiveStreamMetadataBus.setAudioConnecting(true)
        Alive905GlanceWidget.requestWidgetUpdate(application)

        _uiState.update {
            it.copy(
                streamError = null,
                isStartingPlayback = true,
                isBuffering = true,
                isSessionActive = false
            )
        }

        lastNotificationSignature = null
        val initialMetadata = buildCurrentMediaMetadata(_uiState.value)
        LiveStreamMetadataBus.updateDisplayMetadata(initialMetadata)
        val mediaItem = MediaItem.Builder()
            .setUri(RadioEndpoints.STREAM_URL)
            .setMediaMetadata(initialMetadata)
            .build()

        controller.stop()
        controller.clearMediaItems()
        controller.setMediaItem(mediaItem)
        controller.setPlaybackSpeed(1.0f)
        controller.volume = 1.0f
        controller.playWhenReady = true
        controller.prepare()
        isPreparingNewStream.set(false)

        needsImmediatePostStartPoll.set(false)
        startPlaybackJob = scope.launch {
            val reqSeq = stationNowRequestSeq.incrementAndGet()
            val freshResult = withTimeoutOrNull(STARTUP_METADATA_TIMEOUT_MS.milliseconds) {
                repository.fetchStationNow().getOrNull()
            }
            if (!isStreamingRequested.get() || activeAudioMode.get() != ActiveAudioMode.LIVE_RADIO) {
                return@launch
            }

            if (freshResult != null) {
                applyStationNow(freshResult, requestSeq = reqSeq)
                needsImmediatePostStartPoll.set(false)
            } else {
                needsImmediatePostStartPoll.set(true)
            }
            hasFreshMetadataForSession.set(true)
            tryRevealLiveSession()
        }
    }

    private fun tryRevealLiveSession() {
        if (activeAudioMode.get() != ActiveAudioMode.LIVE_RADIO) return
        if (!isStreamingRequested.get()) return
        if (!hasAudioConfirmedForSession.get()) return
        if (!hasFreshMetadataForSession.get()) return

        _uiState.update { prev ->
            prev.copy(
                isStartingPlayback = false,
                isBuffering = false,
                isPlaying = true,
                isSessionActive = true
            )
        }
        pushNotificationMetadataIfChanged(_uiState.value)
        val pollNow = needsImmediatePostStartPoll.getAndSet(false)
        ensureStationNowPollingStarted(restartImmediately = pollNow)
    }

    // =====================================
    // OMNY STUDIO ON-DEMAND PLAYBACK (MUTUALLY EXCLUSIVE WITH LIVE RADIO)
    // =====================================
    fun playOrToggleOnDemandClip(
        clip: OmnyClipInfo,
        showId: String,
        showName: String,
        explicitStartPositionMs: Long? = null
    ) {
        clearBluetoothResumePending()
        val controller = mediaController
        if (controller == null) {
            if (PermissionGuard.hasNotificationPermission(application)) {
                pendingStartLiveAfterConnect.set(false)
                pendingClipAfterConnect.set(Triple(clip, showId, showName))
            }
            return
        }
        val currentClip = _uiState.value.activeOnDemandClip

        // Toggle pause/resume (or seek + resume when jumping to a bookmark) on the already-loaded clip
        if (activeAudioMode.get() == ActiveAudioMode.ON_DEMAND && currentClip?.id == clip.id) {
            if (explicitStartPositionMs != null) {
                if (!PermissionGuard.hasNotificationPermission(application)) return
                val clamped = explicitStartPositionMs.coerceAtLeast(0L)
                controller.seekTo(clamped)
                controller.setPlaybackSpeed(_uiState.value.showPlaybackSpeeds[showId] ?: _uiState.value.onDemandPlaybackSpeed)
                controller.volume = 1.0f
                controller.play()
                _uiState.update { it.copy(onDemandPositionMs = clamped, onDemandError = null) }
                return
            }
            if (controller.isPlaying || controller.playbackState == Player.STATE_BUFFERING) {
                val pos = controller.currentPosition.coerceAtLeast(0L)
                val dur = controller.duration.takeIf { it > 0L } ?: _uiState.value.onDemandDurationMs
                persistClipPosition(clip.id, pos, dur)
                saveContinueListening(clip, showId, showName, pos, dur)
                controller.pause()
                stopOnDemandPositionTicker()
                _uiState.update { it.copy(isOnDemandPlaying = false, isOnDemandBuffering = false) }
            } else {
                if (!PermissionGuard.hasNotificationPermission(application)) return
                controller.setPlaybackSpeed(_uiState.value.showPlaybackSpeeds[showId] ?: _uiState.value.onDemandPlaybackSpeed)
                controller.volume = 1.0f
                controller.play()
                _uiState.update { it.copy(onDemandError = null) }
            }
            return
        }

        if (!PermissionGuard.hasNotificationPermission(application)) return

        // Save position of previously active clip before switching
        if (activeAudioMode.get() == ActiveAudioMode.ON_DEMAND && currentClip != null) {
            val prevPos = controller.currentPosition.coerceAtLeast(0L)
            val prevDur = controller.duration.takeIf { it > 0L } ?: _uiState.value.onDemandDurationMs
            persistClipPosition(currentClip.id, prevPos, prevDur)
        }

        // Mutual exclusion: immediately stop live radio stream & reset Listen screen to Alive logo
        isStreamingRequested.set(false)
        hasAudioConfirmedForSession.set(false)
        hasFreshMetadataForSession.set(false)
        startPlaybackJob?.cancel()
        startPlaybackJob = null
        onDemandPrepareJob?.cancel()
        stopStationNowPolling()
        LiveStreamMetadataBus.setAudioConnecting(false)
        LiveStreamMetadataBus.setAudioActivelyStreaming(false)
        LiveStreamMetadataBus.setReconnecting(false)
        Alive905GlanceWidget.requestWidgetUpdate(application)
        LiveStreamMetadataBus.clearIcy()

        activeAudioMode.set(ActiveAudioMode.ON_DEMAND)
        isPreparingNewStream.set(true)
        stopOnDemandPositionTicker()

        val estDurationMs = if (clip.durationSeconds > 0.0) (clip.durationSeconds * 1000.0).toLong() else 0L
        val savedPos = _uiState.value.savedClipPositionsMs[clip.id] ?: 0L
        val effectiveSpeed = _uiState.value.showPlaybackSpeeds[showId] ?: _uiState.value.onDemandPlaybackSpeed
        val resumePos = explicitStartPositionMs?.coerceAtLeast(0L)
            ?: normalizeSavedResumePositionMs(savedPos, estDurationMs)
            ?: 0L
        pendingOnDemandSeekMs = resumePos

        _uiState.update {
            it.copy(
                isPlaying = false,
                isBuffering = false,
                isStartingPlayback = false,
                isReconnecting = false,
                isSessionActive = false,
                streamError = null,
                activeOnDemandClip = clip,
                activeOnDemandShowId = showId,
                activeOnDemandShowName = showName,
                isOnDemandPlaying = false,
                isOnDemandBuffering = true,
                onDemandPositionMs = resumePos,
                onDemandDurationMs = estDurationMs,
                onDemandError = null
            )
        }

        // Ensure the show's episode list is loaded so Previous/Next episode skipping works
        // even when playback starts from Continue Listening, My Queue, or Bookmarks
        if (showId.isNotBlank() &&
            _uiState.value.omnyClipsByShowId[showId]?.clips.isNullOrEmpty() &&
            !_uiState.value.isOffline
        ) {
            catalogSync.loadOmnyClipsForShow(showId)
        }

        onDemandPrepareJob = scope.launch {
            val localTempFile = if (episodeDownloadManager.isDownloaded(clip.id)) {
                episodeDownloadManager.preparePlaybackFile(clip.id)
            } else {
                episodeDownloadManager.cleanupTemporaryPlaybackFiles()
                null
            }
            val resolvedPlaybackUri: String? = localTempFile?.let { Uri.fromFile(it).toString() }
                ?.takeIf { SecurityPolicy.isAllowedMediaUri(it, application) }
                ?: SecurityPolicy.upgradeToSafeHttpsUrl(clip.audioUrl)
                    ?.takeIf { SecurityPolicy.isAllowedMediaUri(it) }

            if (resolvedPlaybackUri == null) {
                isPreparingNewStream.set(false)
                activeAudioMode.set(ActiveAudioMode.NONE)
                _uiState.update {
                    it.copy(
                        isOnDemandBuffering = false,
                        isOnDemandPlaying = false,
                        onDemandError = "Unable to play this clip over a secure connection."
                    )
                }
                return@launch
            }

            if (activeAudioMode.get() != ActiveAudioMode.ON_DEMAND || _uiState.value.activeOnDemandClip?.id != clip.id) {
                isPreparingNewStream.set(false)
                return@launch
            }

            val clipMetaBuilder = MediaMetadata.Builder()
                .setTitle(clip.displayTitleForShow(showName))
                .setArtist(showName)
                .setStation("Alive 90.5FM On Demand")
            SecurityPolicy.upgradeToSafeHttpsUrl(clip.imageUrl)?.let { safeImg ->
                try {
                    clipMetaBuilder.setArtworkUri(safeImg.toUri())
                } catch (_: Throwable) {
                }
            }
            val clipMetadata = clipMetaBuilder.build()
            LiveStreamMetadataBus.updateDisplayMetadata(clipMetadata)

            val mediaItem = MediaItem.Builder()
                .setUri(resolvedPlaybackUri)
                .setMediaMetadata(clipMetadata)
                .build()

            controller.stop()
            controller.clearMediaItems()
            controller.setMediaItem(mediaItem)
            controller.setPlaybackSpeed(effectiveSpeed)
            controller.volume = 1.0f
            controller.playWhenReady = true
            controller.prepare()
            isPreparingNewStream.set(false)

            if (_uiState.value.autoQueueNextEpisode && showId.isNotBlank()) {
                val snapState = _uiState.value
                val rawShowClips = snapState.omnyClipsByShowId[showId]?.clips.orEmpty()
                val orderedClips = if (snapState.reverseEpisodesOrder) rawShowClips.reversed() else rawShowClips
                val idx = orderedClips.indexOfFirst { it.id == clip.id }
                val nextClip = if (idx >= 0) orderedClips.getOrNull(idx + 1) else null
                val alreadyQueued = _uiState.value.onDemandQueue.any { it.clip.id == nextClip?.id }
                val alreadyActive = _uiState.value.activeOnDemandClip?.id == nextClip?.id
                if (nextClip != null && !alreadyQueued && !alreadyActive) {
                    val item = QueuedEpisodeItem(
                        clip = nextClip,
                        showId = showId,
                        showName = showName
                    )
                    val updatedQueue = _uiState.value.onDemandQueue + item
                    prefsStore.saveOnDemandQueue(updatedQueue)
                    _uiState.update { it.copy(onDemandQueue = updatedQueue) }
                }
            }
        }
    }

    fun toggleActiveOnDemandPlayPause() {
        val state = _uiState.value
        val clip = state.activeOnDemandClip ?: return
        playOrToggleOnDemandClip(
            clip = clip,
            showId = state.activeOnDemandShowId.orEmpty(),
            showName = state.activeOnDemandShowName.orEmpty()
        )
    }

    fun skipOnDemandBy(deltaMs: Long) {
        if (activeAudioMode.get() != ActiveAudioMode.ON_DEMAND) return
        val controller = mediaController ?: return
        val dur = controller.duration.takeIf { it > 0L } ?: _uiState.value.onDemandDurationMs
        val current = controller.currentPosition.coerceAtLeast(0L)
        val target = if (dur > 0L) (current + deltaMs).coerceIn(0L, dur) else (current + deltaMs).coerceAtLeast(0L)
        seekOnDemandTo(target)
    }

    fun setOnDemandPlaybackSpeed(speed: Float, showId: String? = null) {
        val next = if (speed in RadioPreferencesStore.PLAYBACK_SPEEDS) speed else 1.0f
        prefsStore.savePlaybackSpeed(next)
        val activeShow = showId?.takeIf { it.isNotBlank() } ?: _uiState.value.activeOnDemandShowId
        val updatedShowSpeeds = if (activeShow != null) {
            prefsStore.saveShowPlaybackSpeed(activeShow, next)
            _uiState.value.showPlaybackSpeeds + (activeShow to next)
        } else {
            _uiState.value.showPlaybackSpeeds
        }
        _uiState.update {
            it.copy(
                onDemandPlaybackSpeed = next,
                showPlaybackSpeeds = updatedShowSpeeds
            )
        }
        if (activeAudioMode.get() == ActiveAudioMode.ON_DEMAND) {
            mediaController?.setPlaybackSpeed(next)
        }
    }

    fun stopOnDemandPlayback() {
        clearBluetoothResumePending()
        if (_uiState.value.stopAtEndOfEpisode) {
            cancelSleepTimer()
        }
        if (activeAudioMode.get() == ActiveAudioMode.ON_DEMAND) {
            val stateSnap = _uiState.value
            val activeClip = stateSnap.activeOnDemandClip
            val pos = mediaController?.currentPosition?.coerceAtLeast(0L) ?: 0L
            val dur = mediaController?.duration?.takeIf { it > 0L } ?: stateSnap.onDemandDurationMs
            if (activeClip != null) {
                persistClipPosition(activeClip.id, pos, dur)
                saveContinueListening(
                    clip = activeClip,
                    showId = stateSnap.activeOnDemandShowId.orEmpty(),
                    showName = stateSnap.activeOnDemandShowName.orEmpty(),
                    positionMs = pos,
                    durationMs = dur
                )
            }
            activeAudioMode.set(ActiveAudioMode.NONE)
            LiveStreamMetadataBus.updateDisplayMetadata(null)
            mediaController?.let { controller ->
                controller.volume = 1.0f
                controller.playWhenReady = false
                controller.stop()
                controller.clearMediaItems()
            }
        }
        clearOnDemandStateOnly()
    }

    fun pushAudioEnhancements(voiceBoost: Boolean, trimSilence: Boolean) {
        val controller = mediaController ?: return
        try {
            val args = Bundle().apply {
                putBoolean(RadioPlaybackService.EXTRA_VOICE_BOOST, voiceBoost)
                putBoolean(RadioPlaybackService.EXTRA_TRIM_SILENCE, trimSilence)
            }
            controller.sendCustomCommand(
                SessionCommand(RadioPlaybackService.ACTION_SET_AUDIO_ENHANCEMENTS, Bundle.EMPTY),
                args
            )
        } catch (_: Throwable) {
        }
    }

    fun setOnDemandScrubbingMode(enabled: Boolean) {
        isScrubbingOnDemand.set(enabled)
        if (activeAudioMode.get() != ActiveAudioMode.ON_DEMAND) return
        val controller = mediaController ?: return
        if (!enabled) {
            val snap = _uiState.value
            val dur = controller.duration.takeIf { it > 0L } ?: snap.onDemandDurationMs
            val pos = snap.onDemandPositionMs.coerceAtLeast(0L)
            snap.activeOnDemandClip?.let { clip ->
                persistClipPosition(clip.id, pos, dur)
                saveContinueListening(
                    clip = clip,
                    showId = snap.activeOnDemandShowId.orEmpty(),
                    showName = snap.activeOnDemandShowName.orEmpty(),
                    positionMs = pos,
                    durationMs = dur
                )
            }
        }
        try {
            val args = Bundle().apply {
                putBoolean(RadioPlaybackService.EXTRA_SCRUBBING_ENABLED, enabled)
            }
            controller.sendCustomCommand(
                SessionCommand(RadioPlaybackService.ACTION_SET_SCRUBBING_MODE, Bundle.EMPTY),
                args
            )
        } catch (_: Throwable) {
        }
    }

    fun seekOnDemandTo(positionMs: Long) {
        if (activeAudioMode.get() != ActiveAudioMode.ON_DEMAND) return
        val clamped = positionMs.coerceAtLeast(0L)
        mediaController?.seekTo(clamped)
        _uiState.update { it.copy(onDemandPositionMs = clamped) }
        if (!isScrubbingOnDemand.get()) {
            val snap = _uiState.value
            val dur = mediaController?.duration?.takeIf { it > 0L } ?: snap.onDemandDurationMs
            snap.activeOnDemandClip?.let { clip ->
                persistClipPosition(clip.id, clamped, dur)
                saveContinueListening(
                    clip = clip,
                    showId = snap.activeOnDemandShowId.orEmpty(),
                    showName = snap.activeOnDemandShowName.orEmpty(),
                    positionMs = clamped,
                    durationMs = dur
                )
            }
        }
    }

    private fun clearOnDemandStateOnly() {
        isScrubbingOnDemand.set(false)
        pendingOnDemandSeekMs = 0L
        onDemandPrepareJob?.cancel()
        onDemandPrepareJob = null
        stopOnDemandPositionTicker()
        episodeDownloadManager.cleanupTemporaryPlaybackFiles()
        _uiState.update {
            it.copy(
                activeOnDemandClip = null,
                activeOnDemandShowId = null,
                activeOnDemandShowName = null,
                isOnDemandPlaying = false,
                isOnDemandBuffering = false,
                onDemandPositionMs = 0L,
                onDemandDurationMs = 0L,
                onDemandError = null
            )
        }
    }

    private fun startOnDemandPositionTicker() {
        if (onDemandTickerJob?.isActive == true) return
        onDemandTickerJob = scope.launch {
            var tickCount = 0
            while (isActive && activeAudioMode.get() == ActiveAudioMode.ON_DEMAND) {
                val controller = mediaController
                if (controller != null) {
                    val pos = controller.currentPosition.coerceAtLeast(0L)
                    val dur = controller.duration.takeIf { it > 0L } ?: _uiState.value.onDemandDurationMs
                    _uiState.update { prev ->
                        prev.copy(
                            onDemandPositionMs = pos,
                            onDemandDurationMs = dur
                        )
                    }
                    tickCount++
                    if (tickCount % 6 == 0 && !isScrubbingOnDemand.get()) {
                        val snap = _uiState.value
                        snap.activeOnDemandClip?.let { activeClip ->
                            persistClipPosition(activeClip.id, pos, dur)
                            saveContinueListening(
                                clip = activeClip,
                                showId = snap.activeOnDemandShowId.orEmpty(),
                                showName = snap.activeOnDemandShowName.orEmpty(),
                                positionMs = pos,
                                durationMs = dur
                            )
                        }
                    }
                }
                delay(500L.milliseconds)
            }
        }
    }

    private fun stopOnDemandPositionTicker() {
        onDemandTickerJob?.cancel()
        onDemandTickerJob = null
    }

        private fun buildCurrentMediaMetadata(state: RadioUiState): MediaMetadata {
        val activeSong = state.activeSong.takeIf { state.broadcastMode == BroadcastMode.SONG_PLAYING }
        val currentShow = state.stationNow?.currentProgram
            ?: ScheduleMatcher.findScheduledOnAirShow(state.guideByDay)
        val showName = currentShow?.name?.trim()?.takeIf { it.isNotBlank() }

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

        val title = showName
            ?: songLine.ifBlank { null }
            ?: "Alive 90.5FM Live"

        val artist = when {
            showName != null && songLine.isNotEmpty() -> songLine
            showName != null && currentShow.presenter.isNotBlank() -> "with ${currentShow.presenter.trim()}"
            activeSong?.artist?.isNotBlank() == true -> activeSong.artist.trim()
            else -> "Your Sound, Your Community"
        }

        val artUrl = currentShow?.imageUrl ?: activeSong?.artworkUrl
        val builder = MediaMetadata.Builder()
            .setTitle(title)
            .setArtist(artist)
            .setStation("Alive 90.5FM")
        if (showName != null) {
            builder.setSubtitle(showName)
        }
        val albumOrShow = activeSong?.album?.trim()?.takeIf { it.isNotEmpty() } ?: showName
        if (albumOrShow != null) {
            builder.setAlbumTitle(albumOrShow)
        }
        SecurityPolicy.upgradeToSafeHttpsUrl(artUrl)?.let { safeArt ->
            try {
                builder.setArtworkUri(safeArt.toUri())
            } catch (_: Throwable) {
            }
        }
        return builder.build()
    }
    private fun pushNotificationMetadataIfChanged(state: RadioUiState) {
        val castingLive = state.castState.isConnected && state.castState.isCastingLive
        val localLive = activeAudioMode.get() == ActiveAudioMode.LIVE_RADIO &&
                (isStreamingRequested.get() || state.isPlaying)
        if (!localLive && !castingLive) return
        val resolvedShow = state.stationNow?.currentProgram
            ?: ScheduleMatcher.findScheduledOnAirShow(state.guideByDay)
        val resolvedShowName = resolvedShow?.name.orEmpty()
        val sig = "${state.broadcastMode}|${state.activeSong?.title}|${state.activeSong?.artist}|${state.activeSong?.artworkUrl}|$resolvedShowName|${resolvedShow?.imageUrl}"
        if (sig == lastNotificationSignature) return
        lastNotificationSignature = sig
        val metadata = buildCurrentMediaMetadata(state)
        if (localLive) {
            LiveStreamMetadataBus.updateDisplayMetadata(metadata)
            Alive905GlanceWidget.requestWidgetUpdate(application)
        }
        if (castingLive) {
            castController.syncLiveMetadataIfCasting(
                title = metadata.title?.toString().orEmpty(),
                subtitle = metadata.artist?.toString().orEmpty()
            )
        }
    }

    private suspend fun fetchStationNowOnce(): Boolean {
        val reqSeq = stationNowRequestSeq.incrementAndGet()
        val result = repository.fetchStationNow()
        result.onSuccess { data ->
            applyStationNow(data, requestSeq = reqSeq)
        }
        return result.isSuccess
    }

    private fun ensureStationNowPollingStarted(restartImmediately: Boolean = false) {
        LiveStreamMetadataBus.setAppHandlingLiveMetadata(true)
        if (!restartImmediately && stationNowPollingJob?.isActive == true) return
        stationNowPollingJob?.cancel()
        stationNowPollingJob = scope.launch {
            var consecutiveErrors = 0
            if (!restartImmediately) {
                val baseMs = if (isForeground.get()) FOREGROUND_POLL_MS else BACKGROUND_PLAYING_POLL_MS
                delay((baseMs + Random.nextLong(0L, POLL_JITTER_MAX_MS)).milliseconds)
            }
            while (isActive && (
                        (isStreamingRequested.get() && activeAudioMode.get() == ActiveAudioMode.LIVE_RADIO) ||
                                _uiState.value.isSessionActive ||
                                (_uiState.value.castState.isConnected && _uiState.value.castState.isCastingLive)
                        )
            ) {
                val ok = try {
                    withTimeoutOrNull(POLL_REQUEST_TIMEOUT_MS.milliseconds) {
                        fetchStationNowOnce()
                    } ?: false
                } catch (ce: CancellationException) {
                    throw ce
                } catch (_: Throwable) {
                    false
                }
                consecutiveErrors = if (ok) 0 else (consecutiveErrors + 1).coerceAtMost(3)
                val baseMs = if (isForeground.get()) FOREGROUND_POLL_MS else BACKGROUND_PLAYING_POLL_MS
                val backedOffMs = if (consecutiveErrors == 0) {
                    baseMs
                } else {
                    (baseMs * (1L shl consecutiveErrors)).coerceAtMost(MAX_ERROR_BACKOFF_MS)
                }
                delay((backedOffMs + Random.nextLong(0L, POLL_JITTER_MAX_MS)).milliseconds)
            }
        }
    }

    private fun stopStationNowPolling() {
        LiveStreamMetadataBus.setAppHandlingLiveMetadata(false)
        stationNowPollingJob?.cancel()
        stationNowPollingJob = null
    }

    private fun trackIdentityKey(track: TrackInfo): String =
        "${ScheduleMatcher.normalizeTitle(track.artist)}|${ScheduleMatcher.normalizeTitle(track.title)}"

    private fun preserveKnownTrackArtwork(
        incoming: StationNowData,
        prevState: RadioUiState
    ): StationNowData {
        val knownArtByKey = mutableMapOf<String, Pair<String?, String>>()
        prevState.activeSong?.let { song ->
            if (!song.artworkUrl.isNullOrBlank() || song.album.isNotBlank()) {
                knownArtByKey[trackIdentityKey(song)] = song.artworkUrl to song.album
            }
        }
        prevState.stationNow?.recentTracks.orEmpty().forEach { recent ->
            if (!recent.artworkUrl.isNullOrBlank() || recent.album.isNotBlank()) {
                knownArtByKey.putIfAbsent(trackIdentityKey(recent), recent.artworkUrl to recent.album)
            }
        }

        fun mergeTrack(track: TrackInfo): TrackInfo {
            val known = knownArtByKey[trackIdentityKey(track)] ?: return track
            return track.copy(
                artworkUrl = track.artworkUrl ?: known.first,
                album = track.album.ifBlank { known.second }
            )
        }

        fun recentDedupKey(track: TrackInfo): String {
            val cleanToken = track.token.trim()
            if (cleanToken.isNotEmpty()) return "tok:$cleanToken"
            val stamp = track.rawTime.ifBlank { track.time }.trim()
            return if (stamp.isNotEmpty()) "${trackIdentityKey(track)}|$stamp" else trackIdentityKey(track)
        }

        val mergedIncomingRecents = incoming.recentTracks.map(::mergeTrack)
        val prevRecents = prevState.stationNow?.recentTracks.orEmpty()
        val combinedRecents = buildList {
            val seen = HashSet<String>()
            val seenIdentityOnly = HashSet<String>()
            fun appendUnique(track: TrackInfo) {
                val idKey = trackIdentityKey(track)
                if (idKey.isBlank()) return
                val fullKey = recentDedupKey(track)
                val stamp = track.rawTime.ifBlank { track.time }.trim()
                if (fullKey in seen) return
                if (stamp.isEmpty() && idKey in seenIdentityOnly) return
                seen.add(fullKey)
                seenIdentityOnly.add(idKey)
                add(track)
            }
            mergedIncomingRecents.forEach(::appendUnique)
            prevRecents.forEach(::appendUnique)
        }.take(MAX_RECENT_TRACKS)

        return incoming.copy(
            nowTrack = incoming.nowTrack?.let(::mergeTrack),
            recentTracks = combinedRecents
        )
    }

    fun applyStationNow(rawData: StationNowData, requestSeq: Long = stationNowRequestSeq.incrementAndGet()) {
        // Ignore out-of-order slower HTTP responses so stale JSON never overwrites newer metadata
        while (true) {
            val prevSeq = lastAppliedStationNowSeq.get()
            if (requestSeq < prevSeq) return
            if (lastAppliedStationNowSeq.compareAndSet(prevSeq, requestSeq)) break
        }

        val guideEnriched = catalogSync.enrichWithGuideMetadata(rawData, _uiState.value.guideByDay)
        val data = preserveKnownTrackArtwork(guideEnriched, _uiState.value)
        val currentShowName = data.currentProgram?.name?.trim().orEmpty()
        if (currentShowName.isNotEmpty()) {
            LiveStreamMetadataBus.updateCurrentShowName(currentShowName)
            if (currentShowName != lastPublishedTileShowName) {
                lastPublishedTileShowName = currentShowName
                Alive905TileService.requestTileUpdate(application)
                Alive905GlanceWidget.requestWidgetUpdate(application)
            }
        }
        val liveTrack = data.nowTrack

        if (liveTrack == null) {
            val recentTrack = data.recentTracks.firstOrNull()
            _uiState.update { prev ->
                val justEnded = prev.activeSong ?: recentTrack
                prev.copy(
                    stationNow = data,
                    broadcastMode = BroadcastMode.PRESENTER_TALKING,
                    activeSong = null,
                    justFinishedSong = justEnded,
                    todayDayName = ScheduleMatcher.currentSydneyDayName()
                )
            }
            pushNotificationMetadataIfChanged(_uiState.value)
            cacheCurrentLiveArtworkUrls(data, null)
            triggerAsyncRecentArtLookups(data.recentTracks)
            return
        }

        _uiState.update { prev ->
            prev.copy(
                stationNow = data,
                broadcastMode = BroadcastMode.SONG_PLAYING,
                activeSong = liveTrack,
                justFinishedSong = null,
                todayDayName = ScheduleMatcher.currentSydneyDayName()
            )
        }
        pushNotificationMetadataIfChanged(_uiState.value)
        cacheCurrentLiveArtworkUrls(data, liveTrack)

        if (repository.needsAlbumArtLookup(liveTrack)) {
            triggerAsyncAlbumArtLookup(liveTrack)
        }
        triggerAsyncRecentArtLookups(data.recentTracks)
    }

    private fun cacheCurrentLiveArtworkUrls(data: StationNowData?, activeTrack: TrackInfo?) {
        val urls = buildList {
            activeTrack?.artworkUrl?.let { add(it) }
            data?.nowTrack?.artworkUrl?.let { add(it) }
            data?.currentProgram?.imageUrl?.let { add(it) }
            data?.nextProgram?.imageUrl?.let { add(it) }
            data?.nextProgram?.presenters.orEmpty().flatMap { it.allPhotos }.forEach { add(it) }
            data?.recentTracks.orEmpty().take(MAX_RECENT_TRACKS).mapNotNull { it.artworkUrl }.forEach { add(it) }
        }.distinct()
        if (urls.isEmpty()) return
        scope.launch(Dispatchers.IO) {
            cacheStorage.updateLiveArtworkUrls(urls)
            val due = urls.filter { cacheStorage.isImageDueForRefresh(it) }
            if (due.isNotEmpty()) {
                catalogSync.downloadImageUrlsPolitely(due)
            }
        }
    }

    private fun triggerAsyncAlbumArtLookup(track: TrackInfo) {
        val lookupKey = trackIdentityKey(track)
        if (lookupKey == lastArtLookupKey && albumArtLookupJob?.isActive == true) return
        lastArtLookupKey = lookupKey

        albumArtLookupJob?.cancel()
        albumArtLookupJob = scope.launch {
            val enriched = withTimeoutOrNull(5_000L.milliseconds) {
                repository.enrichLiveTrack(track)
            } ?: return@launch

            if (enriched.artworkUrl != track.artworkUrl || enriched.album != track.album) {
                val targetKey = trackIdentityKey(track)
                _uiState.update { prev ->
                    val updatedActive = prev.activeSong?.let { current ->
                        if (trackIdentityKey(current) == targetKey) {
                            current.copy(
                                artworkUrl = enriched.artworkUrl ?: current.artworkUrl,
                                album = current.album.ifBlank { enriched.album }
                            )
                        } else {
                            current
                        }
                    }
                    val updatedStationNow = prev.stationNow?.let { sn ->
                        sn.copy(
                            nowTrack = sn.nowTrack?.let { nt ->
                                if (trackIdentityKey(nt) == targetKey) {
                                    nt.copy(
                                        artworkUrl = enriched.artworkUrl ?: nt.artworkUrl,
                                        album = nt.album.ifBlank { enriched.album }
                                    )
                                } else {
                                    nt
                                }
                            },
                            recentTracks = sn.recentTracks.map { rt ->
                                if (trackIdentityKey(rt) == targetKey) {
                                    rt.copy(
                                        artworkUrl = enriched.artworkUrl ?: rt.artworkUrl,
                                        album = rt.album.ifBlank { enriched.album }
                                    )
                                } else {
                                    rt
                                }
                            }
                        )
                    }
                    prev.copy(
                        activeSong = updatedActive,
                        stationNow = updatedStationNow
                    )
                }
                val latest = _uiState.value
                pushNotificationMetadataIfChanged(latest)
                cacheCurrentLiveArtworkUrls(latest.stationNow, latest.activeSong)
            }
        }
    }

    /**
     * Called by the UI when Coil fails to load a track's remote artwork URL (e.g. a broken or 404
     * MetaRadio cover URL): blacklists the dead URL, clears it from state, and immediately fetches
     * a working cover from iTunes/Deezer so the thumbnail recovers instead of staying on the music icon.
     */
    fun onTrackArtworkLoadFailed(track: TrackInfo) {
        val brokenUrl = track.artworkUrl
        if (!brokenUrl.isNullOrBlank()) {
            cacheStorage.evictCorruptImage(brokenUrl)
            repository.markTrackArtworkUrlBroken(track, brokenUrl)
        }
        val targetKey = trackIdentityKey(track)
        if (targetKey.isBlank()) return

        val clearedTrack = track.copy(artworkUrl = null)
        _uiState.update { prev ->
            val updatedActive = prev.activeSong?.let { current ->
                if (trackIdentityKey(current) == targetKey && current.artworkUrl == brokenUrl) {
                    current.copy(artworkUrl = null)
                } else {
                    current
                }
            }
            val updatedSn = prev.stationNow?.let { sn ->
                sn.copy(
                    nowTrack = sn.nowTrack?.let { nt ->
                        if (trackIdentityKey(nt) == targetKey && nt.artworkUrl == brokenUrl) {
                            nt.copy(artworkUrl = null)
                        } else {
                            nt
                        }
                    },
                    recentTracks = sn.recentTracks.map { rt ->
                        if (trackIdentityKey(rt) == targetKey && rt.artworkUrl == brokenUrl) {
                            rt.copy(artworkUrl = null)
                        } else {
                            rt
                        }
                    }
                )
            }
            prev.copy(activeSong = updatedActive, stationNow = updatedSn)
        }

        if (repository.needsAlbumArtLookup(clearedTrack)) {
            val activeKey = _uiState.value.activeSong?.let(::trackIdentityKey)
            if (activeKey == targetKey) {
                triggerAsyncAlbumArtLookup(clearedTrack)
            } else {
                triggerAsyncRecentArtLookups(listOf(clearedTrack))
            }
        }
    }

    /**
     * Resolves missing album covers for Recently Played tracks individually without cancelling
     * in-flight lookups on every 6-second stationnow poll, updating each row as soon as its
     * cover arrives.
     */
    private fun triggerAsyncRecentArtLookups(recentTracks: List<TrackInfo>) {
        val missing = recentTracks.take(MAX_RECENT_TRACKS)
            .filter { it.artworkUrl.isNullOrBlank() && repository.needsAlbumArtLookup(it) }
            .distinctBy { trackIdentityKey(it) }
        if (missing.isEmpty()) return

        for (track in missing) {
            val targetKey = trackIdentityKey(track)
            if (targetKey.isBlank() || !inFlightRecentArtKeys.add(targetKey)) continue

            val job = scope.launch(Dispatchers.IO) {
                try {
                    val enriched = recentArtSemaphore.withPermit {
                        val res = withTimeoutOrNull(6_000L.milliseconds) {
                            repository.enrichLiveTrack(track)
                        }
                        // Brief polite pacing to avoid iTunes/Deezer burst throttling
                        delay(150L.milliseconds)
                        res
                    }
                    if (enriched != null && (!enriched.artworkUrl.isNullOrBlank() || enriched.album.isNotBlank())) {
                        _uiState.update { prev ->
                            val sn = prev.stationNow ?: return@update prev
                            var changed = false
                            val updatedRecents = sn.recentTracks.map { rt ->
                                if (trackIdentityKey(rt) == targetKey) {
                                    val newArt = rt.artworkUrl ?: enriched.artworkUrl
                                    val newAlbum = rt.album.ifBlank { enriched.album }
                                    if (newArt != rt.artworkUrl || newAlbum != rt.album) {
                                        changed = true
                                        rt.copy(artworkUrl = newArt, album = newAlbum)
                                    } else {
                                        rt
                                    }
                                } else {
                                    rt
                                }
                            }
                            if (!changed) prev else prev.copy(stationNow = sn.copy(recentTracks = updatedRecents))
                        }
                        val latest = _uiState.value
                        cacheCurrentLiveArtworkUrls(latest.stationNow, latest.activeSong)
                    }
                } finally {
                    inFlightRecentArtKeys.remove(targetKey)
                    recentArtJobs.remove(targetKey)
                }
            }
            recentArtJobs[targetKey] = job
        }
    }
}