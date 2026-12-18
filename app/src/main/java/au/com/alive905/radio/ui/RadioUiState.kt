package au.com.alive905.radio.ui

import au.com.alive905.radio.cast.CastUiState
import au.com.alive905.radio.data.BroadcastMode
import au.com.alive905.radio.data.EpisodeBookmark
import au.com.alive905.radio.data.DiagnosticsReport
import au.com.alive905.radio.data.DownloadedEpisodeRecord
import au.com.alive905.radio.data.EpisodeDownloadProgress
import au.com.alive905.radio.data.CacheStats
import au.com.alive905.radio.data.OmnyClipInfo
import au.com.alive905.radio.data.OmnyShowClipsResult
import au.com.alive905.radio.data.ProgramCatalogItem
import au.com.alive905.radio.data.ProgramInfo
import au.com.alive905.radio.data.QueuedEpisodeItem
import au.com.alive905.radio.data.SavedSongEntry
import au.com.alive905.radio.data.ScheduleMatcher
import au.com.alive905.radio.data.SocialLinkItem
import au.com.alive905.radio.data.SponsorItem
import au.com.alive905.radio.data.StationNowData
import au.com.alive905.radio.data.TrackInfo
import au.com.alive905.radio.data.ListeningStats
import au.com.alive905.radio.data.WakeUpAlarmConfig
import au.com.alive905.radio.ui.theme.ThemePreference

enum class ActiveAudioMode {
    NONE,
    LIVE_RADIO,
    ON_DEMAND
}

enum class SleepTimerOption(val label: String, val minutes: Int?) {
    MIN_15("15 minutes", 15),
    MIN_30("30 minutes", 30),
    MIN_45("45 minutes", 45),
    MIN_60("60 minutes", 60),
    END_OF_SHOW("End of current show", null),
    END_OF_EPISODE("Finish current episode", null)
}

data class ContinueListeningEntry(
    val clip: OmnyClipInfo,
    val showId: String,
    val showName: String,
    val positionMs: Long,
    val durationMs: Long
)

data class RadioUiState(
    val themePreference: ThemePreference = ThemePreference.SYSTEM,
    val isPlaying: Boolean = false,
    val isBuffering: Boolean = false,
    val isStartingPlayback: Boolean = false,
    val isReconnecting: Boolean = false,
    val isSessionActive: Boolean = false,
    val streamError: String? = null,
    val stationNow: StationNowData? = null,
    val broadcastMode: BroadcastMode = BroadcastMode.PRESENTER_TALKING,
    val activeSong: TrackInfo? = null,
    val justFinishedSong: TrackInfo? = null,
    val guideByDay: Map<String, List<ProgramInfo>> = emptyMap(),
    val programsCatalog: List<ProgramCatalogItem> = emptyList(),
    val favouriteShowIds: Set<String> = emptySet(),
    val reminderShowIds: Set<String> = emptySet(),
    val loadingShowDetailIds: Set<String> = emptySet(),
    val omnyClipsByShowId: Map<String, OmnyShowClipsResult> = emptyMap(),
    val loadingOmnyShowIds: Set<String> = emptySet(),
    val loadingMoreOmnyShowIds: Set<String> = emptySet(),
    val omnyErrorByShowId: Map<String, String> = emptyMap(),
    val activeOnDemandClip: OmnyClipInfo? = null,
    val activeOnDemandShowId: String? = null,
    val activeOnDemandShowName: String? = null,
    val isOnDemandPlaying: Boolean = false,
    val isOnDemandBuffering: Boolean = false,
    val onDemandPositionMs: Long = 0L,
    val onDemandDurationMs: Long = 0L,
    val onDemandPlaybackSpeed: Float = 1.0f,
    val showPlaybackSpeeds: Map<String, Float> = emptyMap(),
    val savedClipPositionsMs: Map<String, Long> = emptyMap(),
    val continueListening: ContinueListeningEntry? = null,
    val onDemandError: String? = null,
    val sleepTimerRemainingSec: Long? = null,
    val sleepTimerLabel: String? = null,
    val castState: CastUiState = CastUiState(),
    val isOffline: Boolean = false,
    val socialLinks: List<SocialLinkItem> = emptyList(),
    val sponsors: List<SponsorItem> = emptyList(),
    val isLoadingSponsors: Boolean = false,
    val cacheStats: CacheStats = CacheStats(),
    val cacheRevision: Int = 0,
    val todayDayName: String = ScheduleMatcher.currentSydneyDayName(),
    val selectedDay: String = ScheduleMatcher.currentSydneyDayName(),
    val isLoadingGuide: Boolean = true,
    val isUserRefreshingGuide: Boolean = false,
    val guideError: String? = null,
    val downloadedEpisodes: Map<String, DownloadedEpisodeRecord> = emptyMap(),
    val episodeDownloadProgress: Map<String, EpisodeDownloadProgress> = emptyMap(),
    val downloadedEpisodesBytes: Long = 0L,
    val diagnosticsReport: DiagnosticsReport? = null,
    val isRunningDiagnostics: Boolean = false,
    val playerDiagnosticState: String = "IDLE",
    val lastPlayerError: String? = null,
    val onDemandQueue: List<QueuedEpisodeItem> = emptyList(),
    val savedSongs: List<SavedSongEntry> = emptyList(),
    val wakeUpAlarm: WakeUpAlarmConfig = WakeUpAlarmConfig(),
    val newEpisodeAlertsEnabled: Boolean = false,
    val voiceBoostEnabled: Boolean = false,
    val trimSilenceEnabled: Boolean = false,
    val autoQueueNextEpisode: Boolean = false,
    val vaultMaxBytes: Long = 0L,
    val largeTextAccessibilityMode: Boolean = false,
    val completedClipIds: Set<String> = emptySet(),
    val isBehindLiveEdge: Boolean = false,
    val warnOnMeteredData: Boolean = false,
    val lowDataStreamModeEnabled: Boolean = false,
    val downloadOverWifiOnly: Boolean = false,
    val autoDeletePlayedDownloads: Boolean = false,
    val keepScreenAwakeOnListen: Boolean = false,
    val recentlySavedSongIds: Set<String> = emptySet(),
    val isMeteredNetwork: Boolean = false,
    val cacheDiskBytes: Long = 0L,
    val listeningStats: ListeningStats = ListeningStats(),
    val episodeBookmarks: List<EpisodeBookmark> = emptyList(),
    val hideCompletedEpisodes: Boolean = false,
    val resumeOnBluetoothReconnect: Boolean = false,
    val customSleepMinutes: Int = 20,
    val bedtimeModeEnabled: Boolean = false,
    val stopAtEndOfEpisode: Boolean = false,
    val reverseEpisodesOrder: Boolean = false,
    val cmcdTelemetryEnabled: Boolean = false
)
