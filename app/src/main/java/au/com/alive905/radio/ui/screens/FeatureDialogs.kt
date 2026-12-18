package au.com.alive905.radio.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Launch
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.CellTower
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DragHandle
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.text.TextStyle
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import android.os.Looper
import android.os.Handler
import android.media.RingtoneManager
import android.media.Ringtone
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.zIndex
import au.com.alive905.radio.data.QueuedEpisodeItem
import au.com.alive905.radio.data.SavedSongEntry
import au.com.alive905.radio.data.EpisodeBookmark
import au.com.alive905.radio.data.ListeningStats
import au.com.alive905.radio.data.WakeUpAlarmConfig
import au.com.alive905.radio.ui.theme.AliveCyan
import au.com.alive905.radio.ui.theme.AliveMagenta
import au.com.alive905.radio.ui.theme.AliveOrange
import au.com.alive905.radio.ui.theme.AlivePurple
import au.com.alive905.radio.ui.theme.LocalIosColors
import java.util.Locale

@Composable
internal fun MyQueueDialog(
    queue: List<QueuedEpisodeItem>,
    downloadedClipIds: Set<String> = emptySet(),
    onPlayItem: (QueuedEpisodeItem) -> Unit,
    onMoveItem: (Int, Int) -> Unit,
    onRemoveItem: (String) -> Unit,
    onClearQueue: () -> Unit,
    onDownloadAllQueue: (List<QueuedEpisodeItem>) -> Unit = {},
    onDismiss: () -> Unit
) {
    val ios = LocalIosColors.current
    val view = LocalView.current
    val density = LocalDensity.current
    val rowSwapThresholdPx = with(density) { 54.dp.toPx() }
    val latestQueue by rememberUpdatedState(queue)
    var draggingClipId by remember { mutableStateOf<String?>(null) }
    var dragDeltaY by remember { mutableFloatStateOf(0f) }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = ios.cardSurface,
            border = BorderStroke(0.5.dp, ios.separator.copy(alpha = 0.55f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(20.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.QueueMusic,
                        contentDescription = null,
                        tint = AlivePurple,
                        modifier = Modifier.size(24.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "My Queue (${queue.size})",
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        color = ios.labelPrimary,
                        modifier = Modifier.weight(1f)
                    )
                    if (queue.isNotEmpty()) {
                        TextButton(onClick = { performSubtleHaptic(view); onClearQueue() }) {
                            Text("Clear", color = AliveMagenta, fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
                        }
                    }
                }

                Spacer(Modifier.height(6.dp))
                Text(
                    text = "Episodes play in order across different shows. Drag the handle or use arrows to reorder.",
                    fontSize = 12.sp,
                    lineHeight = 17.sp,
                    color = ios.labelSecondary
                )
                Spacer(Modifier.height(6.dp))
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = if (queue.isNotEmpty()) AlivePurple.copy(alpha = 0.14f) else ios.secondaryFill.copy(alpha = 0.6f)
                ) {
                    Text(
                        text = if (queue.isNotEmpty()) {
                            "Auto-Advance: Next episode in My Queue"
                        } else {
                            "Auto-Advance: Next episode in current show"
                        },
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = if (queue.isNotEmpty()) ios.accentTint else ios.labelSecondary,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
                Spacer(Modifier.height(12.dp))

                if (queue.isEmpty()) {
                    Text(
                        text = "Your queue is empty. Open any show and tap the + Queue icon on an On-Demand episode to line up multiple shows back to back.",
                        fontSize = 13.sp,
                        lineHeight = 19.sp,
                        color = ios.labelSecondary,
                        modifier = Modifier.padding(vertical = 10.dp)
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f, fill = false)
                            .heightIn(max = 340.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        itemsIndexed(queue, key = { _, item -> item.clip.id }) { index, item ->
                            val isDraggingThis = draggingClipId == item.clip.id
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = if (isDraggingThis) {
                                    AlivePurple.copy(alpha = 0.16f)
                                } else {
                                    ios.secondaryFill.copy(alpha = 0.45f)
                                },
                                border = if (isDraggingThis) {
                                    BorderStroke(1.dp, AlivePurple.copy(alpha = 0.6f))
                                } else {
                                    null
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .zIndex(if (isDraggingThis) 1f else 0f)
                                    .graphicsLayer {
                                        translationY = if (isDraggingThis) dragDeltaY else 0f
                                    }
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            performSubtleHaptic(view)
                                            onPlayItem(item)
                                        }
                                        .padding(horizontal = 8.dp, vertical = 9.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(30.dp)
                                            .pointerInput(item.clip.id) {
                                                detectVerticalDragGestures(
                                                    onDragStart = {
                                                        performSubtleHaptic(view)
                                                        draggingClipId = item.clip.id
                                                        dragDeltaY = 0f
                                                    },
                                                    onDragEnd = {
                                                        draggingClipId = null
                                                        dragDeltaY = 0f
                                                    },
                                                    onDragCancel = {
                                                        draggingClipId = null
                                                        dragDeltaY = 0f
                                                    },
                                                    onVerticalDrag = { change, dragAmount ->
                                                        change.consume()
                                                        dragDeltaY += dragAmount
                                                        val curIdx = latestQueue.indexOfFirst { it.clip.id == item.clip.id }
                                                        if (curIdx >= 0) {
                                                            if (dragDeltaY > rowSwapThresholdPx && curIdx < latestQueue.lastIndex) {
                                                                onMoveItem(curIdx, curIdx + 1)
                                                                dragDeltaY -= rowSwapThresholdPx
                                                                performSubtleHaptic(view)
                                                            } else if (dragDeltaY < -rowSwapThresholdPx && curIdx > 0) {
                                                                onMoveItem(curIdx, curIdx - 1)
                                                                dragDeltaY += rowSwapThresholdPx
                                                                performSubtleHaptic(view)
                                                            }
                                                        }
                                                    }
                                                )
                                            },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.DragHandle,
                                            contentDescription = "Drag to reorder",
                                            tint = if (isDraggingThis) AlivePurple else ios.labelSecondary,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                    Box(
                                        modifier = Modifier
                                            .size(30.dp)
                                            .clip(CircleShape)
                                            .background(AlivePurple.copy(alpha = 0.16f)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.PlayArrow,
                                            contentDescription = "Play queued episode",
                                            tint = ios.accentTint,
                                            modifier = Modifier.size(17.dp)
                                        )
                                    }
                                    Spacer(Modifier.width(8.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        if (index == 0) {
                                            Text(
                                                text = "UP NEXT",
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.Bold,
                                                letterSpacing = 0.5.sp,
                                                color = AliveOrange
                                            )
                                        }
                                        Text(
                                            text = item.clip.displayTitleForShow(item.showName),
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = ios.labelPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        val dur = if (item.clip.durationSeconds > 0.0) {
                                            formatDurationMs((item.clip.durationSeconds * 1000.0).toLong())
                                        } else {
                                            ""
                                        }
                                        val sub = listOf(item.showName, dur).filter { it.isNotBlank() }.joinToString(" • ")
                                        Text(
                                            text = sub,
                                            fontSize = 11.sp,
                                            color = ios.labelSecondary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    if (index > 0) {
                                        IconButton(
                                            onClick = { performSubtleHaptic(view); onMoveItem(index, index - 1) },
                                            modifier = Modifier.size(26.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.ArrowUpward,
                                                contentDescription = "Move up",
                                                tint = ios.labelSecondary,
                                                modifier = Modifier.size(15.dp)
                                            )
                                        }
                                    }
                                    if (index < queue.lastIndex) {
                                        IconButton(
                                            onClick = { performSubtleHaptic(view); onMoveItem(index, index + 1) },
                                            modifier = Modifier.size(26.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Rounded.ArrowDownward,
                                                contentDescription = "Move down",
                                                tint = ios.labelSecondary,
                                                modifier = Modifier.size(15.dp)
                                            )
                                        }
                                    }
                                    IconButton(
                                        onClick = { performSubtleHaptic(view); onRemoveItem(item.clip.id) },
                                        modifier = Modifier.size(26.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.DeleteOutline,
                                            contentDescription = "Remove from queue",
                                            tint = ios.labelSecondary,
                                            modifier = Modifier.size(15.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                val missingDownloads = remember(queue, downloadedClipIds) {
                    queue.filter { it.clip.id !in downloadedClipIds }
                }
                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (missingDownloads.isNotEmpty()) {
                        TextButton(
                            onClick = {
                                performSubtleHaptic(view)
                                onDownloadAllQueue(missingDownloads)
                            }
                        ) {
                            Text(
                                text = "Download All Offline (${missingDownloads.size})",
                                color = AliveCyan,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 12.sp
                            )
                        }
                    } else {
                        Spacer(Modifier.width(1.dp))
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
internal fun SavedSongsDialog(
    songs: List<SavedSongEntry>,
    onOpenInMusicApp: (String, String) -> Unit,
    onRemoveSong: (String) -> Unit,
    onClearAll: () -> Unit,
    onDismiss: () -> Unit
) {
    val ios = LocalIosColors.current
    val view = LocalView.current

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = ios.cardSurface,
            border = BorderStroke(0.5.dp, ios.separator.copy(alpha = 0.55f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(20.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Favorite,
                        contentDescription = null,
                        tint = AliveMagenta,
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "Saved Songs (${songs.size})",
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold,
                        color = ios.labelPrimary,
                        modifier = Modifier.weight(1f)
                    )
                    if (songs.isNotEmpty()) {
                        TextButton(onClick = { performSubtleHaptic(view); onClearAll() }) {
                            Text("Clear", color = AliveMagenta, fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
                        }
                    }
                }

                Spacer(Modifier.height(10.dp))

                if (songs.isEmpty()) {
                    Text(
                        text = "Tap the heart icon on any live or recently played track on the Listen tab to save songs you discover on Alive 90.5FM.",
                        fontSize = 13.sp,
                        lineHeight = 19.sp,
                        color = ios.labelSecondary,
                        modifier = Modifier.padding(vertical = 10.dp)
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f, fill = false)
                            .heightIn(max = 340.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        itemsIndexed(songs, key = { _, s -> s.id }) { _, song ->
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = ios.secondaryFill.copy(alpha = 0.45f),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            performSubtleHaptic(view)
                                            onOpenInMusicApp(song.title, song.artist)
                                        }
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(34.dp)
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(AliveMagenta.copy(alpha = 0.14f)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.MusicNote,
                                            contentDescription = null,
                                            tint = AliveMagenta,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                    Spacer(Modifier.width(10.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = song.title,
                                            fontSize = 14.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = ios.labelPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        val sub = listOf(song.artist, song.showName)
                                            .filter { it.isNotBlank() }
                                            .joinToString(" • ")
                                        if (sub.isNotBlank()) {
                                            Text(
                                                text = sub,
                                                fontSize = 12.sp,
                                                color = ios.labelSecondary,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                    IconButton(
                                        onClick = { performSubtleHaptic(view); onOpenInMusicApp(song.title, song.artist) },
                                        modifier = Modifier.size(30.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Rounded.Launch,
                                            contentDescription = "Open in music app",
                                            tint = ios.accentTint,
                                            modifier = Modifier.size(17.dp)
                                        )
                                    }
                                    IconButton(
                                        onClick = { performSubtleHaptic(view); onRemoveSong(song.id) },
                                        modifier = Modifier.size(30.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.DeleteOutline,
                                            contentDescription = "Remove saved song",
                                            tint = ios.labelSecondary,
                                            modifier = Modifier.size(17.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                Spacer(Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    TextButton(onClick = onDismiss) {
                        Text("Close", color = ios.accentTint, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }
}

@Composable
internal fun WakeUpAlarmDialog(
    initialConfig: WakeUpAlarmConfig,
    onSave: (WakeUpAlarmConfig) -> Unit,
    onDismiss: () -> Unit
) {
    val ios = LocalIosColors.current
    val view = LocalView.current
    var enabled by remember(initialConfig) { mutableStateOf(initialConfig.enabled) }
    var hour by remember(initialConfig) { mutableIntStateOf(initialConfig.hour) }
    var minute by remember(initialConfig) { mutableIntStateOf(initialConfig.minute) }
    var selectedDays by remember(initialConfig) { mutableStateOf(initialConfig.daysOfWeek) }
    var snoozeMinutes by remember(initialConfig) { mutableIntStateOf(initialConfig.snoozeMinutes.coerceIn(1, 60)) }
    var previewStatus by remember { mutableStateOf<String?>(null) }
    var activePreviewRingtone by remember { mutableStateOf<Ringtone?>(null) }
    val previewHandler = remember { Handler(Looper.getMainLooper()) }
    var pendingStopRunnable by remember { mutableStateOf<Runnable?>(null) }
    DisposableEffect(Unit) {
        onDispose {
            pendingStopRunnable?.let { previewHandler.removeCallbacks(it) }
            pendingStopRunnable = null
            try { activePreviewRingtone?.stop() } catch (_: Throwable) {}
            activePreviewRingtone = null
        }
    }

    val previewConfig = WakeUpAlarmConfig(
        enabled = enabled,
        hour = hour,
        minute = minute,
        daysOfWeek = selectedDays,
        snoozeMinutes = snoozeMinutes
    )
    val dayChips = listOf(
        1 to "M",
        2 to "T",
        3 to "W",
        4 to "T",
        5 to "F",
        6 to "S",
        7 to "S"
    )

    val adaptive = LocalAdaptiveLayout.current
    val compactLandscape = adaptive.isLandscape && adaptive.isCompactHeight

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = !compactLandscape)
    ) {
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = ios.cardSurface,
            border = BorderStroke(0.5.dp, ios.separator.copy(alpha = 0.55f)),
            modifier = Modifier
                .fillMaxWidth()
                .then(if (compactLandscape) Modifier.widthIn(max = 560.dp) else Modifier)
        ) {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = if (compactLandscape) 14.dp else 20.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Alarm,
                        contentDescription = null,
                        tint = AlivePurple,
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "Wake-Up Radio Alarm",
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold,
                        color = ios.labelPrimary,
                        modifier = Modifier.weight(1f)
                    )
                    Switch(
                        checked = enabled,
                        onCheckedChange = {
                            performSubtleHaptic(view)
                            enabled = it
                        },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = Color.White,
                            checkedTrackColor = AlivePurple
                        )
                    )
                }

                Spacer(Modifier.height(if (compactLandscape) 8.dp else 12.dp))

                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = ios.secondaryFill.copy(alpha = 0.5f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = if (compactLandscape) 10.dp else 14.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = previewConfig.formattedTime(),
                            fontSize = if (compactLandscape) 26.sp else 32.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (enabled) AlivePurple else ios.labelSecondary
                        )
                        Spacer(Modifier.height(if (compactLandscape) 6.dp else 10.dp))
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(16.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                IconButton(
                                    onClick = {
                                        performSubtleHaptic(view)
                                        hour = (hour + 23) % 24
                                    },
                                    modifier = Modifier.size(34.dp)
                                ) {
                                    Icon(Icons.Rounded.Remove, contentDescription = "Decrease hour", tint = ios.labelPrimary)
                                }
                                Text(
                                    text = String.format(Locale.ENGLISH, "%02dh", hour),
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = ios.labelPrimary
                                )
                                IconButton(
                                    onClick = {
                                        performSubtleHaptic(view)
                                        hour = (hour + 1) % 24
                                    },
                                    modifier = Modifier.size(34.dp)
                                ) {
                                    Icon(Icons.Rounded.Add, contentDescription = "Increase hour", tint = ios.labelPrimary)
                                }
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                IconButton(
                                    onClick = {
                                        performSubtleHaptic(view)
                                        minute = (minute + 55) % 60
                                    },
                                    modifier = Modifier.size(34.dp)
                                ) {
                                    Icon(Icons.Rounded.Remove, contentDescription = "Decrease minute", tint = ios.labelPrimary)
                                }
                                Text(
                                    text = String.format(Locale.ENGLISH, "%02dm", minute),
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = ios.labelPrimary
                                )
                                IconButton(
                                    onClick = {
                                        performSubtleHaptic(view)
                                        minute = (minute + 5) % 60
                                    },
                                    modifier = Modifier.size(34.dp)
                                ) {
                                    Icon(Icons.Rounded.Add, contentDescription = "Increase minute", tint = ios.labelPrimary)
                                }
                            }
                        }
                    }
                }

                Spacer(Modifier.height(if (compactLandscape) 10.dp else 14.dp))
                Text(
                    text = "Repeat (${previewConfig.formattedDaysSummary()})",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = ios.labelSecondary
                )
                Spacer(Modifier.height(6.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    dayChips.forEach { chip ->
                        val dayVal = chip.first
                        val label = chip.second
                        val active = dayVal in selectedDays
                        Surface(
                            onClick = {
                                performSubtleHaptic(view)
                                selectedDays = if (active) selectedDays - dayVal else selectedDays + dayVal
                            },
                            shape = CircleShape,
                            color = if (active) AlivePurple else ios.secondaryFill.copy(alpha = 0.6f),
                            modifier = Modifier.size(34.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    text = label,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (active) Color.White else ios.labelPrimary
                                )
                            }
                        }
                    }
                }

                Spacer(Modifier.height(if (compactLandscape) 8.dp else 12.dp))
                Text(
                    text = "Snooze Interval",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = ios.labelSecondary
                )
                Spacer(Modifier.height(6.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf(5, 9, 15).forEach { mins ->
                        val isSnoozeSel = snoozeMinutes == mins
                        Surface(
                            onClick = {
                                performSubtleHaptic(view)
                                snoozeMinutes = mins
                            },
                            shape = RoundedCornerShape(8.dp),
                            color = if (isSnoozeSel) AlivePurple else ios.secondaryFill.copy(alpha = 0.6f)
                        ) {
                            Text(
                                text = "${mins}m",
                                fontSize = 11.sp,
                                fontWeight = if (isSnoozeSel) FontWeight.Bold else FontWeight.Medium,
                                color = if (isSnoozeSel) Color.White else ios.labelPrimary,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                            )
                        }
                    }
                    Surface(
                        onClick = {
                            performSubtleHaptic(view)
                            previewStatus = try {
                                try { activePreviewRingtone?.stop() } catch (_: Throwable) {}
                                activePreviewRingtone = null
                                val ringUri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
                                    ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
                                val rt = ringUri?.let { RingtoneManager.getRingtone(view.context.applicationContext, it) }
                                if (rt != null) {
                                    activePreviewRingtone = rt
                                    rt.play()
                                    pendingStopRunnable?.let { previewHandler.removeCallbacks(it) }
                                    val stopRun = Runnable {
                                        try { rt.stop() } catch (_: Throwable) {}
                                        if (activePreviewRingtone === rt) {
                                            activePreviewRingtone = null
                                        }
                                        pendingStopRunnable = null
                                    }
                                    pendingStopRunnable = stopRun
                                    previewHandler.postDelayed(stopRun, 1_400L)
                                    "Previewing local fallback tone • ${snoozeMinutes}m snooze"
                                } else {
                                    "Fallback tone ready • ${snoozeMinutes}m snooze"
                                }
                            } catch (_: Throwable) {
                                "Fallback tone ready • ${snoozeMinutes}m snooze"
                            }
                        },
                        shape = RoundedCornerShape(8.dp),
                        color = AliveCyan.copy(alpha = 0.16f)
                    ) {
                        Text(
                            text = "Preview Alarm",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = AliveCyan,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                        )
                    }
                }
                if (!previewStatus.isNullOrBlank()) {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = previewStatus.orEmpty(),
                        fontSize = 11.sp,
                        color = AliveCyan
                    )
                }
                Spacer(Modifier.height(if (compactLandscape) 8.dp else 12.dp))
                Text(
                    text = "Starts Alive 90.5FM live radio with a gentle 12-second fade-in, and falls back to your local alarm tone if offline (${snoozeMinutes}m snooze).",
                    fontSize = 11.sp,
                    lineHeight = 15.sp,
                    color = ios.labelSecondary
                )

                Spacer(Modifier.height(if (compactLandscape) 12.dp else 16.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    TextButton(onClick = onDismiss) {
                        Text("Cancel", color = ios.labelSecondary)
                    }
                    Spacer(Modifier.width(8.dp))
                    Button(
                        onClick = {
                            performSubtleHaptic(view)
                            onSave(previewConfig)
                        },
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = AlivePurple)
                    ) {
                        Text("Save Alarm", color = Color.White, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }
}

@Composable
internal fun MeteredDataWarningDialog(
    streamDescription: String,
    onContinueStreaming: () -> Unit,
    onDisableWarningAndContinue: () -> Unit,
    onDismiss: () -> Unit
) {
    val ios = LocalIosColors.current
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = ios.cardSurface,
            border = BorderStroke(0.5.dp, ios.separator.copy(alpha = 0.55f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(22.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(AliveOrange.copy(alpha = 0.16f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.CellTower,
                            contentDescription = null,
                            tint = AliveOrange,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Mobile Data Warning",
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold,
                            color = ios.labelPrimary
                        )
                        Text(
                            text = "Metered connection detected",
                            fontSize = 12.sp,
                            color = ios.labelSecondary
                        )
                    }
                }

                Spacer(Modifier.height(14.dp))
                HorizontalDivider(thickness = 0.5.dp, color = ios.separator.copy(alpha = 0.45f))
                Spacer(Modifier.height(12.dp))

                Text(
                    text = "You are currently on mobile/metered data. Streaming $streamDescription will use your mobile data allowance.",
                    fontSize = 14.sp,
                    lineHeight = 20.sp,
                    color = ios.labelPrimary.copy(alpha = 0.9f)
                )

                Spacer(Modifier.height(18.dp))

                Button(
                    onClick = onContinueStreaming,
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = AlivePurple),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Stream Anyway", color = Color.White, fontWeight = FontWeight.SemiBold)
                }

                Spacer(Modifier.height(4.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    TextButton(onClick = onDisableWarningAndContinue) {
                        Text("Don't Warn Again", color = AliveCyan, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    }
                    TextButton(onClick = onDismiss) {
                        Text("Cancel", color = ios.labelSecondary)
                    }
                }
            }
        }
    }
}


@Composable
internal fun MyAliveStatsDialog(
    stats: ListeningStats,
    savedSongsCount: Int,
    favouriteShowsCount: Int,
    downloadedCount: Int,
    onResetStats: () -> Unit,
    onDismiss: () -> Unit
) {
    val ios = LocalIosColors.current
    val view = LocalView.current
    val topShows = remember(stats) { stats.topShows(5) }
    val maxShowSec = remember(topShows) { (topShows.firstOrNull()?.second ?: 1L).coerceAtLeast(1L) }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = ios.cardSurface,
            border = BorderStroke(0.5.dp, ios.separator.copy(alpha = 0.55f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(20.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Rounded.BarChart,
                        contentDescription = null,
                        tint = AlivePurple,
                        modifier = Modifier.size(24.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "My Alive",
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold,
                            color = ios.labelPrimary
                        )
                        Text(
                            text = "100% on-device • private listening summary",
                            fontSize = 11.sp,
                            color = ios.labelSecondary
                        )
                    }
                    if (stats.totalListeningSeconds > 0L || stats.completedEpisodesCount > 0) {
                        TextButton(onClick = { performSubtleHaptic(view); onResetStats() }) {
                            Text("Reset", color = AliveMagenta, fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
                        }
                    }
                }

                Spacer(Modifier.height(14.dp))

                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = AlivePurple.copy(alpha = 0.12f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = stats.formattedDuration(),
                            fontSize = 30.sp,
                            fontWeight = FontWeight.Bold,
                            color = ios.accentTint
                        )
                        Text(
                            text = "Total Time Listened",
                            fontSize = 12.sp,
                            color = ios.labelSecondary
                        )
                        Spacer(Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceEvenly
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(
                                    text = stats.formattedDuration(stats.liveListeningSeconds),
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = AliveMagenta
                                )
                                Text("Live Radio", fontSize = 11.sp, color = ios.labelSecondary)
                            }
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(
                                    text = stats.formattedDuration(stats.onDemandListeningSeconds),
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = AliveCyan
                                )
                                Text("On-Demand", fontSize = 11.sp, color = ios.labelSecondary)
                            }
                        }
                    }
                }

                Spacer(Modifier.height(12.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    StatMiniTile(label = "Saved Songs", value = "$savedSongsCount", accent = AliveMagenta, modifier = Modifier.weight(1f))
                    StatMiniTile(label = "Favourites", value = "$favouriteShowsCount", accent = AliveOrange, modifier = Modifier.weight(1f))
                    StatMiniTile(label = "Finished", value = "${stats.completedEpisodesCount}", accent = AliveCyan, modifier = Modifier.weight(1f))
                }

                if (downloadedCount > 0) {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = "$downloadedCount offline episodes saved in private vault",
                        fontSize = 11.sp,
                        color = ios.labelSecondary
                    )
                }

                Spacer(Modifier.height(14.dp))
                Text(
                    text = "Top Shows",
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    color = ios.labelPrimary
                )
                Spacer(Modifier.height(6.dp))

                if (topShows.isEmpty()) {
                    Text(
                        text = "Listen to live radio or On-Demand shows to see your favourites ranked here.",
                        fontSize = 12.sp,
                        lineHeight = 17.sp,
                        color = ios.labelSecondary
                    )
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        topShows.forEachIndexed { idx, entry ->
                            val showName = entry.first
                            val showSec = entry.second
                            val frac = (showSec.toFloat() / maxShowSec.toFloat()).coerceIn(0.08f, 1f)
                            Column(modifier = Modifier.fillMaxWidth()) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "${idx + 1}. $showName",
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Medium,
                                        color = ios.labelPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Text(
                                        text = stats.formattedDuration(showSec),
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = ios.accentTint
                                    )
                                }
                                Spacer(Modifier.height(4.dp))
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(4.dp)
                                        .clip(RoundedCornerShape(50))
                                        .background(ios.secondaryFill)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth(frac)
                                            .height(4.dp)
                                            .clip(RoundedCornerShape(50))
                                            .background(if (idx == 0) AliveMagenta else AlivePurple)
                                    )
                                }
                            }
                        }
                    }
                }

                Spacer(Modifier.height(14.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    TextButton(onClick = onDismiss) {
                        Text("Close", color = ios.accentTint, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }
}

@Composable
private fun StatMiniTile(
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    val ios = LocalIosColors.current
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = ios.secondaryFill.copy(alpha = 0.55f),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = value,
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                color = accent
            )
            Text(
                text = label,
                fontSize = 10.sp,
                color = ios.labelSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
@Composable
internal fun CustomSleepTimerDialog(
    initialMinutes: Int,
    onStartCustomSleep: (Int) -> Unit,
    onDismiss: () -> Unit,
    onAddMinutes: ((Int) -> Unit)? = null
) {
    val ios = LocalIosColors.current
    val view = LocalView.current
    var mins by remember(initialMinutes) { mutableIntStateOf(initialMinutes.coerceIn(1, 240)) }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = ios.cardSurface,
            border = BorderStroke(0.5.dp, ios.separator.copy(alpha = 0.55f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(20.dp)
            ) {
                Text(
                    text = "Custom Sleep Timer",
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    color = ios.labelPrimary
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = "Fades out gently over the last 5 seconds before stopping playback.",
                    fontSize = 12.sp,
                    color = ios.labelSecondary
                )
                Spacer(Modifier.height(16.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = {
                            performSubtleHaptic(view)
                            mins = (mins - 5).coerceAtLeast(1)
                        }
                    ) {
                        Icon(Icons.Rounded.Remove, contentDescription = "Decrease minutes", tint = ios.labelPrimary)
                    }
                    Spacer(Modifier.width(12.dp))
                    Text(
                        text = "$mins min",
                        fontSize = 26.sp,
                        fontWeight = FontWeight.Bold,
                        color = AlivePurple
                    )
                    Spacer(Modifier.width(12.dp))
                    IconButton(
                        onClick = {
                            performSubtleHaptic(view)
                            mins = (mins + 5).coerceAtMost(240)
                        }
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = "Increase minutes", tint = ios.labelPrimary)
                    }
                }
                if (onAddMinutes != null) {
                    Spacer(Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)
                    ) {
                        listOf(5, 10).forEach { step ->
                            Surface(
                                onClick = {
                                    performSubtleHaptic(view)
                                    mins = (mins + step).coerceAtMost(240)
                                    onAddMinutes(step)
                                },
                                shape = RoundedCornerShape(10.dp),
                                color = ios.secondaryFill.copy(alpha = 0.55f),
                                border = BorderStroke(0.8.dp, AlivePurple.copy(alpha = 0.5f))
                            ) {
                                Text(
                                    text = "+${step}m",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = AlivePurple,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                )
                            }
                        }
                    }
                }
                Spacer(Modifier.height(16.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    TextButton(onClick = onDismiss) {
                        Text("Cancel", color = ios.labelSecondary)
                    }
                    Spacer(Modifier.width(8.dp))
                    Button(
                        onClick = {
                            performSubtleHaptic(view)
                            onStartCustomSleep(mins)
                        },
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = AlivePurple)
                    ) {
                        Text("Start Timer", color = Color.White, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }
}

@Composable
internal fun EpisodeBookmarksDialog(
    bookmarks: List<EpisodeBookmark>,
    onJumpToBookmark: (EpisodeBookmark) -> Unit,
    onDeleteBookmark: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val ios = LocalIosColors.current
    val view = LocalView.current

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = ios.cardSurface,
            border = BorderStroke(0.5.dp, ios.separator.copy(alpha = 0.55f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(20.dp)) {
                Text(
                    text = "Saved Segment Bookmarks (${bookmarks.size})",
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    color = ios.labelPrimary
                )
                Spacer(Modifier.height(10.dp))
                if (bookmarks.isEmpty()) {
                    Text(
                        text = "No timestamp bookmarks saved yet. Add a note while listening to an On-Demand episode to jump back to key segments.",
                        fontSize = 13.sp,
                        lineHeight = 19.sp,
                        color = ios.labelSecondary
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 320.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        itemsIndexed(bookmarks, key = { _, b -> b.id }) { _, bm ->
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = ios.secondaryFill.copy(alpha = 0.5f),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            performSubtleHaptic(view)
                                            onJumpToBookmark(bm)
                                        }
                                        .padding(horizontal = 12.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = if (bm.note.isNotBlank()) {
                                                "${formatDurationMs(bm.positionMs)} • ${bm.note}"
                                            } else {
                                                formatDurationMs(bm.positionMs)
                                            },
                                            fontSize = 13.sp,
                                            fontWeight = FontWeight.SemiBold,
                                            color = ios.labelPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = listOf(bm.showName, bm.episodeTitle).filter { it.isNotBlank() }.joinToString(" • "),
                                            fontSize = 11.sp,
                                            color = ios.labelSecondary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    IconButton(
                                        onClick = { performSubtleHaptic(view); onDeleteBookmark(bm.id) },
                                        modifier = Modifier.size(28.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.DeleteOutline,
                                            contentDescription = "Delete bookmark",
                                            tint = ios.labelSecondary,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
                Spacer(Modifier.height(10.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = onDismiss) {
                        Text("Close", color = ios.accentTint, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }
}
@Composable
internal fun AddBookmarkNoteDialog(
    episodeTitle: String,
    positionMs: Long,
    onSaveBookmark: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val ios = LocalIosColors.current
    val view = LocalView.current
    val noteState = rememberTextFieldState()
    val stampLabel = formatDurationMs(positionMs.coerceAtLeast(0L))

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = ios.cardSurface,
            border = BorderStroke(0.5.dp, ios.separator.copy(alpha = 0.55f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(20.dp)
            ) {
                Text(
                    text = "Add Segment Bookmark ($stampLabel)",
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Bold,
                    color = ios.labelPrimary
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = episodeTitle,
                    fontSize = 12.sp,
                    color = ios.labelSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(12.dp))
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = ios.secondaryFill.copy(alpha = 0.45f),
                    border = BorderStroke(0.6.dp, ios.separator.copy(alpha = 0.6f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Box(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
                        if (noteState.text.isEmpty()) {
                            Text(
                                text = "Optional note (e.g. song ID or interview topic)",
                                fontSize = 13.sp,
                                color = ios.labelSecondary
                            )
                        }
                        BasicTextField(
                            state = noteState,
                            lineLimits = TextFieldLineLimits.SingleLine,
                            textStyle = TextStyle(
                                fontSize = 14.sp,
                                color = ios.labelPrimary
                            ),
                            cursorBrush = SolidColor(ios.accentTint),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
                Spacer(Modifier.height(16.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    TextButton(onClick = onDismiss) {
                        Text("Cancel", color = ios.labelSecondary)
                    }
                    Spacer(Modifier.width(8.dp))
                    Button(
                        onClick = {
                            performSubtleHaptic(view)
                            onSaveBookmark(noteState.text.toString().trim())
                        },
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = AlivePurple)
                    ) {
                        Text("Save", color = Color.White, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }
}
