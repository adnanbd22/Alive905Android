package au.com.alive905.radio.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.Build
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.Bedtime
import kotlin.time.Duration.Companion.milliseconds
import kotlinx.coroutines.delay
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.Bookmarks
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CellTower
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.StayCurrentPortrait
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.FastRewind
import androidx.compose.material.icons.rounded.Forward30
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.OfflinePin
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import au.com.alive905.radio.BuildConfig
import au.com.alive905.radio.data.DiagnosticsReport
import au.com.alive905.radio.data.DownloadedEpisodeRecord
import au.com.alive905.radio.data.WakeUpAlarmConfig
import au.com.alive905.radio.ui.theme.AliveCyan
import au.com.alive905.radio.ui.theme.AliveLime
import au.com.alive905.radio.ui.theme.AliveMagenta
import au.com.alive905.radio.ui.theme.AliveOrange
import au.com.alive905.radio.ui.theme.AlivePurple
import au.com.alive905.radio.ui.theme.LocalIosColors
import au.com.alive905.radio.ui.theme.ThemePreference
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
internal fun IosSettingsScreen(
    isDarkTheme: Boolean,
    themePreference: ThemePreference,
    downloadedEpisodeCount: Int,
    downloadedEpisodesBytes: Long,
    queueCount: Int = 0,
    savedSongsCount: Int = 0,
    bookmarksCount: Int = 0,
    listeningStatsSummary: String = "0m listened",
    wakeUpAlarm: WakeUpAlarmConfig = WakeUpAlarmConfig(),
    newEpisodeAlertsEnabled: Boolean = false,
    voiceBoostEnabled: Boolean = false,
    trimSilenceEnabled: Boolean = false,
    autoQueueNextEpisode: Boolean = false,
    vaultMaxBytes: Long = 0L,
    largeTextAccessibilityMode: Boolean = false,
    warnOnMeteredData: Boolean = false,
    lowDataStreamModeEnabled: Boolean = false,
    downloadOverWifiOnly: Boolean = false,
    autoDeletePlayedDownloads: Boolean = false,
    keepScreenAwakeOnListen: Boolean = false,
    resumeOnBluetoothReconnect: Boolean = false,
    bedtimeModeEnabled: Boolean = false,
    customSleepMinutes: Int = 20,
    cmcdTelemetryEnabled: Boolean = false,
    cacheDiskBytes: Long = 0L,
    cachedImageCount: Int = 0,
    onSetThemePreference: (ThemePreference) -> Unit,
    onToggleVoiceBoost: (Boolean) -> Unit = {},
    onToggleTrimSilence: (Boolean) -> Unit = {},
    onToggleAutoQueueNext: (Boolean) -> Unit = {},
    onSelectVaultMaxBytes: (Long) -> Unit = {},
    onToggleLargeTextAccessibility: (Boolean) -> Unit = {},
    onOpenQueue: () -> Unit = {},
    onOpenSavedSongs: () -> Unit = {},
    onOpenBookmarks: () -> Unit = {},
    onOpenListeningStats: () -> Unit = {},
    onOpenWakeUpAlarm: () -> Unit = {},
    onToggleNewEpisodeAlerts: (Boolean) -> Unit = {},
    onToggleWarnMeteredData: (Boolean) -> Unit = {},
    onToggleLowDataStreamMode: (Boolean) -> Unit = {},
    onToggleDownloadWifiOnly: (Boolean) -> Unit = {},
    onToggleAutoDeletePlayed: (Boolean) -> Unit = {},
    onToggleKeepScreenAwake: (Boolean) -> Unit = {},
    onToggleResumeOnBluetoothReconnect: (Boolean) -> Unit = {},
    onToggleBedtimeMode: (Boolean) -> Unit = {},
    onToggleCmcdTelemetry: (Boolean) -> Unit = {},
    onClearCache: () -> Unit = {},
    onOpenDownloadManager: () -> Unit,
    onOpenDiagnostics: () -> Unit = {}
) {
    val ios = LocalIosColors.current
    val adaptive = LocalAdaptiveLayout.current
    val view = LocalView.current
    val contentMaxWidth = if (adaptive.isLandscape) 680.dp else 620.dp
    val themeOptions = listOf(
        ThemePreference.LIGHT to "Light",
        ThemePreference.DARK to "Dark",
        ThemePreference.SYSTEM to "System"
    )

    val downloadSummary = if (downloadedEpisodeCount == 0) {
        "No downloaded podcasts • 0 B used"
    } else {
        val unit = if (downloadedEpisodeCount == 1) "episode" else "episodes"
        "$downloadedEpisodeCount $unit • ${formatStorageBytes(downloadedEpisodesBytes)} used"
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            horizontal = adaptive.screenPaddingH,
            vertical = adaptive.screenPaddingV
        ),
        verticalArrangement = Arrangement.spacedBy(adaptive.sectionGap)
    ) {
        item(key = "settings_appearance") {
            Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                Column(modifier = Modifier.widthIn(max = contentMaxWidth).fillMaxWidth()) {
                    IosSectionHeader("Appearance")
                    IosGroupedCard {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 14.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(32.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(AlivePurple),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.DarkMode,
                                        contentDescription = null,
                                        tint = Color.White,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                                Spacer(Modifier.width(14.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Theme",
                                        fontSize = 16.sp,
                                        lineHeight = 21.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = ios.labelPrimary
                                    )
                                    Text(
                                        text = when (themePreference) {
                                            ThemePreference.LIGHT -> "Light"
                                            ThemePreference.DARK -> "Dark"
                                            ThemePreference.SYSTEM -> if (isDarkTheme) "System (Dark)" else "System (Light)"
                                        },
                                        fontSize = 13.sp,
                                        lineHeight = 18.sp,
                                        color = ios.labelSecondary
                                    )
                                }
                            }
                            Spacer(Modifier.height(12.dp))
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(ios.segmentedTrack)
                                    .padding(3.dp),
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                themeOptions.forEach { option ->
                                    val prefVal = option.first
                                    val prefLabel = option.second
                                    val selected = themePreference == prefVal
                                    Surface(
                                        onClick = {
                                            performSubtleHaptic(view)
                                            onSetThemePreference(prefVal)
                                        },
                                        shape = RoundedCornerShape(8.dp),
                                        color = if (selected) ios.cardSurface else Color.Transparent,
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Box(
                                            modifier = Modifier.padding(vertical = 7.dp),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(
                                                text = prefLabel,
                                                fontSize = 13.sp,
                                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                                color = if (selected) AlivePurple else ios.labelSecondary,
                                                maxLines = 1,
                                                softWrap = false
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        item(key = "settings_playback_audio") {
            Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                Column(modifier = Modifier.widthIn(max = contentMaxWidth).fillMaxWidth()) {
                    IosSectionHeader("Playback & Audio")
                    IosGroupedCard {
                        SettingsSwitchRow(
                            icon = Icons.Rounded.RecordVoiceOver,
                            badgeColor = AliveMagenta,
                            title = "Voice Boost (On-Demand)",
                            subtitle = "Lifts studio speech clarity on spoken-word shows",
                            checked = voiceBoostEnabled,
                            onCheckedChange = {
                                performSubtleHaptic(view)
                                onToggleVoiceBoost(it)
                            }
                        )
                        IosSettingsDivider()
                        SettingsSwitchRow(
                            icon = Icons.Rounded.GraphicEq,
                            badgeColor = AliveCyan,
                            title = "Trim Silence (On-Demand)",
                            subtitle = "Skips quiet pauses during catch-up episodes",
                            checked = trimSilenceEnabled,
                            onCheckedChange = {
                                performSubtleHaptic(view)
                                onToggleTrimSilence(it)
                            }
                        )
                        IosSettingsDivider()
                        SettingsSwitchRow(
                            icon = Icons.AutoMirrored.Rounded.QueueMusic,
                            badgeColor = AlivePurple,
                            title = "Auto-Queue Next Episode",
                            subtitle = "Automatically appends the next episode in a show to My Queue",
                            checked = autoQueueNextEpisode,
                            onCheckedChange = {
                                performSubtleHaptic(view)
                                onToggleAutoQueueNext(it)
                            }
                        )
                        IosSettingsDivider()
                        SettingsSwitchRow(
                            icon = Icons.Rounded.Bluetooth,
                            badgeColor = AliveCyan,
                            title = "Resume on Bluetooth Reconnect",
                            subtitle = "Resumes playback paused by a Bluetooth disconnect (within 30 min)",
                            checked = resumeOnBluetoothReconnect,
                            onCheckedChange = {
                                performSubtleHaptic(view)
                                onToggleResumeOnBluetoothReconnect(it)
                            }
                        )
                        IosSettingsDivider()
                        IosSettingsRow(
                            icon = Icons.AutoMirrored.Rounded.QueueMusic,
                            badgeColor = AlivePurple,
                            title = "My Queue",
                            subtitle = if (queueCount == 0) "No episodes queued" else if (queueCount == 1) "1 episode queued" else "$queueCount episodes queued",
                            onClick = {
                                performSubtleHaptic(view)
                                onOpenQueue()
                            }
                        )
                        IosSettingsDivider()
                        IosSettingsRow(
                            icon = Icons.Rounded.Favorite,
                            badgeColor = AliveMagenta,
                            title = "Saved Songs",
                            subtitle = if (savedSongsCount == 0) "No tracks saved yet" else if (savedSongsCount == 1) "1 saved track" else "$savedSongsCount saved tracks",
                            onClick = {
                                performSubtleHaptic(view)
                                onOpenSavedSongs()
                            }
                        )
                        IosSettingsDivider()
                        IosSettingsRow(
                            icon = Icons.Rounded.Bookmarks,
                            badgeColor = AliveCyan,
                            title = "Segment Bookmarks",
                            subtitle = when (bookmarksCount) {
                                0 -> "No bookmarks saved yet"
                                1 -> "1 saved bookmark"
                                else -> "$bookmarksCount saved bookmarks"
                            },
                            onClick = {
                                performSubtleHaptic(view)
                                onOpenBookmarks()
                            }
                        )
                        IosSettingsDivider()
                        IosSettingsRow(
                            icon = Icons.Rounded.BarChart,
                            badgeColor = AliveOrange,
                            title = "My Alive • Listening Stats",
                            subtitle = "$listeningStatsSummary • Private & on-device",
                            onClick = {
                                performSubtleHaptic(view)
                                onOpenListeningStats()
                            }
                        )
                    }
                }
            }
        }

        item(key = "settings_alarms_alerts") {
            Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                Column(modifier = Modifier.widthIn(max = contentMaxWidth).fillMaxWidth()) {
                    IosSectionHeader("Alarms & Alerts")
                    IosGroupedCard {
                        val alarmSubtitle = if (wakeUpAlarm.enabled) {
                            "${wakeUpAlarm.formattedTime()} • ${wakeUpAlarm.formattedDaysSummary()}"
                        } else {
                            "Off • Wake up to Alive 90.5FM with gentle fade-in"
                        }
                        IosSettingsRow(
                            icon = Icons.Rounded.Alarm,
                            badgeColor = AliveOrange,
                            title = "Wake-Up Radio Alarm",
                            subtitle = alarmSubtitle,
                            onClick = {
                                performSubtleHaptic(view)
                                onOpenWakeUpAlarm()
                            }
                        )
                        IosSettingsDivider()
                        SettingsSwitchRow(
                            icon = Icons.Rounded.Bedtime,
                            badgeColor = AlivePurple,
                            title = "Bedtime Mode",
                            subtitle = "Turns off Keep Screen Awake and starts a ${customSleepMinutes}m sleep timer",
                            checked = bedtimeModeEnabled,
                            onCheckedChange = {
                                performSubtleHaptic(view)
                                onToggleBedtimeMode(it)
                            }
                        )
                        IosSettingsDivider()
                        SettingsSwitchRow(
                            icon = Icons.Rounded.NotificationsActive,
                            badgeColor = AliveLime,
                            title = "New Episode Alerts",
                            subtitle = "Checks favourited shows on Wi-Fi every 6 hours",
                            checked = newEpisodeAlertsEnabled,
                            onCheckedChange = {
                                performSubtleHaptic(view)
                                onToggleNewEpisodeAlerts(it)
                            }
                        )
                    }
                }
            }
        }

        item(key = "settings_downloads") {
            Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                Column(modifier = Modifier.widthIn(max = contentMaxWidth).fillMaxWidth()) {
                    IosSectionHeader("Data, Downloads & Storage")
                    IosGroupedCard {
                        IosSettingsRow(
                            icon = Icons.Rounded.OfflinePin,
                            badgeColor = AlivePurple,
                            title = "Download Manager",
                            subtitle = downloadSummary,
                            onClick = {
                                performSubtleHaptic(view)
                                onOpenDownloadManager()
                            }
                        )
                        IosSettingsDivider()
                        SettingsSwitchRow(
                            icon = Icons.Rounded.CellTower,
                            badgeColor = AliveOrange,
                            title = "Warn on Mobile Data",
                            subtitle = "Ask before streaming live or online clips on cellular",
                            checked = warnOnMeteredData,
                            onCheckedChange = {
                                performSubtleHaptic(view)
                                onToggleWarnMeteredData(it)
                            }
                        )
                        IosSettingsDivider()
                        SettingsSwitchRow(
                            icon = Icons.Rounded.GraphicEq,
                            badgeColor = AliveOrange,
                            title = "Prefer Low-Data / Buffer Longer",
                            subtitle = "Larger buffer for spotty cellular handoffs (reopen app to apply)",
                            checked = lowDataStreamModeEnabled,
                            onCheckedChange = {
                                performSubtleHaptic(view)
                                onToggleLowDataStreamMode(it)
                            }
                        )
                        IosSettingsDivider()
                        SettingsSwitchRow(
                            icon = Icons.Rounded.StayCurrentPortrait,
                            badgeColor = AlivePurple,
                            title = "Keep Screen Awake on Listen",
                            subtitle = "Prevent display sleep while viewing live show & track info",
                            checked = keepScreenAwakeOnListen,
                            onCheckedChange = {
                                performSubtleHaptic(view)
                                onToggleKeepScreenAwake(it)
                            }
                        )
                        IosSettingsDivider()
                        SettingsSwitchRow(
                            icon = Icons.Rounded.RecordVoiceOver,
                            badgeColor = AliveCyan,
                            title = "Large-Text Accessibility Mode",
                            subtitle = "Increases readability & wrapping comfort on labels and cards",
                            checked = largeTextAccessibilityMode,
                            onCheckedChange = {
                                performSubtleHaptic(view)
                                onToggleLargeTextAccessibility(it)
                            }
                        )
                        IosSettingsDivider()
                        val capChoices = listOf(
                            0L to "Unlimited",
                            500L * 1024L * 1024L to "500 MB",
                            1024L * 1024L * 1024L to "1 GB",
                            2L * 1024L * 1024L * 1024L to "2 GB"
                        )
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 12.dp)
                        ) {
                            Text(
                                text = "Offline Vault Storage Cap",
                                fontSize = 16.sp,
                                lineHeight = 21.sp,
                                color = ios.labelPrimary
                            )
                            Text(
                                text = "Warns or blocks new downloads when vault cap is reached",
                                fontSize = 13.sp,
                                lineHeight = 18.sp,
                                color = ios.labelSecondary
                            )
                            Spacer(Modifier.height(8.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                capChoices.forEach { capPair ->
                                    val isSel = vaultMaxBytes == capPair.first
                                    Surface(
                                        onClick = {
                                            performSubtleHaptic(view)
                                            onSelectVaultMaxBytes(capPair.first)
                                        },
                                        shape = RoundedCornerShape(8.dp),
                                        color = if (isSel) AlivePurple else ios.secondaryFill,
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Box(
                                            modifier = Modifier.padding(vertical = 6.dp),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(
                                                text = capPair.second,
                                                fontSize = 11.sp,
                                                fontWeight = FontWeight.SemiBold,
                                                color = if (isSel) Color.White else ios.labelPrimary,
                                                maxLines = 1,
                                                softWrap = false
                                            )
                                        }
                                    }
                                }
                            }
                        }
                        IosSettingsDivider()
                        SettingsSwitchRow(
                            icon = Icons.Rounded.Wifi,
                            badgeColor = AliveCyan,
                            title = "Download Over Wi-Fi Only",
                            subtitle = "Block episode downloads while on mobile/metered data",
                            checked = downloadOverWifiOnly,
                            onCheckedChange = {
                                performSubtleHaptic(view)
                                onToggleDownloadWifiOnly(it)
                            }
                        )
                        IosSettingsDivider()
                        SettingsSwitchRow(
                            icon = Icons.Rounded.DeleteOutline,
                            badgeColor = AliveMagenta,
                            title = "Auto-Delete Played Downloads",
                            subtitle = "Remove privately saved episodes after they finish playing",
                            checked = autoDeletePlayedDownloads,
                            onCheckedChange = {
                                performSubtleHaptic(view)
                                onToggleAutoDeletePlayed(it)
                            }
                        )
                        IosSettingsDivider()
                        SettingsSwitchRow(
                            icon = Icons.Rounded.BarChart,
                            badgeColor = AlivePurple,
                            title = "CMCD Stream Telemetry",
                            subtitle = "Attach Media3 playback telemetry headers on streams (reopen app to apply)",
                            checked = cmcdTelemetryEnabled,
                            onCheckedChange = {
                                performSubtleHaptic(view)
                                onToggleCmcdTelemetry(it)
                            }
                        )
                        IosSettingsDivider()
                        val cacheSubtitle = "${formatStorageBytes(cacheDiskBytes)} cached • $cachedImageCount images (keeps downloaded episodes)"
                        IosSettingsRow(
                            icon = Icons.Rounded.CleaningServices,
                            badgeColor = AliveCyan,
                            title = "Clear Image & Metadata Cache",
                            subtitle = cacheSubtitle,
                            onClick = {
                                performSubtleHaptic(view)
                                onClearCache()
                            }
                        )
                    }
                }
            }
        }

        item(key = "settings_app_version") {
            Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                SettingsAppVersionFooter(
                    onUnlockDiagnostics = onOpenDiagnostics,
                    modifier = Modifier.widthIn(max = contentMaxWidth)
                )
            }
        }
    }
}

@Composable
private fun SettingsSwitchRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    badgeColor: Color,
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    val ios = LocalIosColors.current
    val largeText = LocalLargeTextAccessibility.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(horizontal = 16.dp, vertical = if (largeText) 15.dp else 12.dp),
        verticalAlignment = if (largeText) Alignment.Top else Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(32.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(badgeColor),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(18.dp)
            )
        }
        Spacer(Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                fontSize = 16.sp,
                lineHeight = 21.sp,
                fontWeight = FontWeight.Normal,
                color = ios.labelPrimary
            )
            Text(
                text = subtitle,
                fontSize = 13.sp,
                lineHeight = 18.sp,
                color = ios.labelSecondary
            )
        }
        Spacer(Modifier.width(8.dp))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color.White,
                checkedTrackColor = AlivePurple
            )
        )
    }
}

