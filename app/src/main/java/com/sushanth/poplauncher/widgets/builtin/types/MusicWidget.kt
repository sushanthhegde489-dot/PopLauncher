package com.sushanth.poplauncher.widgets.builtin.types

import com.sushanth.poplauncher.util.drawableToBitmap
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import android.media.AudioManager
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material.icons.rounded.VolumeDown
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.fillMaxHeight
import com.sushanth.poplauncher.widgets.builtin.WidgetStack
import com.sushanth.poplauncher.widgets.builtin.StackItem
import com.sushanth.poplauncher.widgets.builtin.LocalWidgetScale
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.min
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.BoxWithConstraints
import android.provider.Settings
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.MusicNote
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sushanth.poplauncher.widgets.builtin.BuiltinWidgetState
import com.sushanth.poplauncher.widgets.builtin.LocalWidgetPalette
import com.sushanth.poplauncher.widgets.builtin.scaled
import com.sushanth.poplauncher.widgets.builtin.WidgetLabel
import com.sushanth.poplauncher.widgets.builtin.WidgetText

@Composable
fun MusicWidget(state: BuiltinWidgetState) {
    val context = LocalContext.current
    val tick = rememberResumeTick()
    val hasAccess = remember(tick) { hasNotificationAccess(context) }
    val now = rememberNowPlaying()
    BoxWithConstraints(Modifier.fillMaxSize()) {
        when {
            maxHeight >= maxWidth * 1.05f && maxHeight >= 150.dp ->
                MusicVertical(now, hasAccess, wideControls = maxWidth >= 150.dp, artMin = maxHeight * 0.34f)
            maxWidth >= 300.dp && maxHeight >= 190.dp -> MusicLargeWide(now, hasAccess, maxWidth, maxHeight)
            else -> MusicHorizontal(state, now, hasAccess, maxWidth, maxHeight)
        }
    }
}

/** Big and wide: artwork on the left, everything else stacked beside it. */
@Composable
private fun MusicLargeWide(now: NowPlaying, hasAccess: Boolean, width: Dp, height: Dp) {
    val context = LocalContext.current
    val s = LocalWidgetScale.current
    Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        Box(Modifier.fillMaxHeight(), contentAlignment = Alignment.TopCenter) {
            MusicArt(now, min(height, width * 0.42f))
        }
        WidgetStack(
            buildList {
                // Listed in screen order; the numbers say what stays when space runs out.
                add(StackItem(0) {
                    Column(
                        Modifier.fillMaxWidth().clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null
                        ) { now.openPlayer(context) }
                    ) { SongText(now, centered = false) }
                })
                add(StackItem(2) { MusicSource(now) })
                if (!hasAccess) add(StackItem(1) { AccessHint(centered = false) })
                add(StackItem(1) { MusicProgress(now) })
                add(StackItem(0) { MediaControlsRow(now, buttonSize = 42.dp * s.text) })
                add(StackItem(3) { MusicVolume() })
                if (now.upNext.isNotEmpty()) add(StackItem(4) { WidgetLabel("Up next") })
                now.upNext.forEachIndexed { i, entry -> add(StackItem(5 + i) { UpNextRow(now, entry) }) }
            },
            Modifier.weight(1f).fillMaxHeight(),
            gap = 8.dp
        )
    }
}

/** Square artwork that breathes while music plays; tap opens the player. */
@Composable
private fun MusicArt(now: NowPlaying, size: Dp) {
    val context = LocalContext.current
    val p = LocalWidgetPalette.current
    val artScale by animateFloatAsState(if (now.isPlaying) 1f else 0.92f, spring(dampingRatio = 0.6f), label = "art")
    Box(
        Modifier.size(size)
            .graphicsLayer { scaleX = artScale; scaleY = artScale }
            .clip(if (p.isNothing) CircleShape else RoundedCornerShape(size * 0.16f))
            .background(p.track)
            .clickable { now.openPlayer(context) },
        contentAlignment = Alignment.Center
    ) {
        AnimatedContent(
            targetState = now.art,
            transitionSpec = { fadeIn() togetherWith fadeOut() },
            label = "artwork"
        ) { art ->
            if (art != null) {
                Image(art.asImageBitmap(), contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
            } else {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Icon(Icons.Outlined.MusicNote, contentDescription = null, tint = p.muted, modifier = Modifier.size(size * 0.36f))
                }
            }
        }
        if (p.isNothing && now.isPlaying) {
            Box(Modifier.align(Alignment.TopEnd).padding(size * 0.08f).size(10.dp).clip(CircleShape).background(p.accent))
        }
    }
}

