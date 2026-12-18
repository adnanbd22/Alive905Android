package au.com.alive905.radio.tile

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.drawable.Icon
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import androidx.core.content.ContextCompat
import androidx.core.service.quicksettings.PendingIntentActivityWrapper
import androidx.core.service.quicksettings.TileServiceCompat
import android.app.PendingIntent
import au.com.alive905.radio.MainActivity
import au.com.alive905.radio.R
import au.com.alive905.radio.security.PermissionGatedFeature
import au.com.alive905.radio.security.PermissionGuard
import au.com.alive905.radio.data.MetaRadioRepository
import au.com.alive905.radio.data.ScheduleMatcher
import au.com.alive905.radio.data.StationCacheStorage
import au.com.alive905.radio.player.LiveStreamMetadataBus
import au.com.alive905.radio.player.RadioPlaybackService
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.atomic.AtomicLong

class Alive905TileService : TileService() {

    companion object {
        private const val TILE_SHOW_REFRESH_THROTTLE_MS = 30_000L
        private val lastNetworkFetchMs = AtomicLong(0L)

        fun requestTileUpdate(context: Context) {
            try {
                requestListeningState(
                    context.applicationContext,
                    ComponentName(context.applicationContext, Alive905TileService::class.java)
                )
            } catch (_: Throwable) {
            }
        }
    }

    private val tileScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var showLookupJob: Job? = null

    override fun onStartListening() {
        super.onStartListening()
        refreshTileState()
        ensureCurrentShowNameFresh()
    }

    override fun onStopListening() {
        showLookupJob?.cancel()
        showLookupJob = null
        super.onStopListening()
    }

    override fun onDestroy() {
        showLookupJob?.cancel()
        tileScope.cancel()
        super.onDestroy()
    }

    override fun onClick() {
        super.onClick()
        val currentlyPlaying = LiveStreamMetadataBus.isAudioActivelyStreaming.value ||
            LiveStreamMetadataBus.isAudioConnecting.value ||
            LiveStreamMetadataBus.isReconnecting.value
        if (!currentlyPlaying && !PermissionGuard.hasNotificationPermission(this)) {
            val openPermIntent = Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra(MainActivity.EXTRA_REQUEST_PERMISSION_FEATURE, PermissionGatedFeature.LIVE_PLAYBACK.name)
            }
            try {
                val wrapper = PendingIntentActivityWrapper(
                    this,
                    905_901,
                    openPermIntent,
                    PendingIntent.FLAG_UPDATE_CURRENT,
                    false
                )
                TileServiceCompat.startActivityAndCollapse(this, wrapper)
            } catch (_: Throwable) {
            }
            refreshTileState(optimisticPlaying = false)
            return
        }
        if (currentlyPlaying) {
            LiveStreamMetadataBus.setReconnecting(false)
            LiveStreamMetadataBus.setAudioConnecting(false)
            LiveStreamMetadataBus.setAudioActivelyStreaming(false)
            val stopIntent = Intent(this, RadioPlaybackService::class.java).apply {
                action = RadioPlaybackService.ACTION_STOP_STREAM
            }
            try {
                startService(stopIntent)
            } catch (_: Throwable) {
            }
            refreshTileState(optimisticPlaying = false)
        } else {
            val startIntent = Intent(this, RadioPlaybackService::class.java).apply {
                action = RadioPlaybackService.ACTION_TOGGLE_LIVE_FROM_TILE
                putExtra(RadioPlaybackService.EXTRA_STARTED_AS_FOREGROUND, true)
            }
            try {
                ContextCompat.startForegroundService(this, startIntent)
                refreshTileState(optimisticPlaying = true)
            } catch (_: Throwable) {
                refreshTileState(optimisticPlaying = false)
            }
        }
    }

    private fun ensureCurrentShowNameFresh() {
        val nowMs = System.currentTimeMillis()
        val hasKnownShow = !LiveStreamMetadataBus.currentShowName.value.isNullOrBlank()
        val shouldFetchNetwork = !LiveStreamMetadataBus.isAppHandlingLiveMetadata.value &&
            (nowMs - lastNetworkFetchMs.get() >= TILE_SHOW_REFRESH_THROTTLE_MS || !hasKnownShow)

        if (hasKnownShow && !shouldFetchNetwork) return

        showLookupJob?.cancel()
        showLookupJob = tileScope.launch {
            try {
                val appContext = applicationContext
                val repo = MetaRadioRepository()

                // Fast local fallback from cached or bundled weekly schedule so the show name appears immediately
                if (LiveStreamMetadataBus.currentShowName.value.isNullOrBlank()) {
                    val guide = StationCacheStorage(appContext).loadGuide()?.guideByDay
                        ?.takeIf { it.isNotEmpty() }
                        ?: repo.loadBundledFallbackGuide(appContext)
                    ScheduleMatcher.findScheduledOnAirShow(guide)?.name?.let { scheduledName ->
                        LiveStreamMetadataBus.updateCurrentShowName(scheduledName)
                        withContext(Dispatchers.Main) {
                            refreshTileState()
                        }
                    }
                }

                // Confirm live on-air show from MetaRadio stationnow
                if (shouldFetchNetwork) {
                    lastNetworkFetchMs.set(System.currentTimeMillis())
                    repo.fetchStationNow().onSuccess { nowData ->
                        val liveShow = nowData.currentProgram?.name?.trim()?.takeIf { it.isNotEmpty() }
                        if (liveShow != null) {
                            LiveStreamMetadataBus.updateCurrentShowName(liveShow)
                            withContext(Dispatchers.Main) {
                                refreshTileState()
                            }
                        }
                    }
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (_: Throwable) {
            }
        }
    }

    private fun refreshTileState(optimisticPlaying: Boolean? = null) {
        val tile = qsTile ?: return
        val isReconnecting = optimisticPlaying == null &&
            !LiveStreamMetadataBus.isAudioActivelyStreaming.value &&
            LiveStreamMetadataBus.isReconnecting.value
        val isConnecting = optimisticPlaying == null &&
            !LiveStreamMetadataBus.isAudioActivelyStreaming.value &&
            (LiveStreamMetadataBus.isAudioConnecting.value || isReconnecting)
        val isPlaying = optimisticPlaying ?: (LiveStreamMetadataBus.isAudioActivelyStreaming.value || isConnecting)
        val showName = LiveStreamMetadataBus.currentShowName.value?.takeIf { it.isNotBlank() }
            ?: LiveStreamMetadataBus.displayMetadata.value?.subtitle?.toString()?.takeIf { it.isNotBlank() }

        tile.state = if (isPlaying) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        tile.label = getString(R.string.app_name)
        tile.icon = Icon.createWithResource(this, R.drawable.ic_stat_alive905)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            tile.subtitle = when {
                isReconnecting -> "Reconnecting…"
                isConnecting -> "Connecting…"
                showName != null -> showName
                isPlaying -> "On Air • Live"
                else -> "Tap to listen"
            }
        }
        tile.updateTile()
    }
}
