package com.sushanth.poplauncher.widgets.builtin

import androidx.compose.ui.text.TextStyle
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.text.BasicText
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import androidx.compose.ui.unit.sp
import kotlin.math.sqrt

/** Colours a built-in widget draws with. Read it with [LocalWidgetPalette]. */
data class WidgetPalette(
    val style: BuiltinWidgetStyle,
    val background: Color,
    val content: Color,
    val muted: Color,
    val accent: Color,
    /** Faint colour for empty dots, tracks and dividers. */
    val track: Color
) {
    val isNothing: Boolean get() = style == BuiltinWidgetStyle.NOTHING
}

val LocalWidgetPalette = staticCompositionLocalOf {
    WidgetPalette(BuiltinWidgetStyle.STANDARD, Color.Black, Color.White, Color.Gray, Color.Red, Color.DarkGray)
}

/**
 * How much a widget's contents grow or shrink with its size, so a resized widget still
 * looks balanced instead of keeping small text in a big card.
 * [ui] scales headline values, icons and dots; [text] scales body text more gently.
 */
data class WidgetScale(val ui: Float, val text: Float) {
    companion object {
        val Default = WidgetScale(1f, 1f)

        /** Reference size is the default 2x1 cell widget (about 200 x 120 dp). */
        fun forSize(widthDp: Float, heightDp: Float): WidgetScale {
            if (widthDp <= 0f || heightDp <= 0f) return Default
            val ui = minOf(widthDp / 200f, heightDp / 120f).coerceIn(0.8f, 2.2f)
            return WidgetScale(ui, sqrt(ui).coerceIn(0.9f, 1.4f))
        }
    }
}

val LocalWidgetScale = staticCompositionLocalOf { WidgetScale.Default }

/** This size, grown or shrunk with the widget. */
@Composable
@ReadOnlyComposable
fun Dp.scaled(): Dp = this * LocalWidgetScale.current.ui

/** Nothing's signature red. */
val NothingRed = Color(0xFFD71921)

@Composable
fun rememberWidgetPalette(style: BuiltinWidgetStyle): WidgetPalette {
    val scheme = MaterialTheme.colorScheme
    val dark = scheme.background.luminance() < 0.5f
    return when (style) {
        BuiltinWidgetStyle.NOTHING -> if (dark) {
            WidgetPalette(style, Color(0xFF1C1C1E), Color(0xFFF2F2F2), Color(0xFF8E8E93), NothingRed, Color(0xFF3A3A3C))
        } else {
            WidgetPalette(style, Color(0xFFF4F4F4), Color(0xFF111111), Color(0xFF6E6E6E), NothingRed, Color(0xFFD9D9D9))
        }
        BuiltinWidgetStyle.STANDARD -> WidgetPalette(
            style,
            background = scheme.surfaceContainerHigh,
            content = scheme.onSurface,
            muted = scheme.onSurfaceVariant,
            accent = scheme.primary,
            track = scheme.outlineVariant.copy(alpha = 0.5f)
        )
    }
}

/** Everything a widget body needs: its saved data, its size, and a way to save settings. */
data class BuiltinWidgetState(
    val widget: BuiltinWidget,
    val widthDp: Float,
    val heightDp: Float,
    val updateConfig: (Map<String, String?>) -> Unit
) {
    val config: Map<String, String> get() = widget.config
    /** Rough size buckets so layouts can adapt. Standard cell = 2 fine cells. */
    val isCompact: Boolean get() = widthDp < 150f || heightDp < 110f
    val isWide: Boolean get() = widthDp >= heightDp * 1.6f
    /** About one standard cell wide (2 fine cells): room for a word or two per line. */
    val isNarrow: Boolean get() = widthDp < 130f
    /** Clearly taller than wide, with room to stack things vertically. */
    val isTall: Boolean get() = heightDp >= widthDp * 1.3f && heightDp >= 200f
    /** Roomy in both directions (4x4 and up). */
    val isLarge: Boolean get() = widthDp >= 170f && heightDp >= 200f
    val scale: WidgetScale get() = WidgetScale.forSize(widthDp, heightDp)
}