@Composable
private fun SettingsAppVersionFooter(
    onUnlockDiagnostics: () -> Unit,
    modifier: Modifier = Modifier
) {
    val ios = LocalIosColors.current
    val view = LocalView.current
    val requiredTaps = 5
    var tapCount by remember { mutableIntStateOf(0) }
    var lastTapMs by remember { mutableLongStateOf(0L) }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable {
                val now = System.currentTimeMillis()
                val nextCount = if (now - lastTapMs <= 2_500L) tapCount + 1 else 1
                lastTapMs = now
                if (nextCount >= requiredTaps) {
                    tapCount = 0
                    performSubtleHaptic(view)
                    onUnlockDiagnostics()
                } else {
                    tapCount = nextCount
                }
            }
            .padding(vertical = 10.dp, horizontal = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = "Version ${BuildConfig.VERSION_NAME}",
            fontSize = 12.sp,
            lineHeight = 16.sp,
            color = ios.labelSecondary,
            textAlign = TextAlign.Center
        )
        if (tapCount in 2 until requiredTaps) {
            val remaining = requiredTaps - tapCount
            val tapWord = if (remaining == 1) "tap" else "taps"
            Spacer(Modifier.height(3.dp))
            Text(
                text = "$remaining more $tapWord to open Station Diagnostics",
                fontSize = 11.sp,
                lineHeight = 14.sp,
                color = ios.accentTint,
                textAlign = TextAlign.Center
            )
        }
    }
}

