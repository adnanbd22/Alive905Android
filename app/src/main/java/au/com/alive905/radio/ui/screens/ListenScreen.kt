package au.com.alive905.radio.ui.screens

import android.annotation.SuppressLint
import android.os.Build
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Launch
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Radio
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.ContentScale
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import au.com.alive905.radio.R
import au.com.alive905.radio.data.BroadcastMode
import au.com.alive905.radio.data.PresenterInfo
import au.com.alive905.radio.data.ProgramCatalogItem
import au.com.alive905.radio.data.ProgramInfo
import au.com.alive905.radio.data.RadioEndpoints
import au.com.alive905.radio.data.SavedSongEntry
import au.com.alive905.radio.data.ScheduleMatcher
import au.com.alive905.radio.data.TrackInfo
import au.com.alive905.radio.ui.RadioUiState
import au.com.alive905.radio.ui.theme.AliveBrandColors
import au.com.alive905.radio.ui.theme.AliveCyan
import au.com.alive905.radio.ui.theme.AliveLime
import au.com.alive905.radio.ui.theme.AliveMagenta
import au.com.alive905.radio.ui.theme.AliveOrange
import au.com.alive905.radio.ui.theme.AlivePurple
import au.com.alive905.radio.ui.theme.LocalIosColors
import coil.compose.AsyncImage
import kotlinx.coroutines.delay
import kotlin.math.hypot
import kotlin.time.Duration.Companion.milliseconds
import java.io.File

@Composable
internal fun IosStreamingTab(
    uiState: RadioUiState,
    onTogglePlay: () -> Unit,
    onOpenSleepTimer: () -> Unit,
    onOpenProgramInfo: (ProgramInfo?) -> Unit,
    onTrackArtworkLoadFailed: (TrackInfo) -> Unit = {},
    onToggleSaveSong: (TrackInfo, String) -> Unit = { _, _ -> },
    onOpenInMusicApp: (String, String) -> Unit = { _, _ -> },
    onOpenSavedSongs: () -> Unit = {},
    onRetryStream: () -> Unit = {},
    onJumpToLiveEdge: () -> Unit = {}
) {
    val adaptive = LocalAdaptiveLayout.current

    // Smooth scale + fade transition between the clean Alive 90.5FM logo screen and the active Live Player
    AnimatedContent(
        targetState = uiState.isSessionActive,
        transitionSpec = {
            (fadeIn(animationSpec = tween(260, easing = FastOutSlowInEasing)) +
                    scaleIn(initialScale = 0.96f, animationSpec = tween(260, easing = FastOutSlowInEasing))) togetherWith
                    (fadeOut(animationSpec = tween(180, easing = FastOutSlowInEasing)) +
                            scaleOut(targetScale = 0.97f, animationSpec = tween(180, easing = FastOutSlowInEasing)))
        },
        label = "streamSessionTransition"
    ) { activeSession ->
        if (!activeSession) {
            IdleLogoStreamingLayout(
                uiState = uiState,
                onTogglePlay = onTogglePlay,
                onRetryStream = onRetryStream,
                onJumpToLiveEdge = onJumpToLiveEdge
            )
        } else if (adaptive.useTwoPanePlayer) {
            TwoPaneStreamingLayout(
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
        } else {
            SingleColumnStreamingLayout(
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
        }
    }
}

/**
 * Clean idle view shown before Play is pressed (and briefly while live show info syncs in background
 * before audio starts): displays only the full Alive 90.5FM logo and the Play button.
 */
@SuppressLint("UnusedBoxWithConstraintsScope")
@Composable
private fun IdleLogoStreamingLayout(
    uiState: RadioUiState,
    onTogglePlay: () -> Unit,
    onRetryStream: () -> Unit = {},
    onJumpToLiveEdge: () -> Unit = {}
) {
    val adaptive = LocalAdaptiveLayout.current
    val ios = LocalIosColors.current

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .padding(
                horizontal = adaptive.screenPaddingH,
                vertical = adaptive.screenPaddingV
            ),
        contentAlignment = Alignment.Center
    ) {
        val isPhoneLandscape = adaptive.isCompactHeight && adaptive.isLandscape

        if (isPhoneLandscape) {
            val logoHeight = minOf(this.maxHeight * 0.56f, 136.dp).coerceAtLeast(82.dp)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 580.dp),
                horizontalArrangement = Arrangement.spacedBy(32.dp, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = RoundedCornerShape(24.dp),
                    color = Color.White,
                    shadowElevation = 10.dp,
                    border = BorderStroke(0.5.dp, ios.separator.copy(alpha = 0.4f)),
                    modifier = Modifier
                        .height(logoHeight)
                        .aspectRatio(1.42f)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 18.dp, vertical = 14.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.alive_logo),
                            contentDescription = "Alive 90.5FM",
                            modifier = Modifier.fillMaxSize(),
                            contentScale = ContentScale.Fit
                        )
                    }
                }

                PlayerPlayStopButton(
                    uiState = uiState,
                    buttonSize = 64.dp,
                    onTogglePlay = onTogglePlay,
                    onRetryStream = onRetryStream,
                    onJumpToLiveEdge = onJumpToLiveEdge
                )
            }
        } else {
            val logoCardWidth = minOf(this.maxWidth * 0.78f, 300.dp).coerceAtLeast(210.dp)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Surface(
                    shape = RoundedCornerShape(28.dp),
                    color = Color.White,
                    shadowElevation = 12.dp,
                    border = BorderStroke(0.5.dp, ios.separator.copy(alpha = 0.4f)),
                    modifier = Modifier
                        .width(logoCardWidth)
                        .aspectRatio(1.42f)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 22.dp, vertical = 18.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.alive_logo),
                            contentDescription = "Alive 90.5FM",
                            modifier = Modifier.fillMaxSize(),
                            contentScale = ContentScale.Fit
                        )
                    }
                }

                Spacer(Modifier.height(34.dp))

                PlayerPlayStopButton(
                    uiState = uiState,
                    buttonSize = 78.dp,
                    onTogglePlay = onTogglePlay,
                    onRetryStream = onRetryStream,
                    onJumpToLiveEdge = onJumpToLiveEdge
                )
            }
        }
    }
}

