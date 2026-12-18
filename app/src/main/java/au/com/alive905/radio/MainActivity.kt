package au.com.alive905.radio

import android.Manifest
import android.app.Activity
import android.content.ClipData
import android.content.Intent
import android.content.res.Configuration
import android.os.Build
import android.os.Bundle
import android.provider.MediaStore
import android.view.View
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.net.toUri
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.core.view.ViewCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.viewmodel.compose.viewModel
import au.com.alive905.radio.data.EpisodeSkipTarget
import au.com.alive905.radio.data.OmnyClipInfo
import au.com.alive905.radio.data.OnDemandEpisodeNavigator
import au.com.alive905.radio.data.ProgramCatalogItem
import au.com.alive905.radio.data.ProgramInfo
import au.com.alive905.radio.data.ScheduleMatcher
import au.com.alive905.radio.data.TrackInfo
import au.com.alive905.radio.data.WakeUpAlarmConfig
import au.com.alive905.radio.security.PermissionGatedFeature
import au.com.alive905.radio.security.PermissionGuard
import au.com.alive905.radio.security.SecurityPolicy
import au.com.alive905.radio.ui.RadioUiState
import au.com.alive905.radio.ui.RadioViewModel
import au.com.alive905.radio.ui.screens.CastDeviceDialog
import au.com.alive905.radio.ui.screens.FullScreenPhotoLightbox
import au.com.alive905.radio.ui.screens.IosBottomTabBar
import au.com.alive905.radio.ui.screens.IosDownloadedPodcastsScreen
import au.com.alive905.radio.ui.screens.IosNavigationHeader
import au.com.alive905.radio.ui.screens.IosPresenterDetailScreen
import au.com.alive905.radio.ui.screens.IosProgramGuideTab
import au.com.alive905.radio.ui.screens.IosProgramsTab
import au.com.alive905.radio.ui.screens.IosSettingsScreen
import au.com.alive905.radio.ui.screens.IosShowDetailScreen
import au.com.alive905.radio.ui.screens.IosSideNavigation
import au.com.alive905.radio.ui.screens.IosStationInfoTab
import au.com.alive905.radio.ui.screens.IosStreamingTab
import au.com.alive905.radio.ui.screens.LocalAdaptiveLayout
import au.com.alive905.radio.ui.screens.LocalImageAspectRatioResolver
import au.com.alive905.radio.ui.screens.LocalImageErrorHandler
import au.com.alive905.radio.ui.screens.LocalImageModelResolver
import au.com.alive905.radio.ui.screens.LocalLargeTextAccessibility
import au.com.alive905.radio.ui.screens.MeteredDataWarningDialog
import au.com.alive905.radio.ui.screens.MyAliveStatsDialog
import au.com.alive905.radio.ui.screens.MyQueueDialog
import au.com.alive905.radio.ui.screens.NavChromeType
import au.com.alive905.radio.ui.screens.OfflineStatusBanner
import au.com.alive905.radio.ui.screens.OnDemandMiniPlayerBar
import au.com.alive905.radio.ui.screens.PermissionRequiredDialog
import au.com.alive905.radio.ui.screens.RadioTab
import au.com.alive905.radio.ui.screens.SavedSongsDialog
import au.com.alive905.radio.ui.screens.SleepTimerDialog
import au.com.alive905.radio.ui.screens.StationDiagnosticsDialog
import au.com.alive905.radio.ui.screens.WakeUpAlarmDialog
import au.com.alive905.radio.ui.screens.formatDurationMs
import au.com.alive905.radio.ui.screens.EpisodeBookmarksDialog
import au.com.alive905.radio.ui.screens.CustomSleepTimerDialog
import au.com.alive905.radio.ui.screens.AddBookmarkNoteDialog
import au.com.alive905.radio.ui.screens.calculateAdaptiveLayout
import au.com.alive905.radio.ui.screens.isProgramCurrentlyOnAir
import au.com.alive905.radio.ui.screens.openAppNotificationSettings
import au.com.alive905.radio.ui.screens.openNativeOutputSwitcher
import au.com.alive905.radio.ui.screens.performSubtleHaptic
import au.com.alive905.radio.ui.theme.Alive905Theme
import au.com.alive905.radio.ui.theme.LocalIosColors
import au.com.alive905.radio.ui.theme.ThemePreference
import kotlinx.coroutines.launch
import java.util.Locale

data class IncomingLaunchCommand(
    val id: Long = System.nanoTime(),
    val openLiveStream: Boolean = false,
    val openProgramGuide: Boolean = false,
    val openPrograms: Boolean = false,
    val showIdOrSlug: String? = null,
    val requestPermissionFeature: PermissionGatedFeature? = null
)

@Immutable
data class WindowBoundsSnapshot(
    val widthDp: Dp,
    val heightDp: Dp,
    val orientation: Int,
    val isInMultiWindow: Boolean
)

private data class PendingBookmarkTarget(
    val clip: OmnyClipInfo,
    val showId: String,
    val showName: String,
    val positionMs: Long
)

class MainActivity : ComponentActivity() {

    companion object {
        const val EXTRA_OPEN_SHOW_ID = "au.com.alive905.radio.EXTRA_OPEN_SHOW_ID"
        const val ACTION_SHORTCUT_LISTEN_LIVE = "au.com.alive905.radio.ACTION_SHORTCUT_LISTEN_LIVE"
        const val ACTION_SHORTCUT_PROGRAM_GUIDE = "au.com.alive905.radio.ACTION_SHORTCUT_PROGRAM_GUIDE"
        const val ACTION_SHORTCUT_PROGRAMS = "au.com.alive905.radio.ACTION_SHORTCUT_PROGRAMS"
        const val EXTRA_REQUEST_PERMISSION_FEATURE = "au.com.alive905.radio.EXTRA_REQUEST_PERMISSION_FEATURE"
    }

    private var pendingCommand by mutableStateOf<IncomingLaunchCommand?>(null)
    private var windowBounds by mutableStateOf(
        WindowBoundsSnapshot(400.dp, 800.dp, Configuration.ORIENTATION_PORTRAIT, false)
    )
    private var decorLayoutListener: View.OnLayoutChangeListener? = null

    private fun readWindowBounds(
        config: Configuration,
        preferConfigOrientation: Boolean = false
    ): WindowBoundsSnapshot {
        val density = resources.displayMetrics.density.coerceAtLeast(1f)
        val multiWindow = isInMultiWindowMode
        var wDp: Dp
        var hDp: Dp

        val decor = window?.decorView
        if (!preferConfigOrientation && decor != null && decor.width > 0 && decor.height > 0) {
            wDp = (decor.width / density).dp
            hDp = (decor.height / density).dp
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val bounds = windowManager.currentWindowMetrics.bounds
            wDp = (bounds.width() / density).dp
            hDp = (bounds.height() / density).dp
        } else {
            wDp = config.screenWidthDp.coerceAtLeast(320).dp
            hDp = config.screenHeightDp.coerceAtLeast(320).dp
        }

        // Prevent pre-rotation swapped bounds from locking the previous orientation
        if (!multiWindow) {
            when (config.orientation) {
                Configuration.ORIENTATION_PORTRAIT -> if (wDp > hDp) {
                    val minSide = hDp
                    hDp = wDp
                    wDp = minSide
                }
                Configuration.ORIENTATION_LANDSCAPE -> if (hDp > wDp) {
                    val maxSide = hDp
                    hDp = wDp
                    wDp = maxSide
                }
                else -> Unit
            }
        }

        return WindowBoundsSnapshot(
            widthDp = wDp,
            heightDp = hDp,
            orientation = config.orientation,
            isInMultiWindow = multiWindow
        )
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        windowBounds = readWindowBounds(resources.configuration, preferConfigOrientation = true)
        val listener = View.OnLayoutChangeListener { _, l, t, r, b, oldL, oldT, oldR, oldB ->
            val newW = r - l
            val newH = b - t
            if (newW > 0 && newH > 0 && (newW != oldR - oldL || newH != oldB - oldT)) {
                windowBounds = readWindowBounds(resources.configuration, preferConfigOrientation = false)
            }
        }
        decorLayoutListener = listener
        window.decorView.addOnLayoutChangeListener(listener)
        parseIntentCommand(intent)?.let { pendingCommand = it }
        setContent {
            val radioViewModel: RadioViewModel = viewModel()
            val uiState by radioViewModel.uiState.collectAsState()
            val systemDark = isSystemInDarkTheme()
            val darkTheme = when (uiState.themePreference) {
                ThemePreference.DARK -> true
                ThemePreference.LIGHT -> false
                ThemePreference.SYSTEM -> systemDark
            }

            DisposableEffect(darkTheme) {
                enableEdgeToEdge(
                    statusBarStyle = if (darkTheme) {
                        SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
                    } else {
                        SystemBarStyle.light(
                            android.graphics.Color.TRANSPARENT,
                            android.graphics.Color.TRANSPARENT
                        )
                    },
                    navigationBarStyle = if (darkTheme) {
                        SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
                    } else {
                        SystemBarStyle.light(
                            android.graphics.Color.TRANSPARENT,
                            android.graphics.Color.TRANSPARENT
                        )
                    }
                )
                onDispose {}
            }

            Alive905Theme(darkTheme = darkTheme) {
                AliveIosStyleApp(
                    viewModel = radioViewModel,
                    isDarkTheme = darkTheme,
                    windowBounds = windowBounds,
                    launchCommand = pendingCommand,
                    onConsumeLaunchCommand = { pendingCommand = null }
                )
            }
        }
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        windowBounds = readWindowBounds(newConfig, preferConfigOrientation = true)
        window?.decorView?.let { decor ->
            ViewCompat.requestApplyInsets(decor)
            decor.post {
                windowBounds = readWindowBounds(resources.configuration, preferConfigOrientation = false)
            }
        }
    }

    override fun onDestroy() {
        decorLayoutListener?.let { window?.decorView?.removeOnLayoutChangeListener(it) }
        decorLayoutListener = null
        super.onDestroy()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        this.intent = intent
        parseIntentCommand(intent)?.let { pendingCommand = it }
    }

    private fun parseIntentCommand(intent: Intent?): IncomingLaunchCommand? {
        if (intent == null) return null
        when (intent.action) {
            ACTION_SHORTCUT_LISTEN_LIVE -> return IncomingLaunchCommand(openLiveStream = true)
            ACTION_SHORTCUT_PROGRAM_GUIDE -> return IncomingLaunchCommand(openProgramGuide = true)
            ACTION_SHORTCUT_PROGRAMS -> return IncomingLaunchCommand(openPrograms = true)
            MediaStore.INTENT_ACTION_MEDIA_PLAY_FROM_SEARCH -> {
                val query = intent.getStringExtra(android.app.SearchManager.QUERY)?.trim()
                return if (!query.isNullOrBlank()) {
                    IncomingLaunchCommand(showIdOrSlug = query)
                } else {
                    IncomingLaunchCommand(openLiveStream = true)
                }
            }
        }
        val permFeatureName = intent.getStringExtra(EXTRA_REQUEST_PERMISSION_FEATURE)?.trim()
        if (!permFeatureName.isNullOrBlank()) {
            val feature = try {
                PermissionGatedFeature.valueOf(permFeatureName)
            } catch (_: Throwable) {
                PermissionGatedFeature.LIVE_PLAYBACK
            }
            return IncomingLaunchCommand(requestPermissionFeature = feature)
        }
        val reminderShowId = intent.getStringExtra(EXTRA_OPEN_SHOW_ID)?.trim()
        if (!reminderShowId.isNullOrBlank()) {
            return IncomingLaunchCommand(showIdOrSlug = reminderShowId)
        }
        if (intent.action == Intent.ACTION_VIEW) {
            val dataUri = intent.data ?: return null
            val host = dataUri.host.orEmpty().lowercase(Locale.ENGLISH)
            val path = dataUri.path.orEmpty()
            val showsPrefix = "/alive-905fm-shows/"
            if ((host == "www.alive905.com.au" || host == "alive905.com.au") &&
                path.startsWith(showsPrefix, ignoreCase = true)
            ) {
                val slug = path.substring(showsPrefix.length).trim('/').substringBefore("/")
                if (slug.isNotBlank()) {
                    return IncomingLaunchCommand(showIdOrSlug = slug)
                }
            }
        }
        return null
    }
}

