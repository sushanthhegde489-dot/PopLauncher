package com.sushanth.poplauncher.widgets.builtin.types

import java.time.format.DateTimeFormatter
import java.time.ZoneId
import java.time.LocalDate
import java.time.Instant
import kotlinx.coroutines.withContext
import kotlinx.coroutines.Dispatchers
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.material3.Icon
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.Icons
import android.provider.MediaStore
import android.net.Uri
import android.content.ContentUris
import com.sushanth.poplauncher.widgets.builtin.WidgetStack
import com.sushanth.poplauncher.widgets.builtin.StackItem
import com.sushanth.poplauncher.widgets.builtin.WidgetNotice
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.min
import androidx.compose.ui.unit.Dp
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.media.projection.MediaProjectionConfig
import android.media.projection.MediaProjectionManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sushanth.poplauncher.widgets.builtin.BuiltinWidgetState
import com.sushanth.poplauncher.widgets.builtin.LocalWidgetPalette
import com.sushanth.poplauncher.widgets.builtin.scaled
import com.sushanth.poplauncher.widgets.builtin.WidgetLabel
import com.sushanth.poplauncher.widgets.builtin.WidgetSetupPrompt
import com.sushanth.poplauncher.widgets.builtin.WidgetText
import com.sushanth.poplauncher.widgets.builtin.WidgetValue
import com.sushanth.poplauncher.widgets.builtin.services.AudioRecorderService
import com.sushanth.poplauncher.widgets.builtin.services.RecorderMode
import com.sushanth.poplauncher.widgets.builtin.services.RecorderState
import kotlinx.coroutines.delay

private const val KEY_MODE = "mode"

private fun modeOf(state: BuiltinWidgetState) =
    RecorderMode.entries.firstOrNull { it.name == state.config[KEY_MODE] } ?: RecorderMode.SYSTEM_MIC

@Composable
fun RecorderWidget(state: BuiltinWidgetState) {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
        WidgetNotice("Recorder", "Recording phone audio needs Android 10 or newer")
        return
    }
    RecorderContent(state)
}

@Composable
private fun RecorderContent(state: BuiltinWidgetState) {
    val context = LocalContext.current
    val p = LocalWidgetPalette.current
    val mode = modeOf(state)
    val recorder by AudioRecorderService.state.collectAsStateWithLifecycle()
    val mic = rememberPermission(Manifest.permission.RECORD_AUDIO)

    val captureLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val data = result.data
        if (result.resultCode == Activity.RESULT_OK && data != null) {
            runCatching { AudioRecorderService.start(context, result.resultCode, data, mode) }
        }
    }

    fun startCapture() {
        val mpm = context.getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
        // Whole-display capture so all phone audio is included (Android 14+ otherwise offers "one app").
        val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            mpm.createScreenCaptureIntent(MediaProjectionConfig.createConfigForDefaultDisplay())
        } else {
            mpm.createScreenCaptureIntent()
        }
        runCatching { captureLauncher.launch(intent) }
    }

    if (!mic.granted) {
        WidgetSetupPrompt(
            "Recorder",
            "Allow the microphone. Android also requires it to record phone audio.",
            "Allow",
            mic.request
        )
        return
    }

    val recording = recorder as? RecorderState.Recording
    var elapsed by remember { mutableLongStateOf(0L) }
    LaunchedWhileVisible(recording?.startedAt) {
        while (recording != null) {
            elapsed = (System.currentTimeMillis() - recording.startedAt) / 1000
            delay(500)
        }
        elapsed = 0
    }
    val idle = recorder as? RecorderState.Idle

    val haptic = LocalHapticFeedback.current
    val recordButton: @Composable (Dp) -> Unit = { size ->
        Box(
            Modifier.size(size).clip(CircleShape)
                .background(if (p.isNothing) p.content else p.track)
                .clickable(role = Role.Button, onClickLabel = if (recording != null) "Stop recording" else "Start recording") {
                    haptic.performHapticFeedback(if (recording != null) HapticFeedbackType.ToggleOff else HapticFeedbackType.ToggleOn)
                    if (recording != null) AudioRecorderService.stop(context) else startCapture()
                },
            contentAlignment = Alignment.Center
        ) {
            Box(
                Modifier.size(size * (if (recording != null) 0.32f else 0.4f))
                    .clip(if (recording != null) RoundedCornerShape(size * 0.07f) else CircleShape)
                    .background(p.accent)
            )
        }
    }
    val status: @Composable (Boolean) -> Unit = { centered ->
        val align = if (centered) TextAlign.Center else null
        if (recording != null) {
            WidgetValue("%02d:%02d".format(elapsed / 60, elapsed % 60), height = 22.dp, color = p.accent)
            WidgetLabel(recording.mode.shortLabel)
        } else {
            WidgetLabel(mode.shortLabel)
            when {
                idle?.error != null -> WidgetText(idle.error, size = 12.sp, color = p.muted, maxLines = 2, textAlign = align)
                idle?.lastUri != null -> WidgetText(
                    "Play last",
                    size = 13.sp,
                    color = p.accent,
                    weight = FontWeight.Medium,
                    modifier = Modifier.clickable {
                        val intent = Intent(Intent.ACTION_VIEW)
                            .setDataAndType(idle.lastUri, "audio/mp4")
                            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
                        runCatching { context.startActivity(intent) }
                    }
                )
                else -> WidgetText("Tap to record", size = 13.sp, textAlign = align)
            }
        }
    }
    var recordings by remember { mutableStateOf<List<SavedRecording>>(emptyList()) }
    // Refresh when a recording finishes and whenever the launcher comes back.
    LaunchedWhileVisible(recording == null, idle?.lastUri) {
        recordings = withContext(Dispatchers.IO) { loadRecordings(context, 8) }
    }
    val recent: List<StackItem> = buildList {
        if (recordings.isNotEmpty()) add(StackItem(2) { WidgetLabel("Recent") })
        recordings.forEachIndexed { i, r -> add(StackItem(3 + i) { RecordingRow(r) }) }
    }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        if (maxHeight >= maxWidth * 0.9f && maxHeight >= 160.dp) {
            // Tall: a big button with the status underneath, then recent recordings as room allows.
            WidgetStack(
                listOf(
                    StackItem(0, fill = true, minHeight = 64.dp) {
                        BoxWithConstraints(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            recordButton(min(min(maxWidth, maxHeight) * 0.7f, 96.dp))
                        }
                    },
                    StackItem(0) {
                        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) { status(true) }
                    }
                ) + recent,
                Modifier.fillMaxSize(),
                gap = 6.dp
            )
        } else {
            val buttonSize = min(maxHeight * 0.8f, 72.dp).coerceAtLeast(40.dp)
            val wide = maxWidth >= 300.dp
            Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
                recordButton(buttonSize)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.Center) { status(false) }
                // Wide: the latest recordings beside the button.
                if (wide && recent.isNotEmpty()) {
                    Spacer(Modifier.width(12.dp))
                    WidgetStack(recent, Modifier.weight(1.2f).fillMaxHeight(), gap = 4.dp)
                }
            }
        }
    }
}

