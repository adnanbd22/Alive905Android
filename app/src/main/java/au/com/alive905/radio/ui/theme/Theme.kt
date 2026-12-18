package au.com.alive905.radio.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import au.com.alive905.radio.ui.screens.LocalLargeTextAccessibility
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.sp

// Alive 90.5FM Brand Palette
val AlivePurple = Color(0xFF4E2A84)
val AliveCyan = Color(0xFF1CB5E0)
val AliveMagenta = Color(0xFFE81C7B)
val AliveOrange = Color(0xFFF0722E)
val AliveLime = Color(0xFF96C93D)

val AliveBrandColors = listOf(AlivePurple, AliveCyan, AliveMagenta, AliveOrange, AliveLime)

enum class ThemePreference {
    SYSTEM,
    LIGHT,
    DARK
}

@Immutable
data class IosColors(
    val isDark: Boolean,
    val groupedBackground: Color,
    val cardSurface: Color,
    val secondaryFill: Color,
    val segmentedTrack: Color,
    val segmentedThumb: Color,
    val separator: Color,
    val labelPrimary: Color,
    val labelSecondary: Color,
    val labelTertiary: Color,
    val chromeBar: Color,
    val accentTint: Color
)

private val LightIosColors = IosColors(
    isDark = false,
    groupedBackground = Color(0xFFF2F2F7),
    cardSurface = Color(0xFFFFFFFF),
    secondaryFill = Color(0xFFE5E5EA),
    segmentedTrack = Color(0xFFE3E3E8),
    segmentedThumb = Color(0xFFFFFFFF),
    separator = Color(0xFFC6C6C8),
    labelPrimary = Color(0xFF000000),
    labelSecondary = Color(0xFF6C6C70),
    labelTertiary = Color(0xFFC7C7CC),
    chromeBar = Color(0xFFF9F9FB),
    accentTint = AlivePurple
)

private val DarkIosColors = IosColors(
    isDark = true,
    groupedBackground = Color(0xFF000000),
    cardSurface = Color(0xFF1C1C1E),
    secondaryFill = Color(0xFF2C2C2E),
    segmentedTrack = Color(0xFF2C2C2E),
    segmentedThumb = Color(0xFF636366),
    separator = Color(0xFF38383A),
    labelPrimary = Color(0xFFFFFFFF),
    labelSecondary = Color(0xFF98989D),
    labelTertiary = Color(0xFF48484A),
    chromeBar = Color(0xFF161618),
    accentTint = Color(0xFFBF94FF)
)

val LocalIosColors = staticCompositionLocalOf { LightIosColors }

private val LightColors = lightColorScheme(
    primary = AlivePurple,
    onPrimary = Color.White,
    secondary = AliveCyan,
    onSecondary = Color.White,
    tertiary = AliveMagenta,
    onTertiary = Color.White,
    background = Color(0xFFF2F2F7),
    onBackground = Color(0xFF000000),
    surface = Color.White,
    onSurface = Color(0xFF000000),
    surfaceVariant = Color(0xFFE5E5EA),
    onSurfaceVariant = Color(0xFF6C6C70)
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFFBF94FF),
    onPrimary = Color(0xFF1A0E2E),
    secondary = AliveCyan,
    onSecondary = Color.Black,
    tertiary = AliveMagenta,
    onTertiary = Color.White,
    background = Color(0xFF000000),
    onBackground = Color.White,
    surface = Color(0xFF1C1C1E),
    onSurface = Color.White,
    surfaceVariant = Color(0xFF2C2C2E),
    onSurfaceVariant = Color(0xFF98989D)
)

@Composable
fun Alive905Theme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkColors else LightColors
    val iosColors = if (darkTheme) DarkIosColors else LightIosColors
    CompositionLocalProvider(LocalIosColors provides iosColors) {
        val largeText = LocalLargeTextAccessibility.current
        val baseTypography = MaterialTheme.typography
        val scaledTypography = if (!largeText) {
            baseTypography
        } else {
            baseTypography.copy(
                headlineMedium = baseTypography.headlineMedium.copy(fontSize = 26.sp, lineHeight = 32.sp),
                titleLarge = baseTypography.titleLarge.copy(fontSize = 21.sp, lineHeight = 27.sp),
                titleMedium = baseTypography.titleMedium.copy(fontSize = 18.sp, lineHeight = 24.sp),
                bodyLarge = baseTypography.bodyLarge.copy(fontSize = 18.sp, lineHeight = 25.sp),
                bodyMedium = baseTypography.bodyMedium.copy(fontSize = 16.sp, lineHeight = 22.sp),
                bodySmall = baseTypography.bodySmall.copy(fontSize = 14.sp, lineHeight = 19.sp),
                labelLarge = baseTypography.labelLarge.copy(fontSize = 16.sp, lineHeight = 21.sp),
                labelMedium = baseTypography.labelMedium.copy(fontSize = 14.sp, lineHeight = 18.sp),
                labelSmall = baseTypography.labelSmall.copy(fontSize = 12.sp, lineHeight = 16.sp)
            )
        }
        CompositionLocalProvider(LocalLargeTextAccessibility provides largeText) {
            MaterialTheme(
                colorScheme = colorScheme,
                typography = scaledTypography,
                content = content
            )
        }
    }
}
