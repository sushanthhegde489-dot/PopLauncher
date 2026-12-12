package com.sushanth.poplauncher.ui.theme

import androidx.compose.foundation.IndicationNodeFactory
import androidx.compose.foundation.LocalIndication
import androidx.compose.ui.platform.LocalHapticFeedback
import com.sushanth.poplauncher.ui.HapticIndication
import com.sushanth.poplauncher.ui.TrackingHapticFeedback
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

val PopLauncherDarkColorScheme = darkColorScheme(
    primary = MaroonLight,
    onPrimary = Color.White,
    primaryContainer = MaroonContainer,
    onPrimaryContainer = MaroonContainerLight,
    secondary = RoseLight,
    onSecondary = Color(0xFF3B0718),
    secondaryContainer = Color(0xFF5A1C30),
    onSecondaryContainer = Color(0xFFFFD9E2),
    tertiary = PeachLight,
    onTertiary = Color(0xFF3A0E06),
    tertiaryContainer = Color(0xFF633021),
    onTertiaryContainer = Color(0xFFFFDBD0),
    background = DarkBackground,
    onBackground = DarkOnBackground,
    surface = DarkSurface,
    onSurface = DarkOnSurface,
    surfaceVariant = DarkSurfaceVariant,
    onSurfaceVariant = DarkOnSurfaceVariant,
    surfaceContainer = DarkSurfaceContainer,
    outline = DarkOutline,
    outlineVariant = DarkOutlineVariant,
    error = Color(0xFFFFB4AB),
    onError = Color(0xFF690005),
    errorContainer = Color(0xFF93000A),
    onErrorContainer = Color(0xFFFFDAD6)
)

val PopLauncherLightColorScheme = lightColorScheme(
    primary = Maroon,
    onPrimary = Color.White,
    primaryContainer = MaroonContainerLight,
    onPrimaryContainer = MaroonDark,
    secondary = RoseDark,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFFFD9E2),
    onSecondaryContainer = Color(0xFF4A0B20),
    tertiary = PeachDark,
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFFFDBD0),
    onTertiaryContainer = Color(0xFF4A160D),
    background = LightBackground,
    onBackground = LightOnBackground,
    surface = LightSurface,
    onSurface = LightOnSurface,
    surfaceVariant = LightSurfaceVariant,
    onSurfaceVariant = LightOnSurfaceVariant,
    surfaceContainer = LightSurfaceContainer,
    outline = LightOutline,
    outlineVariant = LightOutlineVariant,
    error = Color(0xFFBA1A1A),
    onError = Color.White,
    errorContainer = Color(0xFFFFDAD6),
    onErrorContainer = Color(0xFF410002)
)

val LocalIsMonochromeTheme = staticCompositionLocalOf { false }

@Composable
fun PopLauncherTheme(
    palette: ThemePalette = ThemePalette.DEFAULT_MAROON,
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = remember(palette, darkTheme) {
        val baseScheme = if (darkTheme) PopLauncherDarkColorScheme else PopLauncherLightColorScheme
        val paletteScheme = when {
            palette.isMonochrome -> {
                val monoPrimary = if (darkTheme) Color(0xFFEEEEEE) else Color(0xFF1E1E1E)
                val monoOnPrimary = if (darkTheme) Color(0xFF121212) else Color(0xFFFFFFFF)
                val monoBackground = if (darkTheme) Color(0xFF121212) else Color(0xFFF8F8F8)
                val monoSurface = if (darkTheme) Color(0xFF1C1C1C) else Color(0xFFEFEFEF)
                val monoSurfaceVariant = if (darkTheme) Color(0xFF282828) else Color(0xFFE2E2E2)
                val monoOnBg = if (darkTheme) Color(0xFFF5F5F5) else Color(0xFF151515)
                baseScheme.copy(
                    primary = monoPrimary,
                    onPrimary = monoOnPrimary,
                    primaryContainer = if (darkTheme) Color(0xFF333333) else Color(0xFFDDDDDD),
                    onPrimaryContainer = monoPrimary,
                    secondary = if (darkTheme) Color(0xFFCCCCCC) else Color(0xFF333333),
                    onSecondary = monoOnPrimary,
                    secondaryContainer = if (darkTheme) Color(0xFF2A2A2A) else Color(0xFFE8E8E8),
                    onSecondaryContainer = if (darkTheme) Color(0xFFEEEEEE) else Color(0xFF111111),
                    tertiary = if (darkTheme) Color(0xFFAAAAAA) else Color(0xFF555555),
                    onTertiary = monoOnPrimary,
                    background = monoBackground,
                    onBackground = monoOnBg,
                    surface = monoSurface,
                    onSurface = monoOnBg,
                    surfaceVariant = monoSurfaceVariant,
                    onSurfaceVariant = if (darkTheme) Color(0xFFCCCCCC) else Color(0xFF444444)
                )
            }
            palette != ThemePalette.DEFAULT_MAROON -> {
                val background = baseScheme.background
                val primary = palette.primary
                val accent = palette.accent
                val onAccent = bestOnColor(accent)
                val primaryContainer = blend(primary, background, if (darkTheme) 0.28f else 0.12f)
                val secondaryContainer = blend(accent, background, if (darkTheme) 0.22f else 0.10f)
                val tertiaryContainer = blend(accent, background, if (darkTheme) 0.20f else 0.10f)
                baseScheme.copy(
                    primary = primary,
                    onPrimary = palette.onPrimary,
                    primaryContainer = primaryContainer,
                    onPrimaryContainer = bestOnColor(primaryContainer),
                    secondary = accent,
                    onSecondary = onAccent,
                    secondaryContainer = secondaryContainer,
                    onSecondaryContainer = bestOnColor(secondaryContainer),
                    tertiary = accent,
                    onTertiary = onAccent,
                    tertiaryContainer = tertiaryContainer,
                    onTertiaryContainer = bestOnColor(tertiaryContainer)
                )
            }
            else -> baseScheme
        }
        // The accent is also used as text ("Select all", "Not now", links). Keep it readable
        // (WCAG AA, 4.5:1) on the lightest surface it sits on, and pick text that reads on it.
        val towards = if (darkTheme) Color.White else Color.Black
        val readablePrimary = readableOn(paletteScheme.primary, paletteScheme.surfaceVariant, towards)
        val readableSecondary = readableOn(paletteScheme.secondary, paletteScheme.surfaceVariant, towards)
        paletteScheme.copy(
            primary = readablePrimary,
            onPrimary = if (readablePrimary == paletteScheme.primary) paletteScheme.onPrimary else bestOnColor(readablePrimary),
            secondary = readableSecondary,
            onSecondary = if (readableSecondary == paletteScheme.secondary) paletteScheme.onSecondary else bestOnColor(readableSecondary)
        )
    }

    CompositionLocalProvider(
        LocalIsMonochromeTheme provides palette.isMonochrome
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = PopLauncherTypography
        ) {
            // Light tick on every standard tap, never doubled with a control's own haptic.
            val platformHaptics = LocalHapticFeedback.current
            val haptics = remember(platformHaptics) { TrackingHapticFeedback(platformHaptics) }
            val ripple = LocalIndication.current
            val indication = remember(ripple, haptics) {
                (ripple as? IndicationNodeFactory)?.let { HapticIndication(it, haptics) } ?: ripple
            }
            CompositionLocalProvider(
                LocalHapticFeedback provides haptics,
                LocalIndication provides indication,
                content = content
            )
        }
    }
}
