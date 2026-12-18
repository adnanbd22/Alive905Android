package au.com.alive905.radio.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Cancel
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.OfflinePin
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarOutline
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import au.com.alive905.radio.R
import au.com.alive905.radio.data.CacheStats
import au.com.alive905.radio.data.ProgramCatalogItem
import au.com.alive905.radio.data.ScheduleMatcher
import au.com.alive905.radio.data.ShowCategoryGroup
import au.com.alive905.radio.data.ShowTypeResolver
import au.com.alive905.radio.ui.ContinueListeningEntry
import au.com.alive905.radio.ui.RadioUiState
import au.com.alive905.radio.ui.theme.AliveBrandColors
import au.com.alive905.radio.ui.theme.AliveMagenta
import au.com.alive905.radio.ui.theme.AliveOrange
import au.com.alive905.radio.ui.theme.AlivePurple
import au.com.alive905.radio.ui.theme.LocalIosColors
import coil.compose.AsyncImage
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
internal fun IosProgramsTab(
    uiState: RadioUiState,
    onSelectProgram: (String) -> Unit,
    onToggleFavourite: (String) -> Unit,
    onRefreshCatalog: () -> Unit,
    onPullRefreshCatalog: () -> Unit,
    onResumeContinueListening: () -> Unit,
    onDismissContinueListening: () -> Unit,
    onOpenDownloads: () -> Unit = {},
    onOpenQueue: () -> Unit = {}
) {
    val ios = LocalIosColors.current
    val adaptive = LocalAdaptiveLayout.current
    val view = LocalView.current
    val searchState = rememberTextFieldState("")
    val searchQuery = searchState.text.toString()
    var selectedCategory by rememberSaveable { mutableStateOf("All") }
    var onlyInProgress by rememberSaveable { mutableStateOf(false) }

    val inProgressShowIds = remember(
        uiState.programsCatalog,
        uiState.savedClipPositionsMs,
        uiState.continueListening,
        uiState.activeOnDemandShowId,
        uiState.activeOnDemandClip,
        uiState.omnyClipsByShowId,
        uiState.downloadedEpisodes
    ) {
        val clEntry = uiState.continueListening
        val activeClipHasProgress = uiState.activeOnDemandClip?.id?.let { id ->
            (uiState.savedClipPositionsMs[id] ?: 0L) > 3_000L
        } == true
        val downloadedInProgressShowIds = uiState.downloadedEpisodes.values
            .filter { rec -> (uiState.savedClipPositionsMs[rec.clipId] ?: 0L) > 3_000L }
            .map { it.showId }
            .toSet()
        uiState.programsCatalog.filter { prog ->
            val matchesContinue = clEntry != null &&
                    (clEntry.showId == prog.id ||
                            (clEntry.showName.isNotBlank() && clEntry.showName.equals(prog.name, ignoreCase = true)))
            val matchesActiveShow = activeClipHasProgress && uiState.activeOnDemandShowId == prog.id
            val matchesLoadedOmny = uiState.omnyClipsByShowId[prog.id]?.clips?.any { clip ->
                (uiState.savedClipPositionsMs[clip.id] ?: 0L) > 3_000L
            } == true
            val matchesDownloads = prog.id in downloadedInProgressShowIds
            matchesContinue || matchesActiveShow || matchesLoadedOmny || matchesDownloads
        }.map { it.id }.toSet()
    }

    val categories = listOf(
        "All", "Favourites", "Music", "Cultural", "Talk", "Breakfast", "Drive", "Wellbeing", "Youth", "Sports"
    )

    val filteredPrograms = remember(uiState.programsCatalog, uiState.favouriteShowIds, inProgressShowIds, searchQuery, selectedCategory, onlyInProgress) {
        val q = searchQuery.trim().lowercase(Locale.ENGLISH)
        uiState.programsCatalog.filter { program ->
            val matchesCategory = when (selectedCategory) {
                "All" -> true
                "Favourites" -> program.id in uiState.favouriteShowIds
                else -> {
                    val group = ShowTypeResolver.categoryGroup(program.showType)
                    when (selectedCategory) {
                        "Music" -> group == ShowCategoryGroup.MUSIC
                        "Cultural" -> group == ShowCategoryGroup.CULTURAL
                        "Talk" -> group == ShowCategoryGroup.TALK
                        "Breakfast" -> group == ShowCategoryGroup.BREAKFAST
                        "Drive" -> group == ShowCategoryGroup.DRIVE
                        "Wellbeing" -> group == ShowCategoryGroup.WELLBEING
                        "Youth" -> group == ShowCategoryGroup.YOUTH
                        "Sports" -> group == ShowCategoryGroup.SPORTS
                        else -> true
                    }
                }
            }
            val matchesInProgress = !onlyInProgress || program.id in inProgressShowIds
            val matchesSearch = q.isEmpty() ||
                    program.name.lowercase(Locale.ENGLISH).contains(q) ||
                    program.showType.lowercase(Locale.ENGLISH).contains(q) ||
                    program.presenters.any { it.name.lowercase(Locale.ENGLISH).contains(q) }
            matchesCategory && matchesInProgress && matchesSearch
        }
    }

    val showInitialLoadingScreen = uiState.cacheStats.isInitialCatalogCaching ||
            (uiState.isLoadingGuide && uiState.programsCatalog.isEmpty())

    AnimatedContent(
        targetState = showInitialLoadingScreen,
        transitionSpec = {
            fadeIn(animationSpec = tween(320, easing = FastOutSlowInEasing)) togetherWith
                    fadeOut(animationSpec = tween(220, easing = FastOutSlowInEasing))
        },
        label = "programsInitialCacheReveal"
    ) { isInitialLoading ->
        if (isInitialLoading) {
            val stats = uiState.cacheStats
            val pct = (stats.syncProgress.coerceIn(0f, 1f) * 100f).toInt()
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = adaptive.screenPaddingH, vertical = 24.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .widthIn(max = 320.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    AliveLogoLoadingIndicator(
                        size = 116.dp,
                        strokeWidth = 5.dp,
                        progress = stats.syncProgress
                    )

                    Spacer(Modifier.height(22.dp))

                    Text(
                        text = "Downloading Program List",
                        fontSize = 18.sp,
                        lineHeight = 24.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = (-0.3).sp,
                        color = ios.labelPrimary,
                        textAlign = TextAlign.Center
                    )



                    Spacer(Modifier.height(18.dp))

                    AliveGradientProgressBar(
                        progress = stats.syncProgress,
                        height = 7.dp
                    )

                    Spacer(Modifier.height(8.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        val countLabel = if (stats.syncTotalCount > 0) {
                            "${stats.syncCompletedCount} / ${stats.syncTotalCount} shows"
                        } else {
                            "Preparing cache…"
                        }
                        Text(
                            text = countLabel,
                            fontSize = 12.sp,
                            lineHeight = 16.sp,
                            color = ios.labelSecondary
                        )
                        Text(
                            text = "$pct%",
                            fontSize = 12.sp,
                            lineHeight = 16.sp,
                            fontWeight = FontWeight.Bold,
                            color = ios.accentTint
                        )
                    }
                }
            }
        } else {
            Column(modifier = Modifier.fillMaxSize()) {
                // In compact landscape, combine Search Bar + Category Pills on one compact row so the
                // show cards grid gets maximum vertical space without feeling jumbled or cramped.
                if (adaptive.isCompactHeight && adaptive.isLandscape) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(
                                start = adaptive.screenPaddingH,
                                end = adaptive.screenPaddingH,
                                top = 8.dp,
                                bottom = 4.dp
                            ),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .weight(0.42f)
                                .clip(RoundedCornerShape(10.dp))
                                .background(ios.segmentedTrack)
                                .padding(horizontal = 10.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Search,
                                contentDescription = "Search shows",
                                tint = ios.labelSecondary,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Box(modifier = Modifier.weight(1f)) {
                                if (searchQuery.isEmpty()) {
                                    Text(
                                        text = "Search shows…",
                                        fontSize = 13.sp,
                                        lineHeight = 18.sp,
                                        color = ios.labelSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                BasicTextField(
                                    state = searchState,
                                    lineLimits = TextFieldLineLimits.SingleLine,
                                    textStyle = TextStyle(
                                        fontSize = 13.sp,
                                        lineHeight = 18.sp,
                                        color = ios.labelPrimary
                                    ),
                                    cursorBrush = SolidColor(ios.accentTint),
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                            if (searchQuery.isNotEmpty()) {
                                Spacer(Modifier.width(4.dp))
                                Icon(
                                    imageVector = Icons.Rounded.Cancel,
                                    contentDescription = "Clear search",
                                    tint = ios.labelSecondary,
                                    modifier = Modifier
                                        .size(16.dp)
                                        .clickable { searchState.setTextAndPlaceCursorAtEnd("") }
                                )
                            }
                        }

                        LazyRow(
                            modifier = Modifier.weight(0.58f),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            item(key = "filter_in_progress_compact") {
                                Surface(
                                    onClick = { onlyInProgress = !onlyInProgress },
                                    shape = RoundedCornerShape(50),
                                    color = if (onlyInProgress) AliveOrange else ios.cardSurface,
                                    border = if (onlyInProgress) null else BorderStroke(0.5.dp, AliveOrange.copy(alpha = 0.55f))
                                ) {
                                    Text(
                                        text = "In Progress",
                                        fontSize = 12.sp,
                                        lineHeight = 16.sp,
                                        fontWeight = if (onlyInProgress) FontWeight.Bold else FontWeight.Medium,
                                        color = if (onlyInProgress) Color.White else AliveOrange,
                                        maxLines = 1,
                                        softWrap = false,
                                        modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp)
                                    )
                                }
                            }
                            items(categories, key = { it }) { category ->
                                val isSelected = category == selectedCategory
                                Surface(
                                    onClick = { selectedCategory = category },
                                    shape = RoundedCornerShape(50),
                                    color = if (isSelected) AlivePurple else ios.cardSurface,
                                    border = if (isSelected) null else BorderStroke(0.5.dp, ios.separator.copy(alpha = 0.6f))
                                ) {
                                    Text(
                                        text = category,
                                        fontSize = 12.sp,
                                        lineHeight = 16.sp,
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                        color = if (isSelected) Color.White else ios.labelPrimary,
                                        maxLines = 1,
                                        softWrap = false,
                                        modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp)
                                    )
                                }
                            }
                        }
                    }
                } else {
                    // Portrait / Tablet: full-width Search Bar + Category Filter Pills
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(
                                start = adaptive.screenPaddingH,
                                end = adaptive.screenPaddingH,
                                top = 14.dp,
                                bottom = 8.dp
                            )
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(ios.segmentedTrack)
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Search,
                                contentDescription = "Search shows",
                                tint = ios.labelSecondary,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Box(modifier = Modifier.weight(1f)) {
                                if (searchQuery.isEmpty()) {
                                    Text(
                                        text = "Search shows or presenters",
                                        fontSize = 15.sp,
                                        lineHeight = 20.sp,
                                        color = ios.labelSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                BasicTextField(
                                    state = searchState,
                                    lineLimits = TextFieldLineLimits.SingleLine,
                                    textStyle = TextStyle(
                                        fontSize = 15.sp,
                                        lineHeight = 20.sp,
                                        color = ios.labelPrimary
                                    ),
                                    cursorBrush = SolidColor(ios.accentTint),
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                            if (searchQuery.isNotEmpty()) {
                                Spacer(Modifier.width(6.dp))
                                Icon(
                                    imageVector = Icons.Rounded.Cancel,
                                    contentDescription = "Clear search",
                                    tint = ios.labelSecondary,
                                    modifier = Modifier
                                        .size(18.dp)
                                        .clickable { searchState.setTextAndPlaceCursorAtEnd("") }
                                )
                            }
                        }
                    }

                    LazyRow(
                        contentPadding = PaddingValues(horizontal = adaptive.screenPaddingH, vertical = 4.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        item(key = "filter_in_progress") {
                            Surface(
                                onClick = { onlyInProgress = !onlyInProgress },
                                shape = RoundedCornerShape(50),
                                color = if (onlyInProgress) AliveOrange else ios.cardSurface,
                                border = if (onlyInProgress) null else BorderStroke(0.5.dp, AliveOrange.copy(alpha = 0.55f))
                            ) {
                                Text(
                                    text = "In Progress",
                                    fontSize = 12.sp,
                                    lineHeight = 16.sp,
                                    fontWeight = if (onlyInProgress) FontWeight.Bold else FontWeight.Medium,
                                    color = if (onlyInProgress) Color.White else AliveOrange,
                                    maxLines = 1,
                                    softWrap = false,
                                    modifier = Modifier.padding(horizontal = 13.dp, vertical = 7.dp)
                                )
                            }
                        }
                        items(categories, key = { it }) { category ->
                            val isSelected = category == selectedCategory
                            Surface(
                                onClick = { selectedCategory = category },
                                shape = RoundedCornerShape(50),
                                color = if (isSelected) AlivePurple else ios.cardSurface,
                                border = if (isSelected) null else BorderStroke(0.5.dp, ios.separator.copy(alpha = 0.6f))
                            ) {
                                Text(
                                    text = category,
                                    fontSize = 12.sp,
                                    lineHeight = 16.sp,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                    color = if (isSelected) Color.White else ios.labelPrimary,
                                    maxLines = 1,
                                    softWrap = false,
                                    modifier = Modifier.padding(horizontal = 13.dp, vertical = 7.dp)
                                )
                            }
                        }
                    }
                }

                Spacer(Modifier.height(6.dp))

                when {
                    uiState.programsCatalog.isEmpty() && uiState.guideError != null -> {
                        Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                            IosGroupedCard(modifier = Modifier.widthIn(max = 460.dp)) {
                                Column(
                                    modifier = Modifier.fillMaxWidth().padding(24.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Text(
                                        text = "Unable to Load Programs",
                                        fontSize = 17.sp,
                                        lineHeight = 22.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = ios.labelPrimary
                                    )
                                    Spacer(Modifier.height(6.dp))
                                    Text(
                                        text = uiState.guideError,
                                        fontSize = 14.sp,
                                        lineHeight = 20.sp,
                                        color = ios.labelSecondary,
                                        textAlign = TextAlign.Center
                                    )
                                    Spacer(Modifier.height(16.dp))
                                    Button(
                                        onClick = onRefreshCatalog,
                                        shape = RoundedCornerShape(10.dp),
                                        colors = ButtonDefaults.buttonColors(containerColor = AlivePurple)
                                    ) {
                                        Text("Try Again", fontWeight = FontWeight.SemiBold)
                                    }
                                }
                            }
                        }
                    }
                    else -> {
                        PullToRefreshBox(
                            isRefreshing = uiState.isUserRefreshingGuide,
                            onRefresh = {
                                performSubtleHaptic(view)
                                onPullRefreshCatalog()
                            },
                            modifier = Modifier.fillMaxSize()
                        ) {
                            LazyVerticalGrid(
                                columns = GridCells.Fixed(adaptive.guideColumns),
                                modifier = Modifier.fillMaxSize(),
                                contentPadding = PaddingValues(
                                    start = adaptive.screenPaddingH,
                                    end = adaptive.screenPaddingH,
                                    top = 4.dp,
                                    bottom = 28.dp
                                ),
                                horizontalArrangement = Arrangement.spacedBy(adaptive.cardGap),
                                verticalArrangement = Arrangement.spacedBy(adaptive.cardGap)
                            ) {
                                // Subtle Offline Cache Status / Background Refresh Progress Strip
                                item(
                                    key = "cache_status_strip",
                                    span = { GridItemSpan(maxLineSpan) }
                                ) {
                                    OfflineCacheStatusBar(
                                        stats = uiState.cacheStats,
                                        totalShown = filteredPrograms.size
                                    )
                                }

                                if (uiState.onDemandQueue.isNotEmpty()) {
                                    item(
                                        key = "my_queue_banner",
                                        span = { GridItemSpan(maxLineSpan) }
                                    ) {
                                        IosGroupedCard {
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .clickable {
                                                        performSubtleHaptic(view)
                                                        onOpenQueue()
                                                    }
                                                    .padding(horizontal = 16.dp, vertical = 12.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Icon(
                                                    imageVector = Icons.AutoMirrored.Rounded.QueueMusic,
                                                    contentDescription = null,
                                                    tint = AliveMagenta,
                                                    modifier = Modifier.size(22.dp)
                                                )
                                                Spacer(Modifier.width(10.dp))
                                                val qCount = uiState.onDemandQueue.size
                                                val qLabel = if (qCount == 1) "1 episode queued" else "$qCount episodes queued"
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Text(
                                                        text = "My Queue",
                                                        fontSize = 15.sp,
                                                        fontWeight = FontWeight.SemiBold,
                                                        color = ios.labelPrimary
                                                    )
                                                    Text(
                                                        text = qLabel,
                                                        fontSize = 12.sp,
                                                        color = ios.labelSecondary,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                }
                                                Icon(
                                                    imageVector = Icons.Rounded.ChevronRight,
                                                    contentDescription = "Open My Queue",
                                                    tint = ios.labelTertiary
                                                )
                                            }
                                        }
                                    }
                                }

                                if (uiState.downloadedEpisodes.isNotEmpty()) {
                                    item(
                                        key = "downloaded_episodes_banner",
                                        span = { GridItemSpan(maxLineSpan) }
                                    ) {
                                        IosGroupedCard {
                                            Row(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .clickable {
                                                        performSubtleHaptic(view)
                                                        onOpenDownloads()
                                                    }
                                                    .padding(horizontal = 16.dp, vertical = 12.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Icon(
                                                    imageVector = Icons.Rounded.OfflinePin,
                                                    contentDescription = null,
                                                    tint = AlivePurple,
                                                    modifier = Modifier.size(22.dp)
                                                )
                                                Spacer(Modifier.width(10.dp))
                                                val episodeCount = uiState.downloadedEpisodes.size
                                                val countLabel = if (episodeCount == 1) "1 episode" else "$episodeCount episodes"
                                                Column(modifier = Modifier.weight(1f)) {
                                                    Text(
                                                        text = "Downloaded Podcasts",
                                                        fontSize = 15.sp,
                                                        fontWeight = FontWeight.SemiBold,
                                                        color = ios.labelPrimary
                                                    )
                                                    Text(
                                                        text = countLabel,
                                                        fontSize = 12.sp,
                                                        color = ios.labelSecondary,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                }
                                                Icon(
                                                    imageVector = Icons.Rounded.ChevronRight,
                                                    contentDescription = "Manage downloaded podcasts",
                                                    tint = ios.labelTertiary
                                                )
                                            }
                                        }
                                    }
                                }

                                val continueEntry = uiState.continueListening
                                if (continueEntry != null &&
                                    !(uiState.activeOnDemandClip?.id == continueEntry.clip.id && uiState.isOnDemandPlaying)
                                ) {
                                    item(
                                        key = "continue_listening_card",
                                        span = { GridItemSpan(maxLineSpan) }
                                    ) {
                                        ContinueListeningCard(
                                            entry = continueEntry,
                                            onResume = {
                                                performSubtleHaptic(view)
                                                onResumeContinueListening()
                                            },
                                            onOpenShow = {
                                                if (continueEntry.showId.isNotBlank()) {
                                                    onSelectProgram(continueEntry.showId)
                                                }
                                            },
                                            onDismiss = onDismissContinueListening
                                        )
                                    }
                                }

                                if (filteredPrograms.isEmpty()) {
                                    item(
                                        key = "no_matches",
                                        span = { GridItemSpan(maxLineSpan) }
                                    ) {
                                        Column(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(vertical = 36.dp, horizontal = 24.dp),
                                            horizontalAlignment = Alignment.CenterHorizontally
                                        ) {
                                            Text(
                                                text = when {
                                                    onlyInProgress && searchQuery.isBlank() ->
                                                        "No in-progress shows right now."
                                                    selectedCategory == "Favourites" && searchQuery.isBlank() ->
                                                        "Tap the star on any show to save your favourites here."
                                                    else ->
                                                        "No shows match your filter."
                                                },
                                                fontSize = 15.sp,
                                                lineHeight = 20.sp,
                                                color = ios.labelSecondary,
                                                textAlign = TextAlign.Center
                                            )
                                            if (selectedCategory != "All" || onlyInProgress || searchQuery.isNotBlank()) {
                                                Spacer(Modifier.height(14.dp))
                                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                                    Button(
                                                        onClick = {
                                                            performSubtleHaptic(view)
                                                            selectedCategory = "All"
                                                            onlyInProgress = false
                                                            searchState.setTextAndPlaceCursorAtEnd("")
                                                        },
                                                        shape = RoundedCornerShape(10.dp),
                                                        colors = ButtonDefaults.buttonColors(containerColor = AlivePurple)
                                                    ) {
                                                        Text(
                                                            text = "Reset Filters",
                                                            fontSize = 13.sp,
                                                            fontWeight = FontWeight.SemiBold,
                                                            color = Color.White
                                                        )
                                                    }
                                                    if (searchQuery.isNotBlank()) {
                                                        androidx.compose.material3.TextButton(
                                                            onClick = {
                                                                performSubtleHaptic(view)
                                                                searchState.setTextAndPlaceCursorAtEnd("")
                                                            }
                                                        ) {
                                                            Text(
                                                                text = "Clear Search",
                                                                fontSize = 13.sp,
                                                                fontWeight = FontWeight.SemiBold,
                                                                color = AlivePurple
                                                            )
                                                        }
                                                    }
                                                }
                                            }
                                        }
                                    }
                                } else {
                                    itemsIndexed(
                                        items = filteredPrograms,
                                        key = { index, item -> "${item.id}#$index" }
                                    ) { index, program ->
                                        val isOnAir = isProgramCurrentlyOnAir(program, uiState.stationNow?.currentProgram)
                                        val accent = if (isOnAir) AliveMagenta else AliveBrandColors[index % AliveBrandColors.size]
                                        ProgramDirectoryCard(
                                            program = program,
                                            accentColor = accent,
                                            isOnAirNow = isOnAir,
                                            isFavourite = program.id in uiState.favouriteShowIds,
                                            isInProgress = program.id in inProgressShowIds,
                                            onToggleFavourite = {
                                                performSubtleHaptic(view)
                                                onToggleFavourite(program.id)
                                            },
                                            onClick = { onSelectProgram(program.id) }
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
}

@Composable
private fun OfflineCacheStatusBar(
    stats: CacheStats,
    totalShown: Int
) {
    val ios = LocalIosColors.current
    val updatedLabel = remember(stats.lastUpdatedEpochMs) {
        stats.lastUpdatedEpochMs?.let { ts ->
            val fmt = SimpleDateFormat("d MMM, h:mm a", Locale.ENGLISH)
            "Updated ${fmt.format(Date(ts))}"
        }
    }
    val pct = (stats.syncProgress.coerceIn(0f, 1f) * 100f).toInt()

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 2.dp)
    ) {
        AnimatedVisibility(
            visible = stats.isSyncing,
            enter = expandVertically(animationSpec = tween(260, easing = FastOutSlowInEasing)) +
                    fadeIn(animationSpec = tween(220)),
            exit = shrinkVertically(animationSpec = tween(220, easing = FastOutSlowInEasing)) +
                    fadeOut(animationSpec = tween(180))
        ) {
            IosGroupedCard(
                modifier = Modifier.padding(bottom = 8.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        AliveLogoLoadingIndicator(
                            size = 48.dp,
                            strokeWidth = 3.dp,
                            progress = stats.syncProgress
                        )
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Downloading Program List",
                                    fontSize = 14.sp,
                                    lineHeight = 19.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = ios.labelPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = "$pct%",
                                    fontSize = 12.sp,
                                    lineHeight = 16.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = ios.accentTint
                                )
                            }
                            if (!stats.syncStatusMessage.isNullOrBlank()) {
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    text = stats.syncStatusMessage,
                                    fontSize = 12.sp,
                                    lineHeight = 16.sp,
                                    color = ios.labelSecondary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Spacer(Modifier.height(8.dp))
                            AliveGradientProgressBar(
                                progress = stats.syncProgress,
                                height = 5.dp
                            )
                        }
                    }
                }
            }
        }

        if (!stats.isSyncing) {
            val summary = buildString {
                append("$totalShown shows")
                if (updatedLabel != null) append(" • $updatedLabel")
            }
            Text(
                text = summary,
                fontSize = 12.sp,
                lineHeight = 16.sp,
                color = ios.labelSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

@Composable
private fun ContinueListeningCard(
    entry: ContinueListeningEntry,
    onResume: () -> Unit,
    onOpenShow: () -> Unit,
    onDismiss: () -> Unit
) {
    val ios = LocalIosColors.current
    val heading = remember(entry.clip.title, entry.showName) {
        entry.clip.displayTitleForShow(entry.showName)
    }
    val progressFraction = remember(entry.positionMs, entry.durationMs) {
        if (entry.durationMs > 0L) {
            (entry.positionMs.toFloat() / entry.durationMs.toFloat()).coerceIn(0.02f, 0.98f)
        } else {
            0.15f
        }
    }
    val remainingLabel = remember(entry.positionMs, entry.durationMs) {
        if (entry.durationMs > entry.positionMs && entry.durationMs > 0L) {
            "${formatDurationMs(entry.durationMs - entry.positionMs)} left"
        } else {
            "Resume at ${formatDurationMs(entry.positionMs)}"
        }
    }

    IosGroupedCard(
        modifier = Modifier
            .padding(bottom = 2.dp)
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onOpenShow)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(AliveMagenta)
                        .clickable(onClick = onResume),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.PlayArrow,
                        contentDescription = "Resume episode",
                        tint = Color.White,
                        modifier = Modifier.size(22.dp)
                    )
                }
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "CONTINUE LISTENING",
                        fontSize = 10.sp,
                        lineHeight = 13.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 0.6.sp,
                        color = AliveMagenta,
                        maxLines = 1,
                        softWrap = false
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = heading,
                        fontSize = 14.sp,
                        lineHeight = 19.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = ios.labelPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = remainingLabel,
                        fontSize = 12.sp,
                        lineHeight = 16.sp,
                        color = ios.labelSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.size(30.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Dismiss continue listening",
                        tint = ios.labelTertiary,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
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
                        .fillMaxHeight()
                        .fillMaxWidth(progressFraction)
                        .clip(RoundedCornerShape(50))
                        .background(AliveMagenta)
                )
            }
        }
    }
}

@Composable
private fun ProgramDirectoryCard(
    program: ProgramCatalogItem,
    accentColor: Color,
    isOnAirNow: Boolean,
    isFavourite: Boolean,
    isInProgress: Boolean = false,
    onToggleFavourite: () -> Unit,
    onClick: () -> Unit
) {
    val ios = LocalIosColors.current
    val adaptive = LocalAdaptiveLayout.current
    val context = LocalContext.current
    val resolveImage = LocalImageModelResolver.current
    val showImageModel = remember(program.imageUrl, resolveImage) { resolveImage(program.imageUrl) }

    // Uniform fixed card height across every show card in 1-, 2-, and 3-column layouts
    // for seamless grid continuity and visual rhythm.
    val uniformCardHeight = if (adaptive.isCompactHeight) 118.dp else 130.dp
    val cardShape = RoundedCornerShape(16.dp)
    val cardBg = if (isOnAirNow) {
        AliveMagenta.copy(alpha = 0.08f).compositeOver(ios.cardSurface)
    } else {
        ios.cardSurface
    }

    val scheduleSummary = remember(program.scheduleSlots) {
        val grouped = ScheduleMatcher.groupScheduleSlots(program.scheduleSlots)
        when {
            grouped.isEmpty() -> "Alive 90.5FM"
            grouped.size == 1 -> grouped.first().formattedLabel()
            else -> {
                val distinctDayLabels = grouped.map { it.dayRangeLabel }.filter { it.isNotBlank() }.distinct()
                if (distinctDayLabels.size == 1) {
                    val starts = grouped.mapNotNull { g ->
                        ScheduleMatcher.formatTo12HourTime(g.startTime)
                            .ifBlank { g.startTime.trim() }
                            .takeIf { it.isNotBlank() }
                    }.distinct()
                    if (starts.isNotEmpty()) {
                        "${distinctDayLabels.first()} • ${starts.joinToString(", ")}"
                    } else {
                        distinctDayLabels.first()
                    }
                } else {
                    distinctDayLabels.joinToString(" • ")
                }
            }
        }
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .height(uniformCardHeight)
            .clip(cardShape)
            .clickable(onClick = onClick),
        shape = cardShape,
        color = cardBg,
        border = if (isOnAirNow) BorderStroke(1.5.dp, AliveMagenta.copy(alpha = 0.8f)) else null,
        tonalElevation = 0.dp,
        shadowElevation = if (isOnAirNow) 2.dp else 0.dp
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = adaptive.cardPaddingH, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Uniform Show Artwork Thumbnail with overlaid ON AIR pill when live
            Box(
                modifier = Modifier
                    .size(if (adaptive.isCompactHeight) 62.dp else 68.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(
                        Brush.linearGradient(listOf(accentColor.copy(alpha = 0.85f), AlivePurple))
                    ),
                contentAlignment = Alignment.Center
            ) {
                if (showImageModel != null) {
                    AsyncImage(
                        model = buildSafeImageRequest(context, showImageModel),
                        contentDescription = program.name,
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop
                    )
                } else {
                    Image(
                        painter = painterResource(id = R.drawable.alive_logo),
                        contentDescription = program.name,
                        modifier = Modifier
                            .fillMaxWidth(0.82f)
                            .clip(RoundedCornerShape(8.dp))
                            .background(Color.White.copy(alpha = 0.94f))
                            .padding(5.dp),
                        contentScale = ContentScale.Fit
                    )
                }

                if (isOnAirNow) {
                    Row(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .background(AliveMagenta.copy(alpha = 0.92f))
                            .padding(vertical = 2.5.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        PulsingLiveDot(color = Color.White, size = 4.dp)
                        Spacer(Modifier.width(3.dp))
                        Text(
                            text = "ON AIR",
                            fontSize = 8.sp,
                            lineHeight = 10.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 0.4.sp,
                            color = Color.White,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }

            Spacer(Modifier.width(13.dp))

            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight(),
                verticalArrangement = Arrangement.Center
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = program.name,
                        fontSize = 15.sp,
                        lineHeight = 19.sp,
                        fontWeight = FontWeight.Bold,
                        color = ios.labelPrimary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (isInProgress) {
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = AliveOrange.copy(alpha = 0.16f)
                        ) {
                            Text(
                                text = "In Progress",
                                fontSize = 10.sp,
                                lineHeight = 13.sp,
                                fontWeight = FontWeight.Bold,
                                color = AliveOrange,
                                maxLines = 1,
                                softWrap = false,
                                modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                            )
                        }
                    }
                }

                if (program.showType.isNotBlank()) {
                    Spacer(Modifier.height(4.dp))
                    ShowTypeBadge(showType = program.showType, compact = true)
                }

                Spacer(Modifier.height(4.dp))
                Text(
                    text = scheduleSummary,
                    fontSize = 12.sp,
                    lineHeight = 15.sp,
                    fontWeight = FontWeight.Medium,
                    color = accentColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                if (program.presenters.isNotEmpty()) {
                    Spacer(Modifier.height(3.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        val thumbPresenters = program.presenters.filter { it.allPhotos.isNotEmpty() }.take(3)
                        if (thumbPresenters.isNotEmpty()) {
                            Row(horizontalArrangement = Arrangement.spacedBy((-5).dp)) {
                                thumbPresenters.forEach { p ->
                                    val pModel = remember(p.photoUrl, resolveImage) { resolveImage(p.photoUrl) }
                                    AsyncImage(
                                        model = buildSafeImageRequest(context, pModel),
                                        contentDescription = p.name,
                                        modifier = Modifier
                                            .size(17.dp)
                                            .clip(CircleShape)
                                            .border(1.dp, ios.cardSurface, CircleShape),
                                        contentScale = ContentScale.Crop,
                                        alignment = Alignment.TopCenter
                                    )
                                }
                            }
                            Spacer(Modifier.width(6.dp))
                        }
                        Text(
                            text = program.presenters.joinToString(", ") { it.name },
                            fontSize = 11.sp,
                            lineHeight = 15.sp,
                            color = ios.labelSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            Spacer(Modifier.width(4.dp))

            IconButton(
                onClick = onToggleFavourite,
                modifier = Modifier
                    .size(32.dp)
                    .semantics {
                        stateDescription = if (isFavourite) "Favourited" else "Not favourited"
                    }
            ) {
                Icon(
                    imageVector = if (isFavourite) Icons.Rounded.Star else Icons.Rounded.StarOutline,
                    contentDescription = if (isFavourite) "Remove ${program.name} from favourites" else "Add ${program.name} to favourites",
                    tint = if (isFavourite) AliveOrange else ios.labelTertiary,
                    modifier = Modifier.size(19.dp)
                )
            }

            Icon(
                imageVector = Icons.Rounded.ChevronRight,
                contentDescription = "Open show",
                tint = ios.labelTertiary,
                modifier = Modifier.size(19.dp)
            )
        }
    }
}