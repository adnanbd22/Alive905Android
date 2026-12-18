package au.com.alive905.radio.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.widget.RemoteViews
import androidx.core.content.ContextCompat
import au.com.alive905.radio.MainActivity
import au.com.alive905.radio.R
import au.com.alive905.radio.data.MetaRadioRepository
import au.com.alive905.radio.data.ScheduleMatcher
import au.com.alive905.radio.data.StationCacheStorage
import au.com.alive905.radio.player.LiveStreamMetadataBus
import au.com.alive905.radio.player.RadioPlaybackService
import au.com.alive905.radio.security.PermissionGatedFeature
import au.com.alive905.radio.security.PermissionGuard
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap
import kotlin.time.Duration.Companion.milliseconds

/**
 * Animated Home Screen Widget controller for Alive 90.5FM.
 *
 * Uses native Android AppWidget partial updates ([AppWidgetManager.partiallyUpdateAppWidget])
 * combined with hardware-composited [android.widget.ViewFlipper] transitions and 60fps
 * [android.graphics.drawable.AnimatedVectorDrawable] indicators so every state transition
 * (Idle -> Connecting -> On Air Live -> Track Change -> Idle) glides smoothly inside the
 * home screen launcher without tearing down or snapping views.
 */
object Alive905GlanceWidget {

    internal const val ACTION_TOGGLE_LIVE = "au.com.alive905.radio.widget.ACTION_TOGGLE_LIVE"

    private const val VISUAL_STATE_IDLE = 0
    private const val VISUAL_STATE_CONNECTING = 1
    private const val VISUAL_STATE_LIVE = 2

    private const val CONNECTING_SAFETY_TIMEOUT_MS = 12_000L

    private data class RenderedWidgetState(
        val visualState: Int,
        val title: String,
        val subtitle: String,
        val activeTextSlot: Int
    )

    private val widgetScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val renderedStates = ConcurrentHashMap<Int, RenderedWidgetState>()
    private var connectingTimeoutJob: Job? = null
    private var showHydrationJob: Job? = null

    fun requestWidgetUpdate(context: Context, forceFullRebuild: Boolean = false) {
        val appCtx = context.applicationContext
        widgetScope.launch {
            try {
                updateAllWidgets(appCtx, forceFullRebuild = forceFullRebuild)
            } catch (ce: CancellationException) {
                throw ce
            } catch (_: Throwable) {
            }
        }
    }

    internal fun handleToggleLiveClick(context: Context) {
        val appCtx = context.applicationContext
        val isActiveOrConnecting = LiveStreamMetadataBus.isAudioActivelyStreaming.value ||
            LiveStreamMetadataBus.isAudioConnecting.value ||
            LiveStreamMetadataBus.isReconnecting.value

        if (!isActiveOrConnecting && !PermissionGuard.hasNotificationPermission(appCtx)) {
            val openPermIntent = Intent(appCtx, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra(
                    MainActivity.EXTRA_REQUEST_PERMISSION_FEATURE,
                    PermissionGatedFeature.LIVE_PLAYBACK.name
                )
            }
            try {
                appCtx.startActivity(openPermIntent)
            } catch (_: Throwable) {
            }
            return
        }

        if (isActiveOrConnecting) {
            // Immediate optimistic Stop -> Idle glide; send explicit ACTION_STOP_STREAM via
            // startService() only so we never accidentally start playback or trigger an FGS timeout.
            connectingTimeoutJob?.cancel()
            LiveStreamMetadataBus.setReconnecting(false)
            LiveStreamMetadataBus.setAudioConnecting(false)
            LiveStreamMetadataBus.setAudioActivelyStreaming(false)
            updateAllWidgets(appCtx, forceFullRebuild = false)

            val stopIntent = Intent(appCtx, RadioPlaybackService::class.java).apply {
                action = RadioPlaybackService.ACTION_STOP_STREAM
            }
            try {
                appCtx.startService(stopIntent)
            } catch (_: Throwable) {
            }
        } else {
            // Immediate optimistic Play -> Connecting morph on the very next frame.
            LiveStreamMetadataBus.setReconnecting(false)
            LiveStreamMetadataBus.setAudioConnecting(true)
            scheduleConnectingTimeout(appCtx)
            updateAllWidgets(appCtx, forceFullRebuild = false)

            val startIntent = Intent(appCtx, RadioPlaybackService::class.java).apply {
                action = RadioPlaybackService.ACTION_TOGGLE_LIVE_FROM_TILE
                putExtra(RadioPlaybackService.EXTRA_STARTED_AS_FOREGROUND, true)
            }
            try {
                ContextCompat.startForegroundService(appCtx, startIntent)
            } catch (_: Throwable) {
                connectingTimeoutJob?.cancel()
                LiveStreamMetadataBus.setAudioConnecting(false)
                updateAllWidgets(appCtx, forceFullRebuild = false)
            }
        }
    }

