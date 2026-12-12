package com.sushanth.poplauncher.home

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.graphics.Shadow
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sushanth.poplauncher.widgets.builtin.types.NowPlaying

/**
 * A quiet one-line music control under the home clock: "♪ Song · Artist  ⏸ ⏭".
 * When nothing is playing it collapses to a small "▶ Resume music". Play works even when
 * the music app is closed (it sends a headphone-button press, so the last player resumes).
 */
@Composable
fun ClockMusicPlayer(now: NowPlaying, modifier: Modifier = Modifier, onWallpaper: Boolean = false) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    // Brighter, shadowed text on wallpapers so it stays readable.
    val muted = MaterialTheme.colorScheme.onBackground.copy(alpha = if (onWallpaper) 0.9f else 0.55f)
    val textStyle = TextStyle(
        shadow = if (onWallpaper) Shadow(Color.Black.copy(alpha = 0.6f), Offset(0f, 2f), 10f) else null
    )
    val hasTrack = now.title != null

    if (!hasTrack && !now.isPlaying) {
        // Idle: one centred, tappable "▶ Resume music" (48dp tall touch area, same quiet look).
        Row(
            modifier = modifier
                .heightIn(min = 48.dp)
                .clip(CircleShape)
                .clickable(onClickLabel = "Resume music") {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    now.playPause(context)
                }
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(Icons.Rounded.PlayArrow, contentDescription = null, tint = muted, modifier = Modifier.size(14.dp))
            Spacer(Modifier.width(6.dp))
            Text("Resume music", color = muted, fontSize = 12.sp, style = textStyle)
        }
        return
    }

    Row(
        modifier = modifier.widthIn(max = 300.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (hasTrack) {
            Icon(Icons.Rounded.MusicNote, contentDescription = null, tint = muted, modifier = Modifier.size(13.dp))
            Spacer(Modifier.width(4.dp))
        }
        AnimatedContent(
            targetState = now.title?.let { t -> listOfNotNull(t, now.artist?.takeIf { it.isNotBlank() }).joinToString(" · ") },
            transitionSpec = { fadeIn() togetherWith fadeOut() },
            modifier = Modifier.weight(1f, fill = false).clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null
            ) { now.openPlayer(context) },
            label = "clockTrack"
        ) { line ->
            if (line != null) {
                Text(line, color = muted, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, style = textStyle)
            }
        }
        SmallMediaIcon(
            icon = if (now.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
            label = if (now.isPlaying) "Pause" else "Play",
            tint = muted
        ) {
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            now.playPause(context)
        }
        AnimatedVisibility(visible = hasTrack, enter = fadeIn() + expandHorizontally(), exit = fadeOut() + shrinkHorizontally()) {
            SmallMediaIcon(Icons.Rounded.SkipNext, "Next", muted) {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                now.next(context)
            }
        }
    }
}

@Composable
private fun SmallMediaIcon(icon: ImageVector, label: String, tint: androidx.compose.ui.graphics.Color, onClick: () -> Unit) {
    Icon(
        icon,
        contentDescription = label,
        tint = tint,
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .clip(CircleShape)
            .clickable(onClickLabel = label, onClick = onClick)
            .padding(5.dp)
            .size(16.dp)
    )
}
