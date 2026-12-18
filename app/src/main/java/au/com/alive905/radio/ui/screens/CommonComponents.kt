package au.com.alive905.radio.ui.screens

import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.os.Build
import android.provider.Settings
import android.view.HapticFeedbackConstants
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.CubicBezierEasing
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
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.VolumeUp
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.BookmarkAdd
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Cast
import androidx.compose.material.icons.rounded.CastConnected
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material.icons.rounded.FastRewind
import androidx.compose.material.icons.rounded.Forum
import androidx.compose.material.icons.rounded.Forward30
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Podcasts
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Radio
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Spa
import androidx.compose.material.icons.rounded.Speaker
import androidx.compose.material.icons.rounded.Sports
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material.icons.rounded.WbSunny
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
import au.com.alive905.radio.ui.RadioPreferencesStore
import androidx.compose.ui.platform.LocalView
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.DropdownMenu
import androidx.compose.material.icons.rounded.ArrowDropDown
import android.content.ClipboardManager
import android.content.ClipData
import androidx.compose.material3.TextButton
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withLink
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.mediarouter.app.SystemOutputSwitcherDialogController
import au.com.alive905.radio.R
import au.com.alive905.radio.cast.CastUiState
import au.com.alive905.radio.data.OmnyClipInfo
import au.com.alive905.radio.data.ProgramCatalogItem
import au.com.alive905.radio.data.ProgramInfo
import au.com.alive905.radio.data.ScheduleMatcher
import au.com.alive905.radio.data.ShowCategoryGroup
import au.com.alive905.radio.data.ShowTypeResolver
import au.com.alive905.radio.security.PermissionGatedFeature
import au.com.alive905.radio.security.SecurityPolicy
import au.com.alive905.radio.ui.SleepTimerOption
import au.com.alive905.radio.ui.theme.AliveBrandColors
import au.com.alive905.radio.ui.theme.AliveCyan
import au.com.alive905.radio.ui.theme.AliveLime
import au.com.alive905.radio.ui.theme.AliveMagenta
import au.com.alive905.radio.ui.theme.AliveOrange
import au.com.alive905.radio.ui.theme.AlivePurple
import au.com.alive905.radio.ui.theme.LocalIosColors
import coil.compose.AsyncImage
import coil.request.CachePolicy
import coil.request.ImageRequest
import java.io.File
import java.time.Instant
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

internal fun performSubtleHaptic(view: android.view.View) {
    try {
        val code = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            HapticFeedbackConstants.CLOCK_TICK
        } else {
            HapticFeedbackConstants.KEYBOARD_TAP
        }
        view.performHapticFeedback(code)
    } catch (_: Throwable) {
    }
}

// =====================================
// ADAPTIVE LAYOUT & WINDOW SIZE SYSTEM
// =====================================
internal enum class WidthBucket {
    COMPACT,   // < 600dp (phones portrait, narrow split-screen)
    MEDIUM,    // 600dp-839dp (landscape phones, foldables, small tablets)
    EXPANDED   // >= 840dp (tablets, large landscape screens, desktop windows)
}

internal enum class NavChromeType {
    BOTTOM_TAB_BAR, // Compact portrait screens
    SIDE_RAIL,      // Landscape phones, foldables, medium tablets
    SIDEBAR         // Expanded tablets / large displays with comfortable height
}

@Immutable
internal data class AdaptiveLayoutInfo(
    val windowWidth: Dp,
    val windowHeight: Dp,
    val widthBucket: WidthBucket,
    val isLandscape: Boolean,
    val isCompactHeight: Boolean,
    val navChrome: NavChromeType,
    val screenPaddingH: Dp,
    val screenPaddingV: Dp,
    val sectionGap: Dp,
    val cardGap: Dp,
    val cardPaddingH: Dp,
    val cardPaddingV: Dp,
    val useTwoPanePlayer: Boolean,
    val useTwoPaneInfo: Boolean,
    val guideColumns: Int
)

internal fun calculateAdaptiveLayout(
    width: Dp,
    height: Dp,
    configOrientation: Int = Configuration.ORIENTATION_UNDEFINED,
    isInMultiWindow: Boolean = false
): AdaptiveLayoutInfo {
    val isLandscape = if (!isInMultiWindow && configOrientation != Configuration.ORIENTATION_UNDEFINED) {
        configOrientation == Configuration.ORIENTATION_LANDSCAPE
    } else {
        width > height
    }
    val normalizedWidth = when {
        !isInMultiWindow && !isLandscape && width > height -> height
        !isInMultiWindow && isLandscape && height > width -> height
        else -> width
    }
    val normalizedHeight = when {
        !isInMultiWindow && !isLandscape && width > height -> width
        !isInMultiWindow && isLandscape && height > width -> width
        else -> height
    }

    val widthBucket = when {
        normalizedWidth >= 840.dp -> WidthBucket.EXPANDED
        normalizedWidth >= 600.dp -> WidthBucket.MEDIUM
        else -> WidthBucket.COMPACT
    }
    val isCompactHeight = normalizedHeight < 500.dp

    val navChrome = when {
        widthBucket == WidthBucket.EXPANDED && !isCompactHeight -> NavChromeType.SIDEBAR
        widthBucket != WidthBucket.COMPACT || (isLandscape && normalizedWidth >= 520.dp) -> NavChromeType.SIDE_RAIL
        else -> NavChromeType.BOTTOM_TAB_BAR
    }

    // Keep fitted two-pane player in phone landscape & tablets
    val useTwoPanePlayer = (isLandscape && normalizedWidth >= 560.dp) || normalizedWidth >= 720.dp
    // Only split Station Info / Show Detail / Presenter Detail into two side-by-side scrolling panes
    // on tall tablets/foldables (!isCompactHeight); rotated phones use a clean wide single scroll
    // so buttons, sponsor photo grids, and hero cards never squish or jumble.
    val useTwoPaneInfo = normalizedWidth >= 760.dp && !isCompactHeight

    val railWidth = when (navChrome) {
        NavChromeType.SIDEBAR -> 216.dp
        NavChromeType.SIDE_RAIL -> 84.dp
        NavChromeType.BOTTOM_TAB_BAR -> 0.dp
    }
    val contentWidth = (normalizedWidth - railWidth).coerceAtLeast(300.dp)
    val guideColumns = when {
        contentWidth >= 920.dp -> 3
        contentWidth >= 560.dp -> 2
        else -> 1
    }

    val screenPaddingH = when {
        normalizedWidth < 360.dp -> 14.dp
        widthBucket == WidthBucket.EXPANDED -> 28.dp
        isCompactHeight -> 18.dp
        else -> 20.dp
    }
    val screenPaddingV = if (isCompactHeight) 14.dp else 20.dp
    val sectionGap = if (isCompactHeight) 16.dp else 24.dp
    val cardGap = if (isCompactHeight) 10.dp else 12.dp
    val cardPaddingH = if (normalizedWidth < 360.dp) 14.dp else 18.dp
    val cardPaddingV = if (isCompactHeight) 13.dp else 16.dp

    return AdaptiveLayoutInfo(
        windowWidth = normalizedWidth,
        windowHeight = normalizedHeight,
        widthBucket = widthBucket,
        isLandscape = isLandscape,
        isCompactHeight = isCompactHeight,
        navChrome = navChrome,
        screenPaddingH = screenPaddingH,
        screenPaddingV = screenPaddingV,
        sectionGap = sectionGap,
        cardGap = cardGap,
        cardPaddingH = cardPaddingH,
        cardPaddingV = cardPaddingV,
        useTwoPanePlayer = useTwoPanePlayer,
        useTwoPaneInfo = useTwoPaneInfo,
        guideColumns = guideColumns
    )
}

internal val LocalAdaptiveLayout = compositionLocalOf {
    calculateAdaptiveLayout(400.dp, 800.dp)
}

internal val LocalLargeTextAccessibility = compositionLocalOf { false }

internal val LocalImageModelResolver = staticCompositionLocalOf<(String?) -> Any?> {
    { url -> url }
}

internal val LocalImageAspectRatioResolver = staticCompositionLocalOf<(String?) -> Float?> {
    { null }
}

internal val LocalImageErrorHandler = staticCompositionLocalOf<(String?) -> Unit> {
    {}
}

internal fun buildSafeImageRequest(
    context: Context,
    model: Any?,
    cacheKey: String? = null
): ImageRequest {
    val safeModel: Any? = when (model) {
        is File -> model
        is String -> SecurityPolicy.upgradeToSafeHttpsUrl(model)
        else -> null
    }
    val builder = ImageRequest.Builder(context)
        .data(safeModel)
        .crossfade(true)
        .memoryCachePolicy(CachePolicy.ENABLED)
        .diskCachePolicy(if (safeModel is File) CachePolicy.DISABLED else CachePolicy.ENABLED)
        .addHeader("User-Agent", "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Mobile Safari/537.36")
        .addHeader("Accept", "image/jpeg,image/png,image/webp,*/*;q=0.5")
    if (!cacheKey.isNullOrBlank()) {
        builder.memoryCacheKey(cacheKey)
    }
    if (safeModel is String && safeModel.contains("alive905.com.au", ignoreCase = true)) {
        builder.addHeader("Referer", "https://www.alive905.com.au/")
    }
    return builder.build()
}