@Composable
private fun SongText(now: NowPlaying, centered: Boolean) {
    val p = LocalWidgetPalette.current
    val align = if (centered) TextAlign.Center else null
    if (now.title == null) {
        WidgetLabel(if (now.isPlaying) "Playing" else "Music")
        WidgetText("Tap play to resume", size = 14.sp, textAlign = align)
    } else {
        WidgetText(now.title, size = 15.sp, weight = FontWeight.Medium, textAlign = align)
        if (!now.artist.isNullOrBlank()) WidgetText(now.artist, size = 12.sp, color = p.muted, textAlign = align)
    }
}

/** Tall widgets: big artwork on top, song and controls below, extras as room allows. */
@Composable
private fun MusicVertical(now: NowPlaying, hasAccess: Boolean, wideControls: Boolean, artMin: Dp) {
    val context = LocalContext.current
    val p = LocalWidgetPalette.current
    val s = LocalWidgetScale.current
    WidgetStack(
        buildList {
            add(StackItem(0, fill = true, minHeight = artMin) {
                BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    MusicArt(now, min(maxWidth, maxHeight))
                }
            })
            add(StackItem(0) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.fillMaxWidth().clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) { now.openPlayer(context) }
                ) {
                    SongText(now, centered = true)
                    AudioVisualizerBars(
                        playing = now.isPlaying,
                        color = p.accent,
                        modifier = Modifier.padding(top = 4.dp).width(28.dp * s.text).height(12.dp * s.text),
                        bars = 5,
                        nowPlaying = now
                    )
                }
            })
            if (!hasAccess) add(StackItem(1) { AccessHint(centered = true) })
            add(StackItem(1) { MusicProgress(now) })
            add(StackItem(0) {
                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    if (wideControls) {
                        MediaControlsRow(now, buttonSize = 42.dp * s.text)
                    } else {
                        MediaButton(
                            if (now.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            if (now.isPlaying) "Pause" else "Play",
                            primary = true,
                            size = 40.dp * s.text
                        ) { now.playPause(context) }
                    }
                }
            })
            add(StackItem(2) { MusicSource(now, centered = true) })
            add(StackItem(3) { MusicVolume() })
            if (now.upNext.isNotEmpty()) add(StackItem(4) { WidgetLabel("Up next") })
            now.upNext.forEachIndexed { i, entry -> add(StackItem(5 + i) { UpNextRow(now, entry) }) }
        },
        Modifier.fillMaxSize(),
        gap = 8.dp
    )
}

@Composable
private fun AccessHint(centered: Boolean) {
    val context = LocalContext.current
    WidgetText(
        "Allow notification access to see the song",
        size = 11.sp,
        color = LocalWidgetPalette.current.accent,
        maxLines = 2,
        textAlign = if (centered) TextAlign.Center else null,
        modifier = Modifier.fillMaxWidth().clickable { openSettingsScreen(context, Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS) }
    )
}

private fun formatTrackTime(ms: Long): String {
    val total = (ms / 1000).coerceAtLeast(0)
    val h = total / 3600
    val m = (total % 3600) / 60
    val sec = total % 60
    return if (h > 0) "%d:%02d:%02d".format(h, m, sec) else "%d:%02d".format(m, sec)
}