@Composable
fun AliveIosStyleApp(
    viewModel: RadioViewModel = viewModel(),
    isDarkTheme: Boolean = isSystemInDarkTheme(),
    windowBounds: WindowBoundsSnapshot = WindowBoundsSnapshot(
        400.dp,
        800.dp,
        Configuration.ORIENTATION_PORTRAIT,
        false
    ),
    launchCommand: IncomingLaunchCommand? = null,
    onConsumeLaunchCommand: () -> Unit = {}
) {
    val uiState by viewModel.uiState.collectAsState()
    var selectedTab by rememberSaveable { mutableStateOf(RadioTab.STREAM) }
    var selectedProgramId by rememberSaveable { mutableStateOf<String?>(null) }
    var selectedPresenterKey by rememberSaveable { mutableStateOf<String?>(null) }
    var fullScreenPhotoUrl by rememberSaveable { mutableStateOf<String?>(null) }
    var showSleepTimerDialog by rememberSaveable { mutableStateOf(false) }
    var showCustomSleepTimerDialog by rememberSaveable { mutableStateOf(false) }
    var showCastDialog by rememberSaveable { mutableStateOf(false) }
    var showDiagnosticsDialog by rememberSaveable { mutableStateOf(false) }
    var showQueueDialog by rememberSaveable { mutableStateOf(false) }
    var showSavedSongsDialog by rememberSaveable { mutableStateOf(false) }
    var showBookmarksDialog by rememberSaveable { mutableStateOf(false) }
    var pendingBookmarkTarget by remember { mutableStateOf<PendingBookmarkTarget?>(null) }
    var showWakeUpAlarmDialog by rememberSaveable { mutableStateOf(false) }
    var showListeningStatsDialog by rememberSaveable { mutableStateOf(false) }
    var musicAppTarget by remember { mutableStateOf<Pair<String, String>?>(null) }
    var meteredPromptDescription by remember { mutableStateOf<String?>(null) }
    var pendingMeteredAction by remember { mutableStateOf<(() -> Unit)?>(null) }
    var activeSubScreen by rememberSaveable { mutableStateOf(AppSubScreen.NONE) }
    var pendingPermissionFeature by remember { mutableStateOf<PermissionGatedFeature?>(null) }
    var blockedPermissionFeature by remember { mutableStateOf<PermissionGatedFeature?>(null) }
    var pendingPermittedAction by remember { mutableStateOf<(() -> Unit)?>(null) }
    var hasRequestedNotifPermission by rememberSaveable { mutableStateOf(false) }
    val ios = LocalIosColors.current
    val rootView = LocalView.current
    val appContext = LocalContext.current
    val hostActivity = appContext as? Activity
    val snackbarHostState = remember { SnackbarHostState() }
    val coroutineScope = rememberCoroutineScope()

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasRequestedNotifPermission = true
        if (granted && PermissionGuard.hasNotificationPermission(appContext)) {
            val actionToRun = pendingPermittedAction
            pendingPermissionFeature = null
            blockedPermissionFeature = null
            pendingPermittedAction = null
            actionToRun?.invoke()
        } else {
            // Only show the custom Permission Required dialog after the user declines the system prompt
            blockedPermissionFeature = pendingPermissionFeature
        }
    }

    fun runWithNotificationPermission(
        feature: PermissionGatedFeature,
        action: () -> Unit
    ) {
        if (PermissionGuard.hasNotificationPermission(appContext)) {
            action()
            return
        }
        pendingPermissionFeature = feature
        pendingPermittedAction = action
        val canAskSystemNow = PermissionGuard.canRequestRuntimeNotificationDialog(
            activity = hostActivity,
            hasRequestedBefore = hasRequestedNotifPermission
        )
        if (canAskSystemNow && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            blockedPermissionFeature = null
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            blockedPermissionFeature = feature
        }
    }

    fun runWithMeteredDataGuard(
        description: String,
        isOfflineDownloaded: Boolean = false,
        action: () -> Unit
    ) {
        if (!isOfflineDownloaded && uiState.warnOnMeteredData && uiState.isMeteredNetwork) {
            meteredPromptDescription = description
            pendingMeteredAction = action
        } else {
            action()
        }
    }

    val openAudioOutputSwitcher: () -> Unit = {
        performSubtleHaptic(rootView)
        if (!openNativeOutputSwitcher(appContext)) {
            showCastDialog = true
        }
    }

    val guardedToggleLivePlayback: () -> Unit = {
        val isStoppingExisting = uiState.isPlaying || uiState.isBuffering || uiState.isStartingPlayback || uiState.isSessionActive
        if (isStoppingExisting) {
            viewModel.togglePlayback()
        } else {
            runWithNotificationPermission(PermissionGatedFeature.LIVE_PLAYBACK) {
                runWithMeteredDataGuard("Alive 90.5FM Live Radio") {
                    viewModel.togglePlayback()
                }
            }
        }
    }

    val guardedStartLivePlayback: () -> Unit = {
        activeSubScreen = AppSubScreen.NONE
        selectedTab = RadioTab.STREAM
        runWithNotificationPermission(PermissionGatedFeature.LIVE_PLAYBACK) {
            runWithMeteredDataGuard("Alive 90.5FM Live Radio") {
                viewModel.startPlaybackIfNotPlaying()
            }
        }
    }

    val guardedRetryLiveStream: () -> Unit = {
        runWithNotificationPermission(PermissionGatedFeature.LIVE_PLAYBACK) {
            runWithMeteredDataGuard("Alive 90.5FM Live Radio") {
                viewModel.retryLiveStreamNow()
            }
        }
    }

    val guardedPlayToggleClip: (OmnyClipInfo, String, String) -> Unit = { clip, showId, showName ->
        val isPausingActive = uiState.activeOnDemandClip?.id == clip.id &&
            (uiState.isOnDemandPlaying || uiState.isOnDemandBuffering)
        if (isPausingActive) {
            viewModel.playOrToggleOnDemandClip(clip, showId, showName)
        } else {
            val isDownloaded = clip.id in uiState.downloadedEpisodes
            runWithNotificationPermission(PermissionGatedFeature.ON_DEMAND_PLAYBACK) {
                runWithMeteredDataGuard(clip.displayTitleForShow(showName), isOfflineDownloaded = isDownloaded) {
                    viewModel.playOrToggleOnDemandClip(clip, showId, showName)
                }
            }
        }
    }

    val guardedToggleMiniPlayerPlayPause: () -> Unit = {
        if (uiState.isOnDemandPlaying || uiState.isOnDemandBuffering) {
            viewModel.toggleActiveOnDemandPlayPause()
        } else {
            val isDownloaded = uiState.activeOnDemandClip?.id?.let { it in uiState.downloadedEpisodes } == true
            runWithNotificationPermission(PermissionGatedFeature.ON_DEMAND_PLAYBACK) {
                runWithMeteredDataGuard("On-Demand audio", isOfflineDownloaded = isDownloaded) {
                    viewModel.toggleActiveOnDemandPlayPause()
                }
            }
        }
    }

    val guardedSkipToEpisode: (EpisodeSkipTarget) -> Unit = { target ->
        val isDownloaded = target.clip.id in uiState.downloadedEpisodes
        runWithNotificationPermission(PermissionGatedFeature.ON_DEMAND_PLAYBACK) {
            runWithMeteredDataGuard(
                target.clip.displayTitleForShow(target.showName),
                isOfflineDownloaded = isDownloaded
            ) {
                if (target.fromQueue) {
                    val queuedItem = uiState.onDemandQueue.firstOrNull { it.clip.id == target.clip.id }
                    if (queuedItem != null) {
                        viewModel.playQueuedEpisode(queuedItem)
                    } else {
                        viewModel.playOrToggleOnDemandClip(target.clip, target.showId, target.showName)
                    }
                } else {
                    viewModel.playOrToggleOnDemandClip(target.clip, target.showId, target.showName)
                }
            }
        }
    }

    val activeShowImageUrl = remember(uiState.activeOnDemandShowId, uiState.programsCatalog) {
        val showId = uiState.activeOnDemandShowId ?: return@remember null
        uiState.programsCatalog.firstOrNull { it.id == showId }?.imageUrl
    }

    val adjacentOnDemandEpisodes = remember(
        uiState.activeOnDemandClip,
        uiState.activeOnDemandShowId,
        uiState.activeOnDemandShowName,
        uiState.omnyClipsByShowId,
        uiState.reverseEpisodesOrder,
        uiState.isOffline,
        uiState.downloadedEpisodes,
        uiState.onDemandQueue
    ) {
        val activeClip = uiState.activeOnDemandClip ?: return@remember null
        val activeShowId = uiState.activeOnDemandShowId.orEmpty()
        val activeShowName = uiState.activeOnDemandShowName.orEmpty()
        OnDemandEpisodeNavigator.resolveAdjacent(
            activeClip = activeClip,
            activeShowId = activeShowId,
            activeShowName = activeShowName,
            showClips = uiState.omnyClipsByShowId[activeShowId]?.clips.orEmpty(),
            reverseOrder = uiState.reverseEpisodesOrder,
            isOffline = uiState.isOffline,
            downloadedEpisodes = uiState.downloadedEpisodes,
            onDemandQueue = uiState.onDemandQueue
        )
    }

    val guardedResumeContinueListening: () -> Unit = {
        val isDownloaded = uiState.continueListening?.clip?.id?.let { it in uiState.downloadedEpisodes } == true
        runWithNotificationPermission(PermissionGatedFeature.ON_DEMAND_PLAYBACK) {
            runWithMeteredDataGuard("On-Demand audio", isOfflineDownloaded = isDownloaded) {
                viewModel.resumeContinueListening()
            }
        }
    }

    val handleSaveWakeUpAlarm: (WakeUpAlarmConfig) -> Unit = { config ->
        showWakeUpAlarmDialog = false
        if (config.enabled) {
            runWithNotificationPermission(PermissionGatedFeature.WAKE_UP_ALARM) {
                val msg = viewModel.saveWakeUpAlarm(config)
                coroutineScope.launch {
                    snackbarHostState.currentSnackbarData?.dismiss()
                    snackbarHostState.showSnackbar(msg, duration = SnackbarDuration.Short)
                }
            }
        } else {
            val msg = viewModel.saveWakeUpAlarm(config)
            coroutineScope.launch {
                snackbarHostState.currentSnackbarData?.dismiss()
                snackbarHostState.showSnackbar(msg, duration = SnackbarDuration.Short)
            }
        }
    }

    val handleToggleNewEpisodeAlerts: (Boolean) -> Unit = { enabled ->
        if (enabled) {
            runWithNotificationPermission(PermissionGatedFeature.NEW_EPISODE_ALERTS) {
                val msg = viewModel.setNewEpisodeAlertsEnabled(true)
                coroutineScope.launch {
                    snackbarHostState.currentSnackbarData?.dismiss()
                    snackbarHostState.showSnackbar(msg, duration = SnackbarDuration.Short)
                }
            }
        } else {
            val msg = viewModel.setNewEpisodeAlertsEnabled(false)
            coroutineScope.launch {
                snackbarHostState.currentSnackbarData?.dismiss()
                snackbarHostState.showSnackbar(msg, duration = SnackbarDuration.Short)
            }
        }
    }

    val handleToggleReminder: (ProgramCatalogItem) -> Unit = { program ->
        val alreadyEnabled = program.id in uiState.reminderShowIds
        if (alreadyEnabled) {
            val confirmation = viewModel.toggleShowReminder(program)
            if (!confirmation.isNullOrBlank()) {
                coroutineScope.launch {
                    snackbarHostState.currentSnackbarData?.dismiss()
                    snackbarHostState.showSnackbar(
                        message = confirmation,
                        duration = SnackbarDuration.Short
                    )
                }
            }
        } else {
            runWithNotificationPermission(PermissionGatedFeature.SHOW_REMINDER) {
                val confirmation = viewModel.toggleShowReminder(program)
                if (!confirmation.isNullOrBlank()) {
                    coroutineScope.launch {
                        snackbarHostState.currentSnackbarData?.dismiss()
                        snackbarHostState.showSnackbar(
                            message = confirmation,
                            duration = SnackbarDuration.Short
                        )
                    }
                }
            }
        }
    }

    val navigateToShowPage: (String) -> Unit = { programId ->
        if (programId.isNotBlank()) {
            activeSubScreen = AppSubScreen.NONE
            selectedTab = RadioTab.PROGRAMS
            selectedProgramId = programId
            selectedPresenterKey = null
            viewModel.ensureShowDetailsLoaded(programId)
        }
    }

    val openProgramInfoPage: (ProgramInfo?) -> Unit = { info ->
        if (info != null) {
            val match = viewModel.findCatalogProgramId(info.programId)
                ?: viewModel.findCatalogProgramId(info.name)
            if (match != null) {
                navigateToShowPage(match)
            }
        }
    }

    // Process incoming launcher shortcuts, Show Reminder notification taps, and App Links
    LaunchedEffect(launchCommand?.id, uiState.programsCatalog.size) {
        val cmd = launchCommand ?: return@LaunchedEffect
        fullScreenPhotoUrl = null
        when {
            cmd.requestPermissionFeature != null -> {
                val feat = cmd.requestPermissionFeature
                if (feat == PermissionGatedFeature.LIVE_PLAYBACK) {
                    activeSubScreen = AppSubScreen.NONE
                    selectedTab = RadioTab.STREAM
                    runWithNotificationPermission(feat) {
                        runWithMeteredDataGuard("Alive 90.5FM Live Radio") {
                            viewModel.startPlaybackIfNotPlaying()
                        }
                    }
                } else {
                    runWithNotificationPermission(feat) {}
                }
                onConsumeLaunchCommand()
            }
            cmd.openLiveStream -> {
                guardedStartLivePlayback()
                onConsumeLaunchCommand()
            }
            cmd.openProgramGuide -> {
                activeSubScreen = AppSubScreen.NONE
                selectedTab = RadioTab.GUIDE
                onConsumeLaunchCommand()
            }
            cmd.openPrograms -> {
                activeSubScreen = AppSubScreen.NONE
                selectedTab = RadioTab.PROGRAMS
                selectedProgramId = null
                selectedPresenterKey = null
                onConsumeLaunchCommand()
            }
            !cmd.showIdOrSlug.isNullOrBlank() -> {
                if (uiState.programsCatalog.isNotEmpty()) {
                    val matched = viewModel.findCatalogProgramId(cmd.showIdOrSlug)
                    if (matched != null) {
                        navigateToShowPage(matched)
                    } else {
                        activeSubScreen = AppSubScreen.NONE
                        selectedTab = RadioTab.PROGRAMS
                    }
                    onConsumeLaunchCommand()
                }
            }
        }
    }

    // Keep screen awake ONLY while viewing the Listen tab when enabled in Settings
    val keepAwakeOnListen = uiState.keepScreenAwakeOnListen &&
        selectedTab == RadioTab.STREAM &&
        activeSubScreen == AppSubScreen.NONE
    DisposableEffect(hostActivity, keepAwakeOnListen) {
        val win = hostActivity?.window
        if (keepAwakeOnListen) {
            win?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        } else {
            win?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
        onDispose {
            win?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }

    // Restore show details and On-Demand clips after process death if user was viewing a Show page
    val hasRestoredShowInCatalog = !selectedProgramId.isNullOrBlank() &&
        uiState.programsCatalog.any { it.id == selectedProgramId }
    LaunchedEffect(selectedProgramId, hasRestoredShowInCatalog) {
        val restoredId = selectedProgramId
        if (!restoredId.isNullOrBlank() && hasRestoredShowInCatalog) {
            viewModel.ensureShowDetailsLoaded(restoredId)
        }
    }

    // Immediately refresh Now Playing whenever the app comes back to the foreground
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> {
                    viewModel.onAppForegrounded()
                    if ((blockedPermissionFeature != null || pendingPermissionFeature != null) &&
                        PermissionGuard.hasNotificationPermission(appContext)
                    ) {
                        val actionToRun = pendingPermittedAction
                        pendingPermissionFeature = null
                        blockedPermissionFeature = null
                        pendingPermittedAction = null
                        actionToRun?.invoke()
                    }
                }
                Lifecycle.Event.ON_STOP -> viewModel.onAppBackgrounded()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val resolvedActiveProgram = remember(selectedProgramId, uiState.programsCatalog) {
        selectedProgramId?.let { id -> uiState.programsCatalog.firstOrNull { it.id == id } }
    }
    val resolvedActivePresenter = remember(resolvedActiveProgram, selectedPresenterKey) {
        if (resolvedActiveProgram != null && selectedPresenterKey != null) {
            resolvedActiveProgram.presenters.firstOrNull { presenter ->
                ScheduleMatcher.normalizeTitle(presenter.name) == selectedPresenterKey ||
                    presenter.id == selectedPresenterKey
            }
        } else {
            null
        }
    }

    // Handle Android Back button cleanly across Settings, Downloads, Show Card, and Presenter Photos
    BackHandler(
        enabled = fullScreenPhotoUrl != null ||
                activeSubScreen != AppSubScreen.NONE ||
                (selectedTab == RadioTab.PROGRAMS && (resolvedActivePresenter != null || resolvedActiveProgram != null))
    ) {
        when {
            fullScreenPhotoUrl != null -> fullScreenPhotoUrl = null
            activeSubScreen == AppSubScreen.DOWNLOADS_FROM_SETTINGS -> activeSubScreen = AppSubScreen.SETTINGS
            activeSubScreen != AppSubScreen.NONE -> activeSubScreen = AppSubScreen.NONE
            resolvedActivePresenter != null -> selectedPresenterKey = null
            resolvedActiveProgram != null -> {
                selectedPresenterKey = null
                selectedProgramId = null
            }
        }
    }

    val handleTabSelect: (RadioTab) -> Unit = { tab ->
        activeSubScreen = AppSubScreen.NONE
        if (tab == RadioTab.PROGRAMS && selectedTab == RadioTab.PROGRAMS) {
            // Re-tapping Programs tab returns to the Programs directory root
            selectedPresenterKey = null
            selectedProgramId = null
        }
        selectedTab = tab
    }

    val headerTitle = when (activeSubScreen) {
        AppSubScreen.SETTINGS -> ""
        AppSubScreen.DOWNLOADS_FROM_PROGRAMS,
        AppSubScreen.DOWNLOADS_FROM_SETTINGS -> "Downloads"
        AppSubScreen.NONE -> when (selectedTab) {
            RadioTab.PROGRAMS -> when {
                resolvedActivePresenter != null -> "Presenter"
                resolvedActiveProgram != null -> ""
                else -> selectedTab.navTitle
            }
            else -> selectedTab.navTitle
        }
    }

    val headerBackLabel: String? = when (activeSubScreen) {
        AppSubScreen.SETTINGS -> "Back"
        AppSubScreen.DOWNLOADS_FROM_SETTINGS -> "Settings"
        AppSubScreen.DOWNLOADS_FROM_PROGRAMS -> "Programs"
        AppSubScreen.NONE -> when (selectedTab) {
            RadioTab.PROGRAMS -> when {
                resolvedActivePresenter != null -> resolvedActiveProgram?.name ?: "Show"
                resolvedActiveProgram != null -> "Programs"
                else -> null
            }
            else -> null
        }
    }

    val onHeaderBack: (() -> Unit)? = when (activeSubScreen) {
        AppSubScreen.SETTINGS -> ({ activeSubScreen = AppSubScreen.NONE })
        AppSubScreen.DOWNLOADS_FROM_SETTINGS -> ({ activeSubScreen = AppSubScreen.SETTINGS })
        AppSubScreen.DOWNLOADS_FROM_PROGRAMS -> ({ activeSubScreen = AppSubScreen.NONE })
        AppSubScreen.NONE -> when (selectedTab) {
            RadioTab.PROGRAMS -> when {
                resolvedActivePresenter != null -> ({ selectedPresenterKey = null })
                resolvedActiveProgram != null -> ({
                    selectedPresenterKey = null
                    selectedProgramId = null
                })
                else -> null
            }
            else -> null
        }
    }

    val imageResolver = remember(uiState.cacheRevision) {
        { url: String? -> viewModel.resolveImageModel(url) }
    }
    val imageAspectRatioResolver = remember(uiState.cacheRevision) {
        { url: String? -> viewModel.resolveImageAspectRatio(url) }
    }

    val density = LocalDensity.current
    var rootSizeDp by remember(windowBounds.orientation) { mutableStateOf<Pair<Dp, Dp>?>(null) }

    val effectiveWidth = rootSizeDp?.first?.takeIf { it > 0.dp } ?: windowBounds.widthDp
    val effectiveHeight = rootSizeDp?.second?.takeIf { it > 0.dp } ?: windowBounds.heightDp
    val adaptive = calculateAdaptiveLayout(
        width = effectiveWidth,
        height = effectiveHeight,
        configOrientation = windowBounds.orientation,
        isInMultiWindow = windowBounds.isInMultiWindow
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(ios.groupedBackground)
            .onSizeChanged { intSize ->
                if (intSize.width > 0 && intSize.height > 0) {
                    val wDp = with(density) { intSize.width.toDp() }
                    val hDp = with(density) { intSize.height.toDp() }
                    val prev = rootSizeDp
                    if (prev == null || prev.first != wDp || prev.second != hDp) {
                        rootSizeDp = wDp to hDp
                    }
                }
            }
    ) {
        CompositionLocalProvider(
            LocalAdaptiveLayout provides adaptive,
                LocalLargeTextAccessibility provides uiState.largeTextAccessibilityMode,
            LocalImageModelResolver provides imageResolver,
            LocalImageAspectRatioResolver provides imageAspectRatioResolver,
            LocalImageErrorHandler provides viewModel::onImageLoadFailed
        ) {
            key(adaptive.navChrome, adaptive.isLandscape) {
                when (adaptive.navChrome) {
                    NavChromeType.BOTTOM_TAB_BAR -> {
                        Scaffold(
                            containerColor = ios.groupedBackground,
                            contentWindowInsets = WindowInsets(0, 0, 0, 0),
                            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
                            topBar = {
                                Column(modifier = Modifier.fillMaxWidth()) {
                                    IosNavigationHeader(
                                        title = headerTitle,
                                        showLogo = headerBackLabel == null || activeSubScreen == AppSubScreen.SETTINGS || (activeSubScreen == AppSubScreen.NONE && selectedTab == RadioTab.PROGRAMS && selectedProgramId != null && selectedPresenterKey == null),
                                        compact = adaptive.isCompactHeight,
                                        backLabel = headerBackLabel,
                                        onBackClick = onHeaderBack,
                                        isSettingsOpen = activeSubScreen == AppSubScreen.SETTINGS,
                                        castState = uiState.castState,
                                        onOpenCastDialog = openAudioOutputSwitcher,
                                        onOpenSettings = {
                                            performSubtleHaptic(rootView)
                                            viewModel.refreshCacheDiskUsage()
                                            activeSubScreen = AppSubScreen.SETTINGS
                                        }
                                    )
                                    OfflineStatusBanner(isOffline = uiState.isOffline)
                                }
                            },
                            bottomBar = {
                                val isViewingDownloads = activeSubScreen == AppSubScreen.DOWNLOADS_FROM_PROGRAMS ||
                                        activeSubScreen == AppSubScreen.DOWNLOADS_FROM_SETTINGS
                                val activeClip = uiState.activeOnDemandClip
                                val showMiniPlayer = activeClip != null &&
                                        !(isViewingDownloads && activeClip.id in uiState.downloadedEpisodes) &&
                                        !(activeSubScreen == AppSubScreen.NONE &&
                                                selectedTab == RadioTab.PROGRAMS &&
                                                selectedProgramId == uiState.activeOnDemandShowId &&
                                                selectedPresenterKey == null)
                                Column(modifier = Modifier.fillMaxWidth()) {
                                    AnimatedVisibility(
                                        visible = showMiniPlayer,
                                        enter = slideInVertically(initialOffsetY = { it }) + fadeIn(tween(200)),
                                        exit = slideOutVertically(targetOffsetY = { it }) + fadeOut(tween(150))
                                    ) {
                                        uiState.activeOnDemandClip?.let { activeClip ->
                                            val activeShowId = uiState.activeOnDemandShowId.orEmpty()
                                            val activeShowName = uiState.activeOnDemandShowName.orEmpty()
                                            val activeSpeed = uiState.showPlaybackSpeeds[activeShowId]
                                                ?: uiState.onDemandPlaybackSpeed
                                            val prevTarget = adjacentOnDemandEpisodes?.previous
                                            val nextTarget = adjacentOnDemandEpisodes?.next
                                            OnDemandMiniPlayerBar(
                                                clip = activeClip,
                                                showName = activeShowName,
                                                showImageUrl = activeShowImageUrl,
                                                isPlaying = uiState.isOnDemandPlaying,
                                                isBuffering = uiState.isOnDemandBuffering,
                                                positionMs = uiState.onDemandPositionMs,
                                                durationMs = uiState.onDemandDurationMs,
                                                playbackSpeed = activeSpeed,
                                                sleepTimerRemainingSec = uiState.sleepTimerRemainingSec,
                                                stopAtEndOfEpisode = uiState.stopAtEndOfEpisode,
                                                errorText = uiState.onDemandError,
                                                hasPreviousEpisode = prevTarget != null,
                                                hasNextEpisode = nextTarget != null,
                                                onOpenShow = {
                                                    if (activeShowId.isNotBlank()) {
                                                        activeSubScreen = AppSubScreen.NONE
                                                        selectedTab = RadioTab.PROGRAMS
                                                        selectedProgramId = activeShowId
                                                        selectedPresenterKey = null
                                                        viewModel.ensureShowDetailsLoaded(activeShowId)
                                                    }
                                                },
                                                onPlayPause = guardedToggleMiniPlayerPlayPause,
                                                onStop = viewModel::stopOnDemandPlayback,
                                                onPreviousEpisode = { prevTarget?.let(guardedSkipToEpisode) },
                                                onNextEpisode = { nextTarget?.let(guardedSkipToEpisode) },
                                                onSeek = viewModel::seekOnDemandTo,
                                                onSkipBy = viewModel::skipOnDemandBy,
                                                onSelectSpeed = { speed ->
                                                    viewModel.setOnDemandPlaybackSpeed(speed, activeShowId.ifBlank { null })
                                                },
                                                onOpenSleepTimer = { showSleepTimerDialog = true },
                                                onRequestAddBookmark = { posMs ->
                                                    pendingBookmarkTarget = PendingBookmarkTarget(
                                                        clip = activeClip,
                                                        showId = activeShowId,
                                                        showName = activeShowName,
                                                        positionMs = posMs
                                                    )
                                                },
                                                onScrubbingChanged = viewModel::setOnDemandScrubbingMode
                                            )
                                        }
                                    }
                                    IosBottomTabBar(
                                        selectedTab = selectedTab,
                                        onSelectTab = handleTabSelect
                                    )
                                }
                            }
                        ) { innerPadding ->
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(innerPadding)
                                    .windowInsetsPadding(
                                        WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal)
                                    )
                                    .clipToBounds()
                                    .background(ios.groupedBackground)
                            ) {
                                TabContentHost(
                                    selectedTab = selectedTab,
                                    activeSubScreen = activeSubScreen,
                                    isDarkTheme = isDarkTheme,
                                    uiState = uiState,
                                    selectedProgramId = selectedProgramId,
                                    selectedPresenterKey = selectedPresenterKey,
                                    onTogglePlay = guardedToggleLivePlayback,
                                    onSelectDay = viewModel::selectDay,
                                    onRefreshGuide = { viewModel.refreshProgramGuide(forceNetwork = true, fromUserPull = false) },
                                    onPullRefreshGuide = { viewModel.refreshProgramGuide(forceNetwork = true, fromUserPull = true) },
                                    onListenLive = guardedStartLivePlayback,
                                    onOpenProgramInfo = openProgramInfoPage,
                                    onTrackArtworkLoadFailed = viewModel::onTrackArtworkLoadFailed,
                                    onSelectProgram = navigateToShowPage,
                                    onSelectPresenter = { presenterKey ->
                                        selectedPresenterKey = presenterKey
                                    },
                                    onOpenFullScreenPhoto = { url ->
                                        fullScreenPhotoUrl = url
                                    },
                                    onOpenSleepTimer = { showSleepTimerDialog = true },
                                    onToggleFavourite = viewModel::toggleFavouriteShow,
                                    onToggleReminder = handleToggleReminder,
                                    onPlayToggleClip = guardedPlayToggleClip,
                                    onResumeContinueListening = guardedResumeContinueListening,
                                    onDismissContinueListening = viewModel::dismissContinueListening,
                                    onStopOnDemand = viewModel::stopOnDemandPlayback,
                                    onSeekOnDemand = viewModel::seekOnDemandTo,
                                    onSkipOnDemandBy = viewModel::skipOnDemandBy,
                                    onSelectOnDemandSpeed = viewModel::setOnDemandPlaybackSpeed,
                                    onRetryOmny = { id -> viewModel.loadOmnyClipsForShow(id, forceReload = true) },
                                    onLoadMoreOmny = viewModel::loadMoreOmnyClipsForShow,
                                    onToggleDownloadClip = { clip, showId, showName ->
                                        viewModel.toggleDownloadEpisode(
                                            clip = clip,
                                            showId = showId,
                                            showName = showName,
                                            onBlockedByWifiOnly = { msg ->
                                                coroutineScope.launch {
                                                    snackbarHostState.currentSnackbarData?.dismiss()
                                                    snackbarHostState.showSnackbar(msg, duration = SnackbarDuration.Short)
                                                }
                                            }
                                        )
                                    },
                                    onOpenDownloadsFromPrograms = { activeSubScreen = AppSubScreen.DOWNLOADS_FROM_PROGRAMS },
                                    onBatchDownloadClips = { clips, showId, showName ->
                                        var showedBlockedNotice = false
                                        clips.forEach { clip ->
                                            viewModel.downloadEpisodeIfMissing(
                                                clip = clip,
                                                showId = showId,
                                                showName = showName,
                                                onBlocked = { msg ->
                                                    if (!showedBlockedNotice) {
                                                        showedBlockedNotice = true
                                                        coroutineScope.launch {
                                                            snackbarHostState.currentSnackbarData?.dismiss()
                                                            snackbarHostState.showSnackbar(msg, duration = SnackbarDuration.Short)
                                                        }
                                                    }
                                                }
                                            )
                                        }
                                    },
                                    onOpenDownloadsFromSettings = { activeSubScreen = AppSubScreen.DOWNLOADS_FROM_SETTINGS },
                                    onSetThemePreference = viewModel::setThemePreference,
                                    onDeleteDownloadedEpisode = viewModel::deleteDownloadedEpisode,
                                    onClearAllDownloadedEpisodes = viewModel::clearAllDownloadedEpisodes,
                                    onOpenDiagnostics = {
                                        viewModel.runDiagnosticsProbe()
                                        showDiagnosticsDialog = true
                                    },
                                    onPlayNextClip = { clip, showId, showName ->
                                        viewModel.playNextInQueue(clip, showId, showName)
                                        coroutineScope.launch {
                                            snackbarHostState.currentSnackbarData?.dismiss()
                                            snackbarHostState.showSnackbar(
                                                "Playing next in My Queue",
                                                duration = SnackbarDuration.Short
                                            )
                                        }
                                    },
                                    onClearClipPosition = viewModel::clearSavedClipPosition,
                                    onClearShowClipPositions = viewModel::clearSavedClipPositions,
                                    onRetryStream = guardedRetryLiveStream,
                                    onJumpToLiveEdge = viewModel::jumpToLiveEdge,
                                    onToggleQueueClip = { clip, showId, showName ->
                                        val msg = viewModel.toggleQueueEpisode(clip, showId, showName)
                                        coroutineScope.launch {
                                            snackbarHostState.currentSnackbarData?.dismiss()
                                            snackbarHostState.showSnackbar(msg, duration = SnackbarDuration.Short)
                                        }
                                    },
                                    onOpenQueue = { showQueueDialog = true },
                                    onScrubbingChanged = viewModel::setOnDemandScrubbingMode,
                                    onToggleSaveSong = { track, showName ->
                                        val added = viewModel.toggleSavedSong(track, showName)
                                        coroutineScope.launch {
                                            snackbarHostState.currentSnackbarData?.dismiss()
                                            snackbarHostState.showSnackbar(
                                                if (added) "Saved \"${track.title}\"" else "Removed from Saved Songs",
                                                duration = SnackbarDuration.Short
                                            )
                                        }
                                    },
                                    onOpenInMusicApp = { title, artist -> musicAppTarget = title to artist },
                                    onOpenSavedSongs = { showSavedSongsDialog = true },
                                    onOpenBookmarks = { showBookmarksDialog = true },
                                    onRequestAddBookmark = { clip, showId, showName, posMs ->
                                        pendingBookmarkTarget = PendingBookmarkTarget(
                                            clip = clip,
                                            showId = showId,
                                            showName = showName,
                                            positionMs = posMs
                                        )
                                    },
                                    onOpenListeningStats = { showListeningStatsDialog = true },
                                    onToggleVoiceBoost = viewModel::setVoiceBoostEnabled,
                                    onToggleTrimSilence = viewModel::setTrimSilenceEnabled,
                                    autoQueueNextEpisode = uiState.autoQueueNextEpisode,
                                    onToggleAutoQueueNext = viewModel::setAutoQueueNextEpisode,
                                    vaultMaxBytes = uiState.vaultMaxBytes,
                                    onSelectVaultMaxBytes = viewModel::setVaultMaxBytes,
                                    largeTextAccessibilityMode = uiState.largeTextAccessibilityMode,
                                    onToggleLargeTextAccessibility = viewModel::setLargeTextAccessibilityMode,
                                    completedClipIds = uiState.completedClipIds,
                                    onToggleHideCompletedEpisodes = viewModel::setHideCompletedEpisodes,
                                    onToggleReverseEpisodesOrder = viewModel::toggleReverseEpisodesOrder,
                                    onToggleResumeOnBluetoothReconnect = viewModel::setResumeOnBluetoothReconnect,
                                    onToggleBedtimeMode = { enabled -> viewModel.setBedtimeModeEnabled(enabled) },
                                    onToggleCmcdTelemetry = viewModel::setCmcdTelemetryEnabled,
                                    onOpenWakeUpAlarm = { showWakeUpAlarmDialog = true },
                                    onToggleNewEpisodeAlerts = handleToggleNewEpisodeAlerts,
                                    onToggleWarnMeteredData = viewModel::setWarnOnMeteredData,
                                    onToggleLowDataStreamMode = viewModel::setLowDataStreamModeEnabled,
                                    onToggleDownloadWifiOnly = viewModel::setDownloadOverWifiOnly,
                                    onToggleAutoDeletePlayed = viewModel::setAutoDeletePlayedDownloads,
                                    onToggleKeepScreenAwake = viewModel::setKeepScreenAwakeOnListen,
                                    onClearCache = {
                                        viewModel.clearImageAndMetadataCache { msg ->
                                            coroutineScope.launch {
                                                snackbarHostState.currentSnackbarData?.dismiss()
                                                snackbarHostState.showSnackbar(msg, duration = SnackbarDuration.Short)
                                            }
                                        }
                                    }
                                )
                            }
                        }
                    }

                    NavChromeType.SIDE_RAIL, NavChromeType.SIDEBAR -> {
                        val isExpandedSidebar = adaptive.navChrome == NavChromeType.SIDEBAR
                        Row(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(ios.groupedBackground)
                        ) {
                            IosSideNavigation(
                                selectedTab = selectedTab,
                                onSelectTab = handleTabSelect,
                                expanded = isExpandedSidebar,
                                compactHeight = adaptive.isCompactHeight,
                                isPlaying = uiState.isPlaying
                            )

                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxHeight()
                                    .background(ios.groupedBackground)
                            ) {
                                IosNavigationHeader(
                                    title = headerTitle,
                                    showLogo = !isExpandedSidebar && (headerBackLabel == null || activeSubScreen == AppSubScreen.SETTINGS || (activeSubScreen == AppSubScreen.NONE && selectedTab == RadioTab.PROGRAMS && selectedProgramId != null && selectedPresenterKey == null)),
                                    compact = adaptive.isCompactHeight,
                                    applyStartCutoutInset = false,
                                    backLabel = headerBackLabel,
                                    onBackClick = onHeaderBack,
                                    isSettingsOpen = activeSubScreen == AppSubScreen.SETTINGS,
                                    castState = uiState.castState,
                                    onOpenCastDialog = openAudioOutputSwitcher,
                                    onOpenSettings = {
                                        performSubtleHaptic(rootView)
                                        viewModel.refreshCacheDiskUsage()
                                        activeSubScreen = AppSubScreen.SETTINGS
                                    }
                                )
                                OfflineStatusBanner(isOffline = uiState.isOffline)
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .fillMaxWidth()
                                        .windowInsetsPadding(
                                            WindowInsets.safeDrawing.only(
                                                WindowInsetsSides.End + WindowInsetsSides.Bottom
                                            )
                                        )
                                        .clipToBounds()
                                ) {
                                    TabContentHost(
                                        selectedTab = selectedTab,
                                        activeSubScreen = activeSubScreen,
                                        isDarkTheme = isDarkTheme,
                                        uiState = uiState,
                                        selectedProgramId = selectedProgramId,
                                        selectedPresenterKey = selectedPresenterKey,
                                        onTogglePlay = guardedToggleLivePlayback,
                                        onSelectDay = viewModel::selectDay,
                                        onRefreshGuide = { viewModel.refreshProgramGuide(forceNetwork = true, fromUserPull = false) },
                                        onPullRefreshGuide = { viewModel.refreshProgramGuide(forceNetwork = true, fromUserPull = true) },
                                        onListenLive = guardedStartLivePlayback,
                                        onOpenProgramInfo = openProgramInfoPage,
                                        onTrackArtworkLoadFailed = viewModel::onTrackArtworkLoadFailed,
                                        onSelectProgram = navigateToShowPage,
                                        onSelectPresenter = { presenterKey ->
                                            selectedPresenterKey = presenterKey
                                        },
                                        onOpenFullScreenPhoto = { url ->
                                            fullScreenPhotoUrl = url
                                        },
                                        onOpenSleepTimer = { showSleepTimerDialog = true },
                                        onToggleFavourite = viewModel::toggleFavouriteShow,
                                        onToggleReminder = handleToggleReminder,
                                        onPlayToggleClip = guardedPlayToggleClip,
                                        onResumeContinueListening = guardedResumeContinueListening,
                                        onDismissContinueListening = viewModel::dismissContinueListening,
                                        onStopOnDemand = viewModel::stopOnDemandPlayback,
                                        onSeekOnDemand = viewModel::seekOnDemandTo,
                                        onSkipOnDemandBy = viewModel::skipOnDemandBy,
                                        onSelectOnDemandSpeed = viewModel::setOnDemandPlaybackSpeed,
                                        onRetryOmny = { id -> viewModel.loadOmnyClipsForShow(id, forceReload = true) },
                                        onLoadMoreOmny = viewModel::loadMoreOmnyClipsForShow,
                                        onToggleDownloadClip = { clip, showId, showName ->
                                            viewModel.toggleDownloadEpisode(
                                                clip = clip,
                                                showId = showId,
                                                showName = showName,
                                                onBlockedByWifiOnly = { msg ->
                                                    coroutineScope.launch {
                                                        snackbarHostState.currentSnackbarData?.dismiss()
                                                        snackbarHostState.showSnackbar(msg, duration = SnackbarDuration.Short)
                                                    }
                                                }
                                            )
                                        },
                                        onOpenDownloadsFromPrograms = { activeSubScreen = AppSubScreen.DOWNLOADS_FROM_PROGRAMS },
                                    onBatchDownloadClips = { clips, showId, showName ->
                                        var showedBlockedNotice = false
                                        clips.forEach { clip ->
                                            viewModel.downloadEpisodeIfMissing(
                                                clip = clip,
                                                showId = showId,
                                                showName = showName,
                                                onBlocked = { msg ->
                                                    if (!showedBlockedNotice) {
                                                        showedBlockedNotice = true
                                                        coroutineScope.launch {
                                                            snackbarHostState.currentSnackbarData?.dismiss()
                                                            snackbarHostState.showSnackbar(msg, duration = SnackbarDuration.Short)
                                                        }
                                                    }
                                                }
                                            )
                                        }
                                    },
                                        onOpenDownloadsFromSettings = { activeSubScreen = AppSubScreen.DOWNLOADS_FROM_SETTINGS },
                                        onSetThemePreference = viewModel::setThemePreference,
                                        onDeleteDownloadedEpisode = viewModel::deleteDownloadedEpisode,
                                        onClearAllDownloadedEpisodes = viewModel::clearAllDownloadedEpisodes,
                                    onOpenDiagnostics = {
                                        viewModel.runDiagnosticsProbe()
                                        showDiagnosticsDialog = true
                                    },
                                    onPlayNextClip = { clip, showId, showName ->
                                        viewModel.playNextInQueue(clip, showId, showName)
                                        coroutineScope.launch {
                                            snackbarHostState.currentSnackbarData?.dismiss()
                                            snackbarHostState.showSnackbar(
                                                "Playing next in My Queue",
                                                duration = SnackbarDuration.Short
                                            )
                                        }
                                    },
                                    onClearClipPosition = viewModel::clearSavedClipPosition,
                                    onClearShowClipPositions = viewModel::clearSavedClipPositions,
                                    onRetryStream = guardedRetryLiveStream,
                                    onJumpToLiveEdge = viewModel::jumpToLiveEdge,
                                    onToggleQueueClip = { clip, showId, showName ->
                                        val msg = viewModel.toggleQueueEpisode(clip, showId, showName)
                                        coroutineScope.launch {
                                            snackbarHostState.currentSnackbarData?.dismiss()
                                            snackbarHostState.showSnackbar(msg, duration = SnackbarDuration.Short)
                                        }
                                    },
                                    onOpenQueue = { showQueueDialog = true },
                                    onScrubbingChanged = viewModel::setOnDemandScrubbingMode,
                                    onToggleSaveSong = { track, showName ->
                                        val added = viewModel.toggleSavedSong(track, showName)
                                        coroutineScope.launch {
                                            snackbarHostState.currentSnackbarData?.dismiss()
                                            snackbarHostState.showSnackbar(
                                                if (added) "Saved \"${track.title}\"" else "Removed from Saved Songs",
                                                duration = SnackbarDuration.Short
                                            )
                                        }
                                    },
                                    onOpenInMusicApp = { title, artist -> musicAppTarget = title to artist },
                                    onOpenSavedSongs = { showSavedSongsDialog = true },
                                    onOpenBookmarks = { showBookmarksDialog = true },
                                    onRequestAddBookmark = { clip, showId, showName, posMs ->
                                        pendingBookmarkTarget = PendingBookmarkTarget(
                                            clip = clip,
                                            showId = showId,
                                            showName = showName,
                                            positionMs = posMs
                                        )
                                    },
                                    onOpenListeningStats = { showListeningStatsDialog = true },
                                    onToggleVoiceBoost = viewModel::setVoiceBoostEnabled,
                                    onToggleTrimSilence = viewModel::setTrimSilenceEnabled,
                                        autoQueueNextEpisode = uiState.autoQueueNextEpisode,
                                    onToggleAutoQueueNext = viewModel::setAutoQueueNextEpisode,
                                    vaultMaxBytes = uiState.vaultMaxBytes,
                                    onSelectVaultMaxBytes = viewModel::setVaultMaxBytes,
                                    largeTextAccessibilityMode = uiState.largeTextAccessibilityMode,
                                    onToggleLargeTextAccessibility = viewModel::setLargeTextAccessibilityMode,
                                    completedClipIds = uiState.completedClipIds,
                                    onToggleHideCompletedEpisodes = viewModel::setHideCompletedEpisodes,
                                    onToggleReverseEpisodesOrder = viewModel::toggleReverseEpisodesOrder,
                                    onToggleResumeOnBluetoothReconnect = viewModel::setResumeOnBluetoothReconnect,
                                    onToggleBedtimeMode = { enabled -> viewModel.setBedtimeModeEnabled(enabled) },
                                    onToggleCmcdTelemetry = viewModel::setCmcdTelemetryEnabled,
                                    onOpenWakeUpAlarm = { showWakeUpAlarmDialog = true },
                                    onToggleNewEpisodeAlerts = handleToggleNewEpisodeAlerts,
                                    onToggleWarnMeteredData = viewModel::setWarnOnMeteredData,
                                    onToggleLowDataStreamMode = viewModel::setLowDataStreamModeEnabled,
                                    onToggleDownloadWifiOnly = viewModel::setDownloadOverWifiOnly,
                                    onToggleAutoDeletePlayed = viewModel::setAutoDeletePlayedDownloads,
                                    onToggleKeepScreenAwake = viewModel::setKeepScreenAwakeOnListen,
                                    onClearCache = {
                                        viewModel.clearImageAndMetadataCache { msg ->
                                            coroutineScope.launch {
                                                snackbarHostState.currentSnackbarData?.dismiss()
                                                snackbarHostState.showSnackbar(msg, duration = SnackbarDuration.Short)
                                            }
                                        }
                                    }
                                    )
                                    SnackbarHost(
                                        hostState = snackbarHostState,
                                        modifier = Modifier
                                            .align(Alignment.BottomCenter)
                                            .padding(12.dp)
                                    )
                                }
                                val isViewingSideDownloads = activeSubScreen == AppSubScreen.DOWNLOADS_FROM_PROGRAMS ||
                                        activeSubScreen == AppSubScreen.DOWNLOADS_FROM_SETTINGS
                                val activeSideClip = uiState.activeOnDemandClip
                                val showSideMiniPlayer = activeSideClip != null &&
                                        !(isViewingSideDownloads && activeSideClip.id in uiState.downloadedEpisodes) &&
                                        !(activeSubScreen == AppSubScreen.NONE &&
                                                selectedTab == RadioTab.PROGRAMS &&
                                                selectedProgramId == uiState.activeOnDemandShowId &&
                                                selectedPresenterKey == null)
                                AnimatedVisibility(
                                    visible = showSideMiniPlayer,
                                    enter = slideInVertically(initialOffsetY = { it }) + fadeIn(tween(200)),
                                    exit = slideOutVertically(targetOffsetY = { it }) + fadeOut(tween(150))
                                ) {
                                    uiState.activeOnDemandClip?.let { activeClip ->
                                        val activeShowId = uiState.activeOnDemandShowId.orEmpty()
                                        val activeShowName = uiState.activeOnDemandShowName.orEmpty()
                                        val activeSpeed = uiState.showPlaybackSpeeds[activeShowId]
                                            ?: uiState.onDemandPlaybackSpeed
                                        val prevTarget = adjacentOnDemandEpisodes?.previous
                                        val nextTarget = adjacentOnDemandEpisodes?.next
                                        OnDemandMiniPlayerBar(
                                            clip = activeClip,
                                            showName = activeShowName,
                                            showImageUrl = activeShowImageUrl,
                                            isPlaying = uiState.isOnDemandPlaying,
                                            isBuffering = uiState.isOnDemandBuffering,
                                            positionMs = uiState.onDemandPositionMs,
                                            durationMs = uiState.onDemandDurationMs,
                                            playbackSpeed = activeSpeed,
                                            sleepTimerRemainingSec = uiState.sleepTimerRemainingSec,
                                            stopAtEndOfEpisode = uiState.stopAtEndOfEpisode,
                                            errorText = uiState.onDemandError,
                                            hasPreviousEpisode = prevTarget != null,
                                            hasNextEpisode = nextTarget != null,
                                            onOpenShow = {
                                                if (activeShowId.isNotBlank()) {
                                                    activeSubScreen = AppSubScreen.NONE
                                                    selectedTab = RadioTab.PROGRAMS
                                                    selectedProgramId = activeShowId
                                                    selectedPresenterKey = null
                                                    viewModel.ensureShowDetailsLoaded(activeShowId)
                                                }
                                            },
                                            onPlayPause = guardedToggleMiniPlayerPlayPause,
                                            onStop = viewModel::stopOnDemandPlayback,
                                            onPreviousEpisode = { prevTarget?.let(guardedSkipToEpisode) },
                                            onNextEpisode = { nextTarget?.let(guardedSkipToEpisode) },
                                            onSeek = viewModel::seekOnDemandTo,
                                            onSkipBy = viewModel::skipOnDemandBy,
                                            onSelectSpeed = { speed ->
                                                viewModel.setOnDemandPlaybackSpeed(speed, activeShowId.ifBlank { null })
                                            },
                                            onOpenSleepTimer = { showSleepTimerDialog = true },
                                            onRequestAddBookmark = { posMs ->
                                                pendingBookmarkTarget = PendingBookmarkTarget(
                                                    clip = activeClip,
                                                    showId = activeShowId,
                                                    showName = activeShowName,
                                                    positionMs = posMs
                                                )
                                            },
                                            onScrubbingChanged = viewModel::setOnDemandScrubbingMode
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

            }

            if (showSleepTimerDialog) {
                SleepTimerDialog(
                    remainingSec = uiState.sleepTimerRemainingSec,
                    activeLabel = uiState.sleepTimerLabel,
                    hasCurrentShowEndTime = !uiState.stationNow?.currentProgram?.endTime.isNullOrBlank(),
                    hasActiveOnDemandEpisode = uiState.activeOnDemandClip != null && !uiState.isSessionActive,
                    stopAtEndOfEpisode = uiState.stopAtEndOfEpisode,
                    onSelectOption = { opt ->
                        viewModel.setSleepTimer(opt)
                        showSleepTimerDialog = false
                    },
                    onOpenCustomTimer = {
                        showSleepTimerDialog = false
                        showCustomSleepTimerDialog = true
                    },
                    onCancelTimer = {
                        viewModel.cancelSleepTimer()
                        showSleepTimerDialog = false
                    },
                    onDismiss = { showSleepTimerDialog = false }
                )
            }

            if (showCastDialog) {
                CastDeviceDialog(
                    castState = uiState.castState,
                    onSelectDevice = { routeId ->
                        viewModel.selectCastDevice(routeId)
                    },
                    onTogglePlayPause = {
                        performSubtleHaptic(rootView)
                        viewModel.toggleCastPlayPause()
                    },
                    onSeekBy = { deltaMs ->
                        performSubtleHaptic(rootView)
                        viewModel.seekCastBy(deltaMs)
                    },
                    onSetVolume = viewModel::setCastVolume,
                    onDisconnect = {
                        viewModel.disconnectCast()
                        showCastDialog = false
                    },
                    onDismiss = { showCastDialog = false }
                )
            }

            fullScreenPhotoUrl?.let { photoUrl ->
                FullScreenPhotoLightbox(
                    photoUrl = photoUrl,
                    onDismiss = { fullScreenPhotoUrl = null }
                )
            }


            if (showQueueDialog) {
                MyQueueDialog(
                    queue = uiState.onDemandQueue,
                    downloadedClipIds = uiState.downloadedEpisodes.keys,
                    onPlayItem = { queued ->
                        showQueueDialog = false
                        val isDownloaded = queued.clip.id in uiState.downloadedEpisodes
                        runWithNotificationPermission(PermissionGatedFeature.ON_DEMAND_PLAYBACK) {
                            runWithMeteredDataGuard(
                                queued.clip.displayTitleForShow(queued.showName),
                                isOfflineDownloaded = isDownloaded
                            ) {
                                viewModel.playQueuedEpisode(queued)
                            }
                        }
                    },
                    onMoveItem = viewModel::moveQueueItem,
                    onRemoveItem = viewModel::removeFromQueue,
                    onClearQueue = viewModel::clearQueue,
                    onDownloadAllQueue = { targets ->
                        var showedBlockedNotice = false
                        targets.forEach { queued ->
                            viewModel.downloadEpisodeIfMissing(
                                clip = queued.clip,
                                showId = queued.showId,
                                showName = queued.showName,
                                onBlocked = { msg ->
                                    if (!showedBlockedNotice) {
                                        showedBlockedNotice = true
                                        coroutineScope.launch {
                                            snackbarHostState.currentSnackbarData?.dismiss()
                                            snackbarHostState.showSnackbar(msg, duration = SnackbarDuration.Short)
                                        }
                                    }
                                }
                            )
                        }
                    },
                    onDismiss = { showQueueDialog = false }
                )
            }

            if (showSavedSongsDialog) {
                SavedSongsDialog(
                    songs = uiState.savedSongs,
                    onOpenInMusicApp = { title, artist ->
                        showSavedSongsDialog = false
                        musicAppTarget = title to artist
                    },
                    onRemoveSong = viewModel::removeSavedSong,
                    onClearAll = viewModel::clearAllSavedSongs,
                    onDismiss = { showSavedSongsDialog = false }
                )
            }

            musicAppTarget?.let { target ->
                val trackTitle = target.first.trim()
                val trackArtist = target.second.trim()
                val searchQuery = listOf(trackTitle, trackArtist)
                    .filter { it.isNotBlank() }
                    .joinToString(" ")
                val encodedQuery = android.net.Uri.encode(searchQuery)

                fun buildPercent20Query(rawQuery: String): String {
                    val cleaned = rawQuery
                        .trim()
                        .lowercase(Locale.ENGLISH)
                        .replace(Regex("\\s+"), " ")
                    val sb = StringBuilder(cleaned.length * 2)
                    for (ch in cleaned) {
                        when {
                            ch == ' ' -> sb.append("%20")
                            ch == '\'' -> sb.append('\'')
                            ch.code in 0x20..0x7E && ch !in setOf('#', '%', '&', '+', ',', '/', ':', ';', '=', '?', '@', '[', ']') -> sb.append(ch)
                            else -> {
                                val bytes = ch.toString().toByteArray(Charsets.UTF_8)
                                for (b in bytes) {
                                    sb.append(String.format(Locale.ENGLISH, "%%%02X", b.toInt() and 0xFF))
                                }
                            }
                        }
                    }
                    return sb.toString()
                }

                val knownMusicPackages = setOf(
                    "com.spotify.music",
                    "com.apple.android.music",
                    "com.google.android.apps.youtube.music",
                    "deezer.android.app",
                    "com.amazon.mp3",
                    "com.aspiro.tidal",
                    "com.qobuz.music"
                )

                fun isPackageInstalled(pkgName: String): Boolean {
                    return try {
                        val pm = appContext.packageManager
                        if (pm.getLaunchIntentForPackage(pkgName) != null) return true
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            pm.getPackageInfo(
                                pkgName,
                                android.content.pm.PackageManager.PackageInfoFlags.of(0L)
                            )
                        } else {
                            @Suppress("DEPRECATION")
                            pm.getPackageInfo(pkgName, 0)
                        }
                        true
                    } catch (_: Throwable) {
                        false
                    }
                }

                fun tryStartResolvedIntent(intent: Intent): Boolean {
                    return try {
                        if (intent.resolveActivity(appContext.packageManager) == null) return false
                        appContext.startActivity(intent)
                        true
                    } catch (_: Throwable) {
                        false
                    }
                }

                fun openWebSearch(url: String, chooserTitle: String) {
                    if (!SecurityPolicy.isSafeExternalWebUrl(url)) return
                    val webUri = url.toUri()
                    val webIntent = Intent(Intent.ACTION_VIEW, webUri).apply {
                        addCategory(Intent.CATEGORY_BROWSABLE)
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    val browserPkg = appContext.packageManager
                        .queryIntentActivities(
                            Intent(Intent.ACTION_VIEW, "https://www.google.com".toUri()),
                            android.content.pm.PackageManager.MATCH_DEFAULT_ONLY
                        )
                        .mapNotNull { it.activityInfo?.packageName }
                        .firstOrNull { pkg -> pkg !in knownMusicPackages }

                    if (!browserPkg.isNullOrBlank()) {
                        val targeted = Intent(webIntent).apply { setPackage(browserPkg) }
                        if (tryStartResolvedIntent(targeted)) return
                    }
                    if (tryStartResolvedIntent(webIntent)) return
                    try {
                        appContext.startActivity(
                            Intent.createChooser(webIntent, chooserTitle).apply {
                                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            }
                        )
                    } catch (_: Throwable) {
                    }
                }

                fun launchSpotifySearch() {
                    val normalizedQuery = searchQuery.trim().replace(Regex("\\s+"), " ")
                    val percent20Query = buildPercent20Query(normalizedQuery)
                    val spotifyWebSearchUrl = "https://open.spotify.com/search/$percent20Query"

                    if (normalizedQuery.isNotBlank()) {
                        try {
                            val clipboard = appContext.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as? android.content.ClipboardManager
                            @Suppress("UsePropertyAccessSyntax")
                            clipboard?.setPrimaryClip(ClipData.newPlainText("Song Search", normalizedQuery))
                        } catch (_: Throwable) {
                        }

                        if (isPackageInstalled("com.spotify.music")) {
                            // 1. Primary: Spotify HTTPS App Link directly opens the Search screen with the query
                            val appLinkIntent = Intent(Intent.ACTION_VIEW, spotifyWebSearchUrl.toUri()).apply {
                                setPackage("com.spotify.music")
                                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                            }
                            if (tryStartResolvedIntent(appLinkIntent)) return

                            // 2. Secondary: Direct spotify:search:<query> URI intent
                            val schemeIntent = Intent(
                                Intent.ACTION_VIEW,
                                "spotify:search:$percent20Query".toUri()
                            ).apply {
                                setPackage("com.spotify.music")
                                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                            }
                            if (tryStartResolvedIntent(schemeIntent)) return

                            // 3. Tertiary: ACTION_SEARCH with SearchManager.QUERY
                            val actionSearchIntent = Intent(Intent.ACTION_SEARCH).apply {
                                setPackage("com.spotify.music")
                                putExtra(android.app.SearchManager.QUERY, normalizedQuery)
                                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
                            }
                            if (tryStartResolvedIntent(actionSearchIntent)) return
                        }
                    }

                    openWebSearch(
                        url = spotifyWebSearchUrl,
                        chooserTitle = "Search Spotify on the web"
                    )
                }

                fun launchAppOrWebsiteSearch(
                    packageName: String,
                    webSearchUrl: String,
                    chooserTitle: String
                ) {
                    if (packageName == "com.spotify.music") {
                        launchSpotifySearch()
                        return
                    }
                    if (isPackageInstalled(packageName)) {
                        // 1. Primary: App Link ACTION_VIEW directly opens the service's Search results in-app
                        val appLinkIntent = Intent(Intent.ACTION_VIEW, webSearchUrl.toUri()).apply {
                            setPackage(packageName)
                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        }
                        if (tryStartResolvedIntent(appLinkIntent)) return

                        // 2. Secondary: Explicit ACTION_SEARCH if supported by the music app
                        if (searchQuery.isNotBlank()) {
                            val actionSearchIntent = Intent(Intent.ACTION_SEARCH).apply {
                                setPackage(packageName)
                                putExtra(android.app.SearchManager.QUERY, searchQuery)
                                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            }
                            if (tryStartResolvedIntent(actionSearchIntent)) return
                        }
                    }
                    // Always fall back to browser search results rather than dumping the user on an empty home screen
                    openWebSearch(webSearchUrl, chooserTitle)
                }

                @Composable
                fun ServiceDrawableIconBadge(
                    serviceKey: String,
                    label: String
                ) {
                    val (bgColor, iconRes, tintColor) = when (serviceKey) {
                        "spotify" -> Triple(Color(0xFF1DB954), R.drawable.ic_music_spotify, Color.White)
                        "youtube_music" -> Triple(Color(0xFFFF0033), R.drawable.ic_music_ytmusic, Color.White)
                        "apple" -> Triple(Color(0xFFFA243C), R.drawable.ic_music_apple, Color.White)
                        "deezer" -> Triple(Color(0xFF191922), R.drawable.ic_music_deezer, Color.White)
                        "amazon" -> Triple(Color(0xFF00A8E1), R.drawable.ic_music_amazon, Color.White)
                        "tidal" -> Triple(Color(0xFF121216), R.drawable.ic_music_tidal, Color.White)
                        "qobuz" -> Triple(Color(0xFF161B22), R.drawable.ic_music_qobuz, Color.White)
                        else -> Triple(ios.secondaryFill, null, ios.accentTint)
                    }

                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(bgColor),
                        contentAlignment = Alignment.Center
                    ) {
                        if (iconRes != null) {
                            androidx.compose.foundation.Image(
                                painter = painterResource(id = iconRes),
                                contentDescription = label,
                                modifier = Modifier.size(20.dp),
                                contentScale = androidx.compose.ui.layout.ContentScale.Fit
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Rounded.MusicNote,
                                contentDescription = label,
                                tint = tintColor,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }

                val serviceOptions = listOf(
                    Triple("spotify", "Spotify", "com.spotify.music"),
                    Triple("youtube_music", "YouTube Music", "com.google.android.apps.youtube.music"),
                    Triple("apple", "Apple Music", "com.apple.android.music"),
                    Triple("deezer", "Deezer", "deezer.android.app"),
                    Triple("amazon", "Amazon Music", "com.amazon.mp3"),
                    Triple("tidal", "TIDAL", "com.aspiro.tidal"),
                    Triple("qobuz", "Qobuz", "com.qobuz.music")
                )

                AlertDialog(
                    onDismissRequest = { musicAppTarget = null },
                    containerColor = ios.cardSurface,
                    shape = RoundedCornerShape(20.dp),
                    title = {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = "Lookup in Music App",
                                fontSize = 18.sp,
                                lineHeight = 24.sp,
                                fontWeight = androidx.compose.ui.text.font.FontWeight.Bold,
                                color = ios.labelPrimary,
                                textAlign = TextAlign.Center,
                                softWrap = true
                            )
                            if (searchQuery.isNotBlank()) {
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    text = searchQuery,
                                    fontSize = 13.sp,
                                    lineHeight = 18.sp,
                                    fontWeight = androidx.compose.ui.text.font.FontWeight.Medium,
                                    color = ios.accentTint,
                                    textAlign = TextAlign.Center,
                                    softWrap = true
                                )
                            }
                        }
                    },
                    text = {
                        Column(
                            modifier = Modifier.verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {

                            Spacer(Modifier.height(2.dp))
                            serviceOptions.forEach { svc ->
                                val key = svc.first
                                val label = svc.second
                                val pkg = svc.third
                                val webUrl = when (key) {
                                    "spotify" -> "https://open.spotify.com/search/${buildPercent20Query(searchQuery)}"
                                    "youtube_music" -> "https://music.youtube.com/search?q=$encodedQuery"
                                    "apple" -> "https://music.apple.com/search?term=$encodedQuery"
                                    "deezer" -> "https://www.deezer.com/search/$encodedQuery"
                                    "tidal" -> "https://listen.tidal.com/search?q=$encodedQuery"
                                    "qobuz" -> "https://www.qobuz.com/au-en/search?q=$encodedQuery"
                                    else -> "https://music.amazon.com/search/$encodedQuery"
                                }
                                Surface(
                                    onClick = {
                                        musicAppTarget = null
                                        launchAppOrWebsiteSearch(
                                            packageName = pkg,
                                            webSearchUrl = webUrl,
                                            chooserTitle = "Search $label on the web"
                                        )
                                    },
                                    shape = RoundedCornerShape(13.dp),
                                    color = ios.groupedBackground,
                                    border = BorderStroke(0.5.dp, ios.separator.copy(alpha = 0.5f)),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 12.dp, vertical = 10.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        ServiceDrawableIconBadge(
                                            serviceKey = key,
                                            label = label
                                        )
                                        Spacer(Modifier.width(12.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = label,
                                                fontSize = 15.sp,
                                                lineHeight = 20.sp,
                                                fontWeight = androidx.compose.ui.text.font.FontWeight.SemiBold,
                                                color = ios.labelPrimary,
                                                softWrap = true
                                            )

                                        }
                                        Spacer(Modifier.width(6.dp))
                                        Icon(
                                            imageVector = Icons.Rounded.ChevronRight,
                                            contentDescription = null,
                                            tint = ios.labelTertiary,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            }
                        }
                    },
                    confirmButton = {
                        TextButton(onClick = { musicAppTarget = null }) {
                            Text("Cancel", color = ios.labelSecondary)
                        }
                    }
                )
            }

            if (showWakeUpAlarmDialog) {
                WakeUpAlarmDialog(
                    initialConfig = uiState.wakeUpAlarm,
                    onSave = handleSaveWakeUpAlarm,
                    onDismiss = { showWakeUpAlarmDialog = false }
                )
            }

            if (showCustomSleepTimerDialog) {
                val hasActiveTimer = (uiState.sleepTimerRemainingSec ?: 0L) > 0L && !uiState.stopAtEndOfEpisode
                val initialCustomMins = remember {
                    if (hasActiveTimer) {
                        (((uiState.sleepTimerRemainingSec ?: 0L) + 59L) / 60L).toInt().coerceIn(1, 240)
                    } else {
                        uiState.customSleepMinutes
                    }
                }
                CustomSleepTimerDialog(
                    initialMinutes = initialCustomMins,
                    onStartCustomSleep = { mins ->
                        showCustomSleepTimerDialog = false
                        viewModel.setCustomSleepTimer(mins)
                    },
                    onDismiss = { showCustomSleepTimerDialog = false },
                    onAddMinutes = if (hasActiveTimer) {
                        { extraMins -> viewModel.addSleepTimerMinutes(extraMins) }
                    } else {
                        null
                    }
                )
            }

            if (showBookmarksDialog) {
                EpisodeBookmarksDialog(
                    bookmarks = uiState.episodeBookmarks,
                    onJumpToBookmark = { bm ->
                        showBookmarksDialog = false
                        val activeMatch = uiState.activeOnDemandClip?.takeIf { it.id == bm.clipId }
                        if (activeMatch != null) {
                            val isDownloaded = bm.clipId in uiState.downloadedEpisodes
                            runWithNotificationPermission(PermissionGatedFeature.ON_DEMAND_PLAYBACK) {
                                runWithMeteredDataGuard(
                                    activeMatch.displayTitleForShow(bm.showName),
                                    isOfflineDownloaded = isDownloaded
                                ) {
                                    viewModel.playOrToggleOnDemandClip(
                                        clip = activeMatch,
                                        showId = bm.showId,
                                        showName = bm.showName,
                                        explicitStartPositionMs = bm.positionMs
                                    )
                                }
                            }
                        } else {
                            val resolvedClip = uiState.downloadedEpisodes[bm.clipId]?.toOmnyClipInfo()
                                ?: uiState.omnyClipsByShowId[bm.showId]?.clips?.firstOrNull { it.id == bm.clipId }
                                ?: uiState.onDemandQueue.firstOrNull { it.clip.id == bm.clipId }?.clip
                                ?: uiState.continueListening?.takeIf { it.clip.id == bm.clipId }?.clip
                            if (resolvedClip != null) {
                                val isDownloaded = resolvedClip.id in uiState.downloadedEpisodes
                                viewModel.prepareBookmarkSeekPosition(bm.clipId, bm.positionMs)
                                runWithNotificationPermission(PermissionGatedFeature.ON_DEMAND_PLAYBACK) {
                                    runWithMeteredDataGuard(
                                        resolvedClip.displayTitleForShow(bm.showName),
                                        isOfflineDownloaded = isDownloaded
                                    ) {
                                        viewModel.playOrToggleOnDemandClip(
                                            clip = resolvedClip,
                                            showId = bm.showId,
                                            showName = bm.showName,
                                            explicitStartPositionMs = bm.positionMs
                                        )
                                    }
                                }
                            } else if (bm.showId.isNotBlank()) {
                                viewModel.prepareBookmarkSeekPosition(bm.clipId, bm.positionMs)
                                navigateToShowPage(bm.showId)
                                coroutineScope.launch {
                                    snackbarHostState.currentSnackbarData?.dismiss()
                                    snackbarHostState.showSnackbar(
                                        message = "Opened ${bm.showName} — play the episode to resume at ${formatDurationMs(bm.positionMs)}",
                                        duration = SnackbarDuration.Short
                                    )
                                }
                            }
                        }
                    },
                    onDeleteBookmark = viewModel::deleteEpisodeBookmark,
                    onDismiss = { showBookmarksDialog = false }
                )
            }

            pendingBookmarkTarget?.let { target ->
                AddBookmarkNoteDialog(
                    episodeTitle = target.clip.displayTitleForShow(target.showName),
                    positionMs = target.positionMs,
                    onSaveBookmark = { note ->
                        viewModel.addEpisodeBookmark(
                            clip = target.clip,
                            showId = target.showId,
                            showName = target.showName,
                            positionMs = target.positionMs,
                            note = note
                        )
                        pendingBookmarkTarget = null
                        coroutineScope.launch {
                            snackbarHostState.currentSnackbarData?.dismiss()
                            snackbarHostState.showSnackbar(
                                message = "Bookmark saved at ${formatDurationMs(target.positionMs)}",
                                duration = SnackbarDuration.Short
                            )
                        }
                    },
                    onDismiss = { pendingBookmarkTarget = null }
                )
            }

            if (showListeningStatsDialog) {
                MyAliveStatsDialog(
                    stats = uiState.listeningStats,
                    savedSongsCount = uiState.savedSongs.size,
                    favouriteShowsCount = uiState.favouriteShowIds.size,
                    downloadedCount = uiState.downloadedEpisodes.size,
                    onResetStats = {
                        viewModel.resetListeningStats()
                        coroutineScope.launch {
                            snackbarHostState.currentSnackbarData?.dismiss()
                            snackbarHostState.showSnackbar("Listening stats reset", duration = SnackbarDuration.Short)
                        }
                    },
                    onDismiss = { showListeningStatsDialog = false }
                )
            }

            meteredPromptDescription?.let { desc ->
                MeteredDataWarningDialog(
                    streamDescription = desc,
                    onContinueStreaming = {
                        val action = pendingMeteredAction
                        meteredPromptDescription = null
                        pendingMeteredAction = null
                        action?.invoke()
                    },
                    onDisableWarningAndContinue = {
                        viewModel.setWarnOnMeteredData(false)
                        val action = pendingMeteredAction
                        meteredPromptDescription = null
                        pendingMeteredAction = null
                        action?.invoke()
                    },
                    onDismiss = {
                        meteredPromptDescription = null
                        pendingMeteredAction = null
                    }
                )
            }

            if (showDiagnosticsDialog) {
                StationDiagnosticsDialog(
                    report = uiState.diagnosticsReport,
                    isRunning = uiState.isRunningDiagnostics,
                    livePlayerState = uiState.playerDiagnosticState,
                    lastPlayerError = uiState.lastPlayerError,
                    isOffline = uiState.isOffline,
                    downloadedEpisodeCount = uiState.downloadedEpisodes.size,
                    downloadedBytes = uiState.downloadedEpisodesBytes,
                    lowDataStreamModeEnabled = uiState.lowDataStreamModeEnabled,
                    voiceBoostEnabled = uiState.voiceBoostEnabled,
                    trimSilenceEnabled = uiState.trimSilenceEnabled,
                    isReconnecting = uiState.isReconnecting,
                    onRunProbe = viewModel::runDiagnosticsProbe,
                    onCopiedFeedback = {
                        coroutineScope.launch {
                            snackbarHostState.currentSnackbarData?.dismiss()
                            snackbarHostState.showSnackbar(
                                message = "Diagnostics copied to clipboard",
                                duration = SnackbarDuration.Short
                            )
                        }
                    },
                    onDismiss = { showDiagnosticsDialog = false }
                )
            }

            blockedPermissionFeature?.let { feature ->
                val canPromptPopup = PermissionGuard.canRequestRuntimeNotificationDialog(
                    activity = hostActivity,
                    hasRequestedBefore = hasRequestedNotifPermission
                )
                PermissionRequiredDialog(
                    feature = feature,
                    canPromptSystemDialog = canPromptPopup,
                    onRequestPermission = {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            pendingPermissionFeature = feature
                            blockedPermissionFeature = null
                            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        } else {
                            openAppNotificationSettings(appContext)
                        }
                    },
                    onOpenSettings = {
                        openAppNotificationSettings(appContext)
                    },
                    onDismiss = {
                        pendingPermissionFeature = null
                        blockedPermissionFeature = null
                        pendingPermittedAction = null
                    }
                )
            }
        }
    }
}

private enum class AppSubScreen {
    NONE,
    SETTINGS,
    DOWNLOADS_FROM_PROGRAMS,
    DOWNLOADS_FROM_SETTINGS
}

@Immutable
private data class ScreenRouteKey(
    val tab: RadioTab,
    val subScreen: AppSubScreen,
    val programId: String?,
    val presenterKey: String?
) {
    val depth: Int
        get() = when (subScreen) {
            AppSubScreen.DOWNLOADS_FROM_SETTINGS -> 4
            AppSubScreen.SETTINGS -> 3
            AppSubScreen.DOWNLOADS_FROM_PROGRAMS -> 1
            AppSubScreen.NONE -> when {
                tab != RadioTab.PROGRAMS -> 0
                programId != null && presenterKey != null -> 2
                programId != null -> 1
                else -> 0
            }
        }
}

@Composable
private fun TabContentHost(
    selectedTab: RadioTab,
    activeSubScreen: AppSubScreen,
    isDarkTheme: Boolean,
    uiState: RadioUiState,
    selectedProgramId: String?,
    selectedPresenterKey: String?,
    onTogglePlay: () -> Unit,
    onSelectDay: (String) -> Unit,
    onRefreshGuide: () -> Unit,
    onPullRefreshGuide: () -> Unit,
    onListenLive: () -> Unit,
    onOpenProgramInfo: (ProgramInfo?) -> Unit,
    onTrackArtworkLoadFailed: (TrackInfo) -> Unit,
    onSelectProgram: (String) -> Unit,
    onSelectPresenter: (String) -> Unit,
    onOpenFullScreenPhoto: (String) -> Unit,
    onOpenSleepTimer: () -> Unit,
    onToggleFavourite: (String) -> Unit,
    onToggleReminder: (ProgramCatalogItem) -> Unit,
    onPlayToggleClip: (OmnyClipInfo, String, String) -> Unit,
    onResumeContinueListening: () -> Unit,
    onDismissContinueListening: () -> Unit,
    onStopOnDemand: () -> Unit,
    onSeekOnDemand: (Long) -> Unit,
    onSkipOnDemandBy: (Long) -> Unit,
    onSelectOnDemandSpeed: (Float, String?) -> Unit,
    onRetryOmny: (String) -> Unit,
    onLoadMoreOmny: (String) -> Unit,
    onToggleDownloadClip: (OmnyClipInfo, String, String) -> Unit,
    onBatchDownloadClips: (List<OmnyClipInfo>, String, String) -> Unit,
    onOpenDownloadsFromPrograms: () -> Unit,
    onOpenDownloadsFromSettings: () -> Unit,
    onSetThemePreference: (ThemePreference) -> Unit,
    onDeleteDownloadedEpisode: (String) -> Unit,
    onClearAllDownloadedEpisodes: () -> Unit,
    onOpenDiagnostics: () -> Unit,
    onToggleQueueClip: (OmnyClipInfo, String, String) -> Unit,
    onOpenQueue: () -> Unit,
    onScrubbingChanged: (Boolean) -> Unit,
    onToggleSaveSong: (TrackInfo, String) -> Unit,
    onOpenInMusicApp: (String, String) -> Unit,
    onOpenSavedSongs: () -> Unit,
    onOpenBookmarks: () -> Unit = {},
    onRequestAddBookmark: (OmnyClipInfo, String, String, Long) -> Unit = { _, _, _, _ -> },
    onOpenListeningStats: () -> Unit,
    onToggleVoiceBoost: (Boolean) -> Unit,
    onToggleTrimSilence: (Boolean) -> Unit,
    autoQueueNextEpisode: Boolean = false,
    onToggleAutoQueueNext: (Boolean) -> Unit = {},
    vaultMaxBytes: Long = 0L,
    onSelectVaultMaxBytes: (Long) -> Unit = {},
    largeTextAccessibilityMode: Boolean = false,
    onToggleLargeTextAccessibility: (Boolean) -> Unit = {},
    completedClipIds: Set<String>,
    onToggleHideCompletedEpisodes: (Boolean) -> Unit,
    onToggleReverseEpisodesOrder: () -> Unit,
    onToggleResumeOnBluetoothReconnect: (Boolean) -> Unit,
    onToggleBedtimeMode: (Boolean) -> Unit,
    onToggleCmcdTelemetry: (Boolean) -> Unit,
    onOpenWakeUpAlarm: () -> Unit,
    onToggleNewEpisodeAlerts: (Boolean) -> Unit,
    onToggleWarnMeteredData: (Boolean) -> Unit,
    onClearCache: () -> Unit,
    onPlayNextClip: (OmnyClipInfo, String, String) -> Unit,
    onClearClipPosition: (String) -> Unit,
    onClearShowClipPositions: (List<String>) -> Unit,
    onRetryStream: () -> Unit,
    onJumpToLiveEdge: () -> Unit,
    onToggleLowDataStreamMode: (Boolean) -> Unit,
    onToggleDownloadWifiOnly: (Boolean) -> Unit,
    onToggleAutoDeletePlayed: (Boolean) -> Unit,
    onToggleKeepScreenAwake: (Boolean) -> Unit
) {
    val routeKey = ScreenRouteKey(
        tab = selectedTab,
        subScreen = activeSubScreen,
        programId = if (activeSubScreen == AppSubScreen.NONE && selectedTab == RadioTab.PROGRAMS) selectedProgramId else null,
        presenterKey = if (activeSubScreen == AppSubScreen.NONE && selectedTab == RadioTab.PROGRAMS) selectedPresenterKey else null
    )

    AnimatedContent(
        targetState = routeKey,
        transitionSpec = {
            if (initialState.tab == targetState.tab && initialState.depth != targetState.depth) {
                if (targetState.depth > initialState.depth) {
                    // iOS-style forward push (Programs -> Show -> Presenter)
                    (slideInHorizontally(
                        animationSpec = tween(260, easing = FastOutSlowInEasing),
                        initialOffsetX = { fullWidth -> fullWidth / 4 }
                    ) + fadeIn(animationSpec = tween(220))) togetherWith
                            (slideOutHorizontally(
                                animationSpec = tween(240, easing = FastOutSlowInEasing),
                                targetOffsetX = { fullWidth -> -fullWidth / 7 }
                            ) + fadeOut(animationSpec = tween(180)))
                } else {
                    // iOS-style back pop (Presenter -> Show -> Programs)
                    (slideInHorizontally(
                        animationSpec = tween(260, easing = FastOutSlowInEasing),
                        initialOffsetX = { fullWidth -> -fullWidth / 4 }
                    ) + fadeIn(animationSpec = tween(220))) togetherWith
                            (slideOutHorizontally(
                                animationSpec = tween(240, easing = FastOutSlowInEasing),
                                targetOffsetX = { fullWidth -> fullWidth / 7 }
                            ) + fadeOut(animationSpec = tween(180)))
                }
            } else {
                // Smooth crossfade between top-level tabs
                fadeIn(animationSpec = tween(220, easing = FastOutSlowInEasing)) togetherWith
                        fadeOut(animationSpec = tween(170, easing = FastOutSlowInEasing))
            }
        },
        label = "screenRouteTransition"
    ) { target ->
        when (target.subScreen) {
            AppSubScreen.SETTINGS -> IosSettingsScreen(
                isDarkTheme = isDarkTheme,
                themePreference = uiState.themePreference,
                downloadedEpisodeCount = uiState.downloadedEpisodes.size,
                downloadedEpisodesBytes = uiState.downloadedEpisodesBytes,
                queueCount = uiState.onDemandQueue.size,
                savedSongsCount = uiState.savedSongs.size,
                bookmarksCount = uiState.episodeBookmarks.size,
                listeningStatsSummary = "${uiState.listeningStats.formattedDuration()} listened",
                wakeUpAlarm = uiState.wakeUpAlarm,
                newEpisodeAlertsEnabled = uiState.newEpisodeAlertsEnabled,
                voiceBoostEnabled = uiState.voiceBoostEnabled,
                trimSilenceEnabled = uiState.trimSilenceEnabled,
                autoQueueNextEpisode = autoQueueNextEpisode,
                vaultMaxBytes = vaultMaxBytes,
                largeTextAccessibilityMode = largeTextAccessibilityMode,
                onToggleAutoQueueNext = onToggleAutoQueueNext,
                onSelectVaultMaxBytes = onSelectVaultMaxBytes,
                onToggleLargeTextAccessibility = onToggleLargeTextAccessibility,
                warnOnMeteredData = uiState.warnOnMeteredData,
                lowDataStreamModeEnabled = uiState.lowDataStreamModeEnabled,
                downloadOverWifiOnly = uiState.downloadOverWifiOnly,
                autoDeletePlayedDownloads = uiState.autoDeletePlayedDownloads,
                keepScreenAwakeOnListen = uiState.keepScreenAwakeOnListen,
                resumeOnBluetoothReconnect = uiState.resumeOnBluetoothReconnect,
                bedtimeModeEnabled = uiState.bedtimeModeEnabled,
                customSleepMinutes = uiState.customSleepMinutes,
                cmcdTelemetryEnabled = uiState.cmcdTelemetryEnabled,
                cacheDiskBytes = uiState.cacheDiskBytes,
                cachedImageCount = uiState.cacheStats.cachedImageCount,
                onSetThemePreference = onSetThemePreference,
                onToggleVoiceBoost = onToggleVoiceBoost,
                onToggleTrimSilence = onToggleTrimSilence,
                onOpenQueue = onOpenQueue,
                onOpenSavedSongs = onOpenSavedSongs,
                onOpenBookmarks = onOpenBookmarks,
                onOpenListeningStats = onOpenListeningStats,
                onOpenWakeUpAlarm = onOpenWakeUpAlarm,
                onToggleNewEpisodeAlerts = onToggleNewEpisodeAlerts,
                onToggleWarnMeteredData = onToggleWarnMeteredData,
                onToggleLowDataStreamMode = onToggleLowDataStreamMode,
                onToggleDownloadWifiOnly = onToggleDownloadWifiOnly,
                onToggleAutoDeletePlayed = onToggleAutoDeletePlayed,
                onToggleKeepScreenAwake = onToggleKeepScreenAwake,
                onToggleResumeOnBluetoothReconnect = onToggleResumeOnBluetoothReconnect,
                onToggleBedtimeMode = onToggleBedtimeMode,
                onToggleCmcdTelemetry = onToggleCmcdTelemetry,
                onClearCache = onClearCache,
                onOpenDownloadManager = onOpenDownloadsFromSettings,
                onOpenDiagnostics = onOpenDiagnostics
            )
            AppSubScreen.DOWNLOADS_FROM_PROGRAMS,
            AppSubScreen.DOWNLOADS_FROM_SETTINGS -> IosDownloadedPodcastsScreen(
                downloads = uiState.downloadedEpisodes.values.toList(),
                totalBytes = uiState.downloadedEpisodesBytes,
                activeClipId = uiState.activeOnDemandClip?.id,
                isPlaying = uiState.isOnDemandPlaying,
                isBuffering = uiState.isOnDemandBuffering,
                positionMs = uiState.onDemandPositionMs,
                durationMs = uiState.onDemandDurationMs,
                playbackSpeed = uiState.activeOnDemandShowId?.let { uiState.showPlaybackSpeeds[it] }
                    ?: uiState.onDemandPlaybackSpeed,
                savedClipPositionsMs = uiState.savedClipPositionsMs,
                playbackError = uiState.onDemandError,
                sleepTimerRemainingSec = uiState.sleepTimerRemainingSec,
                stopAtEndOfEpisode = uiState.stopAtEndOfEpisode,
                onPlayEpisode = { record ->
                    onPlayToggleClip(record.toOmnyClipInfo(), record.showId, record.showName)
                },
                onStopOnDemand = onStopOnDemand,
                onSeekOnDemand = onSeekOnDemand,
                onSkipOnDemandBy = onSkipOnDemandBy,
                onSelectOnDemandSpeed = onSelectOnDemandSpeed,
                onOpenSleepTimer = onOpenSleepTimer,
                onOpenShow = onSelectProgram,
                onDeleteEpisode = onDeleteDownloadedEpisode,
                onClearAll = onClearAllDownloadedEpisodes,
                onRequestAddBookmark = { record, posMs ->
                    onRequestAddBookmark(record.toOmnyClipInfo(), record.showId, record.showName, posMs)
                },
                onScrubbingChanged = onScrubbingChanged,
                downloadOverWifiOnly = uiState.downloadOverWifiOnly,
                isMeteredNetwork = uiState.isMeteredNetwork
            )
            AppSubScreen.NONE -> when (target.tab) {
            RadioTab.STREAM -> IosStreamingTab(
                uiState = uiState,
                onTogglePlay = onTogglePlay,
                onOpenSleepTimer = onOpenSleepTimer,
                onOpenProgramInfo = onOpenProgramInfo,
                onTrackArtworkLoadFailed = onTrackArtworkLoadFailed,
                onToggleSaveSong = onToggleSaveSong,
                onOpenInMusicApp = onOpenInMusicApp,
                onOpenSavedSongs = onOpenSavedSongs,
                onRetryStream = onRetryStream,
                onJumpToLiveEdge = onJumpToLiveEdge
            )
            RadioTab.GUIDE -> IosProgramGuideTab(
                uiState = uiState,
                onSelectDay = onSelectDay,
                onRefresh = onRefreshGuide,
                onPullRefresh = onPullRefreshGuide,
                onListenLive = onListenLive,
                onOpenProgramInfo = onOpenProgramInfo,
                onToggleFavourite = onToggleFavourite
            )
            RadioTab.PROGRAMS -> {
                val activeProgram = target.programId?.let { id ->
                    uiState.programsCatalog.firstOrNull { it.id == id }
                }
                val activePresenter = if (activeProgram != null && target.presenterKey != null) {
                    activeProgram.presenters.firstOrNull { presenter ->
                        ScheduleMatcher.normalizeTitle(presenter.name) == target.presenterKey ||
                                presenter.id == target.presenterKey
                    }
                } else {
                    null
                }

                when {
                    activeProgram != null && activePresenter != null -> {
                        IosPresenterDetailScreen(
                            presenter = activePresenter,
                            allPrograms = uiState.programsCatalog,
                            onSelectShow = onSelectProgram,
                            onOpenFullScreenPhoto = onOpenFullScreenPhoto
                        )
                    }
                    activeProgram != null -> {
                        val isLiveNow = isProgramCurrentlyOnAir(activeProgram, uiState.stationNow?.currentProgram)
                        IosShowDetailScreen(
                            program = activeProgram,
                            isOnAirNow = isLiveNow,
                            isFavourite = activeProgram.id in uiState.favouriteShowIds,
                            hasReminder = activeProgram.id in uiState.reminderShowIds,
                            isLoadingDetails = activeProgram.id in uiState.loadingShowDetailIds,
                            omnyResult = uiState.omnyClipsByShowId[activeProgram.id],
                            isLoadingOmny = activeProgram.id in uiState.loadingOmnyShowIds,
                            isLoadingMoreOmny = activeProgram.id in uiState.loadingMoreOmnyShowIds,
                            omnyLoadError = uiState.omnyErrorByShowId[activeProgram.id],
                            activeOnDemandClip = uiState.activeOnDemandClip,
                            isOnDemandPlaying = uiState.isOnDemandPlaying,
                            isOnDemandBuffering = uiState.isOnDemandBuffering,
                            onDemandPositionMs = uiState.onDemandPositionMs,
                            onDemandDurationMs = uiState.onDemandDurationMs,
                            onDemandPlaybackSpeed = uiState.showPlaybackSpeeds[activeProgram.id]
                                ?: uiState.onDemandPlaybackSpeed,
                            savedClipPositionsMs = uiState.savedClipPositionsMs,
                            completedClipIds = completedClipIds,
                            onDemandError = uiState.onDemandError,
                            sleepTimerRemainingSec = uiState.sleepTimerRemainingSec,
                            stopAtEndOfEpisode = uiState.stopAtEndOfEpisode,
                            hideCompletedEpisodes = uiState.hideCompletedEpisodes,
                            reverseEpisodesOrder = uiState.reverseEpisodesOrder,
                            onListenLive = onListenLive,
                            onToggleFavourite = { onToggleFavourite(activeProgram.id) },
                            onToggleReminder = { onToggleReminder(activeProgram) },
                            onSelectPresenter = { presenter ->
                                val key = ScheduleMatcher.normalizeTitle(presenter.name)
                                    .ifBlank { presenter.id }
                                onSelectPresenter(key)
                            },
                            onOpenFullScreenPhoto = onOpenFullScreenPhoto,
                            onPlayToggleClip = { clip -> onPlayToggleClip(clip, activeProgram.id, activeProgram.name) },
                            onStopOnDemand = onStopOnDemand,
                            onSeekOnDemand = onSeekOnDemand,
                            onSkipOnDemandBy = onSkipOnDemandBy,
                            onSelectPlaybackSpeed = { speed -> onSelectOnDemandSpeed(speed, activeProgram.id) },
                            onToggleHideCompletedEpisodes = onToggleHideCompletedEpisodes,
                            onToggleReverseEpisodesOrder = onToggleReverseEpisodesOrder,
                            onOpenSleepTimer = onOpenSleepTimer,
                            onRetryOmny = { onRetryOmny(activeProgram.id) },
                            onLoadMoreOmny = { onLoadMoreOmny(activeProgram.id) },
                            downloadedEpisodes = uiState.downloadedEpisodes,
                            downloadProgressByClipId = uiState.episodeDownloadProgress,
                            onToggleDownloadClip = { clip ->
                                onToggleDownloadClip(clip, activeProgram.id, activeProgram.name)
                            },
                            onBatchDownloadClips = { clips ->
                                onBatchDownloadClips(clips, activeProgram.id, activeProgram.name)
                            },
                            queuedClipIds = uiState.onDemandQueue.map { it.clip.id }.toSet(),
                            onToggleQueueClip = { clip ->
                                onToggleQueueClip(clip, activeProgram.id, activeProgram.name)
                            },
                            onPlayNextClip = { clip ->
                                onPlayNextClip(clip, activeProgram.id, activeProgram.name)
                            },
                            onClearClipPosition = onClearClipPosition,
                            onClearShowClipPositions = onClearShowClipPositions,
                            onRequestAddBookmark = { clip, posMs ->
                                onRequestAddBookmark(clip, activeProgram.id, activeProgram.name, posMs)
                            },
                            onScrubbingChanged = onScrubbingChanged
                        )
                    }
                    else -> {
                        IosProgramsTab(
                            uiState = uiState,
                            onSelectProgram = onSelectProgram,
                            onToggleFavourite = onToggleFavourite,
                            onRefreshCatalog = onRefreshGuide,
                            onPullRefreshCatalog = onPullRefreshGuide,
                            onResumeContinueListening = onResumeContinueListening,
                            onDismissContinueListening = onDismissContinueListening,
                            onOpenDownloads = onOpenDownloadsFromPrograms,
                            onOpenQueue = onOpenQueue
                        )
                    }
                }
            }
            RadioTab.INFO -> IosStationInfoTab(
                socialLinks = uiState.socialLinks,
                sponsors = uiState.sponsors,
                isLoadingSponsors = uiState.isLoadingSponsors,
                currentShowName = uiState.stationNow?.currentProgram?.name
            )
            }
        }
    }
}