/** A recording saved by this widget. */
private data class SavedRecording(val uri: Uri, val dateMs: Long, val durationMs: Long)

/** The newest recordings in our Recordings folder. Our own files need no permission. Blocking. */
private fun loadRecordings(context: Context, limit: Int): List<SavedRecording> {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return emptyList()
    return runCatching {
        val collection = MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        context.contentResolver.query(
            collection,
            arrayOf(MediaStore.Audio.Media._ID, MediaStore.Audio.Media.DATE_ADDED, MediaStore.Audio.Media.DURATION),
            "${MediaStore.Audio.Media.RELATIVE_PATH} LIKE ?",
            arrayOf("%PopLauncher Recordings%"),
            "${MediaStore.Audio.Media.DATE_ADDED} DESC"
        )?.use { c ->
            val list = mutableListOf<SavedRecording>()
            while (list.size < limit && c.moveToNext()) {
                list += SavedRecording(ContentUris.withAppendedId(collection, c.getLong(0)), c.getLong(1) * 1000, c.getLong(2))
            }
            list
        }.orEmpty()
    }.getOrDefault(emptyList())
}

@Composable
private fun RecordingRow(r: SavedRecording) {
    val context = LocalContext.current
    val p = LocalWidgetPalette.current
    val zone = ZoneId.systemDefault()
    val date = Instant.ofEpochMilli(r.dateMs).atZone(zone)
    val label = if (date.toLocalDate() == LocalDate.now()) "Today ${date.format(DateTimeFormatter.ofPattern("HH:mm"))}"
    else date.format(DateTimeFormatter.ofPattern("d MMM HH:mm"))
    val secs = r.durationMs / 1000
    Row(
        Modifier.fillMaxWidth().clickable {
            val intent = Intent(Intent.ACTION_VIEW)
                .setDataAndType(r.uri, "audio/mp4")
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
            runCatching { context.startActivity(intent) }
        },
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(Icons.Rounded.PlayArrow, contentDescription = "Play", tint = p.accent, modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(6.dp))
        WidgetText(label, size = 12.sp, modifier = Modifier.weight(1f))
        WidgetText("%d:%02d".format(secs / 60, secs % 60), size = 12.sp, color = p.muted)
    }
}

@Composable
fun RecorderConfigDialog(state: BuiltinWidgetState, onDismiss: () -> Unit) {
    var selected by remember { mutableStateOf(modeOf(state)) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Recorder") },
        text = {
            Column {
                RecorderMode.entries.forEach { m ->
                    Row(
                        Modifier.fillMaxWidth()
                            .selectable(selected = selected == m, role = Role.RadioButton) { selected = m }
                            .padding(vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(selected = selected == m, onClick = null)
                        Spacer(Modifier.width(10.dp))
                        Column {
                            Text(m.label, style = MaterialTheme.typography.bodyLarge)
                            Text(m.description, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
                Text(
                    "Some apps block their audio from being recorded. Recordings are saved to your Recordings folder.",
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(top = 8.dp)
                )
            }
        },
        confirmButton = {
            TextButton(onClick = {
                state.updateConfig(mapOf(KEY_MODE to selected.name))
                onDismiss()
            }) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}