internal enum class RadioTab(
    val navTitle: String,
    val tabLabel: String,
    val icon: ImageVector
) {
    STREAM("Listen Now", "Listen", Icons.Rounded.Radio),
    GUIDE("Program Guide", "Guide", Icons.Rounded.CalendarMonth),
    PROGRAMS("Programs", "Programs", Icons.Rounded.Podcasts),
    INFO("Station Info", "Info", Icons.Rounded.Info)
}


internal fun isProgramCurrentlyOnAir(
    program: ProgramCatalogItem,
    liveProgram: ProgramInfo?
): Boolean {
    if (liveProgram == null) return false
    if (program.programId.isNotBlank() && liveProgram.programId.equals(program.programId, ignoreCase = true)) {
        return true
    }
    val pNorm = ScheduleMatcher.normalizeTitle(program.name)
    val lNorm = ScheduleMatcher.normalizeTitle(liveProgram.name)
    if (pNorm.isEmpty() || lNorm.isEmpty()) return false
    if (pNorm == lNorm) return true
    return minOf(pNorm.length, lNorm.length) >= 5 && (pNorm.contains(lNorm) || lNorm.contains(pNorm))
}

@Composable
internal fun PulsingLiveDot(
    color: Color = AliveMagenta,
    size: Dp = 8.dp
) {
    val transition = rememberInfiniteTransition(label = "liveDotPulse")
    val alpha by transition.animateFloat(
        initialValue = 1f,
        targetValue = 0.25f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 900, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "dotAlpha"
    )
    Box(
        modifier = Modifier
            .size(size)
            .alpha(alpha)
            .clip(CircleShape)
            .background(color)
    )
}

/**
 * Fluid, modern branded loading wheel featuring the Alive 90.5FM logo centered inside:
 * - A soft breathing ambient brand glow
 * - A subtle counter-rotating inner shimmer ring
 * - An elastic, fluidly breathing multi-color Alive sweep-gradient outer arc
 * - Optional determinate progress track overlay when [progress] is supplied
 */
@Composable
internal fun AliveLogoLoadingIndicator(
    modifier: Modifier = Modifier,
    size: Dp = 104.dp,
    strokeWidth: Dp = 4.5.dp,
    progress: Float? = null
) {
    val ios = LocalIosColors.current
    val fluidEasing = remember { CubicBezierEasing(0.42f, 0.0f, 0.22f, 1.0f) }
    val infiniteTransition = rememberInfiniteTransition(label = "aliveFluidLoader")

    // Smooth continuous outer rotation
    val primaryRotation by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1550, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "primaryRotation"
    )
    // Elastic fluid arc length expansion/contraction (creates liquid iOS/Material-fluid feel)
    val arcSweep by infiniteTransition.animateFloat(
        initialValue = 68f,
        targetValue = 250f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1250, easing = fluidEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "fluidArcSweep"
    )
    // Subtle counter-rotating inner orbital shimmer
    val innerRotation by infiniteTransition.animateFloat(
        initialValue = 360f,
        targetValue = 0f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2600, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "innerRotation"
    )
    // Gentle ambient glow breathing
    val glowPulse by infiniteTransition.animateFloat(
        initialValue = 0.88f,
        targetValue = 1.08f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1800, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "glowPulse"
    )
    val logoScale by infiniteTransition.animateFloat(
        initialValue = 0.985f,
        targetValue = 1.015f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1800, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "logoBreathScale"
    )

    val animatedProgress by animateFloatAsState(
        targetValue = (progress ?: 0f).coerceIn(0f, 1f),
        animationSpec = tween(durationMillis = 360, easing = FastOutSlowInEasing),
        label = "ringProgress"
    )

    val trackColor = ios.separator.copy(alpha = if (ios.isDark) 0.28f else 0.34f)
    val isLarge = size >= 72.dp
    val logoCircleSize = (size - strokeWidth * 2 - (if (isLarge) 18.dp else 10.dp)).coerceAtLeast(24.dp)

    Box(
        modifier = modifier.size(size),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val strokePx = strokeWidth.toPx()
            val ringPad = if (isLarge) strokePx * 1.45f else strokePx * 0.7f
            val arcSize = Size(
                width = (this.size.width - ringPad * 2f).coerceAtLeast(8f),
                height = (this.size.height - ringPad * 2f).coerceAtLeast(8f)
            )
            val topLeft = Offset(ringPad, ringPad)

            // 1. Soft breathing ambient aura behind the wheel (only on large hero size)
            if (isLarge) {
                val auraRadius = (this.size.minDimension * 0.52f) * glowPulse
                drawCircle(
                    brush = Brush.radialGradient(
                        0.00f to AlivePurple.copy(alpha = if (ios.isDark) 0.24f else 0.14f),
                        0.52f to AliveCyan.copy(alpha = if (ios.isDark) 0.14f else 0.08f),
                        0.78f to AliveMagenta.copy(alpha = if (ios.isDark) 0.07f else 0.04f),
                        1.00f to Color.Transparent,
                        center = center,
                        radius = auraRadius
                    ),
                    radius = auraRadius,
                    center = center
                )
            }

            // 2. Crisp base track
            drawArc(
                color = trackColor,
                startAngle = 0f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = strokePx, cap = StrokeCap.Round)
            )

            // 3. Soft determinate progress fill under the fluid highlight when progress is tracked
            if (progress != null && animatedProgress > 0.01f) {
                drawArc(
                    brush = Brush.sweepGradient(
                        0.00f to AlivePurple.copy(alpha = 0.32f),
                        0.33f to AliveCyan.copy(alpha = 0.32f),
                        0.66f to AliveMagenta.copy(alpha = 0.32f),
                        1.00f to AliveOrange.copy(alpha = 0.32f)
                    ),
                    startAngle = -90f,
                    sweepAngle = 360f * animatedProgress,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = strokePx, cap = StrokeCap.Round)
                )
            }

            // 4. Delicate counter-rotating inner shimmer arc for fluid multi-layer depth
            if (isLarge) {
                val innerInset = ringPad + strokePx * 1.15f
                val innerSize = Size(
                    width = (this.size.width - innerInset * 2f).coerceAtLeast(8f),
                    height = (this.size.height - innerInset * 2f).coerceAtLeast(8f)
                )
                rotate(degrees = innerRotation) {
                    drawArc(
                        brush = Brush.sweepGradient(
                            0.00f to Color.Transparent,
                            0.40f to AliveCyan.copy(alpha = 0.42f),
                            0.72f to AliveMagenta.copy(alpha = 0.48f),
                            1.00f to Color.Transparent
                        ),
                        startAngle = 0f,
                        sweepAngle = 150f,
                        useCenter = false,
                        topLeft = Offset(innerInset, innerInset),
                        size = innerSize,
                        style = Stroke(width = (strokePx * 0.42f).coerceAtLeast(1.5f), cap = StrokeCap.Round)
                    )
                }
            }

            // 5. Primary fluid elastic multi-color Alive 90.5FM sweep ring
            rotate(degrees = primaryRotation) {
                drawArc(
                    brush = Brush.sweepGradient(
                        0.00f to AlivePurple.copy(alpha = 0.08f),
                        0.15f to AlivePurple,
                        0.36f to AliveCyan,
                        0.58f to AliveMagenta,
                        0.78f to AliveOrange,
                        0.92f to AliveLime,
                        1.00f to AliveCyan.copy(alpha = 0.15f)
                    ),
                    startAngle = 0f,
                    sweepAngle = arcSweep,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = strokePx, cap = StrokeCap.Round)
                )
            }
        }

        // Centered Alive 90.5FM logo medallion
        Surface(
            modifier = Modifier
                .size(logoCircleSize)
                .graphicsLayer {
                    scaleX = logoScale
                    scaleY = logoScale
                },
            shape = CircleShape,
            color = Color.White,
            border = BorderStroke(
                width = 0.75.dp,
                color = ios.separator.copy(alpha = if (ios.isDark) 0.25f else 0.35f)
            ),
            shadowElevation = if (isLarge) 4.dp else 1.dp
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(if (isLarge) 12.dp else 5.dp),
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
    }
}

/**
 * Sleek animated Alive 5-color linear progress bar shown below the loading wheel.
 */
