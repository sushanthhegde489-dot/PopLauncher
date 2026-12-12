package com.sushanth.poplauncher.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.core.graphics.toColorInt
import java.util.Locale
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt

// ============================================================
// MAROON (brand accent)
// ============================================================

val Maroon = Color(0xFF8B1E3F)
val MaroonLight = Color(0xFFB83A5C)
val MaroonDark = Color(0xFF5E1029)

val MaroonContainer = Color(0xFF64182F)
val MaroonContainerLight = Color(0xFFFFD9E2)


// ============================================================
// WARM ACCENT COLORS
// ============================================================

val Rose = Color(0xFFC94F70)
val RoseLight = Color(0xFFE9829D)
val RoseDark = Color(0xFF8F2948)

val Peach = Color(0xFFD9795B)
val PeachLight = Color(0xFFF0A58E)
val PeachDark = Color(0xFF99452F)


// ============================================================
// PREDEFINED THEME PALETTE COLORS
// ============================================================

val CyanPrimary = Color(0xFF4FB8C8)
val CyanSecondary = Color(0xFF8FD3DD)

val AmberPrimary = Color(0xFFE0A43A)
val AmberSecondary = Color(0xFFEDC57A)

val EmeraldPrimary = Color(0xFF3FB58F)
val EmeraldSecondary = Color(0xFF86D3B8)

val VioletPrimary = Color(0xFFA58BD8)
val VioletSecondary = Color(0xFFC6B4E8)

val CoralPrimary = Color(0xFFE0706A)
val CoralSecondary = Color(0xFFEDA09B)

fun parseHexColor(hex: String, fallback: Color = Color(0xFFFF007F)): Color {
    return try {
        val cleanHex = hex.trim().removePrefix("#")
        val colorInt = when (cleanHex.length) {
            6, 8 -> "#$cleanHex".toColorInt()
            else -> return fallback
        }
        Color(colorInt)
    } catch (_: Throwable) {
        fallback
    }
}

fun colorToHex(color: Color): String {
    val r = (color.red * 255f).roundToInt().coerceIn(0, 255)
    val g = (color.green * 255f).roundToInt().coerceIn(0, 255)
    val b = (color.blue * 255f).roundToInt().coerceIn(0, 255)
    return String.format(Locale.US, "#%02X%02X%02X", r, g, b)
}


// ============================================================
// DARK MODE (warm graphite neutrals; maroon stays in the accent)
// ============================================================

val DarkBackground = Color(0xFF121112)
val DarkSurface = Color(0xFF19181A)
val DarkSurfaceVariant = Color(0xFF252325)
val DarkSurfaceContainer = Color(0xFF1F1D1F)

val DarkOnBackground = Color(0xFFF2F0F0)
val DarkOnSurface = Color(0xFFF2F0F0)
val DarkOnSurfaceVariant = Color(0xFFB8B3B4)

val DarkOutline = Color(0xFF6E696B)
val DarkOutlineVariant = Color(0xFF3A3738)


// ============================================================
// LIGHT MODE
// ============================================================

val LightBackground = Color(0xFFF8F7F6)
val LightSurface = Color(0xFFFCFBFA)
val LightSurfaceVariant = Color(0xFFEAE7E6)
val LightSurfaceContainer = Color(0xFFF1EFEE)

val LightOnBackground = Color(0xFF1C1A1B)
val LightOnSurface = Color(0xFF1C1A1B)
val LightOnSurfaceVariant = Color(0xFF5A5556)

val LightOutline = Color(0xFF8C8688)
val LightOutlineVariant = Color(0xFFD6D2D2)


// ============================================================
// ACCENT & PARTICLE COLORS
// ============================================================

val ChartCoral = Color(0xFFE97856)
val ChartAmber = Color(0xFFE5A83B)

private val DarkContrastCandidate = Color(0xFF181516)

fun bestOnColor(background: Color): Color {
    val whiteContrast = contrastRatio(background, Color.White)
    val darkContrast = contrastRatio(background, DarkContrastCandidate)
    return if (whiteContrast >= darkContrast) Color.White else DarkContrastCandidate
}

fun contrastRatio(first: Color, second: Color): Float {
    val l1 = relativeLuminance(first)
    val l2 = relativeLuminance(second)
    val lighter = max(l1, l2)
    val darker = min(l1, l2)
    return (lighter + 0.05f) / (darker + 0.05f)
}

fun blend(foreground: Color, background: Color, amount: Float): Color {
    val a = amount.coerceIn(0f, 1f)
    val inv = 1f - a
    return Color(
        red = foreground.red * a + background.red * inv,
        green = foreground.green * a + background.green * inv,
        blue = foreground.blue * a + background.blue * inv,
        alpha = 1f
    )
}

private fun relativeLuminance(color: Color): Float {
    fun linear(channel: Float): Float =
        if (channel <= 0.03928f) channel / 12.92f else ((channel + 0.055f) / 1.055f).pow(2.4f)
    return 0.2126f * linear(color.red) + 0.7152f * linear(color.green) + 0.0722f * linear(color.blue)
}

/**
 * Moves [color] toward [towards] in small steps until it reads at [minRatio] on [surface].
 * Used so an accent that is fine as a fill is also readable when it is used as text.
 */
fun readableOn(color: Color, surface: Color, towards: Color, minRatio: Float = 4.5f): Color {
    var result = color
    var step = 0
    while (contrastRatio(result, surface) < minRatio && step < 20) {
        step++
        result = blend(towards, color, step * 0.05f)
    }
    return result
}