    internal fun onWidgetsDeleted(appWidgetIds: IntArray) {
        appWidgetIds.forEach { renderedStates.remove(it) }
    }

    internal fun onAllWidgetsDisabled() {
        connectingTimeoutJob?.cancel()
        connectingTimeoutJob = null
        showHydrationJob?.cancel()
        showHydrationJob = null
        renderedStates.clear()
    }

    internal fun updateAllWidgets(
        context: Context,
        specificIds: IntArray? = null,
        forceFullRebuild: Boolean = false
    ) {
        val appCtx = context.applicationContext
        val manager = AppWidgetManager.getInstance(appCtx) ?: return
        val provider = ComponentName(appCtx, Alive905GlanceWidgetReceiver::class.java)
        val widgetIds = specificIds?.takeIf { it.isNotEmpty() } ?: manager.getAppWidgetIds(provider)
        if (widgetIds.isEmpty()) return

        val isPlaying = LiveStreamMetadataBus.isAudioActivelyStreaming.value
        val isReconnecting = LiveStreamMetadataBus.isReconnecting.value
        val isConnecting = !isPlaying && (LiveStreamMetadataBus.isAudioConnecting.value || isReconnecting)
        if (isPlaying || !isConnecting) {
            connectingTimeoutJob?.cancel()
        }

        val visualState = when {
            isPlaying -> VISUAL_STATE_LIVE
            isConnecting -> VISUAL_STATE_CONNECTING
            else -> VISUAL_STATE_IDLE
        }

        val displayMeta = LiveStreamMetadataBus.displayMetadata.value
        val currentShow = LiveStreamMetadataBus.currentShowName.value?.takeIf { it.isNotBlank() }
        if (currentShow == null) {
            hydrateScheduledShowNameAsync(appCtx)
        }

        val title = when (visualState) {
            VISUAL_STATE_LIVE -> {
                displayMeta?.title?.toString()?.takeIf { it.isNotBlank() }
                    ?: currentShow
                    ?: "Alive 90.5FM Live"
            }
            VISUAL_STATE_CONNECTING -> {
                currentShow ?: "Alive 90.5FM Live"
            }
            else -> {
                currentShow ?: "Alive 90.5FM"
            }
        }

        val subtitle = when (visualState) {
            VISUAL_STATE_LIVE -> {
                displayMeta?.artist?.toString()?.takeIf { it.isNotBlank() }
                    ?: currentShow
                    ?: "Streaming Live • AAC"
            }
            VISUAL_STATE_CONNECTING -> {
                if (isReconnecting) "Reconnecting live stream…" else "Tuning into 90.5FM…"
            }
            else -> {
                if (currentShow != null) "Tap Play to Listen Live" else "Your Sound, Your Community"
            }
        }

        val glowIndex = if (visualState == VISUAL_STATE_IDLE) 0 else 1
        val bgIndex = if (visualState == VISUAL_STATE_LIVE) 1 else 0

        for (widgetId in widgetIds) {
            val prev = renderedStates[widgetId]
            if (forceFullRebuild || prev == null) {
                val fullViews = RemoteViews(appCtx.packageName, R.layout.alive905_widget_animated)
                attachPendingIntents(appCtx, fullViews, widgetId)
                fullViews.setTextViewText(R.id.widget_title_a, title)
                fullViews.setTextViewText(R.id.widget_subtitle_a, subtitle)
                fullViews.setTextViewText(R.id.widget_title_b, title)
                fullViews.setTextViewText(R.id.widget_subtitle_b, subtitle)
                fullViews.setDisplayedChild(R.id.widget_text_flipper, 0)
                fullViews.setDisplayedChild(R.id.widget_bg_flipper, bgIndex)
                fullViews.setDisplayedChild(R.id.widget_glow_flipper, glowIndex)
                fullViews.setDisplayedChild(R.id.widget_badge_flipper, visualState)
                fullViews.setDisplayedChild(R.id.widget_action_flipper, visualState)

                manager.updateAppWidget(widgetId, fullViews)
                renderedStates[widgetId] = RenderedWidgetState(
                    visualState = visualState,
                    title = title,
                    subtitle = subtitle,
                    activeTextSlot = 0
                )
            } else {
                val stateChanged = prev.visualState != visualState
                val textChanged = prev.title != title || prev.subtitle != subtitle
                if (!stateChanged && !textChanged) continue

                val deltaViews = RemoteViews(appCtx.packageName, R.layout.alive905_widget_animated)
                var nextSlot = prev.activeTextSlot

                if (stateChanged) {
                    val prevGlow = if (prev.visualState == VISUAL_STATE_IDLE) 0 else 1
                    val prevBg = if (prev.visualState == VISUAL_STATE_LIVE) 1 else 0
                    if (prevBg != bgIndex) {
                        deltaViews.setDisplayedChild(R.id.widget_bg_flipper, bgIndex)
                    }
                    if (prevGlow != glowIndex) {
                        deltaViews.setDisplayedChild(R.id.widget_glow_flipper, glowIndex)
                    }
                    deltaViews.setDisplayedChild(R.id.widget_badge_flipper, visualState)
                    deltaViews.setDisplayedChild(R.id.widget_action_flipper, visualState)
                }

                if (textChanged) {
                    nextSlot = 1 - prev.activeTextSlot
                    if (nextSlot == 0) {
                        deltaViews.setTextViewText(R.id.widget_title_a, title)
                        deltaViews.setTextViewText(R.id.widget_subtitle_a, subtitle)
                    } else {
                        deltaViews.setTextViewText(R.id.widget_title_b, title)
                        deltaViews.setTextViewText(R.id.widget_subtitle_b, subtitle)
                    }
                    deltaViews.setDisplayedChild(R.id.widget_text_flipper, nextSlot)
                }

                manager.partiallyUpdateAppWidget(widgetId, deltaViews)
                renderedStates[widgetId] = RenderedWidgetState(
                    visualState = visualState,
                    title = title,
                    subtitle = subtitle,
                    activeTextSlot = nextSlot
                )
            }
        }
    }