/** The rounded card every built-in widget sits in, filling its grid cells. */
@Composable
fun BuiltinWidgetCard(
    style: BuiltinWidgetStyle,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
    contentPadding: Dp = 14.dp,
    scale: WidgetScale = WidgetScale.Default,
    content: @Composable BoxScope.() -> Unit
) {
    val palette = rememberWidgetPalette(style)
    val haptic = LocalHapticFeedback.current
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    // Fades in with a slight grow when first shown (no bounce), and dips slightly while pressed.
    val appear = remember { Animatable(0.96f) }
    LaunchedEffect(Unit) { appear.animateTo(1f, spring(dampingRatio = 1f, stiffness = 400f)) }
    val press by animateFloatAsState(if (pressed) 0.97f else 1f, spring(dampingRatio = 0.8f, stiffness = 800f), label = "cardPress")
    val shape = RoundedCornerShape(26.dp)
    CompositionLocalProvider(LocalWidgetPalette provides palette, LocalWidgetScale provides scale) {
        Box(
            modifier = modifier
                .fillMaxSize()
                .graphicsLayer {
                    val sc = appear.value * press
                    scaleX = sc
                    scaleY = sc
                    alpha = ((appear.value - 0.96f) / 0.04f).coerceIn(0f, 1f)
                }
                .clip(shape)
                .background(palette.background)
                // Hairline edge so widgets read as objects on busy wallpapers.
                .border(0.75.dp, palette.content.copy(alpha = 0.08f), shape)
                .then(
                    if (onClick != null) Modifier.clickable(interactionSource = interaction, indication = null) {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onClick()
                    } else Modifier
                )
                .padding(contentPadding * scale.text),
            content = content
        )
    }
}

/** Small caption: spaced monospace caps for Nothing style, Material label otherwise. */
@Composable
fun WidgetLabel(text: String, modifier: Modifier = Modifier, color: Color? = null, maxLines: Int = 1) {
    val p = LocalWidgetPalette.current
    val size = (if (p.isNothing) 11.sp else 12.sp) * LocalWidgetScale.current.text
    // Shrinks to fit instead of cutting off with "…".
    BasicText(
        text = if (p.isNothing) text.uppercase() else text,
        modifier = modifier,
        style = TextStyle(
            color = color ?: p.muted,
            fontFamily = if (p.isNothing) FontFamily.Monospace else null,
            fontSize = size,
            letterSpacing = if (p.isNothing) 1.2.sp else 0.2.sp,
            fontWeight = if (p.isNothing) FontWeight.Normal else FontWeight.Medium
        ),
        maxLines = maxLines,
        overflow = TextOverflow.Clip,
        autoSize = TextAutoSize.StepBased(minFontSize = 7.sp, maxFontSize = size, stepSize = 0.5.sp)
    )
}

/** Regular body text in the widget's style. */
@Composable
fun WidgetText(
    text: String,
    modifier: Modifier = Modifier,
    size: TextUnit = 14.sp,
    color: Color? = null,
    weight: FontWeight? = null,
    maxLines: Int = 1,
    textAlign: TextAlign? = null
) {
    val p = LocalWidgetPalette.current
    val scaledSize = size * LocalWidgetScale.current.text
    // Shrinks to fit instead of cutting off with "…".
    BasicText(
        text = text,
        modifier = modifier,
        style = TextStyle(
            color = color ?: p.content,
            fontSize = scaledSize,
            fontFamily = if (p.isNothing) FontFamily.Monospace else null,
            fontWeight = weight,
            textAlign = textAlign ?: TextAlign.Unspecified
        ),
        maxLines = maxLines,
        overflow = TextOverflow.Clip,
        autoSize = TextAutoSize.StepBased(minFontSize = 8.sp, maxFontSize = scaledSize, stepSize = 0.5.sp)
    )
}