@Composable
internal fun StationDiagnosticsDialog(
    report: DiagnosticsReport?,
    isRunning: Boolean,
    livePlayerState: String,
    lastPlayerError: String?,
    isOffline: Boolean,
    downloadedEpisodeCount: Int,
    downloadedBytes: Long,
    lowDataStreamModeEnabled: Boolean = false,
    voiceBoostEnabled: Boolean = false,
    trimSilenceEnabled: Boolean = false,
    isReconnecting: Boolean = false,
    onRunProbe: () -> Unit,
    onCopiedFeedback: () -> Unit,
    onDismiss: () -> Unit
) {
    val ios = LocalIosColors.current
    val context = LocalContext.current
    val view = LocalView.current
    var copiedRecently by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        if (report == null && !isRunning) {
            onRunProbe()
        }
    }

    val checkedTimeStr = remember(report?.checkedAtEpochMs) {
        report?.checkedAtEpochMs?.let { ts ->
            SimpleDateFormat("HH:mm:ss", Locale.ENGLISH).format(Date(ts))
        } ?: "Probing…"
    }

    val effectivePlayerError = lastPlayerError ?: report?.lastPlayerError
    val copyableText = remember(
        report,
        livePlayerState,
        effectivePlayerError,
        isOffline,
        downloadedEpisodeCount,
        downloadedBytes,
        checkedTimeStr,
        lowDataStreamModeEnabled,
        voiceBoostEnabled,
        trimSilenceEnabled,
        isReconnecting
    ) {
        buildString {
            appendLine("=== Alive 90.5FM IT Diagnostics ===")
            appendLine("Timestamp: $checkedTimeStr")
            appendLine("App Version: ${BuildConfig.VERSION_NAME}")
            appendLine("Audio Stream Check: ${report?.audioStreamReachability ?: "Not tested"}")
            appendLine("Device: ${Build.MANUFACTURER} ${Build.MODEL} (Android ${Build.VERSION.RELEASE} / API ${Build.VERSION.SDK_INT})")
            appendLine("Network: ${if (isOffline) "Offline" else "Online"}")
            appendLine("--- MetaRadio /stationnow ---")
            if (report != null) {
                appendLine("HTTP Status / Latency: ${report.statusSummary}")
                appendLine("Cloudflare WAF: ${report.cloudflareDetail}")
                appendLine("MetaRadio Outage Suspected: ${if (report.metaRadioOutageSuspected) "YES" else "No"}")
                appendLine("Parsed Show: ${report.parsedShowName}")
                appendLine("Parsed Track: ${report.parsedTrackSummary}")
            } else {
                appendLine("HTTP Status / Latency: Probing…")
            }
            appendLine("--- ExoPlayer & Buffer Telemetry ---")
            appendLine("Stream State: $livePlayerState")
            appendLine("Reconnecting: ${if (isReconnecting) "YES" else "No"}")
            appendLine("Buffer Profile: ${if (lowDataStreamModeEnabled) "Low-Data (30s/90s/4s/8s)" else "Standard (15s/45s/2.5s/4s)"}")
            appendLine("Metadata Polling: Server-Friendly (14s FG / 30s BG + Real-Time ICY)")
            appendLine("Audio FX: VoiceBoost=${if (voiceBoostEnabled) "ON" else "OFF"}, TrimSilence=${if (trimSilenceEnabled) "ON" else "OFF"}")
            if (!effectivePlayerError.isNullOrBlank()) {
                appendLine("Last Player Error: $effectivePlayerError")
            }
            appendLine("--- Storage ---")
            appendLine("Cached Images: ${report?.cachedImageCount ?: 0}")
            appendLine("Private Downloads: $downloadedEpisodeCount episodes (${formatStorageBytes(downloadedBytes)})")
        }.trim()
    }

    val statusTint = when {
        report == null -> ios.labelSecondary
        report.cloudflareMitigated || report.metaRadioOutageSuspected || report.httpCode == null || report.httpCode !in 200..299 -> AliveMagenta
        else -> AliveLime
    }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = ios.cardSurface,
            border = BorderStroke(0.5.dp, ios.separator.copy(alpha = 0.55f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .padding(20.dp)
                    .verticalScroll(rememberScrollState())
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(CircleShape)
                            .background(AlivePurple.copy(alpha = 0.14f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.BugReport,
                            contentDescription = null,
                            tint = AlivePurple,
                            modifier = Modifier.size(21.dp)
                        )
                    }
                    Spacer(Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Station Diagnostics",
                            fontSize = 18.sp,
                            lineHeight = 22.sp,
                            fontWeight = FontWeight.Bold,
                            color = ios.labelPrimary
                        )
                        Text(
                            text = "v${BuildConfig.VERSION_NAME} • Last checked: $checkedTimeStr",
                            fontSize = 12.sp,
                            lineHeight = 16.sp,
                            color = ios.labelSecondary
                        )
                    }
                    if (isRunning) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = AliveMagenta
                        )
                    } else {
                        IconButton(
                            onClick = {
                                performSubtleHaptic(view)
                                copiedRecently = false
                                onRunProbe()
                            },
                            modifier = Modifier.size(34.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Refresh,
                                contentDescription = "Re-run diagnostics",
                                tint = ios.accentTint,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                }

                Spacer(Modifier.height(14.dp))

                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = ios.secondaryFill.copy(alpha = 0.55f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        DiagnosticKeyValueRow(
                            label = "stationnow HTTP",
                            value = report?.statusSummary ?: "Probing endpoint…",
                            valueColor = statusTint
                        )
                        HorizontalDivider(thickness = 0.5.dp, color = ios.separator.copy(alpha = 0.4f))
                        DiagnosticKeyValueRow(
                            label = "Cloudflare WAF",
                            value = report?.cloudflareDetail ?: "Checking…",
                            valueColor = if (report?.cloudflareMitigated == true) AliveMagenta else ios.labelPrimary
                        )
                        HorizontalDivider(thickness = 0.5.dp, color = ios.separator.copy(alpha = 0.4f))
                        DiagnosticKeyValueRow(
                            label = "MetaRadio Feed",
                            value = if (report != null) {
                                "${report.parsedShowName} • ${report.parsedTrackSummary}"
                            } else {
                                "Checking…"
                            },
                            valueColor = if (report?.metaRadioOutageSuspected == true) AliveMagenta else ios.labelPrimary
                        )
                        HorizontalDivider(thickness = 0.5.dp, color = ios.separator.copy(alpha = 0.4f))
                        DiagnosticKeyValueRow(
                            label = "Audio Stream",
                            value = report?.audioStreamReachability ?: "Checking…",
                            valueColor = ios.labelPrimary
                        )
                        HorizontalDivider(thickness = 0.5.dp, color = ios.separator.copy(alpha = 0.4f))
                        DiagnosticKeyValueRow(
                            label = "ExoPlayer & Reconnect",
                            value = if (isReconnecting) "$livePlayerState • Reconnecting to Alive 90.5FM…" else livePlayerState,
                            valueColor = if (isReconnecting) AliveOrange else ios.labelPrimary
                        )
                        HorizontalDivider(thickness = 0.5.dp, color = ios.separator.copy(alpha = 0.4f))
                        DiagnosticKeyValueRow(
                            label = "Buffer & Audio FX",
                            value = "${if (lowDataStreamModeEnabled) "30s/90s" else "15s/45s"} • Boost ${if (voiceBoostEnabled) "ON" else "OFF"} • Trim ${if (trimSilenceEnabled) "ON" else "OFF"}",
                            valueColor = ios.labelPrimary
                        )
                        if (!effectivePlayerError.isNullOrBlank()) {
                            DiagnosticKeyValueRow(
                                label = "Last Stream Error",
                                value = effectivePlayerError,
                                valueColor = AliveMagenta
                            )
                        }
                        HorizontalDivider(thickness = 0.5.dp, color = ios.separator.copy(alpha = 0.4f))
                        DiagnosticKeyValueRow(
                            label = "Private Downloads",
                            value = "$downloadedEpisodeCount episodes (${formatStorageBytes(downloadedBytes)})",
                            valueColor = ios.labelPrimary
                        )
                    }
                }

                Spacer(Modifier.height(16.dp))

                Button(
                    onClick = {
                        performSubtleHaptic(view)
                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                        @Suppress("UsePropertyAccessSyntax")
                        cm?.setPrimaryClip(ClipData.newPlainText("Alive 90.5FM Diagnostics", copyableText))
                        copiedRecently = true
                        onCopiedFeedback()
                    },
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = AlivePurple),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(
                        imageVector = if (copiedRecently) Icons.Rounded.Check else Icons.Rounded.ContentCopy,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = if (copiedRecently) "Diagnostics Copied" else "Copy Diagnostics",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White
                    )
                }

                Spacer(Modifier.height(4.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        TextButton(
                            onClick = {
                                performSubtleHaptic(view)
                                copiedRecently = false
                                onRunProbe()
                            },
                            enabled = !isRunning
                        ) {
                            Text("Re-Test", color = AliveCyan, fontWeight = FontWeight.SemiBold)
                        }
                        TextButton(
                            onClick = {
                                performSubtleHaptic(view)
                                shareText(
                                    context = context,
                                    text = copyableText,
                                    chooserTitle = "Share Diagnostics Report"
                                )
                            }
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Share,
                                contentDescription = null,
                                tint = AlivePurple,
                                modifier = Modifier.size(15.dp)
                            )
                            Spacer(Modifier.width(4.dp))
                            Text("Share", color = AlivePurple, fontWeight = FontWeight.SemiBold)
                        }
                    }
                    TextButton(onClick = onDismiss) {
                        Text("Close", color = ios.accentTint, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }
}

