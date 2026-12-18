package au.com.alive905.radio.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarOutline
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import au.com.alive905.radio.data.ProgramInfo
import au.com.alive905.radio.data.ScheduleMatcher
import au.com.alive905.radio.ui.RadioUiState
import au.com.alive905.radio.ui.theme.AliveBrandColors
import au.com.alive905.radio.ui.theme.AliveMagenta
import au.com.alive905.radio.ui.theme.AliveOrange
import au.com.alive905.radio.ui.theme.AlivePurple
import au.com.alive905.radio.ui.theme.LocalIosColors
import coil.compose.AsyncImage
import kotlinx.coroutines.delay
import kotlin.time.Duration.Companion.minutes

@Composable
internal fun IosProgramGuideTab(
    uiState: RadioUiState,
    onSelectDay: (String) -> Unit,
    onRefresh: () -> Unit,
    onPullRefresh: () -> Unit,
    onListenLive: () -> Unit,
    onOpenProgramInfo: (ProgramInfo?) -> Unit,
    onToggleFavourite: (String) -> Unit
) {
    val ios = LocalIosColors.current
    val adaptive = LocalAdaptiveLayout.current
    val view = LocalView.current
    val days = listOf("Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday", "Sunday")

    // Lightweight 1-minute tick while Program Guide is visible so ON AIR NOW shifts cleanly across hour boundaries
    var clockTick by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(1.minutes)
            clockTick++
        }
    }

    val currentSydneyDay = remember(clockTick, uiState.todayDayName) {
        ScheduleMatcher.currentSydneyDayName()
    }
    val shows = uiState.guideByDay[uiState.selectedDay].orEmpty()
    val onAirIndex = remember(uiState.selectedDay, shows, uiState.stationNow?.currentProgram, clockTick) {
        ScheduleMatcher.findOnAirShowIndex(
            selectedDay = uiState.selectedDay,
            shows = shows,
            currentProgram = uiState.stationNow?.currentProgram
        )
    }

    val gridState = rememberLazyGridState()
    var hasAutoScrolled by remember(uiState.selectedDay) { mutableStateOf(false) }

    // Scroll once to the currently On-Air show when opening Today (index + 1 accounts for section header)
    LaunchedEffect(uiState.selectedDay, onAirIndex, shows.size) {
        if (!hasAutoScrolled && onAirIndex >= 0 && shows.isNotEmpty()) {
            hasAutoScrolled = true
            gridState.animateScrollToItem(index = onAirIndex + 1, scrollOffset = -16)
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        // Authentic iOS UISegmentedControl Day Selector (centered max-width on very large tablets)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(
                    horizontal = adaptive.screenPaddingH,
                    vertical = if (adaptive.isCompactHeight) 10.dp else 14.dp
                ),
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 760.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(ios.segmentedTrack)
                    .padding(4.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    days.forEach { day ->
                        val selected = day.equals(uiState.selectedDay, ignoreCase = true)
                        val isToday = day.equals(currentSydneyDay, ignoreCase = true)
                        val label = if (adaptive.windowWidth >= 760.dp) day else day.take(3)
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .then(
                                    if (selected) {
                                        Modifier.shadow(
                                            elevation = 1.5.dp,
                                            shape = RoundedCornerShape(8.dp)
                                        )
                                    } else {
                                        Modifier
                                    }
                                )
                                .clip(RoundedCornerShape(8.dp))
                                .clipToBounds()
                                .background(if (selected) ios.segmentedThumb else Color.Transparent)
                                .clickable {
                                    performSubtleHaptic(view)
                                    onSelectDay(day)
                                }
                                .padding(
                                    horizontal = 2.dp,
                                    vertical = if (adaptive.isCompactHeight) 7.dp else 9.dp
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(
                                    text = label,
                                    fontSize = if (adaptive.windowWidth >= 760.dp) 12.sp else 11.sp,
                                    lineHeight = 14.sp,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                    color = if (selected) (if (ios.isDark) Color.White else ios.accentTint) else ios.labelPrimary,
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Clip
                                )
                                Spacer(Modifier.height(3.dp))
                                Box(
                                    modifier = Modifier
                                        .size(5.dp)
                                        .clip(CircleShape)
                                        .background(if (isToday) AliveMagenta else Color.Transparent)
                                )
                            }
                        }
                    }
                }
            }
        }

        when {
            uiState.isLoadingGuide -> {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.padding(24.dp)
                    ) {
                        AliveLogoLoadingIndicator(
                            size = 92.dp,
                            strokeWidth = 4.5.dp
                        )
                        Spacer(Modifier.height(16.dp))
                        Text(
                            text = "Downloading program guide…",
                            fontSize = 16.sp,
                            lineHeight = 22.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = ios.labelPrimary,
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }
            uiState.guideError != null -> {
                Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                    IosGroupedCard(modifier = Modifier.widthIn(max = 460.dp)) {
                        Column(
                            modifier = Modifier.fillMaxWidth().padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = "Unable to Load Schedule",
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
                                onClick = onRefresh,
                                shape = RoundedCornerShape(10.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = AlivePurple)
                            ) {
                                Text("Try Again", fontWeight = FontWeight.SemiBold)
                            }
                            if (!uiState.selectedDay.equals(uiState.todayDayName, ignoreCase = true)) {
                                Spacer(Modifier.height(6.dp))
                                TextButton(onClick = { onSelectDay(uiState.todayDayName) }) {
                                    Text("Jump to Today (${uiState.todayDayName})", color = AlivePurple)
                                }
                            }
                        }
                    }
                }
            }
            else -> {
                if (shows.isEmpty()) {
                    Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = "No shows listed for ${uiState.selectedDay}",
                                fontSize = 15.sp,
                                lineHeight = 20.sp,
                                color = ios.labelSecondary,
                                textAlign = TextAlign.Center
                            )
                            Spacer(Modifier.height(10.dp))
                            TextButton(onClick = onRefresh) {
                                Text("Refresh", color = ios.accentTint, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                } else {
                    PullToRefreshBox(
                        isRefreshing = uiState.isUserRefreshingGuide,
                        onRefresh = {
                            performSubtleHaptic(view)
                            onPullRefresh()
                        },
                        modifier = Modifier.fillMaxSize()
                    ) {
                        LazyVerticalGrid(
                            columns = GridCells.Fixed(adaptive.guideColumns),
                            state = gridState,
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
                            item(
                                key = "section_header",
                                span = { GridItemSpan(maxLineSpan) }
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(top = 2.dp, bottom = 2.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    IosSectionHeader(
                                        title = "${uiState.selectedDay} Schedule",
                                        modifier = Modifier.weight(1f)
                                    )
                                    if (!uiState.selectedDay.equals(currentSydneyDay, ignoreCase = true)) {
                                        Spacer(Modifier.width(8.dp))
                                        Text(
                                            text = "Jump to Live",
                                            fontSize = 12.sp,
                                            lineHeight = 16.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = AliveMagenta,
                                            maxLines = 1,
                                            softWrap = false,
                                            modifier = Modifier
                                                .clickable { onSelectDay(currentSydneyDay) }
                                                .padding(horizontal = 8.dp, vertical = 4.dp)
                                        )
                                    }
                                }
                            }

                            itemsIndexed(
                                items = shows,
                                key = { index, item -> "${uiState.selectedDay}#${item.programId.ifBlank { item.name }}#${item.startTime}#$index" },
                                span = { index, _ ->
                                    // Highlighted ON AIR NOW card spans full width across columns
                                    if (index == onAirIndex) GridItemSpan(maxLineSpan) else GridItemSpan(1)
                                }
                            ) { index, show ->
                                val isOnAir = index == onAirIndex
                                val accent = if (isOnAir) AliveMagenta else AliveBrandColors[index % AliveBrandColors.size]
                                val showKey = show.programId.takeIf { it.isNotBlank() }
                                    ?: ScheduleMatcher.normalizeTitle(show.name)
                                IosProgramItemCard(
                                    show = show,
                                    dayName = uiState.selectedDay,
                                    accentColor = accent,
                                    isOnAirNow = isOnAir,
                                    isFavourite = showKey in uiState.favouriteShowIds,
                                    onToggleFavourite = {
                                        performSubtleHaptic(view)
                                        onToggleFavourite(showKey)
                                    },
                                    onOpenShow = { onOpenProgramInfo(show) },
                                    onListenClick = {
                                        performSubtleHaptic(view)
                                        onListenLive()
                                    }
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
private fun IosProgramItemCard(
    show: ProgramInfo,
    dayName: String,
    accentColor: Color,
    isOnAirNow: Boolean,
    isFavourite: Boolean,
    onToggleFavourite: () -> Unit,
    onOpenShow: () -> Unit,
    onListenClick: () -> Unit
) {
    val ios = LocalIosColors.current
    val adaptive = LocalAdaptiveLayout.current
    val context = LocalContext.current
    val resolveImage = LocalImageModelResolver.current
    val resolvedShowImage = remember(show.imageUrl, resolveImage) { resolveImage(show.imageUrl) }

    // Fully opaque composited tint so elevation shadows never bleed through the card surface
    val cardBg = if (isOnAirNow) {
        AliveMagenta.copy(alpha = 0.09f).compositeOver(ios.cardSurface)
    } else {
        ios.cardSurface
    }

    val cardShape = RoundedCornerShape(14.dp)

    val timeLabel = remember(show.startTime, show.endTime) {
        val startFormatted = ScheduleMatcher.formatTo12HourTime(show.startTime)
            .ifBlank { show.startTime }
        val endFormatted = ScheduleMatcher.formatTo12HourTime(show.endTime)
            .ifBlank { show.endTime }
        listOf(startFormatted, endFormatted)
            .filter { it.isNotBlank() }
            .joinToString(" – ")
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(cardShape)
            .clickable(onClick = onOpenShow),
        shape = cardShape,
        color = cardBg,
        border = if (isOnAirNow) BorderStroke(1.5.dp, AliveMagenta.copy(alpha = 0.85f)) else null,
        tonalElevation = 0.dp,
        shadowElevation = if (isOnAirNow) 3.dp else 0.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = adaptive.cardPaddingH, vertical = adaptive.cardPaddingV)
        ) {
            if (isOnAirNow) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(AliveMagenta)
                            .padding(horizontal = 9.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        PulsingLiveDot(color = Color.White, size = 6.dp)
                        Spacer(Modifier.width(5.dp))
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

                    Surface(
                        onClick = onListenClick,
                        shape = RoundedCornerShape(50),
                        color = AlivePurple
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 11.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.PlayArrow,
                                contentDescription = "Listen live",
                                tint = Color.White,
                                modifier = Modifier.size(15.dp)
                            )
                            Spacer(Modifier.width(3.dp))
                            Text(
                                text = "Listen",
                                fontSize = 11.sp,
                                lineHeight = 14.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color.White,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                }
                Spacer(Modifier.height(12.dp))
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .width(if (isOnAirNow) 5.dp else 4.dp)
                        .height(if (isOnAirNow) 52.dp else 44.dp)
                        .clip(CircleShape)
                        .background(accentColor)
                )
                Spacer(Modifier.width(12.dp))
                if (resolvedShowImage != null) {
                    AsyncImage(
                        model = buildSafeImageRequest(context, resolvedShowImage),
                        contentDescription = show.name,
                        modifier = Modifier
                            .size(if (isOnAirNow) 54.dp else 50.dp)
                            .clip(RoundedCornerShape(10.dp)),
                        contentScale = ContentScale.Crop
                    )
                    Spacer(Modifier.width(14.dp))
                }
                Column(modifier = Modifier.weight(1f)) {
                    val localTimeEquiv = remember(dayName, show.startTime, show.endTime) {
                        ScheduleMatcher.formatLocalTimeRangeEquivalent(dayName, show.startTime, show.endTime)
                    }
                    if (timeLabel.isNotBlank()) {
                        Text(
                            text = timeLabel,
                            fontSize = 12.sp,
                            lineHeight = 16.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = accentColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (!localTimeEquiv.isNullOrBlank()) {
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = localTimeEquiv,
                                fontSize = 11.sp,
                                lineHeight = 14.sp,
                                color = ios.labelSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Spacer(Modifier.height(4.dp))
                    }
                    Text(
                        text = show.name,
                        fontSize = if (isOnAirNow) 17.sp else 16.sp,
                        lineHeight = if (isOnAirNow) 23.sp else 22.sp,
                        fontWeight = if (isOnAirNow) FontWeight.Bold else FontWeight.SemiBold,
                        color = ios.labelPrimary,
                        softWrap = true
                    )
                    if (show.presenter.isNotBlank()) {
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = show.presenter,
                            fontSize = 13.sp,
                            lineHeight = 19.sp,
                            fontWeight = if (isOnAirNow) FontWeight.Medium else FontWeight.Normal,
                            color = if (isOnAirNow) ios.labelPrimary.copy(alpha = 0.8f) else ios.labelSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (show.showType.isNotBlank()) {
                        Spacer(Modifier.height(6.dp))
                        ShowTypeBadge(
                            showType = show.showType,
                            compact = true
                        )
                    }
                    if (show.description.isNotBlank()) {
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = show.description,
                            fontSize = 12.sp,
                            lineHeight = 16.sp,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            color = ios.labelSecondary
                        )
                    }
                }
                IconButton(
                    onClick = onToggleFavourite,
                    modifier = Modifier
                        .size(34.dp)
                        .semantics {
                            stateDescription = if (isFavourite) "Favourited" else "Not favourited"
                        }
                ) {
                    Icon(
                        imageVector = if (isFavourite) Icons.Rounded.Star else Icons.Rounded.StarOutline,
                        contentDescription = if (isFavourite) "Remove ${show.name} from favourites" else "Add ${show.name} to favourites",
                        tint = if (isFavourite) AliveOrange else ios.labelTertiary,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }
    }
}