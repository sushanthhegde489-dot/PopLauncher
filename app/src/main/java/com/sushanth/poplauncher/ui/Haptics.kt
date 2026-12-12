package com.sushanth.poplauncher.ui

import android.os.SystemClock
import androidx.compose.foundation.IndicationNodeFactory
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.node.DelegatableNode
import androidx.compose.ui.node.DelegatingNode
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.launch

/**
 * App-wide haptics, kept subtle and in sync with the finger:
 * - every standard control (anything using the theme's press ripple) ticks on touch-down;
 * - a control's own light tap haptic is skipped when that tick already played, so taps never double up.
 */
internal object HapticClock {
    @Volatile var lastTickMs = 0L
    fun now() = SystemClock.uptimeMillis()
}

/** Light, tap-like haptics that the touch-down tick already covers. Distinct ones (long press, toggles, confirm/reject) still play. */
private val TAP_LIKE = setOf(
    HapticFeedbackType.TextHandleMove, HapticFeedbackType.ContextClick,
    HapticFeedbackType.VirtualKey, HapticFeedbackType.KeyboardTap
)

/** Wraps the platform haptics so taps aren't doubled. */
internal class TrackingHapticFeedback(private val base: HapticFeedback) : HapticFeedback {
    override fun performHapticFeedback(hapticFeedbackType: HapticFeedbackType) {
        if (hapticFeedbackType in TAP_LIKE && HapticClock.now() - HapticClock.lastTickMs < 600) return
        base.performHapticFeedback(hapticFeedbackType)
    }

    /** The touch-down tick. */
    fun pressTick() {
        HapticClock.lastTickMs = HapticClock.now()
        base.performHapticFeedback(HapticFeedbackType.VirtualKey)
    }
}

/** The theme's press ripple plus a light tick the moment a press starts. */
internal class HapticIndication(
    private val base: IndicationNodeFactory,
    private val haptics: TrackingHapticFeedback
) : IndicationNodeFactory {
    override fun create(interactionSource: InteractionSource): DelegatableNode =
        HapticIndicationNode(interactionSource, base.create(interactionSource), haptics)

    override fun equals(other: Any?) = other is HapticIndication && other.base == base && other.haptics == haptics
    override fun hashCode() = 31 * base.hashCode() + haptics.hashCode()
}

private class HapticIndicationNode(
    private val source: InteractionSource,
    ripple: DelegatableNode,
    private val haptics: TrackingHapticFeedback
) : DelegatingNode() {
    init { delegate(ripple) }

    override fun onAttach() {
        // Undispatched: the tick plays in the same frame as the touch, not a frame later.
        coroutineScope.launch(start = CoroutineStart.UNDISPATCHED) {
            source.interactions.collect { interaction ->
                // Press = finger down on the control (inside a list, after Compose rules out a scroll).
                if (interaction is PressInteraction.Press) haptics.pressTick()
            }
        }
    }
}

/**
 * App-wide animation speed (Settings > Animation level). 0 = instant, 0.5 = faster, 1.5 = slower.
 * Compose reads it every frame, so changing the setting applies right away.
 */
internal class AppMotionScale : androidx.compose.ui.MotionDurationScale {
    /** In-app Animation level. */
    @Volatile var appScale: Float = 1f
    /**
     * System animator duration scale (Developer options / Accessibility "Remove animations").
     * Supplying our own MotionDurationScale replaces Compose's system-backed one, so it must be
     * folded in here or the system setting would be ignored.
     */
    @Volatile var systemScale: Float = 1f

    override val scaleFactor: Float get() = appScale * systemScale

    fun refreshSystemScale(context: android.content.Context) {
        systemScale = runCatching {
            android.provider.Settings.Global.getFloat(
                context.contentResolver,
                android.provider.Settings.Global.ANIMATOR_DURATION_SCALE,
                1f
            )
        }.getOrDefault(1f).coerceAtLeast(0f)
    }
}

internal val appMotionScale = AppMotionScale()