@Composable
private fun DiagnosticKeyValueRow(
    label: String,
    value: String,
    valueColor: Color
) {
    val ios = LocalIosColors.current
    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = label.uppercase(Locale.ENGLISH),
            fontSize = 10.sp,
            lineHeight = 13.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = 0.5.sp,
            color = ios.labelSecondary
        )
        Spacer(Modifier.height(2.dp))
        Text(
            text = value,
            fontSize = 12.sp,
            lineHeight = 17.sp,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Medium,
            color = valueColor
        )
    }
}

@Composable
internal fun IosDownloadedPodcastsScreen(
    downloads: List<DownloadedEpisodeRecord>,
    totalBytes: Long,
    activeClipId: String?,
    isPlaying: Boolean,
    isBuffering: Boolean,
    positionMs: Long,
    durationMs: Long,
    playbackSpeed: Float,
    savedClipPositionsMs: Map<String, Long>,
    playbackError: String?,
    sleepTimerRemainingSec: Long?,
    stopAtEndOfEpisode: Boolean = false,
    onPlayEpisode: (DownloadedEpisodeRecord) -> Unit,
    onStopOnDemand: () -> Unit,
    onSeekOnDemand: (Long) -> Unit,
    onSkipOnDemandBy: (Long) -> Unit,
    onSelectOnDemandSpeed: (Float, String?) -> Unit,
    onOpenSleepTimer: () -> Unit,
    onOpenShow: (String) -> Unit,
    onDeleteEpisode: (String) -> Unit,
    onClearAll: () -> Unit,
    onRequestAddBookmark: (DownloadedEpisodeRecord, Long) -> Unit = { _, _ -> },
    onScrubbingChanged: (Boolean) -> Unit = {},
    downloadOverWifiOnly: Boolean = false,
    isMeteredNetwork: Boolean = false
) {
    val ios = LocalIosColors.current
    val adaptive = LocalAdaptiveLayout.current
    val view = LocalView.current
    val contentMaxWidth = if (adaptive.isLandscape) 700.dp else 620.dp
    val allSorted = remember(downloads) { downloads.sortedByDescending { it.downloadedAtEpochMs } }
    val distinctShows = remember(allSorted) {
        allSorted.mapNotNull { rec ->
            if (rec.showId.isNotBlank() && rec.showName.isNotBlank()) rec.showId to rec.showName else null
        }.distinctBy { it.first }
    }
    var selectedShowFilterId by remember { mutableStateOf<String?>(null) }
    var sortMode by remember { mutableStateOf("Newest") }
    val sorted = remember(allSorted, selectedShowFilterId, sortMode) {
        val filterId = selectedShowFilterId
        val filtered = if (filterId == null) allSorted else allSorted.filter { it.showId == filterId }
        when (sortMode) {
            "Size" -> filtered.sortedByDescending { it.sizeBytes }
            "Show" -> filtered.sortedWith(compareBy<DownloadedEpisodeRecord> { it.showName.lowercase(Locale.ENGLISH) }.thenByDescending { it.downloadedAtEpochMs })
            else -> filtered.sortedByDescending { it.downloadedAtEpochMs }
        }
    }
    val activeFilterShowName = remember(distinctShows, selectedShowFilterId) {
        distinctShows.firstOrNull { it.first == selectedShowFilterId }?.second
    }
    var showConfirmClearAll by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            horizontal = adaptive.screenPaddingH,
            vertical = adaptive.screenPaddingV
        ),
        verticalArrangement = Arrangement.spacedBy(adaptive.sectionGap)
    ) {
        if (downloadOverWifiOnly && isMeteredNetwork) {
            item(key = "downloads_metered_wifi_banner") {
                Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = AlivePurple.copy(alpha = 0.12f),
                        border = BorderStroke(0.5.dp, AlivePurple.copy(alpha = 0.35f)),
                        modifier = Modifier.widthIn(max = contentMaxWidth).fillMaxWidth()
                    ) {
                        Text(
                            text = "Wi-Fi Only is active while on mobile data — new downloads will pause or wait for Wi-Fi.",
                            fontSize = 12.sp,
                            color = ios.labelPrimary,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                }
            }
        }
        item(key = "downloads_storage_summary") {
            Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                Column(modifier = Modifier.widthIn(max = contentMaxWidth).fillMaxWidth()) {
                    IosSectionHeader("Storage & Privacy")
                    IosGroupedCard {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(40.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(AlivePurple.copy(alpha = 0.14f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.OfflinePin,
                                        contentDescription = null,
                                        tint = AlivePurple,
                                        modifier = Modifier.size(22.dp)
                                    )
                                }
                                Spacer(Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    val countLabel = if (allSorted.size == 1) "1 Downloaded Episode" else "${allSorted.size} Downloaded Episodes"
                                    Text(
                                        text = countLabel,
                                        fontSize = 16.sp,
                                        lineHeight = 21.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = ios.labelPrimary
                                    )
                                    Text(
                                        text = "${formatStorageBytes(totalBytes)} used in private storage",
                                        fontSize = 13.sp,
                                        lineHeight = 18.sp,
                                        fontWeight = FontWeight.Medium,
                                        color = AlivePurple
                                    )

                                }
                                if (allSorted.isNotEmpty()) {
                                    TextButton(
                                        onClick = {
                                            performSubtleHaptic(view)
                                            showConfirmClearAll = true
                                        }
                                    ) {
                                        Text(
                                            text = "Delete All",
                                            color = AliveMagenta,
                                            fontWeight = FontWeight.SemiBold,
                                            fontSize = 13.sp
                                        )
                                    }
                                }
                            }
                            Spacer(Modifier.height(10.dp))
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Rounded.Lock,
                                    contentDescription = null,
                                    tint = ios.labelSecondary,
                                    modifier = Modifier.size(14.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = "Downloaded episodes are stored privately inside Alive 90.5FM for offline listening and cannot be accessed outside the app.",
                                    fontSize = 12.sp,
                                    lineHeight = 17.sp,
                                    color = ios.labelSecondary
                                )
                            }
                        }
                    }
                }
            }
        }

        if (sorted.isEmpty()) {
            item(key = "downloads_empty_state") {
                Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    IosGroupedCard(modifier = Modifier.widthIn(max = contentMaxWidth)) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.OfflinePin,
                                contentDescription = null,
                                tint = ios.labelTertiary,
                                modifier = Modifier.size(40.dp)
                            )
                            Spacer(Modifier.height(10.dp))
                            val isFilteredEmpty = selectedShowFilterId != null && allSorted.isNotEmpty()
                            Text(
                                text = if (isFilteredEmpty) "No Episodes Match This Filter" else "No Downloaded Podcasts",
                                fontSize = 16.sp,
                                lineHeight = 22.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = ios.labelPrimary,
                                textAlign = TextAlign.Center
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = if (isFilteredEmpty) {
                                    "There are no saved offline episodes for the selected show filter right now."
                                } else {
                                    "Open any show from the Programs tab and tap the download icon on an On-Demand episode to save it for offline playback."
                                },
                                fontSize = 13.sp,
                                lineHeight = 19.sp,
                                color = ios.labelSecondary,
                                textAlign = TextAlign.Center
                            )
                            if (isFilteredEmpty) {
                                Spacer(Modifier.height(12.dp))
                                Button(
                                    onClick = {
                                        performSubtleHaptic(view)
                                        selectedShowFilterId = null
                                    },
                                    shape = RoundedCornerShape(10.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = AlivePurple)
                                ) {
                                    Text(
                                        text = "Reset to All Shows",
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = Color.White
                                    )
                                }
                            }
                        }
                    }
                }
            }
        } else {
            if (allSorted.size > 1 || activeFilterShowName != null) {
                item(key = "downloads_show_filter_bar") {
                    Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                        Column(
                            modifier = Modifier
                                .widthIn(max = contentMaxWidth)
                                .fillMaxWidth(),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            if (distinctShows.size > 1 || activeFilterShowName != null) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Surface(
                                        onClick = {
                                            performSubtleHaptic(view)
                                            selectedShowFilterId = null
                                        },
                                        shape = RoundedCornerShape(50),
                                        color = if (selectedShowFilterId == null) AlivePurple else ios.cardSurface
                                    ) {
                                        Text(
                                            text = "All Shows (${allSorted.size})",
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = if (selectedShowFilterId == null) Color.White else ios.labelPrimary,
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                        )
                                    }
                                    distinctShows.forEach { showEntry ->
                                        val shId = showEntry.first
                                        val shName = showEntry.second
                                        val isSel = selectedShowFilterId == shId
                                        Surface(
                                            onClick = { selectedShowFilterId = shId },
                                            shape = RoundedCornerShape(50),
                                            color = if (isSel) AlivePurple else ios.cardSurface
                                        ) {
                                            Text(
                                                text = shName,
                                                fontSize = 12.sp,
                                                fontWeight = if (isSel) FontWeight.SemiBold else FontWeight.Medium,
                                                color = if (isSel) Color.White else ios.labelPrimary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                            )
                                        }
                                    }
                                }
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Sort:",
                                    fontSize = 11.sp,
                                    color = ios.labelSecondary
                                )
                                listOf("Newest", "Size", "Show").forEach { modeOption ->
                                    val isModeSel = sortMode == modeOption
                                    Surface(
                                        onClick = { sortMode = modeOption },
                                        shape = RoundedCornerShape(8.dp),
                                        color = if (isModeSel) AlivePurple.copy(alpha = 0.16f) else ios.cardSurface
                                    ) {
                                        Text(
                                            text = modeOption,
                                            fontSize = 11.sp,
                                            fontWeight = if (isModeSel) FontWeight.Bold else FontWeight.Medium,
                                            color = if (isModeSel) ios.accentTint else ios.labelSecondary,
                                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                                        )
                                    }
                                }
                            }
                            if (activeFilterShowName != null && sorted.isNotEmpty()) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.End
                                ) {
                                    TextButton(
                                        onClick = {
                                            performSubtleHaptic(view)
                                            sorted.forEach { onDeleteEpisode(it.clipId) }
                                            selectedShowFilterId = null
                                        }
                                    ) {
                                        Text(
                                            text = "Delete Show Downloads ($activeFilterShowName)",
                                            fontSize = 12.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = AliveMagenta
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            item(key = "downloads_section_header") {
                Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    IosSectionHeader(
                        title = activeFilterShowName?.let { "Saved Episodes • $it" } ?: "Saved Episodes",
                        modifier = Modifier.widthIn(max = contentMaxWidth)
                    )
                }
            }

            items(sorted, key = { it.clipId }) { record ->
                val isThisActive = record.clipId == activeClipId
                Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    IosGroupedCard(modifier = Modifier.widthIn(max = contentMaxWidth)) {
                        DownloadedEpisodeDetailRow(
                            record = record,
                            isActive = isThisActive,
                            isPlaying = isThisActive && isPlaying,
                            isBuffering = isThisActive && isBuffering,
                            positionMs = if (isThisActive) positionMs else 0L,
                            durationMs = if (isThisActive && durationMs > 0L) durationMs else (record.durationSeconds * 1000.0).toLong(),
                            savedResumeMs = savedClipPositionsMs[record.clipId] ?: 0L,
                            playbackSpeed = playbackSpeed,
                            sleepTimerRemainingSec = sleepTimerRemainingSec,
                            stopAtEndOfEpisode = stopAtEndOfEpisode,
                            errorText = if (isThisActive) playbackError else null,
                            onPlayToggle = { onPlayEpisode(record) },
                            onStop = onStopOnDemand,
                            onSeek = onSeekOnDemand,
                            onSkipBy = onSkipOnDemandBy,
                            onSelectSpeed = { speed -> onSelectOnDemandSpeed(speed, record.showId.ifBlank { null }) },
                            onOpenSleepTimer = onOpenSleepTimer,
                            onOpenShow = {
                                if (record.showId.isNotBlank()) {
                                    onOpenShow(record.showId)
                                }
                            },
                            onDelete = { onDeleteEpisode(record.clipId) },
                            onRequestAddBookmark = { posMs -> onRequestAddBookmark(record, posMs) },
                            onScrubbingChanged = onScrubbingChanged
                        )
                    }
                }
            }
        }
    }

    if (showConfirmClearAll) {
        AlertDialog(
            onDismissRequest = { showConfirmClearAll = false },
            containerColor = ios.cardSurface,
            title = {
                Text(
                    text = "Delete All Downloads?",
                    fontWeight = FontWeight.Bold,
                    color = ios.labelPrimary
                )
            },
            text = {
                Text(
                    text = "This will permanently remove all ${allSorted.size} downloaded podcast episodes and free ${formatStorageBytes(totalBytes)}.",
                    color = ios.labelSecondary
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showConfirmClearAll = false
                        onClearAll()
                    }
                ) {
                    Text("Delete All", color = AliveMagenta, fontWeight = FontWeight.SemiBold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showConfirmClearAll = false }) {
                    Text("Cancel", color = ios.accentTint)
                }
            }
        )
    }
}

