package au.com.alive905.radio.player

import androidx.media3.common.MediaMetadata
import au.com.alive905.radio.data.OmnyClipInfo
import au.com.alive905.radio.data.ProgramCatalogItem
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class IcyStreamEvent(
    val rawTitle: String,
    val artist: String,
    val title: String,
    val receivedAtEpochMs: Long
)

data class CachedAutoOnDemandEntry(
    val showName: String,
    val clip: OmnyClipInfo
)

object LiveStreamMetadataBus {

    private val _icyEvents = MutableStateFlow<IcyStreamEvent?>(null)
    val icyEvents: StateFlow<IcyStreamEvent?> = _icyEvents.asStateFlow()

    private val _displayMetadata = MutableStateFlow<MediaMetadata?>(null)
    val displayMetadata: StateFlow<MediaMetadata?> = _displayMetadata.asStateFlow()

    private val _currentShowName = MutableStateFlow<String?>(null)
    val currentShowName: StateFlow<String?> = _currentShowName.asStateFlow()

    private val _isAudioActivelyStreaming = MutableStateFlow(false)
    val isAudioActivelyStreaming: StateFlow<Boolean> = _isAudioActivelyStreaming.asStateFlow()

    private val _isAudioConnecting = MutableStateFlow(false)
    val isAudioConnecting: StateFlow<Boolean> = _isAudioConnecting.asStateFlow()

    private val _isReconnecting = MutableStateFlow(false)
    val isReconnecting: StateFlow<Boolean> = _isReconnecting.asStateFlow()

    private val _isAppHandlingLiveMetadata = MutableStateFlow(false)
    val isAppHandlingLiveMetadata: StateFlow<Boolean> = _isAppHandlingLiveMetadata.asStateFlow()

    private val _externalStopEventMs = MutableStateFlow(0L)
    val externalStopEventMs: StateFlow<Long> = _externalStopEventMs.asStateFlow()

    private val _favouriteShows = MutableStateFlow<List<ProgramCatalogItem>>(emptyList())
    val favouriteShows: StateFlow<List<ProgramCatalogItem>> = _favouriteShows.asStateFlow()

    private val _allProgramsCatalog = MutableStateFlow<List<ProgramCatalogItem>>(emptyList())
    val allProgramsCatalog: StateFlow<List<ProgramCatalogItem>> = _allProgramsCatalog.asStateFlow()

    private val _cachedOnDemandClips = MutableStateFlow<List<CachedAutoOnDemandEntry>>(emptyList())
    val cachedOnDemandClips: StateFlow<List<CachedAutoOnDemandEntry>> = _cachedOnDemandClips.asStateFlow()

    private val _playerDiagnosticState = MutableStateFlow("IDLE")
    val playerDiagnosticState: StateFlow<String> = _playerDiagnosticState.asStateFlow()

    private val _lastPlayerError = MutableStateFlow<String?>(null)
    val lastPlayerError: StateFlow<String?> = _lastPlayerError.asStateFlow()


    fun emitIcyTitle(rawTitle: String, artistHint: String = "") {
        val cleaned = rawTitle.trim()
        if (cleaned.isEmpty()) return

        val parsedPair = if (artistHint.isNotBlank()) {
            artistHint.trim() to cleaned
        } else {
            parseIcyStreamTitle(cleaned)
        }
        val parsedArtist = parsedPair.first
        val parsedTitle = parsedPair.second

        val current = _icyEvents.value
        if (current != null &&
            current.rawTitle.equals(cleaned, ignoreCase = true) &&
            current.artist.equals(parsedArtist, ignoreCase = true)
        ) {
            return
        }

        _icyEvents.value = IcyStreamEvent(
            rawTitle = cleaned,
            artist = parsedArtist,
            title = parsedTitle,
            receivedAtEpochMs = System.currentTimeMillis()
        )
    }

    fun updateDisplayMetadata(metadata: MediaMetadata?) {
        _displayMetadata.value = metadata
    }

    fun updateCurrentShowName(showName: String?) {
        val clean = showName?.trim()?.takeIf { it.isNotEmpty() }
        if (clean != null && clean != _currentShowName.value) {
            _currentShowName.value = clean
        }
    }

    fun setAudioActivelyStreaming(active: Boolean) {
        _isAudioActivelyStreaming.value = active
        if (active) {
            _isAudioConnecting.value = false
        }
    }

    fun setAudioConnecting(connecting: Boolean) {
        _isAudioConnecting.value = connecting
    }

    fun setReconnecting(reconnecting: Boolean) {
        _isReconnecting.value = reconnecting
    }

    fun setAppHandlingLiveMetadata(active: Boolean) {
        _isAppHandlingLiveMetadata.value = active
    }

    fun notifyExternalStop() {
        _externalStopEventMs.value = System.currentTimeMillis()
    }

    fun updateFavouriteShows(shows: List<ProgramCatalogItem>) {
        _favouriteShows.value = shows
    }

    fun updateAllProgramsCatalog(shows: List<ProgramCatalogItem>) {
        _allProgramsCatalog.value = shows
    }

    fun updateCachedOnDemandClips(entries: List<CachedAutoOnDemandEntry>) {
        _cachedOnDemandClips.value = entries.take(25)
    }

    fun updatePlayerDiagnosticState(state: String) {
        _playerDiagnosticState.value = state
    }

    fun updateLastPlayerError(error: String?) {
        _lastPlayerError.value = error
    }

    fun clearLastPlayerError() {
        _lastPlayerError.value = null
    }


    fun clearIcy() {
        _icyEvents.value = null
    }

    private fun parseIcyStreamTitle(raw: String): Pair<String, String> {
        val separators = listOf(" - ", " – ", " — ")
        for (sep in separators) {
            val idx = raw.indexOf(sep)
            if (idx > 0 && idx + sep.length < raw.length) {
                val left = raw.substring(0, idx).trim()
                val right = raw.substring(idx + sep.length).trim()
                if (left.isNotEmpty() && right.isNotEmpty()) {
                    return left to right
                }
            }
        }
        return "" to raw
    }
}
