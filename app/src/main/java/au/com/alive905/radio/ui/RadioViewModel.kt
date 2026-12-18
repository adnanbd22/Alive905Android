package au.com.alive905.radio.ui
import android.app.Application
import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import au.com.alive905.radio.data.MetaRadioRepository
import au.com.alive905.radio.data.EpisodeBookmark
import au.com.alive905.radio.data.EpisodeDownloadStatus
import au.com.alive905.radio.data.OmnyClipInfo
import au.com.alive905.radio.data.PrivateEpisodeDownloadManager
import au.com.alive905.radio.data.ProgramCatalogItem
import au.com.alive905.radio.data.QueuedEpisodeItem
import au.com.alive905.radio.data.SavedSongEntry
import au.com.alive905.radio.data.StationCacheStorage
import au.com.alive905.radio.data.TrackInfo
import au.com.alive905.radio.data.ListeningStats
import au.com.alive905.radio.data.WakeUpAlarmConfig
import au.com.alive905.radio.player.LiveStreamMetadataBus
import au.com.alive905.radio.reminders.NewEpisodeAlertScheduler
import au.com.alive905.radio.reminders.ShowReminderManager
import au.com.alive905.radio.reminders.WakeUpAlarmManager
import au.com.alive905.radio.ui.theme.ThemePreference
import coil.annotation.ExperimentalCoilApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
class RadioViewModel(application: Application) : AndroidViewModel(application) {
    private val prefsStore = RadioPreferencesStore(application)
    private val repository = MetaRadioRepository()
    private val cacheStorage = StationCacheStorage(application)
    private val episodeDownloadManager = PrivateEpisodeDownloadManager(application)
    private val defaultExtras = repository.defaultStationExtras()
    private val _uiState = MutableStateFlow(
        RadioUiState(
            themePreference = prefsStore.loadThemePreference(),
            favouriteShowIds = prefsStore.loadFavouriteShowIds(),
            reminderShowIds = prefsStore.loadReminderShowIds(),
            onDemandPlaybackSpeed = prefsStore.loadPlaybackSpeed(),
            showPlaybackSpeeds = prefsStore.loadShowPlaybackSpeeds(),
            savedClipPositionsMs = prefsStore.loadClipPositions(),
            continueListening = prefsStore.loadContinueListening(),
            socialLinks = defaultExtras.socialLinks,
            sponsors = defaultExtras.sponsors,
            downloadedEpisodes = episodeDownloadManager.downloads.value,
            downloadedEpisodesBytes = episodeDownloadManager.totalDownloadedBytes.value,
            onDemandQueue = prefsStore.loadOnDemandQueue(),
            savedSongs = prefsStore.loadSavedSongs(),
            wakeUpAlarm = prefsStore.loadWakeUpAlarm(),
            newEpisodeAlertsEnabled = prefsStore.loadNewEpisodeAlertsEnabled(),
            voiceBoostEnabled = prefsStore.loadVoiceBoostEnabled(),
            trimSilenceEnabled = prefsStore.loadTrimSilenceEnabled(),
            autoQueueNextEpisode = prefsStore.loadAutoQueueNextEpisode(),
            vaultMaxBytes = prefsStore.loadVaultMaxBytes(),
            largeTextAccessibilityMode = prefsStore.loadLargeTextAccessibilityMode(),
            completedClipIds = prefsStore.loadCompletedClipIds(),
            warnOnMeteredData = prefsStore.loadWarnOnMeteredData(),
            lowDataStreamModeEnabled = prefsStore.loadLowDataStreamModeEnabled(),
            downloadOverWifiOnly = prefsStore.loadDownloadOverWifiOnly(),
            autoDeletePlayedDownloads = prefsStore.loadAutoDeletePlayedDownloads(),
            keepScreenAwakeOnListen = prefsStore.loadKeepScreenAwakeOnListen(),
            listeningStats = prefsStore.loadListeningStats(),
            episodeBookmarks = prefsStore.loadEpisodeBookmarks(),
            hideCompletedEpisodes = prefsStore.loadHideCompletedEpisodes(),
            resumeOnBluetoothReconnect = prefsStore.loadResumeOnBluetoothReconnect(),
            customSleepMinutes = prefsStore.loadCustomSleepMinutes(),
            bedtimeModeEnabled = prefsStore.loadBedtimeModeEnabled(),
            cmcdTelemetryEnabled = prefsStore.loadCmcdTelemetryEnabled()
        )
    )
    val uiState: StateFlow<RadioUiState> = _uiState.asStateFlow()
    private val catalogSync = CatalogSyncManager(
        application = application,
        repository = repository,
        cacheStorage = cacheStorage,
        _uiState = _uiState,
        scope = viewModelScope
    )
    private val playbackController = PlaybackSessionController(
        application = application,
        repository = repository,
        cacheStorage = cacheStorage,
        prefsStore = prefsStore,
        catalogSync = catalogSync,
        episodeDownloadManager = episodeDownloadManager,
        _uiState = _uiState,
        scope = viewModelScope
    )
    private var connectivityManager: ConnectivityManager? = null
    private var networkStatusCallback: ConnectivityManager.NetworkCallback? = null
    init {
        playbackController.start()
        observeNetworkConnectivity()
        viewModelScope.launch {
            episodeDownloadManager.downloads.collect { map ->
                _uiState.update { it.copy(downloadedEpisodes = map) }
            }
        }
        viewModelScope.launch {
            episodeDownloadManager.progressMap.collect { prog ->
                _uiState.update { it.copy(episodeDownloadProgress = prog) }
            }
        }
        viewModelScope.launch {
            episodeDownloadManager.totalDownloadedBytes.collect { bytes ->
                _uiState.update { it.copy(downloadedEpisodesBytes = bytes) }
            }
        }
        viewModelScope.launch {
            LiveStreamMetadataBus.playerDiagnosticState.collect { playerState ->
                _uiState.update { it.copy(playerDiagnosticState = playerState) }
            }
        }
        viewModelScope.launch {
            LiveStreamMetadataBus.lastPlayerError.collect { playerErr ->
                _uiState.update { it.copy(lastPlayerError = playerErr) }
            }
        }
        catalogSync.initializeFromCacheAndSync()
        catalogSync.loadStationExtras()
        refreshCacheDiskUsage()
        NewEpisodeAlertScheduler.syncSchedule(application, _uiState.value.newEpisodeAlertsEnabled)
        // Quietly warm live show metadata in background (for Guide ON AIR highlight,
        // never displayed on Listen Now tab until live audio has actually started streaming)
        viewModelScope.launch {
            repository.fetchStationNow().onSuccess { data ->
                playbackController.applyStationNow(data)
            }
        }
    }
    private fun observeNetworkConnectivity() {
        try {
            val app = getApplication<Application>()
            val cm = app.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return
            connectivityManager = cm
            fun checkOnline(): Boolean {
                val active = cm.activeNetwork ?: return false
                val caps = cm.getNetworkCapabilities(active) ?: return false
                return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            }
            _uiState.update {
                it.copy(
                    isOffline = !checkOnline(),
                    isMeteredNetwork = cm.isActiveNetworkMetered
                )
            }
            val cb = object : ConnectivityManager.NetworkCallback() {
                override fun onAvailable(network: Network) {
                    val wasOffline = _uiState.value.isOffline
                    _uiState.update {
                        it.copy(
                            isOffline = false,
                            isMeteredNetwork = cm.isActiveNetworkMetered
                        )
                    }
                    if (wasOffline) {
                        playbackController.onNetworkRestored()
                    }
                }
                override fun onLost(network: Network) {
                    _uiState.update {
                        it.copy(
                            isOffline = !checkOnline(),
                            isMeteredNetwork = cm.isActiveNetworkMetered
                        )
                    }
                }
                override fun onCapabilitiesChanged(network: Network, networkCapabilities: NetworkCapabilities) {
                    val hasNet = networkCapabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                    val isMetered = !networkCapabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED)
                    val wasOffline = _uiState.value.isOffline
                    _uiState.update {
                        it.copy(
                            isOffline = !hasNet,
                            isMeteredNetwork = isMetered
                        )
                    }
                    if (hasNet && wasOffline) {
                        playbackController.onNetworkRestored()
                    }
                }
            }
            networkStatusCallback = cb
            cm.registerDefaultNetworkCallback(cb)
        } catch (_: Throwable) {
        }
    }
    // =====================================
    // USER PREFERENCES, FAVOURITES & REMINDERS
    // =====================================
    fun setThemePreference(preference: ThemePreference) {
        prefsStore.saveThemePreference(preference)
        _uiState.update { it.copy(themePreference = preference) }
    }
    fun toggleFavouriteShow(programId: String) {
        if (programId.isBlank()) return
        val current = _uiState.value.favouriteShowIds
        val updated = if (programId in current) current - programId else current + programId
        prefsStore.saveFavouriteShowIds(updated)
        _uiState.update { it.copy(favouriteShowIds = updated) }
        catalogSync.syncFavouriteShowsToAuto(favIds = updated)
    }
    fun toggleShowReminder(program: ProgramCatalogItem): String? {
        if (program.id.isBlank()) return null
        val app = getApplication<Application>()
        val current = _uiState.value.reminderShowIds
        val message: String
        val updated = if (program.id in current) {
            ShowReminderManager.cancelReminder(app, program.id)
            message = "Reminder turned off for ${program.name}"
            current - program.id
        } else {
            val triggerMs = ShowReminderManager.scheduleReminderForProgram(app, program)
            message = if (triggerMs != null) {
                val formatted = Instant.ofEpochMilli(triggerMs)
                    .atZone(ZoneId.systemDefault())
                    .format(DateTimeFormatter.ofPattern("EEE h:mm a", Locale.ENGLISH))
                "Reminder set for $formatted"
            } else {
                "Reminder set for ${program.name}"
            }
            current + program.id
        }
        prefsStore.saveReminderShowIds(updated)
        _uiState.update { it.copy(reminderShowIds = updated) }
        return message
    }
    fun selectDay(day: String) {
        _uiState.update { it.copy(selectedDay = day) }
    }
    // =====================================
    // CACHE & CATALOG DELEGATION
    // =====================================
    fun resolveImageModel(url: String?): Any? = cacheStorage.resolveImageModel(url)
    fun resolveImageAspectRatio(url: String?): Float? = cacheStorage.getCachedImageAspectRatio(url)
    fun onImageLoadFailed(url: String?) = cacheStorage.evictCorruptImage(url)
    fun onTrackArtworkLoadFailed(track: TrackInfo) = playbackController.onTrackArtworkLoadFailed(track)
    fun findCatalogProgramId(showIdOrSlug: String): String? =
        catalogSync.findCatalogProgramId(showIdOrSlug)
    fun refreshProgramGuide(forceNetwork: Boolean = true, fromUserPull: Boolean = false) =
        catalogSync.refreshProgramGuide(forceNetwork = forceNetwork, fromUserPull = fromUserPull)
    fun ensureShowDetailsLoaded(programId: String) =
        catalogSync.ensureShowDetailsLoaded(programId)
    fun loadOmnyClipsForShow(programId: String, forceReload: Boolean = false) =
        catalogSync.loadOmnyClipsForShow(programId, forceReload)
    fun loadMoreOmnyClipsForShow(programId: String) =
        catalogSync.loadMoreOmnyClipsForShow(programId)
    // =====================================
    // PLAYBACK, SLEEP TIMER, CONTINUE LISTENING & CAST DELEGATION
    // =====================================
    fun onAppForegrounded() = playbackController.onAppForegrounded()
    fun onAppBackgrounded() = playbackController.onAppBackgrounded()
    fun togglePlayback() = playbackController.togglePlayback()
    fun retryLiveStreamNow() = playbackController.retryLiveStreamNow()
    fun startPlaybackIfNotPlaying() = playbackController.startPlaybackIfNotPlaying()
    fun jumpToLiveEdge() = playbackController.jumpToLiveEdge()
    fun playOrToggleOnDemandClip(
        clip: OmnyClipInfo,
        showId: String,
        showName: String,
        explicitStartPositionMs: Long? = null
    ) = playbackController.playOrToggleOnDemandClip(clip, showId, showName, explicitStartPositionMs)
    fun toggleActiveOnDemandPlayPause() = playbackController.toggleActiveOnDemandPlayPause()
    fun skipOnDemandBy(deltaMs: Long) = playbackController.skipOnDemandBy(deltaMs)
    fun setOnDemandPlaybackSpeed(speed: Float, showId: String? = null) =
        playbackController.setOnDemandPlaybackSpeed(speed, showId)
    fun stopOnDemandPlayback() = playbackController.stopOnDemandPlayback()
    fun seekOnDemandTo(positionMs: Long) = playbackController.seekOnDemandTo(positionMs)
    fun setOnDemandScrubbingMode(enabled: Boolean) = playbackController.setOnDemandScrubbingMode(enabled)
    fun resumeContinueListening() = playbackController.resumeContinueListening()
    fun dismissContinueListening() = playbackController.dismissContinueListening()
    fun setSleepTimer(option: SleepTimerOption) = playbackController.setSleepTimer(option)
    fun setCustomSleepTimer(minutes: Int) = playbackController.setCustomSleepTimer(minutes)
    fun cancelSleepTimer() = playbackController.cancelSleepTimer()
    fun selectCastDevice(routeId: String) = playbackController.selectCastDevice(routeId)
    fun toggleCastPlayPause() = playbackController.toggleCastPlayPause()
    fun seekCastBy(deltaMs: Long) = playbackController.seekCastBy(deltaMs)
    fun disconnectCast() = playbackController.disconnectCast()
    fun setCastVolume(volume: Float) = playbackController.setCastVolume(volume)
    fun toggleDownloadEpisode(
        clip: OmnyClipInfo,
        showId: String,
        showName: String,
        onBlockedByWifiOnly: ((String) -> Unit)? = null
    ) {
        if (episodeDownloadManager.isDownloaded(clip.id)) {
            deleteDownloadedEpisode(clip.id)
        } else if (episodeDownloadManager.progressMap.value[clip.id]?.status == EpisodeDownloadStatus.DOWNLOADING) {
            episodeDownloadManager.cancelDownload(clip.id)
        } else {
            downloadEpisodeIfMissing(clip, showId, showName, onBlockedByWifiOnly)
        }
    }
    fun downloadEpisodeIfMissing(
        clip: OmnyClipInfo,
        showId: String,
        showName: String,
        onBlocked: ((String) -> Unit)? = null
    ) {
        if (episodeDownloadManager.isDownloaded(clip.id)) return
        if (episodeDownloadManager.progressMap.value[clip.id]?.status == EpisodeDownloadStatus.DOWNLOADING) return
        if (_uiState.value.downloadOverWifiOnly && _uiState.value.isMeteredNetwork) {
            onBlocked?.invoke("Connect to Wi-Fi to download episodes (Wi-Fi Only is enabled)")
            return
        }
        if (hasLowStorageForClip(clip)) {
            onBlocked?.invoke("Not enough free storage on device to download this episode")
            return
        }
        val cap = _uiState.value.vaultMaxBytes
        if (cap > 0L) {
            val estBytes = if (clip.durationSeconds > 0.0) (clip.durationSeconds * 16_000.0).toLong() else 25_000_000L
            if (_uiState.value.downloadedEpisodesBytes + estBytes > cap) {
                onBlocked?.invoke("Offline vault storage limit reached")
                return
            }
        }
        viewModelScope.launch { episodeDownloadManager.downloadEpisode(clip, showId, showName) }
    }
    fun deleteDownloadedEpisode(clipId: String) {
        if (_uiState.value.activeOnDemandClip?.id == clipId && episodeDownloadManager.isDownloaded(clipId)) {
            playbackController.stopOnDemandPlayback()
        }
        viewModelScope.launch { episodeDownloadManager.deleteDownload(clipId) }
    }
    fun clearAllDownloadedEpisodes() {
        val activeId = _uiState.value.activeOnDemandClip?.id
        if (activeId != null && episodeDownloadManager.isDownloaded(activeId)) {
            playbackController.stopOnDemandPlayback()
        }
        viewModelScope.launch { episodeDownloadManager.clearAllDownloads() }
    }
    fun runDiagnosticsProbe() {
        viewModelScope.launch {
            _uiState.update { it.copy(isRunningDiagnostics = true) }
            val report = repository.probeStationNowDiagnostics(
                playerState = LiveStreamMetadataBus.playerDiagnosticState.value,
                lastPlayerError = LiveStreamMetadataBus.lastPlayerError.value,
                cachedImageCount = cacheStorage.countCachedImages(),
                downloadedEpisodeCount = episodeDownloadManager.downloads.value.size,
                downloadedBytes = episodeDownloadManager.totalDownloadedBytes.value
            )
            _uiState.update {
                it.copy(
                    diagnosticsReport = report,
                    isRunningDiagnostics = false
                )
            }
        }
    }
    // =====================================
    // MY QUEUE (CROSS-SHOW ON-DEMAND QUEUE)
    // =====================================
    fun toggleQueueEpisode(clip: OmnyClipInfo, showId: String, showName: String): String {
        val current = _uiState.value.onDemandQueue
        val exists = current.any { it.clip.id == clip.id }
        val updated = if (exists) {
            current.filterNot { it.clip.id == clip.id }
        } else {
            current + QueuedEpisodeItem(clip = clip, showId = showId, showName = showName)
        }
        prefsStore.saveOnDemandQueue(updated)
        _uiState.update { it.copy(onDemandQueue = updated) }
        return if (exists) "Removed from My Queue" else "Added to My Queue"
    }
    fun playNextInQueue(clip: OmnyClipInfo, showId: String, showName: String) {
        val withoutClip = _uiState.value.onDemandQueue.filterNot { it.clip.id == clip.id }
        val updated = listOf(QueuedEpisodeItem(clip = clip, showId = showId, showName = showName)) + withoutClip
        prefsStore.saveOnDemandQueue(updated)
        _uiState.update { it.copy(onDemandQueue = updated) }
    }
    fun removeFromQueue(clipId: String) {
        val updated = _uiState.value.onDemandQueue.filterNot { it.clip.id == clipId }
        prefsStore.saveOnDemandQueue(updated)
        _uiState.update { it.copy(onDemandQueue = updated) }
    }
    fun moveQueueItem(fromIndex: Int, toIndex: Int) {
        val current = _uiState.value.onDemandQueue.toMutableList()
        if (fromIndex !in current.indices || toIndex !in current.indices || fromIndex == toIndex) return
        val item = current.removeAt(fromIndex)
        current.add(toIndex, item)
        prefsStore.saveOnDemandQueue(current)
        _uiState.update { it.copy(onDemandQueue = current) }
    }
    fun clearQueue() {
        prefsStore.saveOnDemandQueue(emptyList())
        _uiState.update { it.copy(onDemandQueue = emptyList()) }
    }
    fun playQueuedEpisode(item: QueuedEpisodeItem) {
        val updated = _uiState.value.onDemandQueue.filterNot { it.clip.id == item.clip.id }
        prefsStore.saveOnDemandQueue(updated)
        _uiState.update { it.copy(onDemandQueue = updated) }
        playbackController.playOrToggleOnDemandClip(item.clip, item.showId, item.showName)
    }
    // =====================================
    // SAVED SONGS
    // =====================================
    fun toggleSavedSong(track: TrackInfo, showName: String = ""): Boolean {
        val key = SavedSongEntry.keyFor(track.title, track.artist)
        if (key == "|") return false
        val current = _uiState.value.savedSongs
        val exists = current.any { it.id == key }
        val updated = if (exists) {
            current.filterNot { it.id == key }
        } else {
            listOf(
                SavedSongEntry(
                    id = key,
                    title = track.title.trim(),
                    artist = track.artist.trim(),
                    album = track.album.trim(),
                    artworkUrl = track.artworkUrl,
                    showName = showName.trim()
                )
            ) + current
        }
        prefsStore.saveSavedSongs(updated)
        val added = !exists
        _uiState.update { prev ->
            prev.copy(
                savedSongs = updated,
                recentlySavedSongIds = if (added) prev.recentlySavedSongIds + key else prev.recentlySavedSongIds - key
            )
        }
        return added
    }
    fun removeSavedSong(songId: String) {
        val updated = _uiState.value.savedSongs.filterNot { it.id == songId }
        prefsStore.saveSavedSongs(updated)
        _uiState.update { prev ->
            prev.copy(
                savedSongs = updated,
                recentlySavedSongIds = prev.recentlySavedSongIds - songId
            )
        }
    }
    fun clearAllSavedSongs() {
        prefsStore.saveSavedSongs(emptyList())
        _uiState.update { it.copy(savedSongs = emptyList(), recentlySavedSongIds = emptySet()) }
    }
    fun resetListeningStats() {
        prefsStore.clearListeningStats()
        _uiState.update { it.copy(listeningStats = ListeningStats()) }
    }
    // =====================================
    // WAKE-UP RADIO ALARM & NEW EPISODE ALERTS
    // =====================================
    fun saveWakeUpAlarm(config: WakeUpAlarmConfig): String {
        val app = getApplication<Application>()
        prefsStore.saveWakeUpAlarm(config)
        _uiState.update { it.copy(wakeUpAlarm = config) }
        return if (config.enabled) {
            val triggerMs = WakeUpAlarmManager.scheduleAlarm(app, config)
            if (triggerMs != null) {
                val formatted = Instant.ofEpochMilli(triggerMs)
                    .atZone(ZoneId.systemDefault())
                    .format(DateTimeFormatter.ofPattern("EEE h:mm a", Locale.ENGLISH))
                "Wake-Up Alarm set for $formatted"
            } else {
                "Wake-Up Alarm saved"
            }
        } else {
            WakeUpAlarmManager.cancelAlarm(app)
            "Wake-Up Alarm turned off"
        }
    }
    fun setNewEpisodeAlertsEnabled(enabled: Boolean): String {
        val app = getApplication<Application>()
        prefsStore.saveNewEpisodeAlertsEnabled(enabled)
        _uiState.update { it.copy(newEpisodeAlertsEnabled = enabled) }
        NewEpisodeAlertScheduler.syncSchedule(app, enabled)
        return if (enabled) {
            "New Episode Alerts enabled (checks every 6h on Wi-Fi)"
        } else {
            "New Episode Alerts turned off"
        }
    }
    // =====================================
    // AUDIO ENHANCEMENTS, METERED DATA & CACHE CONTROLS
    // =====================================
    fun setVoiceBoostEnabled(enabled: Boolean) {
        prefsStore.saveVoiceBoostEnabled(enabled)
        _uiState.update { it.copy(voiceBoostEnabled = enabled) }
        playbackController.pushAudioEnhancements(
            voiceBoost = enabled,
            trimSilence = _uiState.value.trimSilenceEnabled
        )
    }
    fun setTrimSilenceEnabled(enabled: Boolean) {
        prefsStore.saveTrimSilenceEnabled(enabled)
        _uiState.update { it.copy(trimSilenceEnabled = enabled) }
        playbackController.pushAudioEnhancements(
            voiceBoost = _uiState.value.voiceBoostEnabled,
            trimSilence = enabled
        )
    }
    fun setWarnOnMeteredData(enabled: Boolean) {
        prefsStore.saveWarnOnMeteredData(enabled)
        _uiState.update { it.copy(warnOnMeteredData = enabled) }
    }
    fun setLowDataStreamModeEnabled(enabled: Boolean) {
        prefsStore.saveLowDataStreamModeEnabled(enabled)
        _uiState.update { it.copy(lowDataStreamModeEnabled = enabled) }
    }
    fun setDownloadOverWifiOnly(enabled: Boolean) {
        prefsStore.saveDownloadOverWifiOnly(enabled)
        _uiState.update { it.copy(downloadOverWifiOnly = enabled) }
    }
    fun setAutoDeletePlayedDownloads(enabled: Boolean) {
        prefsStore.saveAutoDeletePlayedDownloads(enabled)
        _uiState.update { it.copy(autoDeletePlayedDownloads = enabled) }
    }
    fun setKeepScreenAwakeOnListen(enabled: Boolean) {
        prefsStore.saveKeepScreenAwakeOnListen(enabled)
        _uiState.update { it.copy(keepScreenAwakeOnListen = enabled) }
    }
    fun clearSavedClipPosition(clipId: String) {
        if (clipId.isBlank()) return
        clearSavedClipPositions(setOf(clipId))
    }
    fun clearSavedClipPositions(clipIds: Collection<String>) {
        val ids = clipIds.filter { it.isNotBlank() }.toSet()
        if (ids.isEmpty()) return
        val updated = _uiState.value.savedClipPositionsMs - ids
        prefsStore.saveClipPositions(updated)
        val clearContinue = _uiState.value.continueListening?.clip?.id in ids
        if (clearContinue) {
            prefsStore.clearContinueListening()
        }
        _uiState.update { prev ->
            prev.copy(
                savedClipPositionsMs = updated,
                continueListening = if (clearContinue) null else prev.continueListening
            )
        }
    }
    fun hasLowStorageForClip(clip: OmnyClipInfo): Boolean {
        val availBytes = try {
            val dirPath = getApplication<Application>().filesDir.absolutePath
            val stat = android.os.StatFs(dirPath)
            stat.availableBytes
        } catch (_: Throwable) {
            Long.MAX_VALUE
        }
        val estBytes = ((clip.durationSeconds * 16_000.0).toLong()).coerceAtLeast(15L * 1024L * 1024L)
        return availBytes < (estBytes + 50L * 1024L * 1024L)
    }
    fun refreshCacheDiskUsage() {
        viewModelScope.launch {
            val bytes = withContext(Dispatchers.IO) { cacheStorage.computeCacheSizeBytes() }
            _uiState.update { it.copy(cacheDiskBytes = bytes) }
        }
    }
    @OptIn(ExperimentalCoilApi::class)
    fun clearImageAndMetadataCache(onComplete: (String) -> Unit = {}) {
        viewModelScope.launch {
            catalogSync.cancel()
            try {
                val loader = coil.Coil.imageLoader(getApplication())
                loader.memoryCache?.clear()
                withContext(Dispatchers.IO) {
                    loader.diskCache?.clear()
                }
            } catch (_: Throwable) {
            }
            val freshStats = cacheStorage.clearAllCache()
            val remainingBytes = withContext(Dispatchers.IO) { cacheStorage.computeCacheSizeBytes() }
            _uiState.update { prev ->
                prev.copy(
                    cacheStats = freshStats,
                    cacheDiskBytes = remainingBytes,
                    cacheRevision = prev.cacheRevision + 1
                )
            }
            onComplete("Image & metadata cache cleared")
        }
    }
    fun setAutoQueueNextEpisode(enabled: Boolean) {
        prefsStore.saveAutoQueueNextEpisode(enabled)
        _uiState.update { it.copy(autoQueueNextEpisode = enabled) }
    }
    fun setVaultMaxBytes(maxBytes: Long) {
        val safe = maxBytes.coerceAtLeast(0L)
        prefsStore.saveVaultMaxBytes(safe)
        _uiState.update { it.copy(vaultMaxBytes = safe) }
    }
    fun setLargeTextAccessibilityMode(enabled: Boolean) {
        prefsStore.saveLargeTextAccessibilityMode(enabled)
        _uiState.update { it.copy(largeTextAccessibilityMode = enabled) }
    }
    fun setBedtimeModeEnabled(enabled: Boolean, sleepMinutes: Int = _uiState.value.customSleepMinutes) {
        if (enabled) {
            prefsStore.saveKeepScreenAwakeOnListen(false)
            playbackController.setCustomSleepTimer(sleepMinutes)
            prefsStore.saveBedtimeModeEnabled(true)
            _uiState.update { it.copy(bedtimeModeEnabled = true, keepScreenAwakeOnListen = false) }
        } else {
            prefsStore.saveBedtimeModeEnabled(false)
            playbackController.cancelSleepTimer()
            _uiState.update { it.copy(bedtimeModeEnabled = false) }
        }
    }
    fun addSleepTimerMinutes(extraMinutes: Int) {
        val currentSec = _uiState.value.sleepTimerRemainingSec ?: 0L
        val addedSec = extraMinutes.coerceIn(1, 120) * 60L
        val nextMins = (((currentSec + addedSec + 59L) / 60L).toInt()).coerceIn(1, 240)
        playbackController.setCustomSleepTimer(nextMins)
    }
    fun setResumeOnBluetoothReconnect(enabled: Boolean) {
        prefsStore.saveResumeOnBluetoothReconnect(enabled)
        _uiState.update { it.copy(resumeOnBluetoothReconnect = enabled) }
    }
    fun setHideCompletedEpisodes(hide: Boolean) {
        prefsStore.saveHideCompletedEpisodes(hide)
        _uiState.update { it.copy(hideCompletedEpisodes = hide) }
    }
    fun toggleReverseEpisodesOrder() {
        _uiState.update { it.copy(reverseEpisodesOrder = !it.reverseEpisodesOrder) }
    }
    fun addEpisodeBookmark(clip: OmnyClipInfo, showId: String, showName: String, positionMs: Long, note: String = "") {
        if (clip.id.isBlank()) return
        val bm = EpisodeBookmark(
            id = "${clip.id}_${positionMs.coerceAtLeast(0L)}_${System.currentTimeMillis()}",
            clipId = clip.id,
            showId = showId,
            showName = showName,
            episodeTitle = clip.displayTitleForShow(showName),
            positionMs = positionMs.coerceAtLeast(0L),
            note = note.trim()
        )
        val updated = (listOf(bm) + _uiState.value.episodeBookmarks).take(200)
        prefsStore.saveEpisodeBookmarks(updated)
        _uiState.update { it.copy(episodeBookmarks = updated) }
    }
    fun prepareBookmarkSeekPosition(clipId: String, positionMs: Long) {
        if (clipId.isBlank()) return
        val clamped = positionMs.coerceAtLeast(0L)
        val updated = LinkedHashMap(_uiState.value.savedClipPositionsMs)
        updated[clipId] = clamped
        prefsStore.saveClipPositions(updated)
        _uiState.update { it.copy(savedClipPositionsMs = updated) }
    }
    fun deleteEpisodeBookmark(bookmarkId: String) {
        val updated = _uiState.value.episodeBookmarks.filterNot { it.id == bookmarkId }
        prefsStore.saveEpisodeBookmarks(updated)
        _uiState.update { it.copy(episodeBookmarks = updated) }
    }
    fun setCmcdTelemetryEnabled(enabled: Boolean) {
        prefsStore.saveCmcdTelemetryEnabled(enabled)
        _uiState.update { it.copy(cmcdTelemetryEnabled = enabled) }
    }
    override fun onCleared() {
        catalogSync.cancel()
        playbackController.release()
        try {
            networkStatusCallback?.let { connectivityManager?.unregisterNetworkCallback(it) }
        } catch (_: Throwable) {
        }
        networkStatusCallback = null
    }
}
