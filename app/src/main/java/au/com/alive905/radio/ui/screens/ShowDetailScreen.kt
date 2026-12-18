package au.com.alive905.radio.ui.screens

import android.annotation.SuppressLint
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.automirrored.rounded.PlaylistAddCheck
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.FileDownload
import androidx.compose.material.icons.rounded.FastRewind
import androidx.compose.material.icons.rounded.Forward30
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.NotificationsNone
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Podcasts
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Sms
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarOutline
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.ZoomIn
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
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import au.com.alive905.radio.R
import au.com.alive905.radio.data.DownloadedEpisodeRecord
import au.com.alive905.radio.data.EpisodeDownloadProgress
import au.com.alive905.radio.data.EpisodeDownloadStatus
import au.com.alive905.radio.data.OmnyClipInfo
import au.com.alive905.radio.data.OmnyShowClipsResult
import au.com.alive905.radio.data.PresenterInfo
import au.com.alive905.radio.data.ProgramCatalogItem
import au.com.alive905.radio.data.RadioEndpoints
import au.com.alive905.radio.data.ScheduleMatcher
import au.com.alive905.radio.data.ShowCategoryGroup
import au.com.alive905.radio.data.ShowTypeResolver
import au.com.alive905.radio.ui.theme.AliveBrandColors
import au.com.alive905.radio.ui.theme.AliveCyan
import au.com.alive905.radio.ui.theme.AliveLime
import au.com.alive905.radio.ui.theme.AliveMagenta
import au.com.alive905.radio.ui.theme.AliveOrange
import au.com.alive905.radio.ui.theme.AlivePurple
import au.com.alive905.radio.ui.theme.LocalIosColors
import coil.compose.AsyncImage
import kotlinx.coroutines.launch
import java.io.File