/** The headline number/value: dot-matrix for Nothing style, bold text for Standard. Grows with the widget. */
@Composable
fun WidgetValue(
    text: String,
    modifier: Modifier = Modifier,
    height: Dp = 30.dp,
    color: Color? = null,
    /** False when [height] is already the final size (see [WidgetHero]). */
    scaleWithWidget: Boolean = true
) {
    val p = LocalWidgetPalette.current
    val target = if (scaleWithWidget) height.scaled() else height
    // Values roll up/down when they change (battery %, steps, temperature...).
    AnimatedContent(
        targetState = text,
        modifier = modifier,
        transitionSpec = {
            (slideInVertically { it / 2 } + fadeIn()) togetherWith (slideOutVertically { -it / 2 } + fadeOut())
        },
        label = "widgetValue"
    ) { value ->
        if (p.isNothing) {
            // Dot-matrix text has a fixed width per character, so cap its height to fit the row.
            BoxWithConstraints {
                val cols = (value.length * (DotMatrixFont.COLS + 1) - 1).coerceAtLeast(1)
                val fit = if (maxWidth == Dp.Infinity) target else maxWidth * DotMatrixFont.ROWS.toFloat() / cols.toFloat()
                DotMatrixText(text = value, color = color ?: p.content, height = min(target, fit))
            }
        } else {
            val fontSize = (target.value * 1.05f).sp
            BasicText(
                text = value,
                style = TextStyle(
                    color = color ?: p.content,
                    fontSize = fontSize,
                    fontWeight = FontWeight.Medium,
                    letterSpacing = (-0.5).sp
                ),
                maxLines = 1,
                autoSize = TextAutoSize.StepBased(minFontSize = 10.sp, maxFontSize = fontSize)
            )
        }
    }
}

/**
 * A row of [total] dots, the first [filled] in [color]. Dots shrink so the whole row
 * always fits the width (a small widget would otherwise cut the last dots off).
 */
@Composable
fun WidgetDots(total: Int, filled: Int, color: Color, modifier: Modifier = Modifier) {
    val p = LocalWidgetPalette.current
    val preferred = 8.dp.scaled()
    BoxWithConstraints(modifier) {
        // Each dot takes its size plus ~60% of it as a gap.
        val fit = if (maxWidth == Dp.Infinity) preferred else maxWidth / (total * 1.6f - 0.6f)
        val dot = min(preferred, fit)
        androidx.compose.foundation.layout.Row(
            horizontalArrangement = Arrangement.spacedBy(dot * 0.6f),
            verticalAlignment = Alignment.CenterVertically
        ) {
            repeat(total) { i ->
                Box(
                    Modifier
                        .size(dot)
                        .clip(androidx.compose.foundation.shape.CircleShape)
                        .background(if (i < filled) color else p.track)
                )
            }
        }
    }
}

/**
 * The headline value, as large as the space it is given allows (up to [maxHeight]) while
 * still fitting the width. Give it a weight in a Column so it takes the room that's left.
 */
@Composable
fun WidgetHero(
    text: String,
    modifier: Modifier = Modifier,
    color: Color? = null,
    maxHeight: Dp = 88.dp,
    alignment: Alignment = Alignment.CenterStart
) {
    BoxWithConstraints(modifier, contentAlignment = alignment) {
        val room = if (this.maxHeight == Dp.Infinity) 30.dp else this.maxHeight * 0.74f
        WidgetValue(text, height = min(room, maxHeight).coerceAtLeast(12.dp), color = color, scaleWithWidget = false)
    }
}

/** Shown inside a widget that still needs a permission or setup step. The message shrinks to fit. */
@Composable
fun WidgetSetupPrompt(title: String, message: String, actionLabel: String, onAction: () -> Unit) {
    val p = LocalWidgetPalette.current
    Column(
        modifier = Modifier.fillMaxSize().clickable(onClick = onAction),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        WidgetLabel(title)
        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.CenterStart) {
            WidgetText(message, size = 13.sp, color = p.content, maxLines = 6)
        }
        WidgetPill(actionLabel)
    }
}

/** A widget that can't work on this phone: title plus a message that shrinks to fit. */
@Composable
fun WidgetNotice(title: String, message: String) {
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        WidgetLabel(title)
        Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.CenterStart) {
            WidgetText(message, size = 13.sp, color = LocalWidgetPalette.current.muted, maxLines = 6)
        }
    }
}

/** A small flat button-like label in the accent colour. */
@Composable
fun WidgetPill(text: String, modifier: Modifier = Modifier) {
    val p = LocalWidgetPalette.current
    Box(
        modifier
            .clip(RoundedCornerShape(50))
            .background(p.accent)
            .padding(horizontal = 12.dp * LocalWidgetScale.current.text, vertical = 5.dp * LocalWidgetScale.current.text)
    ) {
        WidgetText(text, size = 12.sp, color = if (p.isNothing) Color.White else p.background, weight = FontWeight.Medium)
    }
}

/** Formats minutes as "3h 05m" / "42m". */
fun formatMinutes(totalMinutes: Long): String {
    val m = totalMinutes.coerceAtLeast(0)
    return if (m >= 60) "${m / 60}h ${(m % 60).toString().padStart(2, '0')}m" else "${m}m"
}