/** Position bar with elapsed and total time. Tap or drag to seek when the player allows it. */
@Composable
private fun MusicProgress(now: NowPlaying) {
    val p = LocalWidgetPalette.current
    val duration = now.durationMs ?: return
    var position by remember { mutableLongStateOf(now.positionMs() ?: 0L) }
    LaunchedWhileVisible(now.trackKey, now.isPlaying, now.controller?.playbackState?.position) {
        while (true) {
            position = now.positionMs() ?: 0L
            if (!now.isPlaying) break
            delay(500)
        }
    }
    var dragFraction by remember { mutableStateOf<Float?>(null) }
    val fraction = dragFraction ?: (position.toFloat() / duration).coerceIn(0f, 1f)
    val haptic = LocalHapticFeedback.current
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Box(
            Modifier.fillMaxWidth().height(16.dp)
                .then(
                    if (now.canSeek) Modifier
                        .pointerInput(duration) {
                            detectTapGestures { o ->
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                now.seekTo(((o.x / size.width).coerceIn(0f, 1f) * duration).toLong())
                            }
                        }
                        .pointerInput(duration) {
                            detectHorizontalDragGestures(
                                onDragStart = { o -> dragFraction = (o.x / size.width).coerceIn(0f, 1f) },
                                onDragEnd = {
                                    dragFraction?.let { now.seekTo((it * duration).toLong()) }
                                    dragFraction = null
                                },
                                onDragCancel = { dragFraction = null },
                                onHorizontalDrag = { change, _ ->
                                    change.consume()
                                    dragFraction = (change.position.x / size.width).coerceIn(0f, 1f)
                                }
                            )
                        }
                    else Modifier
                ),
            contentAlignment = Alignment.CenterStart
        ) {
            Box(Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp)).background(p.track))
            Box(
                Modifier.fillMaxWidth(fraction).height(4.dp).clip(RoundedCornerShape(2.dp))
                    .background(if (p.isNothing) p.content else p.accent)
            )
        }
        // While dragging, the times follow the finger.
        val shown = dragFraction?.let { (it * duration).toLong() } ?: position
        Row {
            WidgetLabel(formatTrackTime(shown))
            Spacer(Modifier.weight(1f))
            WidgetLabel("-" + formatTrackTime(duration - shown))
        }
    }
}

/** Album and the app that's playing, with its icon. */
@Composable
private fun MusicSource(now: NowPlaying, centered: Boolean = false) {
    val context = LocalContext.current
    val p = LocalWidgetPalette.current
    val pkg = now.appPackage ?: return
    val app = remember(pkg) {
        runCatching {
            val pm = context.packageManager
            val info = pm.getApplicationInfo(pkg, 0)
            pm.getApplicationLabel(info).toString() to drawableToBitmap(pm.getApplicationIcon(info), targetWidth = 48, targetHeight = 48)
        }.getOrNull()
    }
    Row(
        Modifier.fillMaxWidth().clickable { now.openPlayer(context) },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = if (centered) Arrangement.Center else Arrangement.Start
    ) {
        app?.second?.let { Image(it.asImageBitmap(), contentDescription = null, modifier = Modifier.size(16.dp)) }
        Spacer(Modifier.width(6.dp))
        WidgetText(
            listOfNotNull(now.album?.takeIf { it.isNotBlank() }, app?.first).joinToString(" · ").ifBlank { pkg },
            size = 11.sp,
            color = p.muted
        )
    }
}

/** Media volume: minus, a bar you can tap, plus. */
@Composable
private fun MusicVolume() {
    val context = LocalContext.current
    val p = LocalWidgetPalette.current
    val am = remember { context.getSystemService(android.content.Context.AUDIO_SERVICE) as AudioManager }
    val max = remember { am.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1) }
    var volume by remember { mutableIntStateOf(am.getStreamVolume(AudioManager.STREAM_MUSIC)) }
    // Hardware buttons change it too; keep in step while visible.
    LaunchedWhileVisible(Unit) {
        while (true) {
            volume = am.getStreamVolume(AudioManager.STREAM_MUSIC)
            delay(1000)
        }
    }
    fun set(v: Int) {
        volume = v.coerceIn(0, max)
        runCatching { am.setStreamVolume(AudioManager.STREAM_MUSIC, volume, 0) }
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        MediaButton(Icons.Rounded.VolumeDown, "Volume down", primary = false, size = 28.dp) { set(volume - 1) }
        Box(
            Modifier.weight(1f).height(24.dp).padding(horizontal = 8.dp)
                .pointerInput(max) { detectTapGestures { o -> set(((o.x / size.width) * max).roundToInt()) } },
            contentAlignment = Alignment.CenterStart
        ) {
            Box(Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp)).background(p.track))
            Box(
                Modifier.fillMaxWidth(volume.toFloat() / max).height(4.dp).clip(RoundedCornerShape(2.dp))
                    .background(if (p.isNothing) p.content else p.accent)
            )
        }
        MediaButton(Icons.Rounded.VolumeUp, "Volume up", primary = false, size = 28.dp) { set(volume + 1) }
    }
}

@Composable
private fun UpNextRow(now: NowPlaying, entry: QueueEntry) {
    val p = LocalWidgetPalette.current
    Row(
        Modifier.fillMaxWidth().clickable { now.playQueueItem(entry.id) },
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(Icons.Rounded.PlayArrow, contentDescription = "Play", tint = p.muted, modifier = Modifier.size(14.dp))
        Spacer(Modifier.width(6.dp))
        WidgetText(entry.title, size = 12.sp, modifier = Modifier.weight(1f, fill = false))
        entry.subtitle?.takeIf { it.isNotBlank() }?.let {
            Spacer(Modifier.width(6.dp))
            WidgetText(it, size = 11.sp, color = p.muted)
        }
    }
}

