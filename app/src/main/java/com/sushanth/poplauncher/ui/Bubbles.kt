package com.sushanth.poplauncher.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import kotlin.math.sin

/*
 * PopLauncher's shared button/chip fill. Kept flat on purpose: no gloss or highlights.
 */

/** Fills the shape with a flat [tint]. [strength] is kept for older callers and ignored. */
fun Modifier.bubbleFill(tint: Color, shape: Shape = CircleShape, @Suppress("UNUSED_PARAMETER") strength: Float = 1f): Modifier = this
    // Flat fill: no gradient, no highlight, no glossy rim.
    .clip(shape)
    .background(tint)

/** Squishes slightly when pressed, like poking a bubble. Returns the scale to apply. */
@Composable
fun rememberBubblePress(interaction: MutableInteractionSource): Float {
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        if (pressed) 0.92f else 1f,
        spring(dampingRatio = 0.42f, stiffness = 600f),
        label = "bubblePress"
    )
    return scale
}

/** The primary action button: a glossy accent bubble pill. */
@Composable
fun BubbleButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    enabled: Boolean = true
) {
    val haptic = LocalHapticFeedback.current
    val interaction = remember { MutableInteractionSource() }
    val scale = rememberBubblePress(interaction)
    val tint = if (enabled) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant
    Row(
        modifier
            .heightIn(min = 52.dp)
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .bubbleFill(tint, RoundedCornerShape(50))
            .clickable(interactionSource = interaction, indication = null, enabled = enabled) {
                haptic.performHapticFeedback(HapticFeedbackType.ContextClick)
                onClick()
            }
            .padding(horizontal = 24.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)
    ) {
        CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onPrimary) {
            if (icon != null) Icon(icon, contentDescription = null, modifier = Modifier.size(18.dp))
            Text(text, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Medium)
        }
    }
}

/** A selectable bubble chip: selected ones are filled bubbles, others are clear soap rings. */
@Composable
fun BubbleChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    val interaction = remember { MutableInteractionSource() }
    val scale = rememberBubblePress(interaction)
    val shape = RoundedCornerShape(50)
    Box(
        modifier
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .then(
                if (selected) Modifier.bubbleFill(MaterialTheme.colorScheme.primaryContainer, shape, strength = 0.9f)
                else Modifier.clip(shape).border(1.dp, MaterialTheme.colorScheme.outlineVariant, shape)
            )
            .clickable(interactionSource = interaction, indication = null) {
                haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                onClick()
            }
            .padding(horizontal = 16.dp, vertical = 9.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            label,
            style = MaterialTheme.typography.labelLarge,
            color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1
        )
    }
}

private data class AmbientBubble(val x: Float, val y: Float, val r: Float, val speed: Float, val phase: Float)

/**
 * A few faint bubbles drifting slowly upward behind a screen's content.
 * Pass [animate] = false to keep them still (e.g. when animations are off).
 */
@Composable
fun AmbientBubbles(modifier: Modifier = Modifier, animate: Boolean = true, count: Int = 9) {
    val color = MaterialTheme.colorScheme.primary
    val bubbles = remember(count) {
        val rnd = kotlin.random.Random(7)
        List(count) {
            AmbientBubble(
                x = rnd.nextFloat(),
                y = rnd.nextFloat(),
                r = 0.03f + rnd.nextFloat() * 0.07f,
                speed = 0.006f + rnd.nextFloat() * 0.012f,
                phase = rnd.nextFloat() * 6.28f
            )
        }
    }
    var timeNs by remember { mutableLongStateOf(0L) }
    LaunchedEffect(animate) {
        if (!animate) return@LaunchedEffect
        while (true) withFrameNanos { timeNs = it }
    }
    Canvas(modifier) {
        val t = timeNs / 1_000_000_000f
        val w = size.width
        val h = size.height
        bubbles.forEach { b ->
            val r = b.r * minOf(w, h) * 1.4f
            // Rise and wrap around; sway gently side to side.
            val yFrac = ((b.y - t * b.speed) % 1f + 1f) % 1f
            val cx = b.x * w + sin(t * 0.5f + b.phase) * r * 0.6f
            val cy = yFrac * (h + 2 * r) - r
            drawCircle(color.copy(alpha = 0.06f), radius = r, center = Offset(cx, cy))
            drawCircle(color.copy(alpha = 0.16f), radius = r, center = Offset(cx, cy), style = Stroke(width = 1.2.dp.toPx()))
        }
    }
}