@Composable
internal fun AliveGradientProgressBar(
    progress: Float,
    modifier: Modifier = Modifier,
    height: Dp = 6.dp
) {
    val ios = LocalIosColors.current
    val animatedFraction by animateFloatAsState(
        targetValue = progress.coerceIn(0f, 1f),
        animationSpec = tween(durationMillis = 360, easing = FastOutSlowInEasing),
        label = "linearProgressFill"
    )
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .clip(RoundedCornerShape(50))
            .background(ios.separator.copy(alpha = if (ios.isDark) 0.32f else 0.38f))
    ) {
        if (animatedFraction > 0.005f) {
            Box(
                modifier = Modifier
                    .fillMaxHeight()
                    .fillMaxWidth(animatedFraction.coerceAtLeast(0.03f))
                    .clip(RoundedCornerShape(50))
                    .background(
                        Brush.horizontalGradient(
                            listOf(AlivePurple, AliveCyan, AliveMagenta, AliveOrange, AliveLime)
                        )
                    )
            )
        }
    }
}

// =====================================
// ADAPTIVE iOS NAVIGATION CHROME
// =====================================
@Composable
internal fun IosNavigationHeader(
    title: String,
    showLogo: Boolean,
    compact: Boolean,
    applyStartCutoutInset: Boolean = true,
    backLabel: String? = null,
    onBackClick: (() -> Unit)? = null,
    isSettingsOpen: Boolean = false,
    castState: CastUiState = CastUiState(),
    onOpenCastDialog: () -> Unit = {},
    onOpenSettings: () -> Unit = {}
) {
    val ios = LocalIosColors.current
    val adaptive = LocalAdaptiveLayout.current
    val horizontalInsets = if (applyStartCutoutInset) {
        WindowInsetsSides.Top + WindowInsetsSides.Horizontal
    } else {
        WindowInsetsSides.Top + WindowInsetsSides.End
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(ios.chromeBar)
            .windowInsetsPadding(
                WindowInsets.statusBars
                    .union(WindowInsets.displayCutout)
                    .only(horizontalInsets)
            )
    ) {
        // Signature 3dp Alive 5-color top bar
        Row(modifier = Modifier.fillMaxWidth().height(3.dp)) {
            AliveBrandColors.forEach { color ->
                Box(modifier = Modifier.weight(1f).fillMaxHeight().background(color))
            }
        }
        AnimatedContent(
            targetState = Triple(title, backLabel, showLogo),
            transitionSpec = {
                fadeIn(animationSpec = tween(200, easing = FastOutSlowInEasing)) togetherWith
                    fadeOut(animationSpec = tween(150, easing = FastOutSlowInEasing))
            },
            label = "navHeaderTransition"
        ) { headerState ->
            val animTitle = headerState.first
            val animBackLabel = headerState.second
            val animShowLogo = headerState.third
            if (animBackLabel != null && onBackClick != null) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(
                            start = (adaptive.screenPaddingH - 6.dp).coerceAtLeast(10.dp),
                            end = (adaptive.screenPaddingH - 12.dp).coerceAtLeast(6.dp),
                            top = if (compact) 6.dp else 9.dp,
                            bottom = if (compact) 6.dp else 9.dp
                        ),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .clickable(onClick = onBackClick)
                            .padding(horizontal = 6.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ChevronLeft,
                            contentDescription = "Back",
                            tint = ios.accentTint,
                            modifier = Modifier.size(26.dp)
                        )
                        Text(
                            text = animBackLabel,
                            fontSize = 16.sp,
                            lineHeight = 20.sp,
                            fontWeight = FontWeight.Medium,
                            color = ios.accentTint,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.widthIn(max = 150.dp)
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    if (animTitle.isNotBlank()) {
                        Text(
                            text = animTitle,
                            fontSize = 17.sp,
                            lineHeight = 22.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = ios.labelPrimary,
                            maxLines = 1,
                            softWrap = false,
                            overflow = TextOverflow.Ellipsis,
                            textAlign = TextAlign.End,
                            modifier = Modifier
                                .weight(1f)
                                .padding(end = 6.dp)
                        )
                    } else {
                        Spacer(Modifier.weight(1f))
                    }
                    if (animShowLogo) {
                        HeaderAliveLogo(compact = compact)
                        Spacer(Modifier.width(4.dp))
                    }
                    HeaderCastButton(
                        isConnected = castState.isConnected,
                        onClick = onOpenCastDialog
                    )
                    if (!isSettingsOpen) {
                        TopRightSettingsButton(onClick = onOpenSettings)
                    }
                }
            } else {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(
                            start = adaptive.screenPaddingH,
                            end = (adaptive.screenPaddingH - 10.dp).coerceAtLeast(6.dp),
                            top = if (compact) 6.dp else 12.dp,
                            bottom = if (compact) 6.dp else 12.dp
                        ),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = animTitle,
                        fontSize = if (compact) 21.sp else 28.sp,
                        lineHeight = if (compact) 26.sp else 34.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = (-0.5).sp,
                        color = ios.labelPrimary,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    if (animShowLogo) {
                        Spacer(Modifier.width(10.dp))
                        HeaderAliveLogo(compact = compact)
                    }
                    Spacer(Modifier.width(4.dp))
                    HeaderCastButton(
                        isConnected = castState.isConnected,
                        onClick = onOpenCastDialog
                    )
                    if (!isSettingsOpen) {
                        TopRightSettingsButton(onClick = onOpenSettings)
                    }
                }
            }
        }
        HorizontalDivider(thickness = 0.5.dp, color = ios.separator.copy(alpha = 0.6f))
    }
}

@Composable
private fun HeaderAliveLogo(compact: Boolean) {
    val ios = LocalIosColors.current
    Image(
        painter = painterResource(id = R.drawable.alive_logo),
        contentDescription = "Alive 90.5FM",
        modifier = Modifier
            .then(
                if (ios.isDark) {
                    Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color.White)
                        .padding(horizontal = 6.dp, vertical = 3.dp)
                } else {
                    Modifier
                }
            )
            .height(if (compact) 26.dp else 32.dp)
            .widthIn(max = if (compact) 54.dp else 64.dp),
        contentScale = ContentScale.Fit
    )
}

@Composable
internal fun TopRightSettingsButton(
    onClick: () -> Unit
) {
    val ios = LocalIosColors.current
    IconButton(
        onClick = onClick,
        modifier = Modifier.size(36.dp)
    ) {
        Icon(
            imageVector = Icons.Rounded.Settings,
            contentDescription = "Settings",
            tint = ios.accentTint,
            modifier = Modifier.size(22.dp)
        )
    }
}

@Composable
internal fun HeaderCastButton(
    isConnected: Boolean,
    onClick: () -> Unit
) {
    val ios = LocalIosColors.current
    IconButton(
        onClick = onClick,
        modifier = Modifier.size(36.dp)
    ) {
        Icon(
            imageVector = if (isConnected) Icons.Rounded.CastConnected else Icons.Rounded.Cast,
            contentDescription = if (isConnected) "Connected to audio output" else "Switch audio output or Cast",
            tint = if (isConnected) AliveMagenta else ios.accentTint,
            modifier = Modifier.size(21.dp)
        )
    }
}