/** Short and wide widgets: artwork on the left, song and controls beside it. */
@Composable
private fun MusicHorizontal(state: BuiltinWidgetState, now: NowPlaying, hasAccess: Boolean, width: Dp, height: Dp) {
    val context = LocalContext.current
    val p = LocalWidgetPalette.current
    val wide = width >= 200.dp
    val tall = height >= 120.dp
    if (!wide) {
        // Not much width: small art, the song, and play/pause underneath it.
        Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
            MusicArt(now, min(height, width * 0.34f).coerceAtLeast(24.dp))
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Column(
                    Modifier.clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) { now.openPlayer(context) }
                ) { SongText(now, centered = false) }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    MediaButton(
                        if (now.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        if (now.isPlaying) "Pause" else "Play",
                        primary = true,
                        size = 34.dp * state.scale.text
                    ) { now.playPause(context) }
                    AudioVisualizerBars(
                        playing = now.isPlaying,
                        color = p.accent,
                        modifier = Modifier.padding(start = 10.dp).width(22.dp * state.scale.text).height(14.dp * state.scale.text),
                        bars = 4,
                        nowPlaying = now
                    )
                }
            }
        }
        return
    }
    Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
        // Square art that fills the height, but never more than ~40% of the width.
        MusicArt(now, min(height, width * 0.4f).coerceAtLeast(24.dp))
        Spacer(Modifier.width(12.dp))
        Column(
            Modifier.weight(1f).clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null
            ) { now.openPlayer(context) },
            verticalArrangement = Arrangement.spacedBy(if (tall) 8.dp else 4.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) { SongText(now, centered = false) }
                AudioVisualizerBars(
                    playing = now.isPlaying,
                    color = if (p.isNothing) p.accent else p.accent.copy(alpha = 0.85f),
                    modifier = Modifier.padding(start = 6.dp).width(22.dp * state.scale.text).height(16.dp * state.scale.text),
                    bars = 4,
                    nowPlaying = now
                )
            }
            if (!hasAccess && tall) {
                WidgetText(
                    "Allow notification access to see the song",
                    size = 11.sp,
                    color = p.accent,
                    maxLines = 2,
                    modifier = Modifier.clickable { openSettingsScreen(context, Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS) }
                )
            }
            MediaControlsRow(now, buttonSize = (if (tall) 44.dp else 38.dp) * state.scale.text)
            if (height >= 150.dp) MusicProgress(now)
        }
    }
}

/** Previous / play-pause / next, in the widget's style. */
@Composable
fun MediaControlsRow(now: NowPlaying, buttonSize: Dp = 38.dp) {
    val context = LocalContext.current
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
        MediaButton(Icons.Rounded.SkipPrevious, "Previous", false, buttonSize * 0.84f) { now.previous(context) }
        MediaButton(
            if (now.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
            if (now.isPlaying) "Pause" else "Play",
            true,
            buttonSize
        ) { now.playPause(context) }
        MediaButton(Icons.Rounded.SkipNext, "Next", false, buttonSize * 0.84f) { now.next(context) }
    }
}

@Composable
internal fun MediaButton(
    icon: ImageVector,
    label: String,
    primary: Boolean,
    size: Dp = if (primary) 38.dp else 32.dp,
    background: Color? = null,
    tint: Color? = null,
    onClick: () -> Unit
) {
    val p = LocalWidgetPalette.current
    val haptic = LocalHapticFeedback.current
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.86f else 1f, spring(dampingRatio = 0.45f, stiffness = 600f), label = "press")
    Box(
        Modifier.size(size)
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .clip(CircleShape)
            .background(background ?: if (primary) (if (p.isNothing) p.content else p.accent) else p.track.copy(alpha = 0.6f))
            .clickable(interactionSource = interaction, indication = null, onClickLabel = label) {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                runCatching(onClick)
            },
        contentAlignment = Alignment.Center
    ) {
        AnimatedContent(
            targetState = icon,
            transitionSpec = { (scaleIn() + fadeIn()) togetherWith (scaleOut() + fadeOut()) },
            label = "mediaIcon"
        ) { ic ->
            Icon(
                ic,
                contentDescription = label,
                tint = tint ?: if (primary) p.background else p.content,
                modifier = Modifier.size(size * 0.56f)
            )
        }
    }
}