@Composable
private fun SingleColumnStreamingLayout(
    uiState: RadioUiState,
    onTogglePlay: () -> Unit,
    onOpenSleepTimer: () -> Unit,
    onOpenProgramInfo: (ProgramInfo?) -> Unit,
    onTrackArtworkLoadFailed: (TrackInfo) -> Unit,
    onToggleSaveSong: (TrackInfo, String) -> Unit,
    onOpenInMusicApp: (String, String) -> Unit,
    onOpenSavedSongs: () -> Unit,
    onRetryStream: () -> Unit = {},
    onJumpToLiveEdge: () -> Unit = {}
) {
    val adaptive = LocalAdaptiveLayout.current
    val now = uiState.stationNow
    val currentShow = now?.currentProgram
    val nextShow = now?.nextProgram
    val recentTracks = now?.recentTracks.orEmpty()

    val activeSong = uiState.activeSong.takeIf { uiState.broadcastMode == BroadcastMode.SONG_PLAYING }
    val isSongPlaying = activeSong != null
    val artworkUrl = if (isSongPlaying) activeSong.artworkUrl else currentShow?.imageUrl

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = adaptive.screenPaddingH,
            top = adaptive.screenPaddingV,
            end = adaptive.screenPaddingH,
            bottom = 28.dp
        ),
        verticalArrangement = Arrangement.spacedBy(adaptive.sectionGap)
    ) {
        item(key = "player_hero") {
            Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 520.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    if (currentShow != null) {
                        OnAirStatusPill(
                            showName = currentShow.name,
                            isSongPlaying = isSongPlaying,
                            onClick = { onOpenProgramInfo(currentShow) }
                        )
                        if (currentShow.showType.isNotBlank()) {
                            Spacer(Modifier.height(8.dp))
                            ShowTypeBadge(showType = currentShow.showType)
                        }
                        Spacer(Modifier.height(18.dp))
                    }

                    val artKey = remember(activeSong?.token, activeSong?.title, activeSong?.artist, artworkUrl) {
                        "${activeSong?.token.orEmpty()}|${activeSong?.title.orEmpty()}|${activeSong?.artist.orEmpty()}|${artworkUrl.orEmpty()}"
                    }
                    PlayerArtworkCard(
                        artworkUrl = artworkUrl,
                        artworkKey = artKey,
                        isSongPlaying = isSongPlaying,
                        showGlow = isSongPlaying || currentShow != null,
                        isGlowAnimating = uiState.isPlaying || uiState.isBuffering || uiState.isStartingPlayback || uiState.isReconnecting,
                        isVinylSpinning = uiState.isPlaying,
                        onRemoteLoadFailed = {
                            if (activeSong != null && !activeSong.artworkUrl.isNullOrBlank()) {
                                onTrackArtworkLoadFailed(activeSong)
                            }
                        },
                        contentDescription = if (isSongPlaying) {
                            "Album artwork for ${activeSong.title}"
                        } else {
                            "Show artwork for ${currentShow?.name ?: "Alive 90.5FM"}"
                        },
                        modifier = Modifier
                            .fillMaxWidth(0.60f)
                            .widthIn(min = 168.dp, max = 228.dp)
                            .aspectRatio(1f)
                    )

                    Spacer(Modifier.height(24.dp))

                    PlayerTrackMetadataBlock(
                        uiState = uiState,
                        centered = true,
                        onToggleSaveSong = onToggleSaveSong,
                        onOpenInMusicApp = onOpenInMusicApp,
                        onOpenSavedSongs = onOpenSavedSongs
                    )

                    Spacer(Modifier.height(26.dp))

                    PlayerPlayStopButton(
                        uiState = uiState,
                        buttonSize = 74.dp,
                        onTogglePlay = onTogglePlay,
                        onOpenSleepTimer = onOpenSleepTimer,
                        onRetryStream = onRetryStream,
                        onJumpToLiveEdge = onJumpToLiveEdge
                    )
                }
            }
        }

        if (nextShow != null) {
            item(key = "up_next") {
                Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    UpNextCard(
                        nextShow = nextShow,
                        programsCatalog = uiState.programsCatalog,
                        onClick = { onOpenProgramInfo(nextShow) },
                        modifier = Modifier.widthIn(max = 600.dp)
                    )
                }
            }
        }

        if (recentTracks.isNotEmpty()) {
            item(key = "recently_played") {
                Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    RecentlyPlayedSection(
                        recentTracks = recentTracks,
                        savedSongIds = uiState.savedSongs.map { it.id }.toSet(),
                        recentlySavedSongIds = uiState.recentlySavedSongIds,
                        currentShowName = currentShow?.name.orEmpty(),
                        onTrackArtworkLoadFailed = onTrackArtworkLoadFailed,
                        onToggleSaveSong = onToggleSaveSong,
                        onOpenInMusicApp = onOpenInMusicApp,
                        modifier = Modifier.widthIn(max = 600.dp)
                    )
                }
            }
        }
    }
}

/**
 * Dynamic Two-Pane Player for Landscape Phones, Foldables, and Tablets:
 * - On compact-height landscape phones: Left pane shows fitted Artwork + Play/Stop button (always visible
 *   without scrolling); Right pane shows ON AIR pill, Song Metadata, Progress Bar, Up Next, and Recently Played.
 * - On tall tablets/expanded windows: Left pane shows full Hero Player (Pill, Artwork, Metadata, Progress, Play/Stop);
 *   Right pane shows Up Next + Recently Played.
 */