    private fun hydrateScheduledShowNameAsync(context: Context) {
        if (showHydrationJob?.isActive == true) return
        showHydrationJob = widgetScope.launch {
            try {
                val scheduledName = withContext(Dispatchers.IO) {
                    val guide = StationCacheStorage(context).loadGuide()?.guideByDay
                        ?.takeIf { it.isNotEmpty() }
                        ?: MetaRadioRepository().loadBundledFallbackGuide(context)
                    ScheduleMatcher.findScheduledOnAirShow(guide)?.name?.trim()?.takeIf { it.isNotEmpty() }
                }
                if (scheduledName != null && LiveStreamMetadataBus.currentShowName.value.isNullOrBlank()) {
                    LiveStreamMetadataBus.updateCurrentShowName(scheduledName)
                    updateAllWidgets(context, forceFullRebuild = false)
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (_: Throwable) {
            }
        }
    }

    private fun attachPendingIntents(context: Context, views: RemoteViews, widgetId: Int) {
        val openAppIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_SINGLE_TOP or
                Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val openAppPi = PendingIntent.getActivity(
            context,
            10_000 + widgetId,
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        views.setOnClickPendingIntent(R.id.widget_body_click_target, openAppPi)

        val toggleIntent = Intent(context, Alive905WidgetActionReceiver::class.java).apply {
            action = ACTION_TOGGLE_LIVE
        }
        val togglePi = PendingIntent.getBroadcast(
            context,
            20_000 + widgetId,
            toggleIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        views.setOnClickPendingIntent(R.id.widget_action_flipper, togglePi)
    }

    private fun scheduleConnectingTimeout(context: Context) {
        connectingTimeoutJob?.cancel()
        connectingTimeoutJob = widgetScope.launch {
            delay(CONNECTING_SAFETY_TIMEOUT_MS.milliseconds)
            if (LiveStreamMetadataBus.isAudioConnecting.value &&
                !LiveStreamMetadataBus.isAudioActivelyStreaming.value
            ) {
                LiveStreamMetadataBus.setAudioConnecting(false)
                updateAllWidgets(context, forceFullRebuild = false)
            }
        }
    }
}

class Alive905WidgetActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent?) {
        if (intent?.action == Alive905GlanceWidget.ACTION_TOGGLE_LIVE) {
            Alive905GlanceWidget.handleToggleLiveClick(context)
        }
    }
}

class Alive905GlanceWidgetReceiver : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray
    ) {
        Alive905GlanceWidget.updateAllWidgets(
            context = context,
            specificIds = appWidgetIds,
            forceFullRebuild = true
        )
    }

    override fun onAppWidgetOptionsChanged(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetId: Int,
        newOptions: Bundle
    ) {
        super.onAppWidgetOptionsChanged(context, appWidgetManager, appWidgetId, newOptions)
        Alive905GlanceWidget.updateAllWidgets(
            context = context,
            specificIds = intArrayOf(appWidgetId),
            forceFullRebuild = true
        )
    }

    override fun onDeleted(context: Context, appWidgetIds: IntArray) {
        super.onDeleted(context, appWidgetIds)
        Alive905GlanceWidget.onWidgetsDeleted(appWidgetIds)
    }

    override fun onDisabled(context: Context) {
        super.onDisabled(context)
        Alive905GlanceWidget.onAllWidgetsDisabled()
    }
}