@Composable
internal fun IosShowDetailScreen(
    program: ProgramCatalogItem,
    isOnAirNow: Boolean,
    isFavourite: Boolean,
    hasReminder: Boolean,
    isLoadingDetails: Boolean,
    omnyResult: OmnyShowClipsResult?,
    isLoadingOmny: Boolean,
    isLoadingMoreOmny: Boolean = false,
    omnyLoadError: String?,
    activeOnDemandClip: OmnyClipInfo?,
    isOnDemandPlaying: Boolean,
    isOnDemandBuffering: Boolean,
    onDemandPositionMs: Long,
    onDemandDurationMs: Long,
    onDemandPlaybackSpeed: Float,
    savedClipPositionsMs: Map<String, Long>,
    completedClipIds: Set<String> = emptySet(),
    onDemandError: String?,
    sleepTimerRemainingSec: Long?,
    stopAtEndOfEpisode: Boolean = false,
    hideCompletedEpisodes: Boolean = false,
    reverseEpisodesOrder: Boolean = false,
    onListenLive: () -> Unit,
    onToggleFavourite: () -> Unit,
    onToggleReminder: () -> Unit,
    onSelectPresenter: (PresenterInfo) -> Unit,
    onOpenFullScreenPhoto: (String) -> Unit,
    onPlayToggleClip: (OmnyClipInfo) -> Unit,
    onStopOnDemand: () -> Unit,
    onSeekOnDemand: (Long) -> Unit,
    onSkipOnDemandBy: (Long) -> Unit,
    onSelectPlaybackSpeed: (Float) -> Unit,
    onToggleHideCompletedEpisodes: (Boolean) -> Unit = {},
    onToggleReverseEpisodesOrder: () -> Unit = {},
    onOpenSleepTimer: () -> Unit,
    onRetryOmny: () -> Unit,
    onLoadMoreOmny: () -> Unit = {},
    downloadedEpisodes: Map<String, DownloadedEpisodeRecord> = emptyMap(),
    downloadProgressByClipId: Map<String, EpisodeDownloadProgress> = emptyMap(),
    onToggleDownloadClip: (OmnyClipInfo) -> Unit = {},
    onBatchDownloadClips: (List<OmnyClipInfo>) -> Unit = { clips -> clips.forEach { onToggleDownloadClip(it) } },
    queuedClipIds: Set<String> = emptySet(),
    onToggleQueueClip: (OmnyClipInfo) -> Unit = {},
    onPlayNextClip: (OmnyClipInfo) -> Unit = {},
    onClearClipPosition: (String) -> Unit = {},
    onClearShowClipPositions: (List<String>) -> Unit = {},
    onRequestAddBookmark: (OmnyClipInfo, Long) -> Unit = { _, _ -> },
    onScrubbingChanged: (Boolean) -> Unit = {}
) {
    val adaptive = LocalAdaptiveLayout.current
    val showOmnySection = isLoadingOmny ||
        omnyLoadError != null ||
        (omnyResult != null && (omnyResult.clips.isNotEmpty() || omnyResult.omnyPageUrl.isNotBlank())) ||
        !program.omnyShowUrl.isNullOrBlank()

    if (adaptive.useTwoPaneInfo) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = adaptive.screenPaddingH),
            horizontalArrangement = Arrangement.spacedBy(20.dp)
        ) {
            LazyColumn(
                modifier = Modifier
                    .weight(0.46f)
                    .fillMaxHeight(),
                contentPadding = PaddingValues(vertical = adaptive.screenPaddingV),
                verticalArrangement = Arrangement.spacedBy(adaptive.sectionGap)
            ) {
                item(key = "show_hero") {
                    ShowDetailHeroCard(
                        program = program,
                        isOnAirNow = isOnAirNow,
                        isFavourite = isFavourite,
                        hasReminder = hasReminder,
                        onListenLive = onListenLive,
                        onToggleFavourite = onToggleFavourite,
                        onToggleReminder = onToggleReminder,
                        onOpenFullScreenPhoto = onOpenFullScreenPhoto
                    )
                }
            }

            LazyColumn(
                modifier = Modifier
                    .weight(0.54f)
                    .fillMaxHeight(),
                contentPadding = PaddingValues(vertical = adaptive.screenPaddingV),
                verticalArrangement = Arrangement.spacedBy(adaptive.sectionGap)
            ) {
                item(key = "show_description") {
                    ShowDescriptionSection(
                        program = program,
                        isLoadingDetails = isLoadingDetails
                    )
                }
                item(key = "show_presenters") {
                    ShowPresentersSection(
                        presenters = program.presenters,
                        isLoadingDetails = isLoadingDetails,
                        onSelectPresenter = onSelectPresenter
                    )
                }
                if (showOmnySection) {
                    item(key = "show_on_demand") {
                        ShowOnDemandSection(
                            program = program,
                            omnyResult = omnyResult,
                            isLoadingOmny = isLoadingOmny,
                            isLoadingMoreOmny = isLoadingMoreOmny,
                            omnyLoadError = omnyLoadError,
                            activeClip = activeOnDemandClip,
                            activeClipId = activeOnDemandClip?.id,
                            queuedClipIds = queuedClipIds,
                            isClipPlaying = isOnDemandPlaying,
                            isClipBuffering = isOnDemandBuffering,
                            positionMs = onDemandPositionMs,
                            durationMs = onDemandDurationMs,
                            playbackSpeed = onDemandPlaybackSpeed,
                            savedClipPositionsMs = savedClipPositionsMs,
                            completedClipIds = completedClipIds,
                            playbackError = onDemandError,
                            sleepTimerRemainingSec = sleepTimerRemainingSec,
                            stopAtEndOfEpisode = stopAtEndOfEpisode,
                            onPlayToggleClip = onPlayToggleClip,
                            onStopOnDemand = onStopOnDemand,
                            onSeekOnDemand = onSeekOnDemand,
                            onSkipOnDemandBy = onSkipOnDemandBy,
                            onSelectPlaybackSpeed = onSelectPlaybackSpeed,
                            onOpenSleepTimer = onOpenSleepTimer,
                            onRetryOmny = onRetryOmny,
                            onLoadMoreOmny = onLoadMoreOmny,
                            downloadedEpisodes = downloadedEpisodes,
                            downloadProgressByClipId = downloadProgressByClipId,
                            onToggleDownloadClip = onToggleDownloadClip,
                            onBatchDownloadClips = onBatchDownloadClips,
                            onToggleQueueClip = onToggleQueueClip,
                            onPlayNextClip = onPlayNextClip,
                            onClearClipPosition = onClearClipPosition,
                            onClearShowClipPositions = onClearShowClipPositions,
                            onRequestAddBookmark = onRequestAddBookmark,
                            onScrubbingChanged = onScrubbingChanged,
                            reverseEpisodesOrder = reverseEpisodesOrder,
                            hideCompletedEpisodes = hideCompletedEpisodes,
                            onToggleHideCompletedEpisodes = onToggleHideCompletedEpisodes,
                            onToggleReverseEpisodesOrder = onToggleReverseEpisodesOrder
                        )
                    }
                }
            }
        }
    } else {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                horizontal = adaptive.screenPaddingH,
                vertical = adaptive.screenPaddingV
            ),
            verticalArrangement = Arrangement.spacedBy(adaptive.sectionGap)
        ) {
            item(key = "show_hero") {
                Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    ShowDetailHeroCard(
                        program = program,
                        isOnAirNow = isOnAirNow,
                        isFavourite = isFavourite,
                        hasReminder = hasReminder,
                        onListenLive = onListenLive,
                        onToggleFavourite = onToggleFavourite,
                        onToggleReminder = onToggleReminder,
                        onOpenFullScreenPhoto = onOpenFullScreenPhoto,
                        modifier = Modifier.widthIn(max = 620.dp)
                    )
                }
            }

            item(key = "show_description") {
                Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    ShowDescriptionSection(
                        program = program,
                        isLoadingDetails = isLoadingDetails,
                        modifier = Modifier.widthIn(max = 620.dp)
                    )
                }
            }

            item(key = "show_presenters") {
                Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    ShowPresentersSection(
                        presenters = program.presenters,
                        isLoadingDetails = isLoadingDetails,
                        onSelectPresenter = onSelectPresenter,
                        modifier = Modifier.widthIn(max = 620.dp)
                    )
                }
            }

            if (showOmnySection) {
                item(key = "show_on_demand") {
                    Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                        ShowOnDemandSection(
                            program = program,
                            omnyResult = omnyResult,
                            isLoadingOmny = isLoadingOmny,
                            isLoadingMoreOmny = isLoadingMoreOmny,
                            omnyLoadError = omnyLoadError,
                            activeClip = activeOnDemandClip,
                            activeClipId = activeOnDemandClip?.id,
                            queuedClipIds = queuedClipIds,
                            isClipPlaying = isOnDemandPlaying,
                            isClipBuffering = isOnDemandBuffering,
                            positionMs = onDemandPositionMs,
                            durationMs = onDemandDurationMs,
                            playbackSpeed = onDemandPlaybackSpeed,
                            savedClipPositionsMs = savedClipPositionsMs,
                            completedClipIds = completedClipIds,
                            playbackError = onDemandError,
                            sleepTimerRemainingSec = sleepTimerRemainingSec,
                            stopAtEndOfEpisode = stopAtEndOfEpisode,
                            onPlayToggleClip = onPlayToggleClip,
                            onStopOnDemand = onStopOnDemand,
                            onSeekOnDemand = onSeekOnDemand,
                            onSkipOnDemandBy = onSkipOnDemandBy,
                            onSelectPlaybackSpeed = onSelectPlaybackSpeed,
                            onOpenSleepTimer = onOpenSleepTimer,
                            onRetryOmny = onRetryOmny,
                            onLoadMoreOmny = onLoadMoreOmny,
                            downloadedEpisodes = downloadedEpisodes,
                            downloadProgressByClipId = downloadProgressByClipId,
                            onToggleDownloadClip = onToggleDownloadClip,
                            onBatchDownloadClips = onBatchDownloadClips,
                            onToggleQueueClip = onToggleQueueClip,
                            onPlayNextClip = onPlayNextClip,
                            onClearClipPosition = onClearClipPosition,
                            onClearShowClipPositions = onClearShowClipPositions,
                            onRequestAddBookmark = onRequestAddBookmark,
                            onScrubbingChanged = onScrubbingChanged,
                            reverseEpisodesOrder = reverseEpisodesOrder,
                            hideCompletedEpisodes = hideCompletedEpisodes,
                            onToggleHideCompletedEpisodes = onToggleHideCompletedEpisodes,
                            onToggleReverseEpisodesOrder = onToggleReverseEpisodesOrder,
                            modifier = Modifier.widthIn(max = 620.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ShowDescriptionSection(
    program: ProgramCatalogItem,
    isLoadingDetails: Boolean,
    modifier: Modifier = Modifier
) {
    val ios = LocalIosColors.current
    val isCulturalShow = remember(program.showType) {
        ShowTypeResolver.categoryGroup(program.showType) == ShowCategoryGroup.CULTURAL
    }
    // Load the CBF logo only once the show description has finished loading
    val descriptionReady = !isLoadingDetails
    val fallbackText = remember(program.name, program.showType, program.scheduleSlots) {
        val typePart = program.showType.takeIf { it.isNotBlank() } ?: "community radio"
        val slotPart = ScheduleMatcher.groupScheduleSlots(program.scheduleSlots)
            .joinToString(", ") { it.formattedLabel() }
            .takeIf { it.isNotBlank() }
        buildString {
            append("${program.name} is a $typePart show broadcast on Alive 90.5FM")
            if (!slotPart.isNullOrBlank()) {
                append(" ($slotPart)")
            }
            append(".")
        }
    }

    Column(modifier = modifier.fillMaxWidth()) {
        IosSectionHeader("About This Show")
        IosGroupedCard {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(18.dp)
            ) {
                if (!descriptionReady) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                            color = ios.accentTint
                        )
                        Spacer(Modifier.width(10.dp))
                        Text(
                            text = "Loading show description…",
                            fontSize = 14.sp,
                            lineHeight = 20.sp,
                            color = ios.labelSecondary
                        )
                    }
                } else {
                    if (isCulturalShow) {
                        val context = LocalContext.current
                        Image(
                            painter = painterResource(id = R.drawable.cbf_logo_stacked),
                            contentDescription = "Community Broadcasting Foundation",
                            modifier = Modifier
                                .height(62.dp)
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { openUrl(context, "https://cbf.org.au") },
                            alignment = Alignment.CenterStart,
                            contentScale = ContentScale.Fit,
                            colorFilter = ColorFilter.tint(ios.labelPrimary)
                        )
                        Spacer(Modifier.height(10.dp))
                        LinkifiedText(
                            text = "This program was made possible with support from the Community Broadcasting Foundation. Find out more at cbf.org.au.",
                            fontSize = 13.sp,
                            lineHeight = 19.sp,
                            color = ios.labelSecondary
                        )
                        Spacer(Modifier.height(14.dp))
                        HorizontalDivider(
                            thickness = 0.5.dp,
                            color = ios.separator.copy(alpha = 0.45f)
                        )
                        Spacer(Modifier.height(14.dp))
                    }

                    if (program.description.isNotBlank()) {
                        LinkifiedText(
                            text = program.description,
                            fontSize = 15.sp,
                            lineHeight = 22.sp,
                            color = ios.labelPrimary.copy(alpha = 0.88f)
                        )
                    } else {
                        Text(
                            text = fallbackText,
                            fontSize = 14.sp,
                            lineHeight = 21.sp,
                            color = ios.labelSecondary
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ShowOnDemandSection(
    program: ProgramCatalogItem,
    omnyResult: OmnyShowClipsResult?,
    isLoadingOmny: Boolean,
    isLoadingMoreOmny: Boolean = false,
    omnyLoadError: String?,
    activeClip: OmnyClipInfo?,
    activeClipId: String? = null,
    queuedClipIds: Set<String> = emptySet(),
    isClipPlaying: Boolean,
    isClipBuffering: Boolean,
    positionMs: Long,
    durationMs: Long,
    playbackSpeed: Float,
    savedClipPositionsMs: Map<String, Long>,
    completedClipIds: Set<String> = emptySet(),
    playbackError: String?,
    sleepTimerRemainingSec: Long?,
    stopAtEndOfEpisode: Boolean = false,
    onPlayToggleClip: (OmnyClipInfo) -> Unit,
    onStopOnDemand: () -> Unit,
    onSeekOnDemand: (Long) -> Unit,
    onSkipOnDemandBy: (Long) -> Unit,
    onSelectPlaybackSpeed: (Float) -> Unit,
    onOpenSleepTimer: () -> Unit,
    onRetryOmny: () -> Unit,
    onLoadMoreOmny: () -> Unit = {},
    @SuppressLint("ModifierParameter") modifier: Modifier = Modifier,
    downloadedEpisodes: Map<String, DownloadedEpisodeRecord> = emptyMap(),
    downloadProgressByClipId: Map<String, EpisodeDownloadProgress> = emptyMap(),
    onToggleDownloadClip: (OmnyClipInfo) -> Unit = {},
    onBatchDownloadClips: (List<OmnyClipInfo>) -> Unit = { clips -> clips.forEach { onToggleDownloadClip(it) } },
    onToggleQueueClip: (OmnyClipInfo) -> Unit = {},
    onPlayNextClip: (OmnyClipInfo) -> Unit = {},
    onClearClipPosition: (String) -> Unit = {},
    onClearShowClipPositions: (List<String>) -> Unit = {},
    onRequestAddBookmark: (OmnyClipInfo, Long) -> Unit = { _, _ -> },
    onScrubbingChanged: (Boolean) -> Unit = {},
    reverseEpisodesOrder: Boolean = false,
    hideCompletedEpisodes: Boolean = false,
    onToggleHideCompletedEpisodes: (Boolean) -> Unit = {},
    onToggleReverseEpisodesOrder: () -> Unit = {}
) {
    val ios = LocalIosColors.current
    var episodeFilter by remember(program.id) { mutableStateOf("All") }
    val clips = remember(omnyResult?.clips, reverseEpisodesOrder, hideCompletedEpisodes, completedClipIds, episodeFilter, savedClipPositionsMs) {
        val base = omnyResult?.clips.orEmpty()
        val completedFiltered = if (hideCompletedEpisodes) base.filterNot { it.id in completedClipIds } else base
        val stateFiltered = when (episodeFilter) {
            "Unplayed" -> completedFiltered.filter { it.id !in completedClipIds && (savedClipPositionsMs[it.id] ?: 0L) <= 3_000L }
            "In Progress" -> completedFiltered.filter { (savedClipPositionsMs[it.id] ?: 0L) > 3_000L }
            else -> completedFiltered
        }
        if (reverseEpisodesOrder) stateFiltered.reversed() else stateFiltered
    }
    val hasInProgressClip = remember(clips, savedClipPositionsMs) {
        val clipIds = clips.map { it.id }.toSet()
        savedClipPositionsMs.any { entry -> entry.value > 3_000L && entry.key in clipIds }
    }
    val omnyPageUrl = omnyResult?.omnyPageUrl?.takeIf { it.startsWith("http") }
        ?: program.omnyShowUrl?.takeIf { it.startsWith("http") }

    val hasAnyLoadedClips = !omnyResult?.clips.isNullOrEmpty()
    if (!isLoadingOmny && omnyLoadError == null && !hasAnyLoadedClips && omnyPageUrl == null) return

    val view = LocalView.current
    val upcomingClip: OmnyClipInfo? = remember(clips, activeClipId, queuedClipIds) {
        val currentIdx: Int = if (activeClipId != null) {
            clips.indexOfFirst { episode -> episode.id == activeClipId }
        } else {
            -1
        }
        if (currentIdx >= 0) clips.getOrNull(currentIdx + 1) else clips.firstOrNull()
    }
    val upcomingDateLabel: String = remember(upcomingClip) {
        upcomingClip?.let { nextEp -> formatOmnyPublishedDate(nextEp.publishedUtc) }.orEmpty()
    }
    val autoAdvanceModeText = if (queuedClipIds.isNotEmpty()) {
        val qCountLabel = if (queuedClipIds.size == 1) "1 episode" else "${queuedClipIds.size} episodes"
        "Next • My Queue ($qCountLabel)"
    } else if (upcomingClip != null) {
        val epTitle = upcomingClip.displayTitleForShow(program.name)
        val showAndDate = upcomingDateLabel.trim()
        if (showAndDate.isNotBlank()) "Next: $epTitle ($showAndDate)" else "Next: $epTitle"
    } else {
        if (upcomingDateLabel.isNotBlank()) "Next: ${program.name} ($upcomingDateLabel)" else "Next: ${program.name}"
    }
    val unplayedToDownload = remember(clips, downloadedEpisodes, downloadProgressByClipId, savedClipPositionsMs, completedClipIds) {
        clips
            .filter { clip ->
                clip.id !in downloadedEpisodes &&
                    clip.id !in completedClipIds &&
                    downloadProgressByClipId[clip.id]?.status != EpisodeDownloadStatus.DOWNLOADING &&
                    (savedClipPositionsMs[clip.id] ?: 0L) <= 3_000L
            }
    }
    val onDemandTitle = "Listen Again • On Demand"
    val showClipIds = remember(clips) { clips.map { it.id }.toSet() }
    val showDownloadedCount = remember(downloadedEpisodes, program.id, showClipIds) {
        downloadedEpisodes.values.count { record ->
            record.showId == program.id || record.clipId in showClipIds
        }
    }
    val savedStorageText = if (showDownloadedCount > 0) {
        if (showDownloadedCount == 1) "1 episode downloaded" else "$showDownloadedCount episodes downloaded"
    } else {
        ""
    }
    val largeTextHeader = LocalLargeTextAccessibility.current

    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 8.dp),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(start = 12.dp)
            ) {
                Text(
                    text = onDemandTitle.uppercase(),
                    fontSize = if (largeTextHeader) 13.sp else 12.sp,
                    lineHeight = if (largeTextHeader) 18.sp else 16.sp,
                    fontWeight = FontWeight.Medium,
                    letterSpacing = 0.6.sp,
                    color = ios.labelSecondary,
                    softWrap = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .semantics { heading() }
                )
                if (savedStorageText.isNotBlank()) {
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = savedStorageText.uppercase(),
                        fontSize = if (largeTextHeader) 12.sp else 11.sp,
                        lineHeight = if (largeTextHeader) 16.sp else 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = 0.5.sp,
                        color = ios.accentTint,
                        softWrap = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
            Text(
                text = autoAdvanceModeText,
                fontSize = if (largeTextHeader) 12.sp else 11.sp,
                lineHeight = if (largeTextHeader) 16.sp else 14.sp,
                fontWeight = FontWeight.SemiBold,
                color = if (queuedClipIds.isNotEmpty()) ios.accentTint else ios.labelSecondary,
                softWrap = true,
                textAlign = TextAlign.End,
                modifier = Modifier
                    .weight(0.85f, fill = false)
                    .padding(end = 4.dp)
            )
        }
        if (hasInProgressClip || unplayedToDownload.isNotEmpty()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(bottom = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (unplayedToDownload.isNotEmpty()) {
                    Surface(
                        onClick = {
                            performSubtleHaptic(view)
                            onBatchDownloadClips(unplayedToDownload)
                        },
                        shape = RoundedCornerShape(50),
                        color = AlivePurple.copy(alpha = 0.14f)
                    ) {
                        Text(
                            text = "Download Unplayed (${unplayedToDownload.size})",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = ios.accentTint,
                            maxLines = 1,
                            softWrap = false,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }
                if (hasInProgressClip) {
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = AliveOrange.copy(alpha = 0.16f)
                    ) {
                        Text(
                            text = "In Progress",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = AliveOrange,
                            maxLines = 1,
                            softWrap = false,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                    Surface(
                        onClick = {
                            performSubtleHaptic(view)
                            val ids = clips
                                .filter { (savedClipPositionsMs[it.id] ?: 0L) > 3_000L }
                                .map { it.id }
                            onClearShowClipPositions(ids)
                        },
                        shape = RoundedCornerShape(50),
                        color = ios.cardSurface,
                        border = BorderStroke(0.5.dp, AliveOrange.copy(alpha = 0.45f))
                    ) {
                        Text(
                            text = "Reset All",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = AliveOrange,
                            maxLines = 1,
                            softWrap = false,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }
            }
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(bottom = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            listOf("All", "Unplayed", "In Progress").forEach { filterOption ->
                val isSelectedFilter = episodeFilter == filterOption
                Surface(
                    onClick = {
                        performSubtleHaptic(view)
                        episodeFilter = filterOption
                    },
                    shape = RoundedCornerShape(50),
                    color = if (isSelectedFilter) AlivePurple else ios.cardSurface,
                    border = BorderStroke(
                        0.5.dp,
                        if (isSelectedFilter) AlivePurple else ios.separator.copy(alpha = 0.5f)
                    )
                ) {
                    Text(
                        text = filterOption,
                        fontSize = 11.sp,
                        fontWeight = if (isSelectedFilter) FontWeight.Bold else FontWeight.Medium,
                        color = if (isSelectedFilter) Color.White else ios.labelPrimary,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                    )
                }
            }
            Surface(
                onClick = {
                    performSubtleHaptic(view)
                    onToggleHideCompletedEpisodes(!hideCompletedEpisodes)
                },
                shape = RoundedCornerShape(50),
                color = if (hideCompletedEpisodes) AliveCyan.copy(alpha = 0.18f) else ios.cardSurface,
                border = BorderStroke(
                    0.5.dp,
                    if (hideCompletedEpisodes) AliveCyan else ios.separator.copy(alpha = 0.5f)
                )
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Rounded.VisibilityOff,
                        contentDescription = null,
                        tint = if (hideCompletedEpisodes) AliveCyan else ios.labelSecondary,
                        modifier = Modifier.size(13.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = "Hide Played",
                        fontSize = 11.sp,
                        fontWeight = if (hideCompletedEpisodes) FontWeight.Bold else FontWeight.Medium,
                        color = if (hideCompletedEpisodes) AliveCyan else ios.labelPrimary,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }
            Surface(
                onClick = {
                    performSubtleHaptic(view)
                    onToggleReverseEpisodesOrder()
                },
                shape = RoundedCornerShape(50),
                color = if (reverseEpisodesOrder) AlivePurple.copy(alpha = 0.14f) else ios.cardSurface,
                border = BorderStroke(
                    0.5.dp,
                    if (reverseEpisodesOrder) AlivePurple.copy(alpha = 0.6f) else ios.separator.copy(alpha = 0.5f)
                )
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Rounded.SwapVert,
                        contentDescription = null,
                        tint = if (reverseEpisodesOrder) ios.accentTint else ios.labelSecondary,
                        modifier = Modifier.size(13.dp)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = if (reverseEpisodesOrder) "Oldest First" else "Newest First",
                        fontSize = 11.sp,
                        fontWeight = if (reverseEpisodesOrder) FontWeight.Bold else FontWeight.Medium,
                        color = if (reverseEpisodesOrder) ios.accentTint else ios.labelPrimary,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }
        }
        IosGroupedCard {
            when {
                isLoadingOmny && clips.isEmpty() -> {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(18.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                            color = ios.accentTint
                        )
                        Spacer(Modifier.width(10.dp))
                        Text(
                            text = "Loading on-demand recordings…",
                            fontSize = 14.sp,
                            lineHeight = 20.sp,
                            color = ios.labelSecondary
                        )
                    }
                }
                else -> {
                    if (clips.isEmpty() && omnyLoadError != null) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = omnyLoadError,
                                fontSize = 14.sp,
                                lineHeight = 20.sp,
                                color = ios.labelSecondary,
                                modifier = Modifier.weight(1f)
                            )
                            Spacer(Modifier.width(10.dp))
                            Text(
                                text = "Retry",
                                fontSize = 14.sp,
                                lineHeight = 20.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = ios.accentTint,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable(onClick = onRetryOmny)
                                    .padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    } else if (clips.isEmpty() && omnyResult?.clips?.isNotEmpty() == true) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "No episodes match the current filter.",
                                fontSize = 13.sp,
                                lineHeight = 19.sp,
                                color = ios.labelSecondary,
                                modifier = Modifier.weight(1f)
                            )
                            Spacer(Modifier.width(10.dp))
                            Text(
                                text = "Reset",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = ios.accentTint,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable {
                                        performSubtleHaptic(view)
                                        episodeFilter = "All"
                                        if (hideCompletedEpisodes) {
                                            onToggleHideCompletedEpisodes(false)
                                        }
                                    }
                                    .padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }

                    val canLoadMore = omnyResult?.hasMore == true && !omnyResult.nextCursor.isNullOrBlank()
                    val showLoadMoreRow = canLoadMore || isLoadingMoreOmny
                    val remainingEpisodes = omnyResult?.totalCount?.let { total ->
                        (total - omnyResult.clips.size).coerceAtLeast(0)
                    }

                    clips.forEachIndexed { index, clip ->
                        val isThisClipActive = activeClip?.id == clip.id
                        val isThisPlaying = isThisClipActive && isClipPlaying
                        val isThisBuffering = isThisClipActive && isClipBuffering

                        OmnyClipRow(
                            clip = clip,
                            showName = program.name,
                            showImageUrl = program.imageUrl,
                            fallbackShareUrl = omnyPageUrl ?: program.url,
                            isActive = isThisClipActive,
                            isPlaying = isThisPlaying,
                            isBuffering = isThisBuffering,
                            positionMs = if (isThisClipActive) positionMs else 0L,
                            durationMs = if (isThisClipActive && durationMs > 0L) durationMs else (clip.durationSeconds * 1000.0).toLong(),
                            savedResumeMs = savedClipPositionsMs[clip.id] ?: 0L,
                            isCompleted = clip.id in completedClipIds,
                            playbackSpeed = playbackSpeed,
                            sleepTimerRemainingSec = sleepTimerRemainingSec,
                            stopAtEndOfEpisode = stopAtEndOfEpisode,
                            errorText = if (isThisClipActive) playbackError else null,
                            onPlayToggle = { onPlayToggleClip(clip) },
                            onStop = onStopOnDemand,
                            onSeek = onSeekOnDemand,
                            onSkipBy = onSkipOnDemandBy,
                            onSelectSpeed = onSelectPlaybackSpeed,
                            onOpenSleepTimer = onOpenSleepTimer,
                            downloadedRecord = downloadedEpisodes[clip.id],
                            downloadProgress = downloadProgressByClipId[clip.id],
                            onToggleDownload = { onToggleDownloadClip(clip) },
                            isQueued = clip.id in queuedClipIds,
                            onToggleQueue = { onToggleQueueClip(clip) },
                            onPlayNext = { onPlayNextClip(clip) },
                            onClearClipPosition = onClearClipPosition,
                            onRequestAddBookmark = { posMs -> onRequestAddBookmark(clip, posMs) },
                            presenterName = program.presenters.firstOrNull()?.name.orEmpty(),
                            showPageUrl = program.url,
                            onScrubbingChanged = onScrubbingChanged
                        )

                        if (index < clips.lastIndex || showLoadMoreRow) {
                            HorizontalDivider(
                                modifier = Modifier.padding(start = 16.dp),
                                thickness = 0.5.dp,
                                color = ios.separator.copy(alpha = 0.55f)
                            )
                        }
                    }

                    if (clips.isNotEmpty() && !omnyLoadError.isNullOrBlank()) {
                        Text(
                            text = omnyLoadError,
                            fontSize = 12.sp,
                            lineHeight = 16.sp,
                            color = MaterialTheme.colorScheme.error,
                            textAlign = TextAlign.Center,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 8.dp)
                        )
                    }

                    // Bottom "Load More" pagination button (loads next 10 or remaining episodes)
                    if (showLoadMoreRow) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable(enabled = !isLoadingMoreOmny) {
                                    performSubtleHaptic(view)
                                    onLoadMoreOmny()
                                }
                                .padding(horizontal = 16.dp, vertical = 15.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            if (isLoadingMoreOmny) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    strokeWidth = 2.dp,
                                    color = ios.accentTint
                                )
                                Spacer(Modifier.width(10.dp))
                                Text(
                                    text = "Loading more episodes…",
                                    fontSize = 14.sp,
                                    lineHeight = 19.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = ios.labelSecondary,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            } else {
                                val loadMoreLabel = if (remainingEpisodes != null && remainingEpisodes in 1..9) {
                                    "Load More ($remainingEpisodes left)"
                                } else {
                                    "Load More"
                                }
                                Icon(
                                    imageVector = Icons.Rounded.ExpandMore,
                                    contentDescription = null,
                                    tint = ios.accentTint,
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = loadMoreLabel,
                                    fontSize = 15.sp,
                                    lineHeight = 20.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = ios.accentTint,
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

@Composable
private fun OmnyClipRow(
    clip: OmnyClipInfo,
    showName: String,
    showImageUrl: String? = null,
    fallbackShareUrl: String?,
    isActive: Boolean,
    isPlaying: Boolean,
    isBuffering: Boolean,
    positionMs: Long,
    durationMs: Long,
    savedResumeMs: Long,
    isCompleted: Boolean = false,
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
    downloadedRecord: DownloadedEpisodeRecord? = null,
    downloadProgress: EpisodeDownloadProgress? = null,
    onToggleDownload: () -> Unit = {},
    isQueued: Boolean = false,
    onToggleQueue: () -> Unit = {},
    onPlayNext: () -> Unit = {},
    onClearClipPosition: (String) -> Unit = {},
    onRequestAddBookmark: (Long) -> Unit = {},
    presenterName: String = "",
    showPageUrl: String? = null,
    onScrubbingChanged: (Boolean) -> Unit = {}
) {
    val ios = LocalIosColors.current
    val context = LocalContext.current
    val view = LocalView.current
    val resolveImage = LocalImageModelResolver.current
    val onImageError = LocalImageErrorHandler.current
    var showRemainingTime by remember(clip.id) { mutableStateOf(false) }
    var isDescriptionExpanded by remember(clip.id) { mutableStateOf(false) }
    var hasDescriptionOverflow by remember(clip.id) { mutableStateOf(false) }
    val dateLabel = remember(clip.publishedUtc) { formatOmnyPublishedDate(clip.publishedUtc) }
    val durationLabel = remember(clip.durationSeconds) { formatDurationMs((clip.durationSeconds * 1000.0).toLong()) }
    val resumeLabel = if (!isActive && savedResumeMs > 3_000L) {
        "Resume at ${formatDurationMs(savedResumeMs)}"
    } else {
        ""
    }
    val downloadLabel = when {
        downloadProgress?.status == EpisodeDownloadStatus.DOWNLOADING ->
            "Downloading ${downloadProgress.progressPercent}%"
        downloadedRecord != null ->
            "Saved privately (${formatStorageBytes(downloadedRecord.sizeBytes)})"
        downloadProgress?.status == EpisodeDownloadStatus.FAILED ->
            downloadProgress.errorMessage ?: "Download failed"
        else -> ""
    }
    val baseMetaText = remember(dateLabel, durationLabel, resumeLabel) {
        listOf(dateLabel, durationLabel, resumeLabel).filter { it.isNotBlank() }.joinToString(" • ")
    }
    val isDownloadingClip = downloadProgress?.status == EpisodeDownloadStatus.DOWNLOADING
    val displayHeading = remember(clip.title, showName) {
        clip.displayTitleForShow(showName)
    }
    val meaningfulDescription = remember(clip.description, showName) {
        clip.meaningfulDescriptionForShow(showName)
    }

    val episodePhotoUrl = clip.imageUrl?.takeIf { it.startsWith("http") }
    val fallbackShowArt = remember(showImageUrl, resolveImage) { resolveImage(showImageUrl) }
    var episodePhotoFailed by remember(clip.id, episodePhotoUrl) { mutableStateOf(false) }
    var fallbackArtFailed by remember(clip.id, showImageUrl, fallbackShowArt) { mutableStateOf(false) }
    val activeThumbModel: Any? = when {
        episodePhotoUrl != null && !episodePhotoFailed -> episodePhotoUrl
        !fallbackArtFailed -> fallbackShowArt ?: showImageUrl?.takeIf { it.startsWith("http") }
        else -> null
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clickable {
                performSubtleHaptic(view)
                onPlayToggle()
            }
            .padding(horizontal = 16.dp, vertical = 13.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.Top
        ) {
            // Episode Artwork Thumbnail with Play/Pause/Buffering overlay
            Box(
                modifier = Modifier
                    .size(58.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(
                        Brush.linearGradient(
                            if (isActive) listOf(AliveMagenta.copy(alpha = 0.24f), AlivePurple.copy(alpha = 0.24f))
                            else listOf(AlivePurple.copy(alpha = 0.16f), AliveCyan.copy(alpha = 0.16f))
                        )
                    )
                    .then(
                        if (isActive) {
                            Modifier.border(1.5.dp, AliveMagenta, RoundedCornerShape(12.dp))
                        } else {
                            Modifier.border(0.5.dp, ios.separator.copy(alpha = 0.4f), RoundedCornerShape(12.dp))
                        }
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.Podcasts,
                    contentDescription = null,
                    tint = if (isActive) AliveMagenta.copy(alpha = 0.45f) else AlivePurple.copy(alpha = 0.35f),
                    modifier = Modifier.size(26.dp)
                )
                if (activeThumbModel != null) {
                    AsyncImage(
                        model = buildSafeImageRequest(context, activeThumbModel),
                        contentDescription = displayHeading,
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop,
                        onError = {
                            if (episodePhotoUrl != null && !episodePhotoFailed) {
                                episodePhotoFailed = true
                            } else {
                                fallbackArtFailed = true
                                onImageError(showImageUrl)
                            }
                        }
                    )
                }
                Box(
                    modifier = Modifier
                        .size(30.dp)
                        .clip(CircleShape)
                        .background(
                            if (isActive) AliveMagenta.copy(alpha = 0.92f)
                            else Color.Black.copy(alpha = 0.56f)
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    when {
                        isBuffering -> CircularProgressIndicator(
                            color = Color.White,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(16.dp)
                        )
                        isPlaying -> Icon(
                            imageVector = Icons.Rounded.Pause,
                            contentDescription = "Pause clip",
                            tint = Color.White,
                            modifier = Modifier.size(18.dp)
                        )
                        else -> Icon(
                            imageVector = Icons.Rounded.PlayArrow,
                            contentDescription = "Play clip",
                            tint = Color.White,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }

            Spacer(Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = displayHeading,
                    fontSize = 15.sp,
                    lineHeight = 20.sp,
                    fontWeight = if (isActive) FontWeight.Bold else FontWeight.SemiBold,
                    color = if (isActive) AliveMagenta else ios.labelPrimary,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                    softWrap = true
                )
                val episodeStateText = when {
                    isActive -> "Playing"
                    savedResumeMs > 3_000L -> "In Progress"
                    isCompleted -> "Played"
                    else -> "Unplayed"
                }
                val episodeStateColor = when {
                    isActive -> AliveMagenta
                    isCompleted -> AliveLime
                    savedResumeMs > 3_000L -> AliveOrange
                    else -> ios.labelSecondary
                }
                Spacer(Modifier.height(3.dp))
                Text(
                    text = episodeStateText,
                    fontSize = 11.sp,
                    lineHeight = 15.sp,
                    fontWeight = if (isActive || isCompleted || savedResumeMs > 3_000L) FontWeight.SemiBold else FontWeight.Normal,
                    color = episodeStateColor
                )
                if (baseMetaText.isNotBlank() || downloadLabel.isNotBlank()) {
                    if (baseMetaText.isNotBlank()) {
                        Spacer(Modifier.height(2.dp))
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = baseMetaText,
                                fontSize = 12.sp,
                                lineHeight = 16.sp,
                                color = ios.labelSecondary,
                                softWrap = true,
                                modifier = Modifier.weight(1f, fill = false)
                            )
                            if (!isActive && savedResumeMs > 3_000L) {
                                Text(
                                    text = "Reset",
                                    fontSize = 11.sp,
                                    lineHeight = 14.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = AliveOrange,
                                    maxLines = 1,
                                    softWrap = false,
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(6.dp))
                                        .clickable {
                                            performSubtleHaptic(view)
                                            onClearClipPosition(clip.id)
                                        }
                                        .padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }
                    if (downloadLabel.isNotBlank()) {
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = downloadLabel,
                            fontSize = 12.sp,
                            lineHeight = 16.sp,
                            fontWeight = if (isDownloadingClip) FontWeight.SemiBold else FontWeight.Normal,
                            color = when {
                                isDownloadingClip -> ios.accentTint
                                downloadProgress?.status == EpisodeDownloadStatus.FAILED -> MaterialTheme.colorScheme.error
                                else -> ios.labelSecondary
                            },
                            softWrap = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }
        }

        if (!meaningfulDescription.isNullOrBlank()) {
            Spacer(Modifier.height(8.dp))
            Text(
                text = meaningfulDescription,
                fontSize = 13.sp,
                lineHeight = 18.sp,
                color = ios.labelSecondary,
                maxLines = if (isDescriptionExpanded) Int.MAX_VALUE else 3,
                overflow = TextOverflow.Ellipsis,
                softWrap = true,
                onTextLayout = { layoutResult ->
                    if (!isDescriptionExpanded) {
                        hasDescriptionOverflow = layoutResult.hasVisualOverflow
                    }
                },
                modifier = Modifier.fillMaxWidth()
            )
            if (hasDescriptionOverflow || isDescriptionExpanded) {
                Spacer(Modifier.height(2.dp))
                Text(
                    text = if (isDescriptionExpanded) "Show less" else "Read more",
                    fontSize = 12.sp,
                    lineHeight = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = ios.accentTint,
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .clickable {
                            performSubtleHaptic(view)
                            isDescriptionExpanded = !isDescriptionExpanded
                        }
                        .padding(vertical = 2.dp)
                )
            }
        }

        Spacer(Modifier.height(6.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.End),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (isQueued) {
                IconButton(
                    onClick = {
                        performSubtleHaptic(view)
                        onPlayNext()
                    },
                    modifier = Modifier.size(34.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Bolt,
                        contentDescription = "Play next in queue",
                        tint = AliveOrange,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
            IconButton(
                onClick = {
                    performSubtleHaptic(view)
                    onToggleQueue()
                },
                modifier = Modifier.size(34.dp)
            ) {
                Icon(
                    imageVector = if (isQueued) Icons.AutoMirrored.Rounded.PlaylistAddCheck else Icons.AutoMirrored.Rounded.PlaylistAdd,
                    contentDescription = if (isQueued) "In My Queue (tap to remove)" else "Add to My Queue",
                    tint = if (isQueued) AlivePurple else ios.labelSecondary,
                    modifier = Modifier.size(19.dp)
                )
            }
            val isDownloaded = downloadedRecord != null
            IconButton(
                onClick = {
                    performSubtleHaptic(view)
                    onToggleDownload()
                },
                modifier = Modifier.size(34.dp)
            ) {
                when (downloadProgress?.status) {
                    EpisodeDownloadStatus.DOWNLOADING -> CircularProgressIndicator(
                        strokeWidth = 2.dp,
                        color = AlivePurple,
                        modifier = Modifier.size(16.dp)
                    )
                    else -> Icon(
                        imageVector = if (isDownloaded) Icons.Rounded.CheckCircle else Icons.Rounded.FileDownload,
                        contentDescription = if (isDownloaded) "Saved privately (tap to delete)" else "Download episode privately",
                        tint = if (isDownloaded) AliveLime else ios.labelSecondary,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
            IconButton(
                onClick = {
                    performSubtleHaptic(view)
                    val targetUrl = clip.clipUrl?.takeIf { it.startsWith("http") }
                        ?: fallbackShareUrl?.takeIf { it.startsWith("http") }
                        ?: RadioEndpoints.SHOWS_DIRECTORY_URL
                    val episodeLabel = if (dateLabel.isNotBlank()) {
                        "$displayHeading ($dateLabel)"
                    } else {
                        displayHeading
                    }
                    val presenterNote = presenterName.trim().takeIf { it.isNotBlank() }?.let { p -> " • hosted by $p" }.orEmpty()
                    val cleanShowUrl = showPageUrl?.takeIf { u -> u.startsWith("http") }
                    val sharePayload = buildString {
                        append("Listen to $episodeLabel ($showName$presenterNote) on Alive 90.5FM")
                        append("\n$targetUrl")
                        if (cleanShowUrl != null && cleanShowUrl != targetUrl) {
                            append("\nShow page: $cleanShowUrl")
                        }
                    }
                    shareText(
                        context = context,
                        text = sharePayload,
                        chooserTitle = "Share Episode"
                    )
                },
                modifier = Modifier.size(34.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Share,
                    contentDescription = "Share episode",
                    tint = ios.labelSecondary,
                    modifier = Modifier.size(18.dp)
                )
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
                        contentDescription = "Stop clip",
                        tint = ios.labelSecondary,
                        modifier = Modifier.size(20.dp)
                    )
                }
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
                var isDragging by remember(clip.id) { mutableStateOf(false) }
                var dragFraction by remember(clip.id) { mutableFloatStateOf(0f) }
                DisposableEffect(clip.id) {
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

                // Episode Controls: -15s, +30s, Playback Speed, Bookmark, Sleep Timer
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

@Composable
private fun ShowDetailHeroCard(
    program: ProgramCatalogItem,
    isOnAirNow: Boolean,
    isFavourite: Boolean,
    hasReminder: Boolean,
    onListenLive: () -> Unit,
    onToggleFavourite: () -> Unit,
    onToggleReminder: () -> Unit,
    onOpenFullScreenPhoto: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val ios = LocalIosColors.current
    val context = LocalContext.current
    val view = LocalView.current
    val resolveImage = LocalImageModelResolver.current
    val onImageError = LocalImageErrorHandler.current
    val showImageModel = remember(program.imageUrl, resolveImage) { resolveImage(program.imageUrl) }
    var heroFallbackRemote by remember(program.imageUrl, showImageModel) { mutableStateOf(false) }
    var heroLoadFailed by remember(program.imageUrl, showImageModel) { mutableStateOf(false) }
    val activeHeroModel: Any? = when {
        heroLoadFailed -> null
        heroFallbackRemote -> program.imageUrl?.takeIf { it.startsWith("http") }
        else -> showImageModel ?: program.imageUrl?.takeIf { it.startsWith("http") }
    }

    IosGroupedCard(modifier = modifier) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // Large Show Artwork Header (tappable to view fullscreen)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = if (LocalAdaptiveLayout.current.isCompactHeight) 128.dp else 180.dp, max = if (LocalAdaptiveLayout.current.isCompactHeight) 160.dp else 240.dp)
                    .background(Brush.linearGradient(listOf(AlivePurple, AliveCyan, AliveMagenta)))
                    .then(
                        if (!program.imageUrl.isNullOrBlank()) {
                            Modifier.clickable { onOpenFullScreenPhoto(program.imageUrl) }
                        } else {
                            Modifier
                        }
                    ),
                contentAlignment = Alignment.Center
            ) {
                if (activeHeroModel != null) {
                    AsyncImage(
                        model = buildSafeImageRequest(context, activeHeroModel),
                        contentDescription = program.name,
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop,
                        onError = {
                            if (!heroFallbackRemote && activeHeroModel is File && !program.imageUrl.isNullOrBlank()) {
                                onImageError(program.imageUrl)
                                heroFallbackRemote = true
                            } else {
                                heroLoadFailed = true
                                onImageError(program.imageUrl)
                            }
                        }
                    )
                } else {
                    Image(
                        painter = painterResource(id = R.drawable.alive_logo),
                        contentDescription = program.name,
                        modifier = Modifier
                            .height(100.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .background(Color.White.copy(alpha = 0.94f))
                            .padding(horizontal = 20.dp, vertical = 12.dp),
                        contentScale = ContentScale.Fit
                    )
                }

                if (isOnAirNow) {
                    Row(
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(14.dp)
                            .clip(RoundedCornerShape(50))
                            .background(AliveMagenta)
                            .padding(horizontal = 11.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        PulsingLiveDot(color = Color.White, size = 6.dp)
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = "ON AIR NOW",
                            fontSize = 10.sp,
                            lineHeight = 13.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.5.sp,
                            color = Color.White,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(20.dp)
            ) {
                Text(
                    text = program.name,
                    fontSize = 23.sp,
                    lineHeight = 30.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = (-0.4).sp,
                    color = ios.labelPrimary
                )

                if (program.showType.isNotBlank()) {
                    Spacer(Modifier.height(8.dp))
                    ShowTypeBadge(showType = program.showType)
                }

                val groupedScheduleSlots = remember(program.scheduleSlots) {
                    ScheduleMatcher.groupScheduleSlots(program.scheduleSlots)
                }
                if (groupedScheduleSlots.isNotEmpty()) {
                    Spacer(Modifier.height(14.dp))
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        groupedScheduleSlots.forEach { slot ->
                            val localEquiv = remember(slot) {
                                ScheduleMatcher.formatLocalTimeRangeEquivalent(slot)
                            }
                            Surface(
                                color = ios.groupedBackground,
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Column(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(
                                            imageVector = Icons.Rounded.Schedule,
                                            contentDescription = null,
                                            tint = AlivePurple,
                                            modifier = Modifier.size(14.dp)
                                        )
                                        Spacer(Modifier.width(5.dp))
                                        Text(
                                            text = slot.formattedLabel(),
                                            fontSize = 12.sp,
                                            lineHeight = 16.sp,
                                            fontWeight = FontWeight.Medium,
                                            color = ios.labelPrimary,
                                            softWrap = true
                                        )
                                    }
                                    if (!localEquiv.isNullOrBlank()) {
                                        Spacer(Modifier.height(2.dp))
                                        Text(
                                            text = localEquiv,
                                            fontSize = 10.sp,
                                            lineHeight = 13.sp,
                                            color = ios.labelSecondary,
                                            softWrap = true
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Favourite & On-Air Reminder action pills
                Spacer(Modifier.height(14.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Surface(
                        onClick = { performSubtleHaptic(view); onToggleFavourite() },
                        shape = RoundedCornerShape(12.dp),
                        color = if (isFavourite) AliveOrange.copy(alpha = 0.14f) else ios.groupedBackground,
                        border = BorderStroke(
                            width = 0.5.dp,
                            color = if (isFavourite) AliveOrange.copy(alpha = 0.45f) else ios.separator.copy(alpha = 0.5f)
                        ),
                        modifier = Modifier
                            .weight(1f)
                            .semantics {
                                role = Role.Switch
                                stateDescription = if (isFavourite) "Favourited" else "Not favourited"
                            }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.Center,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = if (isFavourite) Icons.Rounded.Star else Icons.Rounded.StarOutline,
                                contentDescription = null,
                                tint = if (isFavourite) AliveOrange else ios.labelPrimary,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = if (isFavourite) "Favourited" else "Favourite",
                                fontSize = 13.sp,
                                lineHeight = 18.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = if (isFavourite) AliveOrange else ios.labelPrimary,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }

                    if (program.scheduleSlots.isNotEmpty()) {
                        Surface(
                            onClick = { performSubtleHaptic(view); onToggleReminder() },
                            shape = RoundedCornerShape(12.dp),
                            color = if (hasReminder) AlivePurple.copy(alpha = 0.14f) else ios.groupedBackground,
                            border = BorderStroke(
                                width = 0.5.dp,
                                color = if (hasReminder) AlivePurple.copy(alpha = 0.45f) else ios.separator.copy(alpha = 0.5f)
                            ),
                            modifier = Modifier
                                .weight(1f)
                                .semantics {
                                    role = Role.Switch
                                    stateDescription = if (hasReminder) "Reminder on" else "Reminder off"
                                }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                horizontalArrangement = Arrangement.Center,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = if (hasReminder) Icons.Rounded.NotificationsActive else Icons.Rounded.NotificationsNone,
                                    contentDescription = null,
                                    tint = if (hasReminder) ios.accentTint else ios.labelPrimary,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = if (hasReminder) "Reminder On" else "Remind Me",
                                    fontSize = 13.sp,
                                    lineHeight = 18.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (hasReminder) ios.accentTint else ios.labelPrimary,
                                    maxLines = 1,
                                    softWrap = false
                                )
                            }
                        }
                    }

                    Surface(
                        onClick = {
                            performSubtleHaptic(view)
                            val showUrl = program.url?.takeIf { it.startsWith("http") }
                                ?: RadioEndpoints.SHOWS_DIRECTORY_URL
                            shareText(
                                context = context,
                                text = "Listen to ${program.name} on Alive 90.5FM\n$showUrl",
                                chooserTitle = "Share ${program.name}"
                            )
                        },
                        shape = RoundedCornerShape(12.dp),
                        color = ios.groupedBackground,
                        border = BorderStroke(
                            width = 0.5.dp,
                            color = ios.separator.copy(alpha = 0.5f)
                        ),
                        modifier = Modifier.semantics {
                            contentDescription = "Share ${program.name}"
                        }
                    ) {
                        Box(
                            modifier = Modifier.padding(horizontal = 13.dp, vertical = 10.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Share,
                                contentDescription = null,
                                tint = ios.labelPrimary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }

                if (isOnAirNow) {
                    Spacer(Modifier.height(12.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Button(
                            onClick = onListenLive,
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = AlivePurple),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.PlayArrow,
                                contentDescription = null,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(Modifier.width(5.dp))
                            Text(
                                text = "Listen Live",
                                fontSize = 14.sp,
                                lineHeight = 19.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                        Surface(
                            onClick = {
                                performSubtleHaptic(view)
                                openUrl(
                                    context,
                                    "sms:0405905905",
                                    smsBody = "Hi ${program.name} team, "
                                )
                            },
                            shape = RoundedCornerShape(12.dp),
                            color = AliveMagenta.copy(alpha = 0.12f),
                            border = BorderStroke(0.8.dp, AliveMagenta.copy(alpha = 0.45f))
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Sms,
                                    contentDescription = "Text Studio",
                                    tint = AliveMagenta,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(5.dp))
                                Text(
                                    text = "SMS",
                                    fontSize = 13.sp,
                                    lineHeight = 18.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = AliveMagenta,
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

@Composable
private fun ShowPresentersSection(
    presenters: List<PresenterInfo>,
    isLoadingDetails: Boolean,
    onSelectPresenter: (PresenterInfo) -> Unit,
    modifier: Modifier = Modifier
) {
    val ios = LocalIosColors.current
    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IosSectionHeader(
                title = if (presenters.size == 1) "Presenter" else "Presenters",
                modifier = Modifier.weight(1f)
            )
            if (isLoadingDetails) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(end = 12.dp, bottom = 8.dp)
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(13.dp),
                        strokeWidth = 1.8.dp,
                        color = ios.accentTint
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = "Loading photos…",
                        fontSize = 11.sp,
                        lineHeight = 14.sp,
                        color = ios.labelSecondary
                    )
                }
            }
        }

        if (presenters.isEmpty()) {
            IosGroupedCard {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(18.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(AlivePurple.copy(alpha = 0.14f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Mic,
                            contentDescription = null,
                            tint = AlivePurple,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                    Spacer(Modifier.width(14.dp))
                    Column {
                        Text(
                            text = "Alive 90.5FM Studio",
                            fontSize = 16.sp,
                            lineHeight = 22.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = ios.labelPrimary
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = "Community broadcast on Alive 90.5FM",
                            fontSize = 13.sp,
                            lineHeight = 18.sp,
                            color = ios.labelSecondary
                        )
                    }
                }
            }
        } else {
            IosGroupedCard {
                presenters.forEachIndexed { index, presenter ->
                    PresenterRowCard(
                        presenter = presenter,
                        accentColor = AliveBrandColors[index % AliveBrandColors.size],
                        onClick = { onSelectPresenter(presenter) }
                    )
                    if (index < presenters.lastIndex) {
                        HorizontalDivider(
                            modifier = Modifier.padding(start = 86.dp),
                            thickness = 0.5.dp,
                            color = ios.separator.copy(alpha = 0.55f)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PresenterRowCard(
    presenter: PresenterInfo,
    accentColor: Color,
    onClick: () -> Unit
) {
    val ios = LocalIosColors.current
    val resolveImage = LocalImageModelResolver.current
    val primaryPhotoModel = remember(presenter.photoUrl, resolveImage) {
        resolveImage(presenter.photoUrl)
    }
    val photoCount = presenter.allPhotos.size

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        PresenterAvatar(
            name = presenter.name,
            imageModel = primaryPhotoModel,
            rawUrl = presenter.photoUrl,
            accentColor = accentColor,
            size = 56.dp
        )

        Spacer(Modifier.width(14.dp))

        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = presenter.name,
                    fontSize = 16.sp,
                    lineHeight = 22.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = ios.labelPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                if (photoCount > 1) {
                    Spacer(Modifier.width(8.dp))
                    Surface(
                        color = accentColor.copy(alpha = 0.14f),
                        shape = RoundedCornerShape(50)
                    ) {
                        Text(
                            text = "$photoCount photos",
                            fontSize = 10.sp,
                            lineHeight = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = accentColor,
                            maxLines = 1,
                            softWrap = false,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                        )
                    }
                }
            }

            Spacer(Modifier.height(3.dp))

            Text(
                text = presenter.bio.ifBlank {
                    if (photoCount > 0) "Tap to view presenter photo" else "Alive 90.5FM Presenter"
                },
                fontSize = 13.sp,
                lineHeight = 18.sp,
                color = ios.labelSecondary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }

        Spacer(Modifier.width(8.dp))

        Icon(
            imageVector = Icons.Rounded.ChevronRight,
            contentDescription = "View presenter",
            tint = ios.labelTertiary,
            modifier = Modifier.size(20.dp)
        )
    }
}

@Composable
private fun PresenterAvatar(
    name: String,
    imageModel: Any?,
    rawUrl: String? = null,
    accentColor: Color,
    size: Dp
) {
    val context = LocalContext.current
    val onImageError = LocalImageErrorHandler.current
    var fallbackToRemote by remember(imageModel, rawUrl) { mutableStateOf(false) }
    var loadFailed by remember(imageModel, rawUrl) { mutableStateOf(false) }

    val activeModel: Any? = when {
        loadFailed -> null
        fallbackToRemote -> rawUrl?.takeIf { it.startsWith("http") }
        else -> imageModel ?: rawUrl?.takeIf { it.startsWith("http") }
    }

    val initials = remember(name) {
        name.trim()
            .split(Regex("\\s+"))
            .filter { it.isNotBlank() && it.first().isLetter() }
            .take(2)
            .joinToString("") { it.first().uppercase() }
            .ifBlank { "A" }
    }

    Box(
        modifier = Modifier
            .size(size)
            .clip(CircleShape)
            .background(accentColor.copy(alpha = 0.16f)),
        contentAlignment = Alignment.Center
    ) {
        // Always show initials underneath so any loading or broken image never appears as an empty circle
        Text(
            text = initials,
            fontSize = (size.value * 0.34f).sp,
            lineHeight = (size.value * 0.42f).sp,
            fontWeight = FontWeight.Bold,
            color = accentColor,
            maxLines = 1,
            softWrap = false
        )
        if (activeModel != null) {
            AsyncImage(
                model = buildSafeImageRequest(context, activeModel),
                contentDescription = name,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop,
                alignment = Alignment.TopCenter,
                onError = {
                    if (!fallbackToRemote && activeModel is File && !rawUrl.isNullOrBlank()) {
                        onImageError(rawUrl)
                        fallbackToRemote = true
                    } else {
                        loadFailed = true
                        onImageError(rawUrl)
                    }
                }
            )
        }
    }
}

// =====================================
// PRESENTER DETAIL & PHOTO GALLERY SCREEN
// Shown when a Presenter Card is pressed
// =====================================
@Composable
internal fun IosPresenterDetailScreen(
    presenter: PresenterInfo,
    allPrograms: List<ProgramCatalogItem>,
    onSelectShow: (String) -> Unit,
    onOpenFullScreenPhoto: (String) -> Unit
) {
    val adaptive = LocalAdaptiveLayout.current
    val hostedShows = remember(presenter.name, allPrograms) {
        val norm = ScheduleMatcher.normalizeTitle(presenter.name)
        allPrograms.filter { prog ->
            prog.presenters.any { ScheduleMatcher.normalizeTitle(it.name) == norm }
        }
    }

    if (adaptive.useTwoPaneInfo) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = adaptive.screenPaddingH),
            horizontalArrangement = Arrangement.spacedBy(20.dp)
        ) {
            LazyColumn(
                modifier = Modifier
                    .weight(0.48f)
                    .fillMaxHeight(),
                contentPadding = PaddingValues(vertical = adaptive.screenPaddingV),
                verticalArrangement = Arrangement.spacedBy(adaptive.sectionGap)
            ) {
                item(key = "presenter_photos") {
                    PresenterPhotoGalleryCard(
                        presenter = presenter,
                        onOpenFullScreenPhoto = onOpenFullScreenPhoto
                    )
                }
            }

            LazyColumn(
                modifier = Modifier
                    .weight(0.52f)
                    .fillMaxHeight(),
                contentPadding = PaddingValues(vertical = adaptive.screenPaddingV),
                verticalArrangement = Arrangement.spacedBy(adaptive.sectionGap)
            ) {
                item(key = "presenter_bio") {
                    PresenterBioAndShowsSection(
                        presenter = presenter,
                        hostedShows = hostedShows,
                        onSelectShow = onSelectShow
                    )
                }
            }
        }
    } else {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                horizontal = adaptive.screenPaddingH,
                vertical = adaptive.screenPaddingV
            ),
            verticalArrangement = Arrangement.spacedBy(adaptive.sectionGap)
        ) {
            item(key = "presenter_photos") {
                Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    PresenterPhotoGalleryCard(
                        presenter = presenter,
                        onOpenFullScreenPhoto = onOpenFullScreenPhoto,
                        modifier = Modifier.widthIn(max = 560.dp)
                    )
                }
            }

            item(key = "presenter_bio") {
                Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    PresenterBioAndShowsSection(
                        presenter = presenter,
                        hostedShows = hostedShows,
                        onSelectShow = onSelectShow,
                        modifier = Modifier.widthIn(max = 560.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun PresenterPhotoGalleryCard(
    presenter: PresenterInfo,
    onOpenFullScreenPhoto: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val ios = LocalIosColors.current
    val context = LocalContext.current
    val resolveImage = LocalImageModelResolver.current
    val photos = presenter.allPhotos
    val scope = rememberCoroutineScope()

    IosGroupedCard(modifier = modifier) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            if (photos.isEmpty()) {
                PresenterAvatar(
                    name = presenter.name,
                    imageModel = null,
                    accentColor = AlivePurple,
                    size = 128.dp
                )
                Spacer(Modifier.height(14.dp))
                Text(
                    text = presenter.name,
                    fontSize = 22.sp,
                    lineHeight = 28.sp,
                    fontWeight = FontWeight.Bold,
                    color = ios.labelPrimary,
                    textAlign = TextAlign.Center
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "No presenter photo listed on alive905.com.au",
                    fontSize = 13.sp,
                    lineHeight = 18.sp,
                    color = ios.labelSecondary,
                    textAlign = TextAlign.Center
                )
            } else {
                val pagerState = rememberPagerState(pageCount = { photos.size })

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(1f)
                        .clip(RoundedCornerShape(18.dp))
                        .background(ios.groupedBackground)
                ) {
                    HorizontalPager(
                        state = pagerState,
                        modifier = Modifier.fillMaxSize()
                    ) { page ->
                        val photoUrl = photos[page]
                        val imageModel = remember(photoUrl, resolveImage) { resolveImage(photoUrl) }
                        val onImageError = LocalImageErrorHandler.current
                        var retryRemote by remember(photoUrl, imageModel) { mutableStateOf(false) }
                        var pageLoadFailed by remember(photoUrl, imageModel) { mutableStateOf(false) }
                        val activePageModel: Any = if (retryRemote) photoUrl else (imageModel ?: photoUrl)
                        if (pageLoadFailed) {
                            Box(
                                modifier = Modifier.fillMaxSize(),
                                contentAlignment = Alignment.Center
                            ) {
                                PresenterAvatar(
                                    name = presenter.name,
                                    imageModel = null,
                                    accentColor = AlivePurple,
                                    size = 116.dp
                                )
                            }
                        } else {
                            AsyncImage(
                                model = buildSafeImageRequest(context, activePageModel),
                                contentDescription = "${presenter.name} photo ${page + 1}",
                                modifier = Modifier
                                    .fillMaxSize()
                                    .clickable { onOpenFullScreenPhoto(photoUrl) },
                                contentScale = ContentScale.Crop,
                                alignment = Alignment.TopCenter,
                                onError = {
                                    if (!retryRemote && activePageModel is File) {
                                        onImageError(photoUrl)
                                        retryRemote = true
                                    } else {
                                        pageLoadFailed = true
                                        onImageError(photoUrl)
                                    }
                                }
                            )
                        }
                    }

                    // Tap to zoom hint / page counter overlay
                    Row(
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(12.dp)
                            .clip(RoundedCornerShape(50))
                            .background(Color.Black.copy(alpha = 0.62f))
                            .padding(horizontal = 10.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ZoomIn,
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = if (photos.size > 1) {
                                "${pagerState.currentPage + 1} / ${photos.size}"
                            } else {
                                "Tap to enlarge"
                            },
                            fontSize = 11.sp,
                            lineHeight = 14.sp,
                            fontWeight = FontWeight.Medium,
                            color = Color.White,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }

                if (photos.size > 1) {
                    Spacer(Modifier.height(12.dp))
                    // Clickable Thumbnail Strip
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(photos.indices.toList(), key = { it }) { idx ->
                            val isSelected = idx == pagerState.currentPage
                            val thumbUrl = photos[idx]
                            val thumbModel = remember(thumbUrl, resolveImage) { resolveImage(thumbUrl) }
                            val onThumbError = LocalImageErrorHandler.current
                            var thumbRetryRemote by remember(thumbUrl, thumbModel) { mutableStateOf(false) }
                            val activeThumbModel: Any = if (thumbRetryRemote) thumbUrl else (thumbModel ?: thumbUrl)
                            AsyncImage(
                                model = buildSafeImageRequest(context, activeThumbModel),
                                contentDescription = "Photo ${idx + 1}",
                                modifier = Modifier
                                    .size(54.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .border(
                                        width = if (isSelected) 2.dp else 0.5.dp,
                                        color = if (isSelected) AliveMagenta else ios.separator,
                                        shape = RoundedCornerShape(10.dp)
                                    )
                                    .clickable {
                                        scope.launch { pagerState.animateScrollToPage(idx) }
                                    },
                                contentScale = ContentScale.Crop,
                                onError = {
                                    if (!thumbRetryRemote && activeThumbModel is File) {
                                        onThumbError(thumbUrl)
                                        thumbRetryRemote = true
                                    } else {
                                        onThumbError(thumbUrl)
                                    }
                                }
                            )
                        }
                    }
                }

                Spacer(Modifier.height(14.dp))

                Text(
                    text = presenter.name,
                    fontSize = 22.sp,
                    lineHeight = 28.sp,
                    fontWeight = FontWeight.Bold,
                    color = ios.labelPrimary,
                    textAlign = TextAlign.Center
                )
            }
        }
    }
}

@Composable
private fun PresenterBioAndShowsSection(
    presenter: PresenterInfo,
    hostedShows: List<ProgramCatalogItem>,
    onSelectShow: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val ios = LocalIosColors.current
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(20.dp)
    ) {
        if (presenter.bio.isNotBlank()) {
            Column {
                IosSectionHeader("About ${presenter.name}")
                IosGroupedCard {
                    LinkifiedText(
                        text = presenter.bio,
                        fontSize = 14.sp,
                        lineHeight = 21.sp,
                        color = ios.labelSecondary,
                        modifier = Modifier.padding(18.dp)
                    )
                }
            }
        }

        if (hostedShows.isNotEmpty()) {
            Column {
                IosSectionHeader("Shows on Alive 90.5FM")
                IosGroupedCard {
                    hostedShows.forEachIndexed { index, show ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onSelectShow(show.id) }
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = show.name,
                                    fontSize = 16.sp,
                                    lineHeight = 22.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = ios.labelPrimary,
                                    softWrap = true
                                )
                                if (show.showType.isNotBlank()) {
                                    Spacer(Modifier.height(4.dp))
                                    ShowTypeBadge(showType = show.showType, compact = true)
                                }
                            }
                            Spacer(Modifier.width(8.dp))
                            Icon(
                                imageVector = Icons.Rounded.ChevronRight,
                                contentDescription = null,
                                tint = ios.labelTertiary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                        if (index < hostedShows.lastIndex) {
                            HorizontalDivider(
                                modifier = Modifier.padding(start = 16.dp),
                                thickness = 0.5.dp,
                                color = ios.separator.copy(alpha = 0.55f)
                            )
                        }
                    }
                }
            }
        }
    }
}