@Composable
private fun DownloadedEpisodeDetailRow(
    record: DownloadedEpisodeRecord,
    isActive: Boolean,
    isPlaying: Boolean,
    isBuffering: Boolean,
    positionMs: Long,
    durationMs: Long,
    savedResumeMs: Long,
    playbackSpeed: Float,
    sleepTimerRemainingSec: Long?,
    stopAtEndOfEpisode: Boolean = false,
    errorText: String?,
    onPlayToggle: () -> Unit,
    onStop: () -> Unit,
    onSeek: (Long) -> Unit,
    onSkipBy: (Long) -> Unit,
    onSelectSpeed: (Float) -> Unit,
    onOpenSleepTimer: () -> Unit,
    onOpenShow: () -> Unit,
    onDelete: () -> Unit,
    onRequestAddBookmark: (Long) -> Unit = {},
    onScrubbingChanged: (Boolean) -> Unit = {}
) {
    val ios = LocalIosColors.current
    val context = LocalContext.current
    val view = LocalView.current
    var showRemainingTime by remember(record.clipId) { mutableStateOf(false) }
    val publishedLabel = remember(record.publishedUtc) { formatOmnyPublishedDate(record.publishedUtc) }
    val durationLabel = remember(record.durationSeconds) {
        if (record.durationSeconds > 0.0) formatDurationMs((record.durationSeconds * 1000.0).toLong()) else ""
    }
    val sizeLabel = remember(record.sizeBytes) { formatStorageBytes(record.sizeBytes) }
    val savedDateLabel = remember(record.downloadedAtEpochMs) {
        if (record.downloadedAtEpochMs > 0L) {
            val fmt = SimpleDateFormat("d MMM yyyy, h:mm a", Locale.ENGLISH)
            "Downloaded ${fmt.format(Date(record.downloadedAtEpochMs))}"
        } else {
            ""
        }
    }
    val resumeLabel = if (!isActive && savedResumeMs > 3_000L) {
        "Resume at ${formatDurationMs(savedResumeMs)}"
    } else {
        ""
    }
    val primaryMeta = remember(publishedLabel, durationLabel, sizeLabel) {
        listOf(publishedLabel, durationLabel, sizeLabel).filter { it.isNotBlank() }.joinToString(" • ")
    }
    val secondaryMeta = remember(savedDateLabel, resumeLabel) {
        listOf(savedDateLabel, resumeLabel).filter { it.isNotBlank() }.joinToString(" • ")
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clickable {
                performSubtleHaptic(view)
                onPlayToggle()
            }
            .padding(horizontal = 16.dp, vertical = 14.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(if (isActive) AliveMagenta else AlivePurple.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center
            ) {
                when {
                    isBuffering -> CircularProgressIndicator(
                        color = if (isActive) Color.White else AlivePurple,
                        strokeWidth = 2.2.dp,
                        modifier = Modifier.size(18.dp)
                    )
                    isPlaying -> Icon(
                        imageVector = Icons.Rounded.Pause,
                        contentDescription = "Pause episode",
                        tint = Color.White,
                        modifier = Modifier.size(22.dp)
                    )
                    else -> Icon(
                        imageVector = Icons.Rounded.PlayArrow,
                        contentDescription = "Play episode",
                        tint = if (isActive) Color.White else ios.accentTint,
                        modifier = Modifier.size(24.dp)
                    )
                }
            }

            Spacer(Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = record.title,
                    fontSize = 15.sp,
                    lineHeight = 20.sp,
                    fontWeight = if (isActive) FontWeight.Bold else FontWeight.SemiBold,
                    color = if (isActive) AliveMagenta else ios.labelPrimary,
                    softWrap = true
                )
                if (record.showName.isNotBlank()) {
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = record.showName,
                        fontSize = 13.sp,
                        lineHeight = 18.sp,
                        fontWeight = FontWeight.Medium,
                        color = ios.accentTint,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                if (primaryMeta.isNotBlank()) {
                    Spacer(Modifier.height(3.dp))
                    Text(
                        text = primaryMeta,
                        fontSize = 12.sp,
                        lineHeight = 16.sp,
                        color = ios.labelSecondary,
                        softWrap = true
                    )
                }
                if (secondaryMeta.isNotBlank()) {
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = secondaryMeta,
                        fontSize = 11.sp,
                        lineHeight = 15.sp,
                        color = ios.labelSecondary.copy(alpha = 0.85f),
                        softWrap = true
                    )
                }
            }

            if (isActive) {
                IconButton(
                    onClick = {
                        performSubtleHaptic(view)
                        onStop()
                    },
                    modifier = Modifier.size(34.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Stop,
                        contentDescription = "Stop episode",
                        tint = ios.labelSecondary,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            IconButton(
                onClick = {
                    performSubtleHaptic(view)
                    onDelete()
                },
                modifier = Modifier.size(34.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.DeleteOutline,
                    contentDescription = "Delete downloaded episode",
                    tint = ios.labelSecondary,
                    modifier = Modifier.size(20.dp)
                )
            }
        }

        if (!isActive && savedResumeMs > 3_000L && durationMs > 0L) {
            val frac = (savedResumeMs.toFloat() / durationMs.toFloat()).coerceIn(0.03f, 1f)
            Spacer(Modifier.height(8.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(3.dp)
                    .clip(RoundedCornerShape(50))
                    .background(ios.secondaryFill)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(frac)
                        .height(3.dp)
                        .clip(RoundedCornerShape(50))
                        .background(AliveOrange)
                )
            }
        }

        if (record.showId.isNotBlank()) {
            Spacer(Modifier.height(8.dp))
            HorizontalDivider(thickness = 0.5.dp, color = ios.separator.copy(alpha = 0.45f))
            Spacer(Modifier.height(6.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .clickable {
                        performSubtleHaptic(view)
                        onOpenShow()
                    }
                    .padding(vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "View Show Page",
                    fontSize = 12.sp,
                    lineHeight = 16.sp,
                    fontWeight = FontWeight.Medium,
                    color = ios.accentTint,
                    modifier = Modifier.weight(1f)
                )
                Icon(
                    imageVector = Icons.Rounded.ChevronRight,
                    contentDescription = null,
                    tint = ios.labelTertiary,
                    modifier = Modifier.size(16.dp)
                )
            }
        }

        AnimatedVisibility(
            visible = isActive,
            enter = expandVertically(animationSpec = tween(240, easing = FastOutSlowInEasing)) +
                    fadeIn(animationSpec = tween(200)),
            exit = shrinkVertically(animationSpec = tween(200, easing = FastOutSlowInEasing)) +
                    fadeOut(animationSpec = tween(150))
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Spacer(Modifier.height(8.dp))
                val safeDuration = durationMs.coerceAtLeast(1_000L)
                var isDragging by remember(record.clipId) { mutableStateOf(false) }
                var dragFraction by remember(record.clipId) { mutableFloatStateOf(0f) }
                DisposableEffect(record.clipId) {
                    onDispose {
                        if (isDragging) {
                            isDragging = false
                            onScrubbingChanged(false)
                        }
                    }
                }
                val currentFraction = if (isDragging) {
                    dragFraction
                } else {
                    (positionMs.toFloat() / safeDuration.toFloat()).coerceIn(0f, 1f)
                }

                @Suppress("DEPRECATION")
                Slider(
                    value = currentFraction,
                    onValueChange = { value ->
                        if (!isDragging) {
                            onScrubbingChanged(true)
                        }
                        isDragging = true
                        dragFraction = value
                        onSeek((value * safeDuration).toLong())
                    },
                    onValueChangeFinished = {
                        val targetMs = (dragFraction * safeDuration).toLong()
                        isDragging = false
                        onSeek(targetMs)
                        onScrubbingChanged(false)
                    },
                    colors = SliderDefaults.colors(
                        thumbColor = AliveMagenta,
                        activeTrackColor = AliveMagenta,
                        inactiveTrackColor = ios.secondaryFill
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(28.dp)
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = formatDurationMs(if (isDragging) (dragFraction * safeDuration).toLong() else positionMs),
                        fontSize = 11.sp,
                        lineHeight = 14.sp,
                        color = ios.labelSecondary,
                        maxLines = 1,
                        softWrap = false
                    )
                    val effPos = if (isDragging) (dragFraction * safeDuration).toLong() else positionMs
                    val remMs = (durationMs - effPos).coerceAtLeast(0L)
                    Text(
                        text = if (showRemainingTime) "-${formatDurationMs(remMs)} left" else formatDurationMs(durationMs),
                        fontSize = 11.sp,
                        lineHeight = 14.sp,
                        color = ios.labelSecondary,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.clickable {
                            performSubtleHaptic(view)
                            showRemainingTime = !showRemainingTime
                        }
                    )
                }

                Spacer(Modifier.height(8.dp))

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        onClick = { performSubtleHaptic(view); onSkipBy(-15_000L) },
                        shape = RoundedCornerShape(10.dp),
                        color = ios.groupedBackground
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.FastRewind,
                                contentDescription = "Back 15 seconds",
                                tint = ios.labelPrimary,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(3.dp))
                            Text(
                                text = "15s",
                                fontSize = 12.sp,
                                lineHeight = 15.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = ios.labelPrimary,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }

                    Surface(
                        onClick = { performSubtleHaptic(view); onSkipBy(30_000L) },
                        shape = RoundedCornerShape(10.dp),
                        color = ios.groupedBackground
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Forward30,
                                contentDescription = "Forward 30 seconds",
                                tint = ios.labelPrimary,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(3.dp))
                            Text(
                                text = "30s",
                                fontSize = 12.sp,
                                lineHeight = 15.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = ios.labelPrimary,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }

                    PlaybackSpeedSelectorChip(
                        playbackSpeed = playbackSpeed,
                        onSelectSpeed = onSelectSpeed
                    )

                    Surface(
                        onClick = {
                            performSubtleHaptic(view)
                            val bookmarkPos = if (isDragging) (dragFraction * safeDuration).toLong() else positionMs
                            onRequestAddBookmark(bookmarkPos)
                        },
                        shape = RoundedCornerShape(10.dp),
                        color = ios.groupedBackground
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.BookmarkAdd,
                                contentDescription = "Bookmark current position",
                                tint = ios.accentTint,
                                modifier = Modifier.size(15.dp)
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(
                                text = "Bookmark",
                                fontSize = 11.sp,
                                lineHeight = 14.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = ios.labelPrimary,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }

                    var copiedEpisode by remember(record.clipId) { mutableStateOf(false) }
                    LaunchedEffect(copiedEpisode) {
                        if (copiedEpisode) {
                            delay(1_600L.milliseconds)
                            copiedEpisode = false
                        }
                    }
                    Surface(
                        onClick = {
                            performSubtleHaptic(view)
                            val copyPos = if (isDragging) (dragFraction * safeDuration).toLong() else positionMs
                            val baseTitle = if (record.showName.isBlank() || record.title.equals(record.showName, ignoreCase = true)) {
                                record.title
                            } else {
                                "${record.title} — ${record.showName}"
                            }
                            val heading = if (publishedLabel.isNotBlank()) "$baseTitle ($publishedLabel)" else baseTitle
                            val stamp = if (copyPos > 0L) " at ${formatDurationMs(copyPos)}" else ""
                            copyTextToClipboard(context, "Episode Info", "$heading$stamp • Alive 90.5FM")
                            copiedEpisode = true
                        },
                        shape = RoundedCornerShape(10.dp),
                        color = if (copiedEpisode) AliveLime.copy(alpha = 0.16f) else ios.groupedBackground
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = if (copiedEpisode) Icons.Rounded.Check else Icons.Rounded.ContentCopy,
                                contentDescription = if (copiedEpisode) "Copied episode info" else "Copy episode info",
                                tint = if (copiedEpisode) AliveLime else ios.labelSecondary,
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(
                                text = if (copiedEpisode) "Copied" else "Copy",
                                fontSize = 11.sp,
                                lineHeight = 14.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = if (copiedEpisode) AliveLime else ios.labelPrimary,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }

                    val timerActive = (sleepTimerRemainingSec != null && sleepTimerRemainingSec > 0L) || stopAtEndOfEpisode
                    Surface(
                        onClick = onOpenSleepTimer,
                        shape = RoundedCornerShape(10.dp),
                        color = if (timerActive) AlivePurple.copy(alpha = 0.14f) else ios.groupedBackground
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Bedtime,
                                contentDescription = "Sleep Timer",
                                tint = if (timerActive) ios.accentTint else ios.labelSecondary,
                                modifier = Modifier.size(15.dp)
                            )
                            if (timerActive) {
                                Spacer(Modifier.width(4.dp))
                                Text(
                                    text = if (sleepTimerRemainingSec != null && sleepTimerRemainingSec > 0L) {
                                        formatDurationMs(sleepTimerRemainingSec * 1000L)
                                    } else {
                                        "End"
                                    },
                                    fontSize = 11.sp,
                                    lineHeight = 14.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = ios.accentTint,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }
                    }
                }

                if (!errorText.isNullOrBlank()) {
                    Spacer(Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = errorText,
                            fontSize = 12.sp,
                            lineHeight = 16.sp,
                            color = MaterialTheme.colorScheme.error,
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(Modifier.width(8.dp))
                        Surface(
                            onClick = {
                                performSubtleHaptic(view)
                                onPlayToggle()
                            },
                            shape = RoundedCornerShape(8.dp),
                            color = AlivePurple.copy(alpha = 0.14f)
                        ) {
                            Text(
                                text = "Retry",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = ios.accentTint,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}