@Composable
internal fun OfflineStatusBanner(isOffline: Boolean) {
    val ios = LocalIosColors.current
    AnimatedVisibility(
        visible = isOffline,
        enter = expandVertically(animationSpec = tween(220, easing = FastOutSlowInEasing)) +
            fadeIn(animationSpec = tween(180)),
        exit = shrinkVertically(animationSpec = tween(180, easing = FastOutSlowInEasing)) +
            fadeOut(animationSpec = tween(150))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(AliveOrange.copy(alpha = if (ios.isDark) 0.22f else 0.14f))
                .padding(horizontal = 16.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.Rounded.CloudOff,
                contentDescription = null,
                tint = AliveOrange,
                modifier = Modifier.size(14.dp)
            )
            Spacer(Modifier.width(6.dp))
            Text(
                text = "Offline • Showing cached schedule",
                fontSize = 12.sp,
                lineHeight = 16.sp,
                fontWeight = FontWeight.Medium,
                color = if (ios.isDark) Color.White else AliveOrange,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
internal fun IosBottomTabBar(
    selectedTab: RadioTab,
    onSelectTab: (RadioTab) -> Unit
) {
    val ios = LocalIosColors.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(ios.chromeBar)
            .windowInsetsPadding(
                WindowInsets.navigationBars.only(WindowInsetsSides.Bottom + WindowInsetsSides.Horizontal)
            )
    ) {
        HorizontalDivider(thickness = 0.5.dp, color = ios.separator.copy(alpha = 0.65f))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 62.dp)
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            RadioTab.entries.forEach { tab ->
                val isSelected = tab == selectedTab
                val tint by animateColorAsState(
                    targetValue = if (isSelected) ios.accentTint else ios.labelSecondary,
                    animationSpec = tween(200),
                    label = "tabTint"
                )
                val iconScale by animateFloatAsState(
                    targetValue = if (isSelected) 1.08f else 1.0f,
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioMediumBouncy,
                        stiffness = Spring.StiffnessMediumLow
                    ),
                    label = "tabIconScale"
                )
                val interactionSource = remember { MutableInteractionSource() }

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clickable(
                            interactionSource = interactionSource,
                            indication = null,
                            onClick = { onSelectTab(tab) }
                        )
                        .padding(vertical = 2.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Icon(
                        imageVector = tab.icon,
                        contentDescription = tab.tabLabel,
                        tint = tint,
                        modifier = Modifier
                            .size(24.dp)
                            .graphicsLayer {
                                scaleX = iconScale
                                scaleY = iconScale
                            }
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = tab.tabLabel,
                        fontSize = 11.sp,
                        lineHeight = 14.sp,
                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                        color = tint,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

/**
 * iPadOS / Landscape iOS Side Navigation Rail (78dp) or Expanded Sidebar (212dp).
 * Respects start display cutouts & system bars so camera punch-holes never overlap nav icons.
 */
@Composable
internal fun IosSideNavigation(
    selectedTab: RadioTab,
    onSelectTab: (RadioTab) -> Unit,
    expanded: Boolean,
    compactHeight: Boolean,
    isPlaying: Boolean
) {
    val ios = LocalIosColors.current
    Row(
        modifier = Modifier
            .fillMaxHeight()
            .background(ios.chromeBar)
            .windowInsetsPadding(
                WindowInsets.safeDrawing.only(
                    WindowInsetsSides.Start + WindowInsetsSides.Top + WindowInsetsSides.Bottom
                )
            )
    ) {
        Column(
            modifier = Modifier
                .width(if (expanded) 216.dp else 84.dp)
                .fillMaxHeight()
                .padding(
                    horizontal = if (expanded) 12.dp else 6.dp,
                    vertical = if (compactHeight) 6.dp else 12.dp
                ),
            horizontalAlignment = if (expanded) Alignment.Start else Alignment.CenterHorizontally
        ) {
            if (expanded) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.alive_logo),
                        contentDescription = "Alive 90.5FM",
                        modifier = Modifier
                            .then(
                                if (ios.isDark) {
                                    Modifier
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(Color.White)
                                        .padding(horizontal = 6.dp, vertical = 3.dp)
                                } else {
                                    Modifier
                                }
                            )
                            .height(40.dp)
                            .widthIn(max = 84.dp),
                        contentScale = ContentScale.Fit
                    )
                    Spacer(Modifier.width(10.dp))
                    if (isPlaying) {
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(50))
                                .background(AliveMagenta.copy(alpha = 0.14f))
                                .padding(horizontal = 8.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            PulsingLiveDot(color = AliveMagenta, size = 6.dp)
                            Spacer(Modifier.width(5.dp))
                            Text(
                                text = "LIVE",
                                fontSize = 10.sp,
                                lineHeight = 13.sp,
                                fontWeight = FontWeight.Bold,
                                color = AliveMagenta,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }
                }
                Spacer(Modifier.height(14.dp))
            } else if (!compactHeight) {
                // Only show the decorative top badge when vertical height is comfortable (tablets/foldables);
                // on landscape phones, reserve full rail height so all 4 tab icons & labels fit cleanly.
                Spacer(Modifier.height(6.dp))
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(
                            if (isPlaying) AliveMagenta.copy(alpha = 0.14f)
                            else AlivePurple.copy(alpha = 0.12f)
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    if (isPlaying) {
                        PulsingLiveDot(color = AliveMagenta, size = 10.dp)
                    } else {
                        Text(
                            text = "90.5",
                            fontSize = 11.sp,
                            lineHeight = 14.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = ios.accentTint,
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
                Spacer(Modifier.height(16.dp))
            }

            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = when {
                    expanded -> Arrangement.spacedBy(6.dp)
                    compactHeight -> Arrangement.spacedBy(4.dp, Alignment.CenterVertically)
                    else -> Arrangement.spacedBy(10.dp, Alignment.CenterVertically)
                }
            ) {
                RadioTab.entries.forEach { tab ->
                    val isSelected = tab == selectedTab
                    val tint = if (isSelected) ios.accentTint else ios.labelSecondary
                    val itemBg = if (isSelected) ios.accentTint.copy(alpha = 0.13f) else Color.Transparent

                    if (expanded) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(itemBg)
                                .clickable { onSelectTab(tab) }
                                .padding(horizontal = 12.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = tab.icon,
                                contentDescription = tab.navTitle,
                                tint = tint,
                                modifier = Modifier.size(22.dp)
                            )
                            Spacer(Modifier.width(12.dp))
                            Text(
                                text = tab.navTitle,
                                fontSize = 15.sp,
                                lineHeight = 20.sp,
                                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                                color = if (isSelected) ios.accentTint else ios.labelPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    } else {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(itemBg)
                                .clickable { onSelectTab(tab) }
                                .padding(
                                    vertical = if (compactHeight) 6.dp else 10.dp,
                                    horizontal = 4.dp
                                ),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Icon(
                                imageVector = tab.icon,
                                contentDescription = tab.tabLabel,
                                tint = tint,
                                modifier = Modifier.size(if (compactHeight) 20.dp else 23.dp)
                            )
                            Spacer(Modifier.height(if (compactHeight) 2.dp else 4.dp))
                            Text(
                                text = tab.tabLabel,
                                fontSize = 11.sp,
                                lineHeight = 14.sp,
                                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                                color = tint,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
        VerticalDivider(thickness = 0.5.dp, color = ios.separator.copy(alpha = 0.65f))
    }
}

// =====================================
// REUSABLE iOS INSET GROUPED COMPONENTS
// =====================================
@Composable
internal fun IosSectionHeader(
    title: String,
    modifier: Modifier = Modifier
) {
    val ios = LocalIosColors.current
    val largeText = LocalLargeTextAccessibility.current
    Text(
        text = title.uppercase(),
        fontSize = if (largeText) 13.sp else 12.sp,
        lineHeight = if (largeText) 18.sp else 16.sp,
        fontWeight = FontWeight.Medium,
        letterSpacing = 0.6.sp,
        color = ios.labelSecondary,
        softWrap = largeText,
        maxLines = if (largeText) 2 else 1,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier
            .semantics { heading() }
            .padding(start = 12.dp, bottom = 8.dp)
    )
}

@Composable
internal fun IosGroupedCard(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    val ios = LocalIosColors.current
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = ios.cardSurface,
        tonalElevation = 0.dp,
        shadowElevation = 0.dp
    ) {
        Column(content = content)
    }
}


@Composable
internal fun ShowTypeBadge(
    showType: String,
    modifier: Modifier = Modifier,
    compact: Boolean = false
) {
    if (showType.isBlank()) return
    val group = remember(showType) { ShowTypeResolver.categoryGroup(showType) }
    val badgeStyle = when (group) {
        ShowCategoryGroup.MUSIC -> AlivePurple to Icons.Rounded.MusicNote
        ShowCategoryGroup.BREAKFAST -> AliveOrange to Icons.Rounded.WbSunny
        ShowCategoryGroup.DRIVE -> AliveOrange to Icons.Rounded.DirectionsCar
        ShowCategoryGroup.CULTURAL -> AliveCyan to Icons.Rounded.Public
        ShowCategoryGroup.TALK -> AliveMagenta to Icons.Rounded.Forum
        ShowCategoryGroup.WELLBEING -> AliveLime to Icons.Rounded.Spa
        ShowCategoryGroup.YOUTH -> AliveLime to Icons.Rounded.AutoAwesome
        ShowCategoryGroup.SPORTS -> AliveOrange to Icons.Rounded.Sports
        ShowCategoryGroup.COMMUNITY -> AlivePurple to Icons.Rounded.Radio
    }
    val accent = badgeStyle.first
    val icon = badgeStyle.second

    Surface(
        modifier = modifier,
        color = accent.copy(alpha = 0.13f),
        shape = RoundedCornerShape(50),
        border = BorderStroke(0.5.dp, accent.copy(alpha = 0.30f))
    ) {
        Row(
            modifier = Modifier.padding(
                horizontal = if (compact) 8.dp else 11.dp,
                vertical = if (compact) 3.dp else 5.dp
            ),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = accent,
                modifier = Modifier.size(if (compact) 12.dp else 14.dp)
            )
            Spacer(Modifier.width(5.dp))
            Text(
                text = showType,
                fontSize = if (compact) 11.sp else 12.sp,
                lineHeight = if (compact) 14.sp else 16.sp,
                fontWeight = FontWeight.SemiBold,
                color = accent,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}


internal fun formatOmnyPublishedDate(rawUtc: String): String {
    if (rawUtc.isBlank()) return ""
    return runCatching {
        val instant = runCatching { Instant.parse(rawUtc) }.getOrNull()
            ?: runCatching { ZonedDateTime.parse(rawUtc).toInstant() }.getOrNull()
            ?: return ""
        val local = instant.atZone(ScheduleMatcher.sydneyZone)
        local.format(DateTimeFormatter.ofPattern("d MMM yyyy", Locale.ENGLISH))
    }.getOrDefault("")
}

internal fun formatDurationMs(ms: Long): String {
    if (ms <= 0L) return "0:00"
    val totalSec = ms / 1000L
    val hours = totalSec / 3600L
    val minutes = (totalSec % 3600L) / 60L
    val seconds = totalSec % 60L
    return if (hours > 0L) {
        String.format(Locale.ENGLISH, "%d:%02d:%02d", hours, minutes, seconds)
    } else {
        String.format(Locale.ENGLISH, "%d:%02d", minutes, seconds)
    }
}


@Composable
internal fun FullScreenPhotoLightbox(
    photoUrl: String,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val resolveImage = LocalImageModelResolver.current
    val imageModel = remember(photoUrl, resolveImage) { resolveImage(photoUrl) }
    var scale by remember(photoUrl) { mutableFloatStateOf(1f) }
    var offset by remember(photoUrl) { mutableStateOf(Offset.Zero) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.94f))
                .pointerInput(photoUrl) {
                    detectTapGestures(
                        onTap = {
                            if (scale <= 1.05f) {
                                onDismiss()
                            } else {
                                scale = 1f
                                offset = Offset.Zero
                            }
                        },
                        onDoubleTap = {
                            if (scale > 1.2f) {
                                scale = 1f
                                offset = Offset.Zero
                            } else {
                                scale = 2.5f
                            }
                        }
                    )
                }
                .pointerInput(photoUrl) {
                    detectTransformGestures { _, pan, zoom, _ ->
                        val nextScale = (scale * zoom).coerceIn(1f, 4f)
                        scale = nextScale
                        offset = if (nextScale <= 1.02f) {
                            Offset.Zero
                        } else {
                            val maxPan = (nextScale - 1f) * 420f
                            Offset(
                                x = (offset.x + pan.x).coerceIn(-maxPan, maxPan),
                                y = (offset.y + pan.y).coerceIn(-maxPan, maxPan)
                            )
                        }
                    }
                },
            contentAlignment = Alignment.Center
        ) {
            AsyncImage(
                model = buildSafeImageRequest(context, imageModel),
                contentDescription = "Fullscreen photo",
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp)
                    .graphicsLayer {
                        scaleX = scale
                        scaleY = scale
                        translationX = offset.x
                        translationY = offset.y
                    },
                contentScale = ContentScale.Fit
            )

            IconButton(
                onClick = onDismiss,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .statusBarsPadding()
                    .padding(16.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.2f))
            ) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = "Close photo",
                    tint = Color.White,
                    modifier = Modifier.size(24.dp)
                )
            }
        }
    }
}


@Composable
internal fun IosSettingsRow(
    icon: ImageVector,
    badgeColor: Color,
    title: String,
    subtitle: String? = null,
    onClick: () -> Unit
) {
    val ios = LocalIosColors.current
    val largeText = LocalLargeTextAccessibility.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = if (largeText) 17.dp else 15.dp),
        verticalAlignment = if (largeText) Alignment.Top else Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(RoundedCornerShape(9.dp))
                .background(badgeColor),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(20.dp)
            )
        }
        Spacer(Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                fontSize = if (largeText) 18.sp else 16.sp,
                lineHeight = if (largeText) 24.sp else 22.sp,
                fontWeight = FontWeight.Normal,
                color = ios.labelPrimary,
                softWrap = true
            )
            if (!subtitle.isNullOrBlank()) {
                Spacer(Modifier.height(3.dp))
                Text(
                    text = subtitle,
                    fontSize = if (largeText) 14.sp else 13.sp,
                    lineHeight = if (largeText) 20.sp else 19.sp,
                    color = ios.labelSecondary,
                    softWrap = true
                )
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
}

@Composable
internal fun IosSettingsDivider() {
    val ios = LocalIosColors.current
    HorizontalDivider(
        modifier = Modifier.padding(start = 66.dp),
        thickness = 0.5.dp,
        color = ios.separator.copy(alpha = 0.55f)
    )
}

private val LINK_DETECT_REGEX = Regex(
    "(?i)(?:https?://[^\\s<>()]+|\\bwww\\.[a-z0-9-]+(?:\\.[a-z0-9-]+)+(?:/[^\\s<>()]*)?|\\b[a-z0-9._%+-]+@[a-z0-9.-]+\\.[a-z]{2,}\\b|\\b(?:[a-z0-9-]+\\.)+(?:com\\.au|org\\.au|net\\.au|gov\\.au|edu\\.au|asn\\.au|id\\.au|com|org|net|gov|edu|io|co|fm|tv|au|uk|nz|us)(?:/[^\\s<>()]*)?)"
)

@Composable
internal fun LinkifiedText(
    text: String,
    fontSize: androidx.compose.ui.unit.TextUnit,
    lineHeight: androidx.compose.ui.unit.TextUnit,
    color: Color,
    modifier: Modifier = Modifier,
    textAlign: TextAlign = TextAlign.Start
) {
    val ios = LocalIosColors.current
    val context = LocalContext.current
    val linkColor = ios.accentTint

    val annotated = remember(text, linkColor) {
        buildAnnotatedString {
            var cursor = 0
            val linkStyle = TextLinkStyles(
                style = SpanStyle(
                    color = linkColor,
                    fontWeight = FontWeight.Medium,
                    textDecoration = TextDecoration.Underline
                )
            )
            for (match in LINK_DETECT_REGEX.findAll(text)) {
                val start = match.range.first
                val raw = match.value
                // Strip trailing sentence punctuation so periods/commas stay outside the clickable link
                val trimmed = raw.trimEnd('.', ',', ';', ':', '!', '?', ')', ']', '"', '\'')
                if (trimmed.isEmpty()) continue
                val end = start + trimmed.length
                if (start > cursor) {
                    append(text.substring(cursor, start))
                }
                val lower = trimmed.lowercase(Locale.ENGLISH)
                val targetUri = when {
                    lower.startsWith("http://") || lower.startsWith("https://") ->
                        trimmed.replace("cfb.org.au", "cbf.org.au", ignoreCase = true)
                    trimmed.contains("@") && !trimmed.contains("/") ->
                        "mailto:$trimmed"
                    lower == "cfb.org.au" || lower.startsWith("cfb.org.au/") ->
                        "https://${trimmed.replaceFirst("cfb.org.au", "cbf.org.au", ignoreCase = true)}"
                    else ->
                        "https://$trimmed"
                }
                withLink(
                    LinkAnnotation.Url(
                        url = targetUri,
                        styles = linkStyle,
                        linkInteractionListener = { openUrl(context, targetUri) }
                    )
                ) {
                    append(trimmed)
                }
                cursor = end
            }
            if (cursor < text.length) {
                append(text.substring(cursor))
            }
        }
    }

    Text(
        text = annotated,
        fontSize = fontSize,
        lineHeight = lineHeight,
        color = color,
        textAlign = textAlign,
        softWrap = true,
        modifier = modifier
    )
}

@Composable
internal fun OnDemandMiniPlayerBar(
    clip: OmnyClipInfo,
    showName: String,
    showImageUrl: String? = null,
    isPlaying: Boolean,
    isBuffering: Boolean,
    positionMs: Long = 0L,
    durationMs: Long = 0L,
    playbackSpeed: Float = 1.0f,
    sleepTimerRemainingSec: Long? = null,
    stopAtEndOfEpisode: Boolean = false,
    errorText: String? = null,
    hasPreviousEpisode: Boolean = false,
    hasNextEpisode: Boolean = false,
    onOpenShow: () -> Unit,
    onPlayPause: () -> Unit,
    onStop: () -> Unit,
    onPreviousEpisode: () -> Unit = {},
    onNextEpisode: () -> Unit = {},
    onSeek: (Long) -> Unit = {},
    onSkipBy: (Long) -> Unit = {},
    onSelectSpeed: (Float) -> Unit = {},
    onOpenSleepTimer: () -> Unit = {},
    onRequestAddBookmark: (Long) -> Unit = {},
    onScrubbingChanged: (Boolean) -> Unit = {}
) {
    val ios = LocalIosColors.current
    val context = LocalContext.current
    val view = LocalView.current
    val adaptive = LocalAdaptiveLayout.current
    val largeText = LocalLargeTextAccessibility.current
    val resolveImage = LocalImageModelResolver.current
    val onImageError = LocalImageErrorHandler.current

    var isExpanded by rememberSaveable(adaptive.isCompactHeight) {
        mutableStateOf(!adaptive.isCompactHeight)
    }
    var showRemainingTime by remember(clip.id) { mutableStateOf(false) }

    val effectiveDurationMs = if (durationMs > 0L) durationMs else (clip.durationSeconds * 1000.0).toLong()
    val safeDuration = effectiveDurationMs.coerceAtLeast(1_000L)
    var isDragging by remember(clip.id) { mutableStateOf(false) }
    var dragFraction by remember(clip.id) { mutableFloatStateOf(0f) }
    DisposableEffect(clip.id, isExpanded) {
        onDispose {
            if (isDragging) {
                isDragging = false
                onScrubbingChanged(false)
            }
        }
    }
    val progressFraction = if (isDragging) {
        dragFraction
    } else if (effectiveDurationMs > 0L) {
        (positionMs.toFloat() / effectiveDurationMs.toFloat()).coerceIn(0f, 1f)
    } else {
        0f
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

    val miniHeading = remember(clip.title, showName) {
        clip.displayTitleForShow(showName)
    }
    val miniDate = remember(clip.publishedUtc) {
        formatOmnyPublishedDate(clip.publishedUtc)
    }
    val miniSubtitle = remember(miniHeading, showName, miniDate) {
        when {
            miniHeading.equals(showName, ignoreCase = true) && miniDate.isNotBlank() ->
                "$miniDate • On Demand"
            miniHeading.equals(showName, ignoreCase = true) ->
                "On Demand"
            showName.isNotBlank() && miniDate.isNotBlank() ->
                "$showName • $miniDate"
            showName.isNotBlank() ->
                "$showName • On Demand"
            miniDate.isNotBlank() ->
                "$miniDate • On Demand"
            else ->
                "On Demand"
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(ios.chromeBar)
    ) {
        if (!isExpanded) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(2.5.dp)
                    .background(ios.separator.copy(alpha = 0.45f))
            ) {
                if (progressFraction > 0f) {
                    Box(
                        modifier = Modifier
                            .fillMaxHeight()
                            .fillMaxWidth(progressFraction)
                            .background(AliveMagenta)
                    )
                }
            }
        } else {
            HorizontalDivider(
                thickness = 0.5.dp,
                color = ios.separator.copy(alpha = 0.65f)
            )
        }

        // Header row: Episode photo + Title/Subtitle (tappable to open show) + quick/expand/close controls
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(10.dp))
                    .clickable(onClick = onOpenShow),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(if (isExpanded) 46.dp else 40.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(
                            Brush.linearGradient(
                                listOf(AliveMagenta.copy(alpha = 0.22f), AlivePurple.copy(alpha = 0.22f))
                            )
                        )
                        .border(0.8.dp, AliveMagenta.copy(alpha = 0.55f), RoundedCornerShape(10.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Podcasts,
                        contentDescription = null,
                        tint = AliveMagenta.copy(alpha = 0.55f),
                        modifier = Modifier.size(20.dp)
                    )
                    if (activeThumbModel != null) {
                        AsyncImage(
                            model = buildSafeImageRequest(context, activeThumbModel),
                            contentDescription = miniHeading,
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
                }
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = miniHeading,
                        fontSize = if (largeText) 14.sp else 13.sp,
                        lineHeight = if (largeText) 19.sp else 17.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = ios.labelPrimary,
                        maxLines = if (largeText) 2 else 1,
                        softWrap = largeText,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = miniSubtitle,
                        fontSize = if (largeText) 12.sp else 11.sp,
                        lineHeight = if (largeText) 16.sp else 14.sp,
                        color = ios.labelSecondary,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            Spacer(Modifier.width(4.dp))

            if (!isExpanded) {
                IconButton(
                    onClick = {
                        performSubtleHaptic(view)
                        onPreviousEpisode()
                    },
                    enabled = hasPreviousEpisode,
                    modifier = Modifier.size(32.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.SkipPrevious,
                        contentDescription = "Previous episode",
                        tint = if (hasPreviousEpisode) ios.labelPrimary else ios.labelTertiary.copy(alpha = 0.4f),
                        modifier = Modifier.size(20.dp)
                    )
                }
                IconButton(
                    onClick = {
                        performSubtleHaptic(view)
                        onPlayPause()
                    },
                    modifier = Modifier.size(34.dp)
                ) {
                    when {
                        isBuffering -> CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = AliveMagenta
                        )
                        isPlaying -> Icon(
                            imageVector = Icons.Rounded.Pause,
                            contentDescription = "Pause clip",
                            tint = ios.labelPrimary,
                            modifier = Modifier.size(22.dp)
                        )
                        else -> Icon(
                            imageVector = Icons.Rounded.PlayArrow,
                            contentDescription = "Resume clip",
                            tint = ios.labelPrimary,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
                IconButton(
                    onClick = {
                        performSubtleHaptic(view)
                        onNextEpisode()
                    },
                    enabled = hasNextEpisode,
                    modifier = Modifier.size(32.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.SkipNext,
                        contentDescription = "Next episode",
                        tint = if (hasNextEpisode) ios.labelPrimary else ios.labelTertiary.copy(alpha = 0.4f),
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            IconButton(
                onClick = {
                    performSubtleHaptic(view)
                    isExpanded = !isExpanded
                },
                modifier = Modifier.size(32.dp)
            ) {
                Icon(
                    imageVector = if (isExpanded) Icons.Rounded.KeyboardArrowDown else Icons.Rounded.KeyboardArrowUp,
                    contentDescription = if (isExpanded) "Collapse player controls" else "Expand player controls",
                    tint = ios.labelSecondary,
                    modifier = Modifier.size(22.dp)
                )
            }
            IconButton(
                onClick = {
                    performSubtleHaptic(view)
                    onStop()
                },
                modifier = Modifier.size(32.dp)
            ) {
                Icon(
                    imageVector = Icons.Rounded.Close,
                    contentDescription = "Stop and dismiss player",
                    tint = ios.labelSecondary,
                    modifier = Modifier.size(20.dp)
                )
            }
        }

        // Expanded Full ExoPlayer Controls: Slider, Elapsed/Remaining time, Prev/Play-Pause/Next, -15s, +30s, Speed, Bookmark, Sleep Timer
        AnimatedVisibility(
            visible = isExpanded,
            enter = expandVertically(animationSpec = tween(220, easing = FastOutSlowInEasing)) +
                fadeIn(animationSpec = tween(180)),
            exit = shrinkVertically(animationSpec = tween(180, easing = FastOutSlowInEasing)) +
                fadeOut(animationSpec = tween(140))
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 12.dp, end = 12.dp, bottom = 10.dp)
            ) {
                @Suppress("DEPRECATION")
                Slider(
                    value = progressFraction,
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
                        .height(24.dp)
                )

                val displayPosMs = if (isDragging) (dragFraction * safeDuration).toLong() else positionMs
                val remMs = (effectiveDurationMs - displayPosMs).coerceAtLeast(0L)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = formatDurationMs(displayPosMs),
                        fontSize = 11.sp,
                        lineHeight = 14.sp,
                        color = ios.labelSecondary,
                        maxLines = 1,
                        softWrap = false
                    )
                    Text(
                        text = if (showRemainingTime) "-${formatDurationMs(remMs)} left" else formatDurationMs(effectiveDurationMs),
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
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // Always-visible episode transport: Previous Episode, Play/Pause, Next Episode
                    IconButton(
                        onClick = {
                            performSubtleHaptic(view)
                            onPreviousEpisode()
                        },
                        enabled = hasPreviousEpisode,
                        modifier = Modifier.size(34.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.SkipPrevious,
                            contentDescription = "Previous episode",
                            tint = if (hasPreviousEpisode) ios.labelPrimary else ios.labelTertiary.copy(alpha = 0.35f),
                            modifier = Modifier.size(22.dp)
                        )
                    }

                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(AliveMagenta)
                            .clickable {
                                performSubtleHaptic(view)
                                onPlayPause()
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        when {
                            isBuffering -> CircularProgressIndicator(
                                color = Color.White,
                                strokeWidth = 2.dp,
                                modifier = Modifier.size(18.dp)
                            )
                            isPlaying -> Icon(
                                imageVector = Icons.Rounded.Pause,
                                contentDescription = "Pause clip",
                                tint = Color.White,
                                modifier = Modifier.size(20.dp)
                            )
                            else -> Icon(
                                imageVector = Icons.Rounded.PlayArrow,
                                contentDescription = "Resume clip",
                                tint = Color.White,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }

                    IconButton(
                        onClick = {
                            performSubtleHaptic(view)
                            onNextEpisode()
                        },
                        enabled = hasNextEpisode,
                        modifier = Modifier.size(34.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.SkipNext,
                            contentDescription = "Next episode",
                            tint = if (hasNextEpisode) ios.labelPrimary else ios.labelTertiary.copy(alpha = 0.35f),
                            modifier = Modifier.size(22.dp)
                        )
                    }

                    Spacer(Modifier.width(4.dp))
                    Box(
                        modifier = Modifier
                            .width(0.8.dp)
                            .height(22.dp)
                            .background(ios.separator.copy(alpha = 0.55f))
                    )
                    Spacer(Modifier.width(8.dp))

                    // Full ExoPlayer controls strip: -15s, +30s, Speed, Bookmark, Sleep Timer
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            onClick = { performSubtleHaptic(view); onSkipBy(-15_000L) },
                            shape = RoundedCornerShape(10.dp),
                            color = ios.cardSurface
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.FastRewind,
                                    contentDescription = "Back 15 seconds",
                                    tint = ios.labelPrimary,
                                    modifier = Modifier.size(15.dp)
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
                            color = ios.cardSurface
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Forward30,
                                    contentDescription = "Forward 30 seconds",
                                    tint = ios.labelPrimary,
                                    modifier = Modifier.size(15.dp)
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
                                onRequestAddBookmark(displayPosMs)
                            },
                            shape = RoundedCornerShape(10.dp),
                            color = ios.cardSurface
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
                            onClick = {
                                performSubtleHaptic(view)
                                onOpenSleepTimer()
                            },
                            shape = RoundedCornerShape(10.dp),
                            color = if (timerActive) AlivePurple.copy(alpha = 0.14f) else ios.cardSurface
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
                                onPlayPause()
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

internal fun copyTextToClipboard(context: Context, label: String, text: String) {
    val clean = text.trim()
    if (clean.isEmpty()) return
    try {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        @Suppress("UsePropertyAccessSyntax")
        cm?.setPrimaryClip(ClipData.newPlainText(label, clean))
    } catch (_: Throwable) {
    }
}

internal fun formatPlaybackSpeedLabel(speed: Float): String = when {
    kotlin.math.abs(speed - 0.75f) < 0.05f -> "0.75×"
    kotlin.math.abs(speed - 1.0f) < 0.05f -> "1×"
    kotlin.math.abs(speed - 1.25f) < 0.05f -> "1.25×"
    kotlin.math.abs(speed - 1.5f) < 0.05f -> "1.5×"
    else -> "2×"
}

@Composable
internal fun PlaybackSpeedSelectorChip(
    playbackSpeed: Float,
    onSelectSpeed: (Float) -> Unit,
    modifier: Modifier = Modifier
) {
    val ios = LocalIosColors.current
    val view = LocalView.current
    var expanded by remember { mutableStateOf(false) }

    Box(modifier = modifier) {
        Surface(
            onClick = {
                performSubtleHaptic(view)
                expanded = true
            },
            shape = RoundedCornerShape(10.dp),
            color = AlivePurple.copy(alpha = 0.14f)
        ) {
            Row(
                modifier = Modifier.padding(start = 10.dp, top = 6.dp, end = 6.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = formatPlaybackSpeedLabel(playbackSpeed),
                    fontSize = 12.sp,
                    lineHeight = 15.sp,
                    fontWeight = FontWeight.Bold,
                    color = ios.accentTint,
                    maxLines = 1,
                    softWrap = false
                )
                Icon(
                    imageVector = Icons.Rounded.ArrowDropDown,
                    contentDescription = "Choose playback speed",
                    tint = ios.accentTint,
                    modifier = Modifier.size(16.dp)
                )
            }
        }
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            modifier = Modifier.background(ios.cardSurface)
        ) {
            RadioPreferencesStore.PLAYBACK_SPEEDS.forEach { speed ->
                val isSelected = kotlin.math.abs(playbackSpeed - speed) < 0.05f
                DropdownMenuItem(
                    text = {
                        Text(
                            text = formatPlaybackSpeedLabel(speed),
                            fontSize = 14.sp,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                            color = if (isSelected) ios.accentTint else ios.labelPrimary
                        )
                    },
                    trailingIcon = if (isSelected) {
                        {
                            Icon(
                                imageVector = Icons.Rounded.Check,
                                contentDescription = "Selected",
                                tint = ios.accentTint,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    } else {
                        null
                    },
                    onClick = {
                        performSubtleHaptic(view)
                        expanded = false
                        onSelectSpeed(speed)
                    }
                )
            }
        }
    }
}

@Composable
internal fun SleepTimerDialog(
    remainingSec: Long?,
    activeLabel: String?,
    hasCurrentShowEndTime: Boolean,
    hasActiveOnDemandEpisode: Boolean = false,
    stopAtEndOfEpisode: Boolean = false,
    onSelectOption: (SleepTimerOption) -> Unit,
    onCancelTimer: () -> Unit,
    onDismiss: () -> Unit,
    onOpenCustomTimer: (() -> Unit)? = null
) {
    val ios = LocalIosColors.current
    val isTimerActive = (remainingSec != null && remainingSec > 0L) || stopAtEndOfEpisode
    val options = remember(hasCurrentShowEndTime, hasActiveOnDemandEpisode) {
        SleepTimerOption.entries.filter { opt ->
            (hasCurrentShowEndTime || opt != SleepTimerOption.END_OF_SHOW) &&
                (hasActiveOnDemandEpisode || opt != SleepTimerOption.END_OF_EPISODE)
        }
    }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = ios.cardSurface,
            border = BorderStroke(0.5.dp, ios.separator.copy(alpha = 0.55f))
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(18.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Rounded.Bedtime,
                        contentDescription = null,
                        tint = ios.accentTint,
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "Sleep Timer",
                        fontSize = 18.sp,
                        lineHeight = 24.sp,
                        fontWeight = FontWeight.Bold,
                        color = ios.labelPrimary,
                        modifier = Modifier.weight(1f)
                    )
                    val headerTimerText = when {
                        remainingSec != null && remainingSec > 0L -> formatDurationMs(remainingSec * 1000L)
                        stopAtEndOfEpisode -> "End of episode"
                        else -> null
                    }
                    if (headerTimerText != null) {
                        Text(
                            text = headerTimerText,
                            fontSize = 13.sp,
                            lineHeight = 18.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = AliveMagenta
                        )
                    }
                }

                Spacer(Modifier.height(6.dp))

                Text(
                    text = if (isTimerActive && !activeLabel.isNullOrBlank()) {
                        "Active: $activeLabel (gently fades out over 5s)"
                    } else {
                        "Audio will gently fade out over the final 5 seconds."
                    },
                    fontSize = 12.sp,
                    lineHeight = 17.sp,
                    color = ios.labelSecondary
                )

                Spacer(Modifier.height(12.dp))

                options.forEachIndexed { idx, opt ->
                    val isSelected = activeLabel == opt.label && isTimerActive
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable { onSelectOption(opt) }
                            .padding(horizontal = 10.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = opt.label,
                            fontSize = 15.sp,
                            lineHeight = 20.sp,
                            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                            color = if (isSelected) ios.accentTint else ios.labelPrimary,
                            modifier = Modifier.weight(1f)
                        )
                        if (isSelected) {
                            Icon(
                                imageVector = Icons.Rounded.Check,
                                contentDescription = "Selected",
                                tint = ios.accentTint,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                    if (idx < options.lastIndex || onOpenCustomTimer != null) {
                        HorizontalDivider(
                            thickness = 0.5.dp,
                            color = ios.separator.copy(alpha = 0.4f)
                        )
                    }
                }

                if (onOpenCustomTimer != null) {
                    val isCustomSelected = activeLabel?.startsWith("Custom") == true &&
                        remainingSec != null && remainingSec > 0L
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable(onClick = onOpenCustomTimer)
                            .padding(horizontal = 10.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (isCustomSelected) "$activeLabel (Edit…)" else "Custom duration…",
                            fontSize = 15.sp,
                            lineHeight = 20.sp,
                            fontWeight = if (isCustomSelected) FontWeight.SemiBold else FontWeight.Normal,
                            color = if (isCustomSelected) ios.accentTint else ios.labelPrimary,
                            modifier = Modifier.weight(1f)
                        )
                        Icon(
                            imageVector = Icons.Rounded.ChevronRight,
                            contentDescription = "Choose custom sleep timer duration",
                            tint = ios.labelTertiary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }

                Spacer(Modifier.height(12.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    if (isTimerActive) {
                        TextButton(onClick = onCancelTimer) {
                            Text(
                                text = "Turn Off",
                                color = AliveMagenta,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                    TextButton(onClick = onDismiss) {
                        Text(
                            text = "Close",
                            color = ios.accentTint,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        }
    }
}

@Composable
internal fun CastDeviceDialog(
    castState: CastUiState,
    onSelectDevice: (String) -> Unit,
    onTogglePlayPause: () -> Unit,
    onSeekBy: (Long) -> Unit,
    onSetVolume: (Float) -> Unit,
    onDisconnect: () -> Unit,
    onDismiss: () -> Unit
) {
    val ios = LocalIosColors.current
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = ios.cardSurface,
            border = BorderStroke(0.5.dp, ios.separator.copy(alpha = 0.55f))
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(18.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = if (castState.isConnected) Icons.Rounded.CastConnected else Icons.Rounded.Cast,
                        contentDescription = null,
                        tint = if (castState.isConnected) AliveMagenta else ios.accentTint,
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = if (castState.isConnected) {
                            castState.connectedDeviceName ?: "Connected Speaker"
                        } else {
                            "Cast to Device"
                        },
                        fontSize = 18.sp,
                        lineHeight = 24.sp,
                        fontWeight = FontWeight.Bold,
                        color = ios.labelPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                }

                Spacer(Modifier.height(10.dp))

                if (castState.isConnected) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = castState.nowCastingTitle?.takeIf { it.isNotBlank() } ?: "Alive 90.5FM",
                                fontSize = 14.sp,
                                lineHeight = 19.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = ios.labelPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = castState.nowCastingSubtitle?.takeIf { it.isNotBlank() }
                                    ?: "Casting Alive 90.5FM audio",
                                fontSize = 12.sp,
                                lineHeight = 16.sp,
                                color = AliveMagenta,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        if (!castState.isCastingLive) {
                            IconButton(
                                onClick = { onSeekBy(-15_000L) },
                                modifier = Modifier.size(34.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.FastRewind,
                                    contentDescription = "Rewind Cast 15 seconds",
                                    tint = ios.labelPrimary,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .background(AliveMagenta)
                                .clickable(onClick = onTogglePlayPause),
                            contentAlignment = Alignment.Center
                        ) {
                            when {
                                castState.isRemoteBuffering -> CircularProgressIndicator(
                                    color = Color.White,
                                    strokeWidth = 2.dp,
                                    modifier = Modifier.size(18.dp)
                                )
                                castState.isRemotePlaying -> Icon(
                                    imageVector = Icons.Rounded.Pause,
                                    contentDescription = "Pause Cast playback",
                                    tint = Color.White,
                                    modifier = Modifier.size(22.dp)
                                )
                                else -> Icon(
                                    imageVector = Icons.Rounded.PlayArrow,
                                    contentDescription = "Resume Cast playback",
                                    tint = Color.White,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        }
                        if (!castState.isCastingLive) {
                            IconButton(
                                onClick = { onSeekBy(30_000L) },
                                modifier = Modifier.size(34.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Forward30,
                                    contentDescription = "Forward Cast 30 seconds",
                                    tint = ios.labelPrimary,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.VolumeUp,
                            contentDescription = "Cast volume",
                            tint = ios.labelSecondary,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        @Suppress("DEPRECATION")
                        Slider(
                            value = castState.volume,
                            onValueChange = onSetVolume,
                            colors = SliderDefaults.colors(
                                thumbColor = AliveMagenta,
                                activeTrackColor = AliveMagenta,
                                inactiveTrackColor = ios.secondaryFill
                            ),
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End
                    ) {
                        TextButton(onClick = onDisconnect) {
                            Text(
                                text = "Disconnect",
                                color = AliveMagenta,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        TextButton(onClick = onDismiss) {
                            Text(
                                text = "Close",
                                color = ios.accentTint,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                } else {
                    if (castState.devices.isEmpty()) {
                        Text(
                            text = "No Cast speakers or TVs found on your Wi-Fi network.",
                            fontSize = 13.sp,
                            lineHeight = 19.sp,
                            color = ios.labelSecondary
                        )
                    } else {
                        castState.devices.forEachIndexed { idx, device ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .clickable {
                                        onSelectDevice(device.routeId)
                                        onDismiss()
                                    }
                                    .padding(horizontal = 10.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Speaker,
                                    contentDescription = null,
                                    tint = ios.accentTint,
                                    modifier = Modifier.size(20.dp)
                                )
                                Spacer(Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = device.name,
                                        fontSize = 15.sp,
                                        lineHeight = 20.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = ios.labelPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    if (device.description.isNotBlank()) {
                                        Text(
                                            text = device.description,
                                            fontSize = 12.sp,
                                            lineHeight = 16.sp,
                                            color = ios.labelSecondary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                            if (idx < castState.devices.lastIndex) {
                                HorizontalDivider(
                                    thickness = 0.5.dp,
                                    color = ios.separator.copy(alpha = 0.4f)
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End
                    ) {
                        TextButton(onClick = onDismiss) {
                            Text(
                                text = "Close",
                                color = ios.accentTint,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                    }
                }
            }
        }
    }
}

internal fun openNativeOutputSwitcher(context: Context): Boolean {
    return try {
        SystemOutputSwitcherDialogController.showDialog(context)
    } catch (_: Throwable) {
        false
    }
}

internal fun openUrl(context: Context, uri: String, smsBody: String? = null) {
    val safeIntent = SecurityPolicy.buildSafeExternalIntent(uri, smsBody) ?: return
    try {
        context.startActivity(safeIntent)
    } catch (_: Throwable) {
    }
}

internal fun openAppNotificationSettings(context: Context) {
    val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
        putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    try {
        context.startActivity(intent)
    } catch (_: Throwable) {
    }
}

internal fun shareText(
    context: Context,
    text: String,
    chooserTitle: String = "Share"
) {
    val cleanText = text.trim()
    if (cleanText.isEmpty()) return
    val sendIntent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_TEXT, cleanText)
    }
    val chooser = Intent.createChooser(sendIntent, chooserTitle).apply {
        if (context !is android.app.Activity) {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }
    try {
        context.startActivity(chooser)
    } catch (_: Throwable) {
    }
}
internal fun formatStorageBytes(bytes: Long): String {
    val safe = bytes.coerceAtLeast(0L)
    if (safe < 1024L) return "$safe B"
    val kb = safe / 1024.0
    if (kb < 1024.0) return String.format(Locale.ENGLISH, "%.1f KB", kb)
    val mb = kb / 1024.0
    if (mb < 1024.0) return String.format(Locale.ENGLISH, "%.1f MB", mb)
    val gb = mb / 1024.0
    return String.format(Locale.ENGLISH, "%.2f GB", gb)
}

@Composable
internal fun PermissionRequiredDialog(
    feature: PermissionGatedFeature,
    canPromptSystemDialog: Boolean,
    onRequestPermission: () -> Unit,
    onOpenSettings: () -> Unit,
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
                            .background(AliveMagenta.copy(alpha = 0.14f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.NotificationsActive,
                            contentDescription = null,
                            tint = AliveMagenta,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Permission Required",
                            fontSize = 18.sp,
                            lineHeight = 23.sp,
                            fontWeight = FontWeight.Bold,
                            color = ios.labelPrimary
                        )
                        Text(
                            text = feature.featureTitle,
                            fontSize = 12.sp,
                            lineHeight = 16.sp,
                            color = ios.labelSecondary
                        )
                    }
                }

                Spacer(Modifier.height(16.dp))

                HorizontalDivider(
                    thickness = 0.5.dp,
                    color = ios.separator.copy(alpha = 0.45f)
                )

                Spacer(Modifier.height(14.dp))

                Text(
                    text = feature.requirementSummary,
                    fontSize = 14.sp,
                    lineHeight = 21.sp,
                    color = ios.labelPrimary.copy(alpha = 0.9f)
                )

                Spacer(Modifier.height(12.dp))

                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = ios.secondaryFill.copy(alpha = 0.55f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = if (canPromptSystemDialog) {
                            feature.actionNote
                        } else {
                            "Android is currently blocking the in-app permission popup. Open App Settings below and enable Notifications to continue."
                        },
                        fontSize = 13.sp,
                        lineHeight = 19.sp,
                        fontWeight = FontWeight.Medium,
                        color = ios.labelSecondary,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                    )
                }

                Spacer(Modifier.height(18.dp))

                Button(
                    onClick = {
                        if (canPromptSystemDialog) onRequestPermission() else onOpenSettings()
                    },
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = AlivePurple),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(
                        imageVector = if (canPromptSystemDialog) Icons.Rounded.VerifiedUser else Icons.Rounded.Settings,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = if (canPromptSystemDialog) "Grant Permission" else "Open Permission Settings",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Color.White
                    )
                }

                Spacer(Modifier.height(6.dp))

                TextButton(
                    onClick = onDismiss,
                    modifier = Modifier.align(Alignment.End)
                ) {
                    Text(
                        text = "Not Now",
                        color = ios.labelSecondary,
                        fontWeight = FontWeight.Medium
                    )
                }
            }
        }
    }
}