@SuppressLint("UnusedBoxWithConstraintsScope")
@Composable
private fun TwoPaneStreamingLayout(
    uiState: RadioUiState,
    onTogglePlay: () -> Unit,
    onOpenSleepTimer: () -> Unit,
    onOpenProgramInfo: (ProgramInfo?) -> Unit,
    onTrackArtworkLoadFailed: (TrackInfo) -> Unit,
    onToggleSaveSong: (TrackInfo, String) -> Unit,
    onOpenInMusicApp: (String, String) -> Unit,
    onOpenSavedSongs: () -> Unit,
    onRetryStream: () -> Unit = {},
    onJumpToLiveEdge: () -> Unit = {}
) {
    val adaptive = LocalAdaptiveLayout.current
    val ios = LocalIosColors.current
    val now = uiState.stationNow
    val currentShow = now?.currentProgram
    val nextShow = now?.nextProgram
    val recentTracks = now?.recentTracks.orEmpty()

    val activeSong = uiState.activeSong.takeIf { uiState.broadcastMode == BroadcastMode.SONG_PLAYING }
    val isSongPlaying = activeSong != null
    val artworkUrl = if (isSongPlaying) activeSong.artworkUrl else currentShow?.imageUrl

    val isPhoneLandscape = adaptive.isCompactHeight

    Row(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = adaptive.screenPaddingH),
        horizontalArrangement = Arrangement.spacedBy(20.dp)
    ) {
        // LEFT PANE: Live Player Controls & Artwork
        BoxWithConstraints(
            modifier = Modifier
                .weight(if (isPhoneLandscape) 0.42f else 0.46f)
                .fillMaxHeight()
        ) {
            val paneWidth = this.maxWidth
            val availableHeight = this.maxHeight
            val artworkSize = if (isPhoneLandscape) {
                minOf(paneWidth * 0.68f, availableHeight * 0.44f, 148.dp).coerceAtLeast(84.dp)
            } else {
                minOf(paneWidth * 0.72f, availableHeight * 0.36f, 250.dp).coerceAtLeast(160.dp)
            }

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(vertical = adaptive.screenPaddingV),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                if (!isPhoneLandscape && currentShow != null) {
                    OnAirStatusPill(
                        showName = currentShow.name,
                        isSongPlaying = isSongPlaying,
                        onClick = { onOpenProgramInfo(currentShow) }
                    )
                    if (currentShow.showType.isNotBlank()) {
                        Spacer(Modifier.height(8.dp))
                        ShowTypeBadge(showType = currentShow.showType)
                    }
                    Spacer(Modifier.height(16.dp))
                }

                val artKey = remember(activeSong?.token, activeSong?.title, activeSong?.artist, artworkUrl) {
                    "${activeSong?.token.orEmpty()}|${activeSong?.title.orEmpty()}|${activeSong?.artist.orEmpty()}|${artworkUrl.orEmpty()}"
                }
                PlayerArtworkCard(
                    artworkUrl = artworkUrl,
                    artworkKey = artKey,
                    isSongPlaying = isSongPlaying,
                    showGlow = isSongPlaying || currentShow != null,
                    isGlowAnimating = uiState.isPlaying || uiState.isBuffering || uiState.isStartingPlayback || uiState.isReconnecting,
                    isVinylSpinning = uiState.isPlaying,
                    onRemoteLoadFailed = {
                        if (activeSong != null && !activeSong.artworkUrl.isNullOrBlank()) {
                            onTrackArtworkLoadFailed(activeSong)
                        }
                    },
                    contentDescription = if (isSongPlaying) {
                        "Album artwork for ${activeSong.title}"
                    } else {
                        "Show artwork for ${currentShow?.name ?: "Alive 90.5FM"}"
                    },
                    modifier = Modifier.size(artworkSize)
                )

                if (!isPhoneLandscape) {
                    Spacer(Modifier.height(20.dp))
                    PlayerTrackMetadataBlock(
                        uiState = uiState,
                        centered = true,
                        onToggleSaveSong = onToggleSaveSong,
                        onOpenInMusicApp = onOpenInMusicApp,
                        onOpenSavedSongs = onOpenSavedSongs
                    )
                    Spacer(Modifier.height(22.dp))
                } else {
                    Spacer(Modifier.height(14.dp))
                }

                PlayerPlayStopButton(
                    uiState = uiState,
                    buttonSize = if (isPhoneLandscape) 54.dp else 74.dp,
                    onTogglePlay = onTogglePlay,
                    onOpenSleepTimer = onOpenSleepTimer,
                    onRetryStream = onRetryStream,
                    onJumpToLiveEdge = onJumpToLiveEdge
                )
            }
        }

        VerticalDivider(
            modifier = Modifier
                .fillMaxHeight()
                .padding(vertical = 16.dp),
            thickness = 0.5.dp,
            color = ios.separator.copy(alpha = 0.45f)
        )

        // RIGHT PANE: Scrollable Metadata (on phone landscape) + Up Next + Recently Played
        LazyColumn(
            modifier = Modifier
                .weight(if (isPhoneLandscape) 0.58f else 0.54f)
                .fillMaxHeight(),
            contentPadding = PaddingValues(top = adaptive.screenPaddingV, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(adaptive.sectionGap)
        ) {
            if (isPhoneLandscape) {
                item(key = "landscape_metadata_card") {
                    IosGroupedCard {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(
                                    horizontal = adaptive.cardPaddingH,
                                    vertical = adaptive.cardPaddingV
                                )
                        ) {
                            if (currentShow != null) {
                                OnAirStatusPill(
                                    showName = currentShow.name,
                                    isSongPlaying = isSongPlaying,
                                    onClick = { onOpenProgramInfo(currentShow) }
                                )
                                if (currentShow.showType.isNotBlank()) {
                                    Spacer(Modifier.height(8.dp))
                                    ShowTypeBadge(showType = currentShow.showType, compact = true)
                                }
                                Spacer(Modifier.height(12.dp))
                            }
                            PlayerTrackMetadataBlock(
                                uiState = uiState,
                                centered = false,
                                onToggleSaveSong = onToggleSaveSong,
                                onOpenInMusicApp = onOpenInMusicApp,
                                onOpenSavedSongs = onOpenSavedSongs
                            )

                        }
                    }
                }
            }

            if (nextShow != null) {
                item(key = "up_next") {
                    UpNextCard(
                        nextShow = nextShow,
                        programsCatalog = uiState.programsCatalog,
                        onClick = { onOpenProgramInfo(nextShow) }
                    )
                }
            }

            if (recentTracks.isNotEmpty()) {
                item(key = "recently_played") {
                    RecentlyPlayedSection(
                        recentTracks = recentTracks,
                        savedSongIds = uiState.savedSongs.map { it.id }.toSet(),
                        recentlySavedSongIds = uiState.recentlySavedSongIds,
                        currentShowName = currentShow?.name.orEmpty(),
                        onTrackArtworkLoadFailed = onTrackArtworkLoadFailed,
                        onToggleSaveSong = onToggleSaveSong,
                        onOpenInMusicApp = onOpenInMusicApp
                    )
                }
            } else if (!isPhoneLandscape && nextShow == null) {
                item(key = "empty_right_placeholder") {
                    IosGroupedCard {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Radio,
                                contentDescription = null,
                                tint = AlivePurple,
                                modifier = Modifier.size(32.dp)
                            )
                            Spacer(Modifier.height(10.dp))
                            Text(
                                text = "Alive 90.5FM Live",
                                fontSize = 16.sp,
                                lineHeight = 22.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = ios.labelPrimary
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = "Recently played tracks and upcoming shows will appear here automatically.",
                                fontSize = 13.sp,
                                lineHeight = 19.sp,
                                color = ios.labelSecondary,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun OnAirStatusPill(
    showName: String,
    isSongPlaying: Boolean,
    onClick: () -> Unit = {}
) {
    val ios = LocalIosColors.current
    val pillAccent = if (isSongPlaying) AliveMagenta else AliveCyan
    Surface(
        onClick = onClick,
        color = ios.cardSurface,
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(
            width = if (isSongPlaying) 0.5.dp else 1.dp,
            color = if (isSongPlaying) ios.separator.copy(alpha = 0.6f)
            else AliveCyan.copy(alpha = 0.65f)
        ),
        modifier = Modifier.widthIn(max = 360.dp)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            PulsingLiveDot(color = pillAccent, size = 7.dp)
            Spacer(Modifier.width(7.dp))
            Text(
                text = buildAnnotatedString {
                    withStyle(
                        SpanStyle(
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.5.sp,
                            color = pillAccent
                        )
                    ) {
                        append(if (isSongPlaying) "ON AIR" else "IN STUDIO")
                    }
                    withStyle(
                        SpanStyle(
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = ios.labelPrimary
                        )
                    ) {
                        append(" • $showName")
                    }
                },
                fontSize = 12.sp,
                lineHeight = 17.sp,
                softWrap = true,
                modifier = Modifier.weight(1f, fill = false)
            )
        }
    }
}


@Composable
private fun AliveHeroGlowBackdrop(
    isSongPlaying: Boolean,
    isAnimating: Boolean = true,
    @SuppressLint("ModifierParameter") modifier: Modifier = Modifier
) {
    val ios = LocalIosColors.current
    val isDarkSurface = ios.groupedBackground.luminance() < 0.5f
    val supportsNativeBlur = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    val baseGlowAlpha = if (isDarkSurface) {
        if (isSongPlaying) 0.96f else 0.85f
    } else {
        if (isSongPlaying) 0.72f else 0.62f
    }

    // Continuous 360° sweep across all five Alive 90.5FM brand colors, wrapping back
    // to AlivePurple so there is no visible seam and equal halo width on every edge and corner.
    val sweepColors = remember {
        listOf(
            AlivePurple,
            AliveCyan,
            AliveLime,
            AliveOrange,
            AliveMagenta,
            AlivePurple
        )
    }

    // Keep animation states read only in draw/layer phases to avoid frame-by-frame recomposition.
    val [rotationState, pulseState] = if (isAnimating) {
        val infiniteTransition = rememberInfiniteTransition(label = "aliveHeroGlow")
        val rotation = infiniteTransition.animateFloat(
            initialValue = 0f,
            targetValue = 360f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 8_500, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "aliveHeroGlowRotation"
        )
        val pulse = infiniteTransition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 3_200, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "aliveHeroGlowBreath"
        )
        rotation to pulse
    } else {
        remember { mutableFloatStateOf(0f) } to remember { mutableFloatStateOf(0.5f) }
    }

    val glowPath = remember { Path() }

    Canvas(
        modifier = if (supportsNativeBlur) {
            modifier
                .graphicsLayer {
                    val breathScale = 1.05f + 0.05f * pulseState.value
                    scaleX = breathScale
                    scaleY = breathScale
                    clip = false
                }
                .blur(
                    radius = if (isDarkSurface) 26.dp else 22.dp,
                    edgeTreatment = BlurredEdgeTreatment.Unbounded
                )
        } else {
            modifier
        }
    ) {
        val cornerPx = 22.dp.toPx()
        val center = Offset(size.width * 0.5f, size.height * 0.5f)
        val rotationDegrees = rotationState.value
        val pulse = pulseState.value
        val animatedAlpha = baseGlowAlpha * (0.88f + 0.12f * pulse)
        val sweepBrush = Brush.sweepGradient(
            colors = sweepColors,
            center = center
        )

        if (supportsNativeBlur) {
            // Rotate only the sweep gradient inside a stationary rounded rectangle so all
            // four edges and corners keep a uniform halo width while colors flow around it.
            val diagRadius = hypot(size.width, size.height) * 0.6f
            glowPath.reset()
            glowPath.addRoundRect(
                RoundRect(
                    left = 0f,
                    top = 0f,
                    right = size.width,
                    bottom = size.height,
                    cornerRadius = CornerRadius(cornerPx, cornerPx)
                )
            )
            clipPath(glowPath) {
                rotate(degrees = rotationDegrees, pivot = center) {
                    drawCircle(
                        brush = sweepBrush,
                        radius = diagRadius,
                        center = center,
                        alpha = animatedAlpha
                    )
                }
            }
        } else {
            // Soft concentric rounded-rect feathering for Android 11 and below where Modifier.blur is a no-op.
            val steps = 12
            val maxSpreadPx = (if (isDarkSurface) 22.dp else 18.dp).toPx() * (0.94f + 0.12f * pulse)
            for (i in 0 until steps) {
                val fraction = (i + 1).toFloat() / steps
                val spread = maxSpreadPx * fraction
                val layerAlpha = animatedAlpha * (0.125f * (1f - (i.toFloat() / steps) * 0.65f))
                val layerCorner = cornerPx + spread
                val diagRadius = hypot(size.width + spread * 2f, size.height + spread * 2f) * 0.55f
                glowPath.reset()
                glowPath.addRoundRect(
                    RoundRect(
                        left = -spread,
                        top = -spread,
                        right = size.width + spread,
                        bottom = size.height + spread,
                        cornerRadius = CornerRadius(layerCorner, layerCorner)
                    )
                )
                clipPath(glowPath) {
                    rotate(degrees = rotationDegrees, pivot = center) {
                        drawCircle(
                            brush = sweepBrush,
                            radius = diagRadius,
                            center = center,
                            alpha = layerAlpha
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PlayerArtworkCard(
    artworkUrl: String?,
    artworkKey: String,
    isSongPlaying: Boolean,
    contentDescription: String,
    modifier: Modifier = Modifier,
    showGlow: Boolean = true,
    isGlowAnimating: Boolean = true,
    isVinylSpinning: Boolean = isGlowAnimating,
    onRemoteLoadFailed: () -> Unit = {}
) {
    val context = LocalContext.current
    val resolveImage = LocalImageModelResolver.current
    val onImageError = LocalImageErrorHandler.current
    val resolvedModel = remember(artworkUrl, resolveImage) { resolveImage(artworkUrl) }
    var fallbackToRemote by remember(artworkKey, resolvedModel) { mutableStateOf(false) }
    var loadFailed by remember(artworkKey, resolvedModel) { mutableStateOf(false) }
    var artLoaded by remember(artworkKey, resolvedModel, fallbackToRemote) { mutableStateOf(false) }

    val activeModel: Any? = when {
        loadFailed -> null
        fallbackToRemote -> artworkUrl?.takeIf { it.startsWith("http") }
        else -> resolvedModel ?: artworkUrl?.takeIf { it.startsWith("http") }
    }
    val shouldSpinVinyl = isSongPlaying && isVinylSpinning && (activeModel == null || !artLoaded)

    Box(
        modifier = modifier,
        contentAlignment = Alignment.Center
    ) {
        if (showGlow) {
            AliveHeroGlowBackdrop(
                isSongPlaying = isSongPlaying,
                isAnimating = isGlowAnimating,
                modifier = Modifier.matchParentSize()
            )
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .shadow(
                    elevation = 12.dp,
                    shape = RoundedCornerShape(22.dp),
                    ambientColor = (if (isSongPlaying) AlivePurple else AliveCyan).copy(alpha = 0.22f),
                    spotColor = (if (isSongPlaying) AlivePurple else AliveCyan).copy(alpha = 0.28f)
                )
                .clip(RoundedCornerShape(22.dp))
                .background(
                    Brush.linearGradient(
                        if (isSongPlaying) listOf(AlivePurple, AliveCyan, AliveMagenta)
                        else listOf(AliveCyan, AlivePurple)
                    )
                ),
            contentAlignment = Alignment.Center
        ) {
            if (isSongPlaying) {
                val vinylRotationState = if (shouldSpinVinyl) {
                    rememberInfiniteTransition(label = "defaultVinylSpin").animateFloat(
                        initialValue = 0f,
                        targetValue = 360f,
                        animationSpec = infiniteRepeatable(
                            animation = tween(durationMillis = 1_800, easing = LinearEasing),
                            repeatMode = RepeatMode.Restart
                        ),
                        label = "defaultVinylAngle"
                    )
                } else {
                    remember { mutableFloatStateOf(0f) }
                }
                Image(
                    painter = painterResource(id = R.drawable.ic_default_track_vinyl),
                    contentDescription = contentDescription,
                    modifier = Modifier
                        .fillMaxSize(0.84f)
                        .graphicsLayer {
                            rotationZ = vinylRotationState.value
                        },
                    contentScale = ContentScale.Fit
                )
            } else {
                Image(
                    painter = painterResource(id = R.drawable.alive_logo),
                    contentDescription = "Alive 90.5FM",
                    modifier = Modifier
                        .fillMaxWidth(0.78f)
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color.White.copy(alpha = 0.94f))
                        .padding(14.dp),
                    contentScale = ContentScale.Fit
                )
            }
            if (activeModel != null) {
                key(artworkKey, fallbackToRemote) {
                    AsyncImage(
                        model = buildSafeImageRequest(
                            context = context,
                            model = activeModel,
                            cacheKey = "$artworkKey|$fallbackToRemote"
                        ),
                        contentDescription = contentDescription,
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop,
                        onSuccess = {
                            artLoaded = true
                        },
                        onError = {
                            artLoaded = false
                            if (!fallbackToRemote && activeModel is File && !artworkUrl.isNullOrBlank()) {
                                onImageError(artworkUrl)
                                fallbackToRemote = true
                            } else {
                                loadFailed = true
                                onImageError(artworkUrl)
                                onRemoteLoadFailed()
                            }
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun PlayerTrackMetadataBlock(
    uiState: RadioUiState,
    centered: Boolean,
    onToggleSaveSong: (TrackInfo, String) -> Unit = { _, _ -> },
    onOpenInMusicApp: (String, String) -> Unit = { _, _ -> },
    onOpenSavedSongs: () -> Unit = {}
) {
    val ios = LocalIosColors.current
    val currentShow = uiState.stationNow?.currentProgram
    val activeSong = uiState.activeSong.takeIf { uiState.broadcastMode == BroadcastMode.SONG_PLAYING }
    val isSongPlaying = activeSong != null
    val justFinishedSong = uiState.justFinishedSong

    val alignment = if (centered) Alignment.CenterHorizontally else Alignment.Start
    val textAlign = if (centered) TextAlign.Center else TextAlign.Start

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .semantics { liveRegion = LiveRegionMode.Polite },
        horizontalAlignment = alignment
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = if (centered) Arrangement.Center else Arrangement.Start
        ) {
            Icon(
                imageVector = if (isSongPlaying) Icons.Rounded.MusicNote else Icons.Rounded.Mic,
                contentDescription = null,
                tint = if (isSongPlaying) AliveMagenta else AliveCyan,
                modifier = Modifier.size(16.dp)
            )
            Spacer(Modifier.width(5.dp))
            Text(
                text = if (isSongPlaying) "CURRENTLY PLAYING" else "PRESENTER ON AIR",
                fontSize = 11.sp,
                lineHeight = 14.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.8.sp,
                color = if (isSongPlaying) AliveMagenta else AliveCyan,
                maxLines = 1,
                softWrap = false
            )
        }

        Spacer(Modifier.height(6.dp))

        Text(
            text = activeSong?.title ?: currentShow?.name ?: "Alive 90.5FM",
            fontSize = if (centered) 22.sp else 20.sp,
            lineHeight = if (centered) 29.sp else 26.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = (-0.4).sp,
            color = ios.labelPrimary,
            textAlign = textAlign,
            softWrap = true,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = if (centered) 8.dp else 0.dp)
        )

        Spacer(Modifier.height(4.dp))

        val subtitleLine = activeSong?.artist?.ifBlank { currentShow?.name ?: "Alive 90.5FM" }
            ?: currentShow?.presenter?.takeIf { it.isNotBlank() }?.let { "with $it" }
            ?: "Live in the studio • Your Sound, Your Community"
        Text(
            text = subtitleLine,
            fontSize = if (centered) 17.sp else 15.sp,
            lineHeight = if (centered) 23.sp else 21.sp,
            fontWeight = FontWeight.Medium,
            color = if (isSongPlaying) ios.accentTint else AliveCyan,
            textAlign = textAlign,
            softWrap = true,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = if (centered) 12.dp else 0.dp)
        )

        if (activeSong != null) {
            val context = LocalContext.current
            val presenterLine = currentShow?.presenter?.takeIf { it.isNotBlank() }?.let { "Show Presenter: $it" }.orEmpty()
            val tertiary = listOfNotNull(
                activeSong.album.takeIf { it.isNotBlank() },
                presenterLine.takeIf { it.isNotBlank() }
            ).joinToString(" • ")
            if (tertiary.isNotBlank()) {
                Spacer(Modifier.height(4.dp))
                Text(
                    text = tertiary,
                    fontSize = 13.sp,
                    lineHeight = 18.sp,
                    color = ios.labelSecondary,
                    textAlign = textAlign,
                    softWrap = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = if (centered) 16.dp else 0.dp)
                )
            }
            val view = LocalView.current
            val songKey = SavedSongEntry.keyFor(activeSong.title, activeSong.artist)
            val isSaved = remember(uiState.savedSongs, uiState.recentlySavedSongIds, songKey) {
                uiState.savedSongs.any { it.id == songKey } || songKey in uiState.recentlySavedSongIds
            }
            Spacer(Modifier.height(10.dp))
            Row(
                horizontalArrangement = if (centered) Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally) else Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
            ) {
                Surface(
                    onClick = {
                        performSubtleHaptic(view)
                        onToggleSaveSong(activeSong, currentShow?.name.orEmpty())
                    },
                    shape = RoundedCornerShape(50),
                    color = if (isSaved) AliveMagenta.copy(alpha = 0.14f) else ios.secondaryFill.copy(alpha = 0.65f)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = if (isSaved) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                            contentDescription = if (isSaved) "Remove saved song" else "Save song",
                            tint = if (isSaved) AliveMagenta else ios.labelPrimary,
                            modifier = Modifier.size(15.dp)
                        )
                        Spacer(Modifier.width(5.dp))
                        Text(
                            text = if (isSaved) "Saved" else "Save Song",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = if (isSaved) AliveMagenta else ios.labelPrimary,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
                Surface(
                    onClick = {
                        performSubtleHaptic(view)
                        onOpenInMusicApp(activeSong.title, activeSong.artist)
                    },
                    shape = RoundedCornerShape(50),
                    color = ios.secondaryFill.copy(alpha = 0.65f)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.Launch,
                            contentDescription = "Lookup On Music App",
                            tint = ios.accentTint,
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(Modifier.width(5.dp))
                        Text(
                            text = "Lookup On Music App",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = ios.accentTint,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
                var copiedTrack by remember(activeSong.title, activeSong.artist) { mutableStateOf(false) }
                LaunchedEffect(copiedTrack) {
                    if (copiedTrack) {
                        delay(1_600L.milliseconds)
                        copiedTrack = false
                    }
                }
                Surface(
                    onClick = {
                        performSubtleHaptic(view)
                        val label = listOf(activeSong.artist.trim(), activeSong.title.trim())
                            .filter { it.isNotBlank() }
                            .joinToString(" — ")
                        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                        @Suppress("UsePropertyAccessSyntax")
                        cm?.setPrimaryClip(ClipData.newPlainText("Track Info", label))
                        copiedTrack = true
                    },
                    shape = RoundedCornerShape(50),
                    color = if (copiedTrack) AliveLime.copy(alpha = 0.16f) else ios.secondaryFill.copy(alpha = 0.65f)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = if (copiedTrack) Icons.Rounded.Check else Icons.Rounded.ContentCopy,
                            contentDescription = if (copiedTrack) "Copied track info" else "Copy artist and title",
                            tint = if (copiedTrack) AliveLime else ios.labelSecondary,
                            modifier = Modifier.size(13.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = if (copiedTrack) "Copied" else "Copy",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = if (copiedTrack) AliveLime else ios.labelPrimary,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
                if (uiState.savedSongs.isNotEmpty()) {
                    Surface(
                        onClick = {
                            performSubtleHaptic(view)
                            onOpenSavedSongs()
                        },
                        shape = RoundedCornerShape(50),
                        color = AlivePurple.copy(alpha = 0.12f)
                    ) {
                        Text(
                            text = "${uiState.savedSongs.size}",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = ios.accentTint,
                            maxLines = 1,
                            softWrap = false,
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp)
                        )
                    }
                }
            }
        } else if (justFinishedSong != null && justFinishedSong.title.isNotBlank()) {
            val view = LocalView.current
            val jfKey = SavedSongEntry.keyFor(justFinishedSong.title, justFinishedSong.artist)
            val jfSaved = uiState.savedSongs.any { it.id == jfKey } || jfKey in uiState.recentlySavedSongIds
            Spacer(Modifier.height(8.dp))
            Surface(
                onClick = {
                    performSubtleHaptic(view)
                    onOpenInMusicApp(justFinishedSong.title, justFinishedSong.artist)
                },
                color = ios.secondaryFill.copy(alpha = 0.65f),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.widthIn(max = 380.dp)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    val lastTrackLabel = listOf(justFinishedSong.title, justFinishedSong.artist)
                        .filter { it.isNotBlank() }
                        .joinToString(" — ")
                    Text(
                        text = "Just finished: $lastTrackLabel",
                        fontSize = 12.sp,
                        lineHeight = 16.sp,
                        color = ios.labelSecondary,
                        textAlign = textAlign,
                        softWrap = true,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    Icon(
                        imageVector = if (jfSaved) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                        contentDescription = if (jfSaved) "Saved track" else "Save finished track",
                        tint = if (jfSaved) AliveMagenta else ios.labelSecondary,
                        modifier = Modifier
                            .size(16.dp)
                            .clickable {
                                performSubtleHaptic(view)
                                onToggleSaveSong(justFinishedSong, currentShow?.name.orEmpty())
                            }
                    )
                }
            }
        }
    }
}

@Composable
private fun PlayerPlayStopButton(
    uiState: RadioUiState,
    buttonSize: Dp,
    onTogglePlay: () -> Unit,
    onOpenSleepTimer: (() -> Unit)? = null,
    onRetryStream: () -> Unit = {},
    onJumpToLiveEdge: () -> Unit = {}
) {
    val ios = LocalIosColors.current
    val context = LocalContext.current
    val view = LocalView.current
    val buttonColor by animateColorAsState(
        targetValue = if (uiState.isPlaying || uiState.isReconnecting) AliveMagenta else AlivePurple,
        animationSpec = tween(250),
        label = "playStopColor"
    )
    val buttonScale by animateFloatAsState(
        targetValue = if (uiState.isStartingPlayback || uiState.isBuffering || uiState.isReconnecting) 0.94f else 1.0f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessLow
        ),
        label = "playStopScale"
    )
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            modifier = Modifier
                .size(buttonSize)
                .graphicsLayer {
                    scaleX = buttonScale
                    scaleY = buttonScale
                }
                .shadow(
                    elevation = 10.dp,
                    shape = CircleShape,
                    spotColor = buttonColor.copy(alpha = 0.35f)
                )
                .clip(CircleShape)
                .background(buttonColor)
                .clickable {
                    performSubtleHaptic(view)
                    onTogglePlay()
                },
            contentAlignment = Alignment.Center
        ) {
            when {
                uiState.isReconnecting || uiState.isBuffering || uiState.isStartingPlayback -> CircularProgressIndicator(
                    color = Color.White,
                    strokeWidth = 2.8.dp,
                    modifier = Modifier.size(buttonSize * 0.38f)
                )
                uiState.isPlaying -> Icon(
                    imageVector = Icons.Rounded.Stop,
                    contentDescription = "Stop stream",
                    tint = Color.White,
                    modifier = Modifier.size(buttonSize * 0.48f)
                )
                else -> Icon(
                    imageVector = Icons.Rounded.PlayArrow,
                    contentDescription = "Play live stream",
                    tint = Color.White,
                    modifier = Modifier.size(buttonSize * 0.54f)
                )
            }
        }

        Spacer(Modifier.height(10.dp))

        val largeTextStatus = LocalLargeTextAccessibility.current
        Text(
            text = when {
                uiState.streamError != null -> uiState.streamError
                uiState.isReconnecting -> "Reconnecting on network handoff…"
                uiState.isStartingPlayback || uiState.isBuffering -> if (uiState.lowDataStreamModeEnabled) "Buffering (Low-Data profile)…" else "Connecting…"
                uiState.isPlaying -> if (uiState.lowDataStreamModeEnabled) "Streaming Live • AAC • Low-Data Buffer" else "Streaming Live • AAC"
                else -> "Tap Play to Listen"
            },
            fontSize = if (largeTextStatus) 13.sp else 12.sp,
            lineHeight = if (largeTextStatus) 18.sp else 16.sp,
            fontWeight = FontWeight.Medium,
            color = when {
                uiState.streamError != null -> MaterialTheme.colorScheme.error
                uiState.isReconnecting -> AliveOrange
                uiState.isPlaying -> AliveLime
                else -> ios.labelSecondary
            },
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )

        if (uiState.isBehindLiveEdge && uiState.streamError == null && uiState.isSessionActive) {
            val largeText = LocalLargeTextAccessibility.current
            Spacer(Modifier.height(8.dp))
            Surface(
                onClick = {
                    performSubtleHaptic(view)
                    onJumpToLiveEdge()
                },
                shape = RoundedCornerShape(50),
                color = AliveCyan.copy(alpha = 0.16f),
                border = BorderStroke(0.5.dp, AliveCyan.copy(alpha = 0.5f))
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 13.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    PulsingLiveDot(color = AliveCyan, size = 6.dp)
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = "Back to Live",
                        fontSize = if (largeText) 13.sp else 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = AliveCyan,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }
        }

        if (uiState.streamError != null) {
            Spacer(Modifier.height(8.dp))
            Surface(
                onClick = {
                    performSubtleHaptic(view)
                    onRetryStream()
                },
                shape = RoundedCornerShape(50),
                color = AliveMagenta.copy(alpha = 0.14f),
                border = BorderStroke(0.5.dp, AliveMagenta.copy(alpha = 0.45f))
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = null,
                        tint = AliveMagenta,
                        modifier = Modifier.size(14.dp)
                    )
                    Spacer(Modifier.width(5.dp))
                    Text(
                        text = "Retry Stream",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = AliveMagenta,
                        maxLines = 1,
                        softWrap = false
                    )
                }
            }
        }

        if (onOpenSleepTimer != null && uiState.isSessionActive) {
            Spacer(Modifier.height(10.dp))
            val remSec = uiState.sleepTimerRemainingSec
            val timerActive = remSec != null && remSec > 0L
            val activeSong = uiState.activeSong.takeIf { uiState.broadcastMode == BroadcastMode.SONG_PLAYING }
            val currentShow = uiState.stationNow?.currentProgram
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    onClick = onOpenSleepTimer,
                    shape = RoundedCornerShape(50),
                    color = if (timerActive) AlivePurple.copy(alpha = 0.14f) else ios.cardSurface,
                    border = BorderStroke(
                        width = 0.5.dp,
                        color = if (timerActive) AlivePurple.copy(alpha = 0.45f) else ios.separator.copy(alpha = 0.55f)
                    )
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Bedtime,
                            contentDescription = "Sleep Timer",
                            tint = if (timerActive) ios.accentTint else ios.labelSecondary,
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(Modifier.width(5.dp))
                        Text(
                            text = if (timerActive) "Sleep • ${formatDurationMs(remSec * 1000L)}" else "Sleep Timer",
                            fontSize = 11.sp,
                            lineHeight = 14.sp,
                            fontWeight = if (timerActive) FontWeight.SemiBold else FontWeight.Medium,
                            color = if (timerActive) ios.accentTint else ios.labelSecondary,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }

                Surface(
                    onClick = {
                        performSubtleHaptic(view)
                        val shareMessage = when {
                            activeSong != null -> {
                                val trackText = if (activeSong.artist.isNotBlank()) {
                                    "${activeSong.title} by ${activeSong.artist}"
                                } else {
                                    activeSong.title
                                }
                                "Listening to $trackText on Alive 90.5FM\n${RadioEndpoints.SITE_HOME_URL}"
                            }
                            currentShow != null -> {
                                val showUrl = currentShow.url?.takeIf { it.startsWith("http") }
                                    ?: RadioEndpoints.SITE_HOME_URL
                                "Listening to ${currentShow.name} on Alive 90.5FM\n$showUrl"
                            }
                            else -> "Listening live to Alive 90.5FM\n${RadioEndpoints.SITE_HOME_URL}"
                        }
                        shareText(
                            context = context,
                            text = shareMessage,
                            chooserTitle = "Share Now Playing"
                        )
                    },
                    shape = RoundedCornerShape(50),
                    color = ios.cardSurface,
                    border = BorderStroke(
                        width = 0.5.dp,
                        color = ios.separator.copy(alpha = 0.55f)
                    )
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Share,
                            contentDescription = "Share now playing",
                            tint = ios.labelSecondary,
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(Modifier.width(5.dp))
                        Text(
                            text = "Share",
                            fontSize = 11.sp,
                            lineHeight = 14.sp,
                            fontWeight = FontWeight.Medium,
                            color = ios.labelSecondary,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun UpNextCard(
    nextShow: ProgramInfo,
    programsCatalog: List<ProgramCatalogItem> = emptyList(),
    modifier: Modifier = Modifier,
    onClick: () -> Unit = {}
) {
    val ios = LocalIosColors.current
    val adaptive = LocalAdaptiveLayout.current
    val context = LocalContext.current
    val resolveImage = LocalImageModelResolver.current
    val onImageError = LocalImageErrorHandler.current

    // Match against enriched catalog so scraped show artwork and presenter photos always appear
    val matchedCatalog = remember(nextShow.programId, nextShow.name, programsCatalog) {
        if (programsCatalog.isEmpty()) return@remember null
        val cleanId = nextShow.programId.trim()
        val normName = ScheduleMatcher.normalizeTitle(nextShow.name)
        programsCatalog.firstOrNull { item ->
            cleanId.isNotEmpty() && (
                item.programId.equals(cleanId, ignoreCase = true) ||
                    item.id.equals(cleanId, ignoreCase = true)
            )
        } ?: programsCatalog.firstOrNull { item ->
            normName.isNotEmpty() && ScheduleMatcher.normalizeTitle(item.name) == normName
        } ?: if (normName.length >= 5) {
            programsCatalog.firstOrNull { item ->
                val itemNorm = ScheduleMatcher.normalizeTitle(item.name)
                itemNorm.length >= 5 && (itemNorm.contains(normName) || normName.contains(itemNorm))
            }
        } else {
            null
        }
    }

    val showPhotoUrl = remember(nextShow.imageUrl, matchedCatalog?.imageUrl) {
        nextShow.imageUrl?.takeIf { it.startsWith("http") }
            ?: matchedCatalog?.imageUrl?.takeIf { it.startsWith("http") }
    }
    val resolvedShowPhoto = remember(showPhotoUrl, resolveImage) { resolveImage(showPhotoUrl) }
    var showFallbackRemote by remember(showPhotoUrl, resolvedShowPhoto) { mutableStateOf(false) }
    var showLoadFailed by remember(showPhotoUrl, resolvedShowPhoto) { mutableStateOf(false) }
    val activeShowPhotoModel: Any? = when {
        showLoadFailed -> null
        showFallbackRemote -> showPhotoUrl
        else -> resolvedShowPhoto ?: showPhotoUrl
    }

    // Merge presenter entries from feed and catalog so presenter photos are attached cleanly
    val resolvedPresenters = remember(nextShow.presenters, nextShow.presenter, matchedCatalog?.presenters) {
        val catalogPresenters = matchedCatalog?.presenters.orEmpty()
        val feedPresenters = nextShow.presenters
        val base = when {
            catalogPresenters.isNotEmpty() && feedPresenters.isNotEmpty() -> {
                val catByNorm = catalogPresenters.associateBy { ScheduleMatcher.normalizeTitle(it.name) }
                val merged = feedPresenters.map { fp ->
                    val norm = ScheduleMatcher.normalizeTitle(fp.name)
                    val matched = catByNorm[norm] ?: catalogPresenters.firstOrNull { cp ->
                        val cNorm = ScheduleMatcher.normalizeTitle(cp.name)
                        cNorm.isNotEmpty() && norm.isNotEmpty() && (cNorm.contains(norm) || norm.contains(cNorm))
                    }
                    if (matched != null) {
                        val combinedPhotos = (fp.allPhotos + matched.allPhotos).distinct()
                        fp.copy(
                            name = if (matched.name.length > fp.name.length) matched.name else fp.name,
                            photoUrl = combinedPhotos.firstOrNull(),
                            photos = combinedPhotos
                        )
                    } else {
                        fp
                    }
                }
                val mergedKeys = merged.map { ScheduleMatcher.normalizeTitle(it.name) }.toSet()
                merged + catalogPresenters.filter { ScheduleMatcher.normalizeTitle(it.name) !in mergedKeys }
            }
            catalogPresenters.isNotEmpty() -> catalogPresenters
            feedPresenters.isNotEmpty() -> feedPresenters
            else -> emptyList()
        }
        base.filter { it.name.isNotBlank() }
    }

    val presenterNamesLabel = remember(resolvedPresenters, nextShow.presenter) {
        nextShow.presenter.trim().ifBlank {
            resolvedPresenters.joinToString(", ") { it.name }
        }
    }

    // Live 1-second countdown timer until the upcoming show starts (replaces static clock time)
    var remainingSeconds by remember(nextShow.startTime) {
        mutableStateOf(ScheduleMatcher.secondsUntilUpcomingSydneyTime(nextShow.startTime))
    }
    LaunchedEffect(nextShow.startTime) {
        while (true) {
            remainingSeconds = ScheduleMatcher.secondsUntilUpcomingSydneyTime(nextShow.startTime)
            delay(1_000L.milliseconds)
        }
    }
    val countdownLabel = remainingSeconds?.let { ScheduleMatcher.formatCountdownTimer(it) }

    IosGroupedCard(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
    ) {
        Column(
            modifier = Modifier.padding(
                horizontal = adaptive.cardPaddingH,
                vertical = adaptive.cardPaddingV
            )
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "UP NEXT",
                    fontSize = 11.sp,
                    lineHeight = 14.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.6.sp,
                    color = AliveOrange,
                    maxLines = 1,
                    softWrap = false
                )
                if (!countdownLabel.isNullOrBlank()) {
                    Spacer(Modifier.width(8.dp))
                    Surface(
                        color = AliveOrange.copy(alpha = 0.14f),
                        shape = RoundedCornerShape(50),
                        border = BorderStroke(0.5.dp, AliveOrange.copy(alpha = 0.35f))
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Schedule,
                                contentDescription = null,
                                tint = AliveOrange,
                                modifier = Modifier.size(12.dp)
                            )
                            Spacer(Modifier.width(4.dp))
                            Text(
                                text = countdownLabel,
                                fontSize = 11.sp,
                                lineHeight = 14.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = AliveOrange,
                                maxLines = 1,
                                softWrap = false,
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontFeatureSettings = "tnum"
                                )
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Show Photo Thumbnail
                Box(
                    modifier = Modifier
                        .size(64.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(
                            Brush.linearGradient(listOf(AlivePurple.copy(alpha = 0.22f), AliveCyan.copy(alpha = 0.22f)))
                        )
                        .border(0.5.dp, ios.separator.copy(alpha = 0.45f), RoundedCornerShape(12.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.alive_logo),
                        contentDescription = nextShow.name,
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(8.dp),
                        contentScale = ContentScale.Fit
                    )
                    if (activeShowPhotoModel != null) {
                        AsyncImage(
                            model = buildSafeImageRequest(context, activeShowPhotoModel),
                            contentDescription = nextShow.name,
                            modifier = Modifier.fillMaxSize(),
                            contentScale = ContentScale.Crop,
                            onError = {
                                if (!showFallbackRemote && activeShowPhotoModel is File && !showPhotoUrl.isNullOrBlank()) {
                                    onImageError(showPhotoUrl)
                                    showFallbackRemote = true
                                } else {
                                    showLoadFailed = true
                                    onImageError(showPhotoUrl)
                                }
                            }
                        )
                    }
                }

                Spacer(Modifier.width(12.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = nextShow.name,
                        fontSize = 16.sp,
                        lineHeight = 21.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = ios.labelPrimary,
                        softWrap = true
                    )

                    if (nextShow.showType.isNotBlank()) {
                        Spacer(Modifier.height(4.dp))
                        ShowTypeBadge(
                            showType = nextShow.showType,
                            compact = true
                        )
                    }

                    if (resolvedPresenters.isNotEmpty() || presenterNamesLabel.isNotBlank()) {
                        Spacer(Modifier.height(7.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (resolvedPresenters.isNotEmpty()) {
                                val displayedAvatars = resolvedPresenters.take(4)
                                val avatarSize = 26.dp
                                val overlapStep = 18.dp
                                val stackWidth = avatarSize + overlapStep * (displayedAvatars.size - 1)
                                Box(
                                    modifier = Modifier
                                        .width(stackWidth)
                                        .height(avatarSize),
                                    contentAlignment = Alignment.CenterStart
                                ) {
                                    displayedAvatars.forEachIndexed { idx, presenter ->
                                        UpNextPresenterAvatar(
                                            presenter = presenter,
                                            accentColor = AliveBrandColors[idx % AliveBrandColors.size],
                                            ringColor = ios.cardSurface,
                                            size = avatarSize,
                                            modifier = Modifier.offset(x = overlapStep * idx)
                                        )
                                    }
                                }
                                Spacer(Modifier.width(8.dp))
                            }
                            if (presenterNamesLabel.isNotBlank()) {
                                Text(
                                    text = presenterNamesLabel,
                                    fontSize = 13.sp,
                                    lineHeight = 18.sp,
                                    color = ios.labelSecondary,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                    softWrap = true,
                                    modifier = Modifier.weight(1f)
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
private fun UpNextPresenterAvatar(
    presenter: PresenterInfo,
    accentColor: Color,
    ringColor: Color,
    size: Dp,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val resolveImage = LocalImageModelResolver.current
    val onImageError = LocalImageErrorHandler.current
    val rawUrl = presenter.allPhotos.firstOrNull()
    val cachedModel = remember(rawUrl, resolveImage) { resolveImage(rawUrl) }
    var fallbackRemote by remember(rawUrl, cachedModel) { mutableStateOf(false) }
    var loadFailed by remember(rawUrl, cachedModel) { mutableStateOf(false) }
    val activeModel: Any? = when {
        loadFailed -> null
        fallbackRemote -> rawUrl
        else -> cachedModel ?: rawUrl
    }
    val initials = remember(presenter.name) {
        presenter.name.trim()
            .split(Regex("\\s+"))
            .filter { it.isNotBlank() && it.first().isLetter() }
            .take(2)
            .joinToString("") { it.first().uppercase() }
            .ifBlank { "A" }
    }

    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(ringColor)
            .padding(1.5.dp)
            .clip(CircleShape)
            .background(accentColor.copy(alpha = 0.18f)),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = initials,
            fontSize = 10.sp,
            lineHeight = 12.sp,
            fontWeight = FontWeight.Bold,
            color = accentColor,
            maxLines = 1,
            softWrap = false
        )
        if (activeModel != null) {
            AsyncImage(
                model = buildSafeImageRequest(context, activeModel),
                contentDescription = presenter.name,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop,
                alignment = Alignment.TopCenter,
                onError = {
                    if (!fallbackRemote && activeModel is File && !rawUrl.isNullOrBlank()) {
                        onImageError(rawUrl)
                        fallbackRemote = true
                    } else {
                        loadFailed = true
                        onImageError(rawUrl)
                    }
                }
            )
        }
    }
}

@Composable
private fun RecentlyPlayedSection(
    recentTracks: List<TrackInfo>,
    modifier: Modifier = Modifier,
    savedSongIds: Set<String> = emptySet(),
    recentlySavedSongIds: Set<String> = emptySet(),
    currentShowName: String = "",
    onTrackArtworkLoadFailed: (TrackInfo) -> Unit = {},
    onToggleSaveSong: (TrackInfo, String) -> Unit = { _, _ -> },
    onOpenInMusicApp: (String, String) -> Unit = { _, _ -> }
) {
    val ios = LocalIosColors.current
    val context = LocalContext.current
    val view = LocalView.current
    Column(modifier = modifier.fillMaxWidth()) {
        IosSectionHeader("Recently Played")
        IosGroupedCard {
            recentTracks.forEachIndexed { index, recent ->
                val rowKey = "${recent.token}|${recent.title}|${recent.artist}|${recent.rawTime.ifBlank { recent.time }}|$index"
                val tKey = SavedSongEntry.keyFor(recent.title, recent.artist)
                val isSaved = tKey in savedSongIds || tKey in recentlySavedSongIds
                key(rowKey) {
                    IosRecentTrackRow(
                        track = recent,
                        isSaved = isSaved,
                        onToggleSave = { onToggleSaveSong(recent, currentShowName) },
                        onOpenInMusicApp = { onOpenInMusicApp(recent.title, recent.artist) },
                        onRemoteLoadFailed = { onTrackArtworkLoadFailed(recent) }
                    )
                }
                HorizontalDivider(
                    modifier = Modifier.padding(start = if (index < recentTracks.lastIndex) 78.dp else 16.dp),
                    thickness = 0.5.dp,
                    color = ios.separator.copy(alpha = 0.55f)
                )
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable {
                        performSubtleHaptic(view)
                        openUrl(context, RadioEndpoints.SONG_HISTORY_URL)
                    }
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                Text(
                    text = "Full Song History",
                    fontSize = 14.sp,
                    lineHeight = 19.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = ios.accentTint,
                    maxLines = 1,
                    softWrap = false
                )
                Spacer(Modifier.width(6.dp))
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.Launch,
                    contentDescription = "Open full song history on website",
                    tint = ios.accentTint,
                    modifier = Modifier.size(15.dp)
                )
            }
        }
    }
}

@Composable
private fun IosRecentTrackRow(
    track: TrackInfo,
    isSaved: Boolean = false,
    onToggleSave: () -> Unit = {},
    onOpenInMusicApp: () -> Unit = {},
    onRemoteLoadFailed: () -> Unit = {}
) {
    val ios = LocalIosColors.current
    val context = LocalContext.current
    val view = LocalView.current
    val resolveImage = LocalImageModelResolver.current
    val onImageError = LocalImageErrorHandler.current
    val resolvedTrackArt = remember(track.artworkUrl, resolveImage) { resolveImage(track.artworkUrl) }
    val artKey = remember(track.token, track.title, track.artist, track.artworkUrl) {
        "${track.token}|${track.title}|${track.artist}|${track.artworkUrl.orEmpty()}"
    }
    var fallbackToRemote by remember(artKey, resolvedTrackArt) { mutableStateOf(false) }
    var loadFailed by remember(artKey, resolvedTrackArt) { mutableStateOf(false) }

    val activeModel: Any? = when {
        loadFailed -> null
        fallbackToRemote -> track.artworkUrl?.takeIf { it.startsWith("http") }
        else -> resolvedTrackArt ?: track.artworkUrl?.takeIf { it.startsWith("http") }
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(48.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(AlivePurple.copy(alpha = 0.12f)),
            contentAlignment = Alignment.Center
        ) {
            Image(
                painter = painterResource(id = R.drawable.ic_default_track_vinyl),
                contentDescription = null,
                modifier = Modifier
                    .fillMaxSize()
                    .padding(3.dp),
                contentScale = ContentScale.Fit
            )
            if (activeModel != null) {
                key(artKey, fallbackToRemote) {
                    AsyncImage(
                        model = buildSafeImageRequest(
                            context = context,
                            model = activeModel,
                            cacheKey = "$artKey|$fallbackToRemote"
                        ),
                        contentDescription = track.title,
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop,
                        onError = {
                            if (!fallbackToRemote && activeModel is File && !track.artworkUrl.isNullOrBlank()) {
                                onImageError(track.artworkUrl)
                                fallbackToRemote = true
                            } else {
                                loadFailed = true
                                onImageError(track.artworkUrl)
                                onRemoteLoadFailed()
                            }
                        }
                    )
                }
            }
        }
        Spacer(Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = track.title,
                fontSize = 15.sp,
                lineHeight = 20.sp,
                fontWeight = FontWeight.SemiBold,
                color = ios.labelPrimary,
                softWrap = true
            )
            if (track.artist.isNotBlank()) {
                Spacer(Modifier.height(3.dp))
                Text(
                    text = track.artist,
                    fontSize = 13.sp,
                    lineHeight = 18.sp,
                    color = ios.labelSecondary,
                    softWrap = true
                )
            }
        }
        val displayTime = remember(track.time) {
            ScheduleMatcher.formatTo12HourTime(track.time)
        }
        if (displayTime.isNotBlank()) {
            Spacer(Modifier.width(6.dp))
            Text(
                text = displayTime,
                fontSize = 11.sp,
                lineHeight = 15.sp,
                fontWeight = FontWeight.Medium,
                color = ios.labelSecondary,
                maxLines = 1,
                softWrap = false
            )
        }
        IconButton(
            onClick = {
                performSubtleHaptic(view)
                onToggleSave()
            },
            modifier = Modifier.size(32.dp)
        ) {
            Icon(
                imageVector = if (isSaved) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                contentDescription = if (isSaved) "Remove saved song" else "Save song",
                tint = if (isSaved) AliveMagenta else ios.labelSecondary,
                modifier = Modifier.size(18.dp)
            )
        }
        IconButton(
            onClick = {
                performSubtleHaptic(view)
                onOpenInMusicApp()
            },
            modifier = Modifier.size(32.dp)
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.Launch,
                contentDescription = "Lookup On Music App",
                tint = ios.labelSecondary,
                modifier = Modifier.size(16.dp)
            )
        }
    }
}
