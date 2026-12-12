package com.sushanth.poplauncher.widgets.builtin.types

import android.content.Context
import android.media.AudioManager
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.delay
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.sin

/**
 * A few rounded bars that dance with the music.
 *
 * Reading the actual audio signal on Android always needs the microphone permission, so:
 * - with that permission, the bars show the real sound;
 * - without it, they follow the player itself: the track's playback position drives a beat
 *   pattern unique to each song (so pause, seek and skip are reflected instantly), and the
 *   media volume sets how tall they get. No permission is needed for this.
 * Bars shrink to dots when nothing is playing.
 */
@Composable
fun AudioVisualizerBars(
    playing: Boolean,
    color: Color,
    modifier: Modifier = Modifier,
    bars: Int = 5,
    nowPlaying: NowPlaying? = null,
    /** Draw the bars right-to-left, for a matching pair on both sides of something. */
    mirrored: Boolean = false,
    /** Bars shrink and fade the further they are from the start (or end, when mirrored). */
    taper: Boolean = false,
    /**
     * Pass levels from one shared [rememberAudioBands] when several bar sets show the same audio
     * (e.g. the two clock wings), so only one Visualizer runs. Null = this instance reads its own.
     */
    sharedBands: (() -> FloatArray?)? = null
) {
    val context = LocalContext.current
    val live = if (sharedBands != null) sharedBands() else rememberAudioBands(enabled = playing, bands = bars)
    val activity by animateFloatAsState(
        targetValue = if (playing) 1f else 0f,
        animationSpec = spring(stiffness = 120f),
        label = "visualizerActivity"
    )

    // Media volume (0..1), re-read every half second; louder music = taller bars.
    var volume by remember { mutableFloatStateOf(0.7f) }
    LaunchedWhileVisible(playing) {
        if (!playing) return@LaunchedWhileVisible
        val am = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        while (true) {
            volume = runCatching {
                val max = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
                am.getStreamVolume(AudioManager.STREAM_MUSIC) / max.toFloat()
            }.getOrDefault(0.7f)
            delay(500)
        }
    }

    // Frame clock for the player-driven pattern (only while playing without live data).
    var frameNs by remember { mutableLongStateOf(0L) }
    LaunchedEffect(playing, live == null) {
        if (!playing || live != null) return@LaunchedEffect
        while (true) withFrameNanos { frameNs = it }
    }

    val trackKey = nowPlaying?.trackKey ?: 0
    // Each song gets its own tempo (90-140 BPM) and bar personalities.
    val beatMs = remember(trackKey) { 60_000.0 / (90 + abs(trackKey % 51)) }

    Canvas(modifier) {
        val gap = size.width / (bars * 3f - 1f)
        val barW = gap * 2f
        val minH = barW
        // Reading frameNs makes this redraw every frame. Song time when the player
        // reports it; otherwise wall-clock time.
        val frameMs = frameNs / 1_000_000.0
        val songMs = nowPlaying?.positionMs()?.toDouble() ?: frameMs
        val loudness = (0.7f + 0.3f * volume).coerceIn(0.5f, 1f)
        for (i in 0 until bars) {
            val level = if (live != null) {
                live.getOrElse(i) { 0f }
            } else {
                (playerDrivenLevel(i, bars, songMs, beatMs, trackKey) * 1.35f).coerceAtMost(1f) * loudness
            }
            // Distance from the thing the bars sit beside: 0 = nearest.
            val reach = if (bars <= 1) 0f else i / (bars - 1f)
            val envelope = if (taper) 1f - 0.55f * reach else 1f
            val h = minH + (size.height - minH) * level.coerceIn(0f, 1f) * activity * envelope
            val slot = if (mirrored) bars - 1 - i else i
            val x = slot * (barW + gap)
            drawRoundRect(
                color = if (taper) color.copy(alpha = color.alpha * (1f - 0.6f * reach)) else color,
                topLeft = Offset(x, (size.height - h) / 2f),
                size = Size(barW, h),
                cornerRadius = CornerRadius(barW / 2f, barW / 2f)
            )
        }
    }
}

/**
 * Level 0..1 for one bar at a point in the song: low bars thump on the beat, high bars
 * tick on off-beats, middle bars sway with a slower phrase. Deterministic for a given
 * song and position, so it moves exactly with play, pause and seek.
 */
internal fun playerDrivenLevel(bar: Int, bars: Int, songMs: Double, beatMs: Double, trackKey: Int): Float {
    val beats = songMs / beatMs
    val beatPhase = beats - kotlin.math.floor(beats)
    val band = if (bars <= 1) 0.5 else bar / (bars - 1.0) // 0 = bass, 1 = treble
    val seed = (trackKey * 31 + bar * 17).toDouble()
    // Kick: sharp attack on the beat, decaying.
    val kick = exp(-beatPhase * 6.0)
    // Hats: on the half-beat.
    val half = (beats * 2) - kotlin.math.floor(beats * 2)
    val hat = exp(-half * 9.0)
    // Phrase sway over 4 beats, offset per bar.
    val sway = 0.5 + 0.5 * sin((beats / 4.0) * 2 * Math.PI + seed)
    val texture = 0.5 + 0.5 * sin(songMs / (140.0 + bar * 37.0) + seed)
    val v = (1 - band) * (0.55 * kick + 0.2 * sway) +
        band * (0.45 * hat + 0.2 * texture) +
        0.25 * sway * texture
    return v.toFloat().coerceIn(0.08f, 1f)
}
