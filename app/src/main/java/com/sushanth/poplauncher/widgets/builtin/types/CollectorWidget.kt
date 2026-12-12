package com.sushanth.poplauncher.widgets.builtin.types

import com.sushanth.poplauncher.widgets.builtin.BuiltinWidgetRepository
import java.time.format.DateTimeFormatter
import java.time.ZoneId
import java.time.LocalDate
import java.time.Instant
import android.content.Intent
import android.content.Context
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.border
import androidx.compose.foundation.pager.PagerState
import kotlinx.coroutines.flow.drop
import androidx.compose.runtime.snapshotFlow
import com.sushanth.poplauncher.widgets.builtin.BuiltinWidgetType
import androidx.compose.ui.semantics.Role
import androidx.compose.material3.Switch
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.FilterChip
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import kotlinx.coroutines.delay
import kotlin.math.abs
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import com.sushanth.poplauncher.widgets.builtin.BuiltinWidgetState
import com.sushanth.poplauncher.widgets.builtin.LocalWidgetPalette
import com.sushanth.poplauncher.widgets.builtin.WidgetLabel
import com.sushanth.poplauncher.widgets.builtin.WidgetText
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

private const val KEY_ITEMS = "items"
private const val ITEM_MAX_PX = 1024
private const val MAX_DOTS = 8

/**
 * How many photos one pick can add: 50, or the phone's picker limit if lower.
 * Picking again always adds more, so the carousel itself has no cap.
 */
private fun pickLimit(): Int {
    val system = if (android.os.Build.VERSION.SDK_INT >= 33 ||
        (android.os.Build.VERSION.SDK_INT >= 30 && android.os.ext.SdkExtensions.getExtensionVersion(30) >= 2)
    ) android.provider.MediaStore.getPickImagesMaxLimit() else Int.MAX_VALUE
    return minOf(50, system).coerceAtLeast(2)
}
private const val KEY_AUTO = "auto"            // "0" = off; anything else = on
private const val KEY_INTERVAL = "intervalSec"
private const val LEGACY_KEY_PHOTOS = "photos"  // from the old Photos widget
private const val LEGACY_KEY_INDEX = "index"

/** Time-per-photo choices shown in the widget's settings. */
private val INTERVAL_CHOICES = listOf(
    3 to "3 s", 5 to "5 s", 10 to "10 s", 30 to "30 s",
    60 to "1 min", 300 to "5 min", 1800 to "30 min", 3600 to "1 h"
)

/** Photos, newest first. Old Photos widgets kept theirs under a different key. */
private fun photoItems(state: BuiltinWidgetState): List<String> =
    splitList(state.config[KEY_ITEMS]).ifEmpty { splitList(state.config[LEGACY_KEY_PHOTOS]) }

/** Saves the list under the current key and drops the old one. */
private fun saveItems(state: BuiltinWidgetState, items: List<String>) = state.updateConfig(
    mapOf(KEY_ITEMS to items.joinToString("|").ifBlank { null }, LEGACY_KEY_PHOTOS to null, LEGACY_KEY_INDEX to null)
)

private fun autoAdvance(state: BuiltinWidgetState) = state.config[KEY_AUTO] != "0"

/** Seconds per photo. Old Photos widgets moved on every 30 minutes, so they keep that. */
private fun intervalSec(state: BuiltinWidgetState): Int =
    state.config[KEY_INTERVAL]?.toIntOrNull()
        ?: if (state.widget.type == BuiltinWidgetType.PHOTOS) 1800 else 5

/** Camera capture into the app cache (shared through the existing FileProvider), then imported. */
@Composable
private fun rememberCameraCapture(widgetId: String, onImported: (String) -> Unit): () -> Unit {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var pendingUri by remember { mutableStateOf<Uri?>(null) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { saved ->
        val uri = pendingUri
        pendingUri = null
        if (saved && uri != null) scope.launch {
            val name = withContext(Dispatchers.IO) { importImage(context, uri, widgetId, ITEM_MAX_PX) }
            runCatching { File(context.cacheDir, "collector_capture.jpg").delete() }
            if (name != null) onImported(name)
        }
    }
    return {
        runCatching {
            val file = File(context.cacheDir, "collector_capture.jpg")
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            pendingUri = uri
            launcher.launch(uri)
        }
    }
}

private const val KEY_SHUFFLE = "shuffle"       // "1" = random order

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun CollectorWidget(state: BuiltinWidgetState) {
    val items = photoItems(state)
    // Newest first.
    fun add(names: List<String>) = saveItems(state, names.reversed() + items)
    val pick = rememberImageImporter(state.widget.id, pickLimit(), ITEM_MAX_PX, ::add)
    val capture = rememberCameraCapture(state.widget.id) { add(listOf(it)) }

    if (items.isEmpty()) {
        Box(Modifier.fillMaxSize()) {
            Column(
                Modifier.fillMaxSize().padding(14.dp).padding(bottom = 40.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                WidgetLabel("Photos")
                Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.CenterStart) {
                    WidgetText(
                        if (state.isNarrow) "Add photos" else "Snap a photo or pick some from your gallery",
                        size = if (state.isLarge) 15.sp else 13.sp,
                        maxLines = 4
                    )
                }
            }
            AddButtons(capture, pick, Modifier.align(Alignment.BottomEnd).padding(4.dp))
        }
        return
    }

    val pager = rememberPagerState { items.size }
    val playing = autoAdvance(state)
    val shuffle = state.config[KEY_SHUFFLE] == "1"
    val autoMs = if (playing) intervalSec(state) * 1000L else null
    val scope = rememberCoroutineScope()
    val jumpTo: (Int) -> Unit = { i -> scope.launch { pager.animateScrollToPage(i) } }
    val togglePlay = { state.updateConfig(mapOf(KEY_AUTO to if (playing) "0" else null)) }
    val toggleShuffle = { state.updateConfig(mapOf(KEY_SHUFFLE to if (shuffle) null else "1")) }

    when {
        state.isCompact -> CollectorCarousel(state.widget.id, items, pager, autoMs, shuffle, details = false)
        // Short: keep the photo big; just the date and count over it.
        state.heightDp < 180f && state.widthDp < 300f -> CollectorCarousel(state.widget.id, items, pager, autoMs, shuffle, details = true)
        state.widthDp >= 300f && state.heightDp < 220f -> {
            // Wide and short: the slideshow plus a grid of the other photos beside it.
            Row(Modifier.fillMaxSize()) {
                Box(Modifier.weight(1f).fillMaxHeight()) {
                    CollectorCarousel(state.widget.id, items, pager, autoMs, shuffle, details = true)
                }
                ThumbnailGrid(state.widget.id, items, pager.currentPage, jumpTo, Modifier.weight(0.8f).fillMaxHeight().padding(6.dp))
            }
        }
        else -> {
            // Roomy: slideshow on top, then controls, then a thumbnail strip when there's space.
            Column(Modifier.fillMaxSize()) {
                Box(Modifier.weight(1f).fillMaxWidth()) {
                    // The controls row below shows the count, so the photo only gets the date.
                    CollectorCarousel(state.widget.id, items, pager, autoMs, shuffle, details = true, showCount = false)
                }
                CollectorControls(playing, shuffle, togglePlay, toggleShuffle, capture, pick, pager.currentPage, items.size)
                if (state.heightDp >= 280f && items.size > 1) {
                    ThumbnailStrip(state.widget.id, items, pager.currentPage, jumpTo, Modifier.padding(start = 10.dp, end = 10.dp, bottom = 10.dp))
                }
            }
        }
    }
}

@Composable
private fun AddButtons(capture: () -> Unit, pick: () -> Unit, modifier: Modifier) {
    // The 48dp tap areas already leave a gap between the buttons.
    Row(modifier, horizontalArrangement = Arrangement.spacedBy((-4).dp)) {
        CollectorButton(Icons.Outlined.PhotoCamera, "Take photo", capture)
        CollectorButton(Icons.Outlined.Add, "Add from gallery", pick)
    }
}

/** Play/pause and shuffle for the slideshow, the photo count, and add buttons. */
@Composable
private fun CollectorControls(
    playing: Boolean,
    shuffle: Boolean,
    togglePlay: () -> Unit,
    toggleShuffle: () -> Unit,
    capture: () -> Unit,
    pick: () -> Unit,
    current: Int,
    total: Int
) {
    val p = LocalWidgetPalette.current
    Row(Modifier.fillMaxWidth().padding(start = 10.dp, end = 2.dp), verticalAlignment = Alignment.CenterVertically) {
        if (total > 1) {
            MediaButton(
                if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                if (playing) "Pause slideshow" else "Play slideshow",
                primary = false,
                size = 30.dp,
                onClick = togglePlay
            )
            Spacer(Modifier.width(6.dp))
            MediaButton(
                Icons.Rounded.Shuffle,
                if (shuffle) "Shuffle on" else "Shuffle off",
                primary = false,
                size = 30.dp,
                tint = if (shuffle) p.accent else p.muted,
                onClick = toggleShuffle
            )
            Spacer(Modifier.width(10.dp))
            WidgetLabel("${current + 1} / $total")
        } else {
            WidgetLabel("1 photo")
        }
        Spacer(Modifier.weight(1f))
        AddButtons(capture, pick, Modifier)
    }
}

/** A row of small thumbnails around the current photo; tap one to jump to it. */
@Composable
private fun ThumbnailStrip(widgetId: String, items: List<String>, current: Int, onPick: (Int) -> Unit, modifier: Modifier) {
    val p = LocalWidgetPalette.current
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val thumb = 44.dp
        val count = ((maxWidth + 6.dp) / (thumb + 6.dp)).toInt().coerceIn(1, items.size)
        // Keep the current photo in view, roughly in the middle.
        val start = (current - count / 2).coerceIn(0, (items.size - count).coerceAtLeast(0))
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            (start until start + count).forEach { i ->
                CollectorTile(
                    widgetId, items[i],
                    Modifier.size(thumb)
                        .then(if (i == current) Modifier.border(2.dp, p.accent, RoundedCornerShape(10.dp)) else Modifier)
                        .clickable(onClickLabel = "Show photo ${i + 1}") { onPick(i) },
                    RoundedCornerShape(10.dp),
                    thumbnail = true
                )
            }
        }
    }
}

/** The next photos as a grid filling the space; tap one to show it. */
@Composable
private fun ThumbnailGrid(widgetId: String, items: List<String>, current: Int, onPick: (Int) -> Unit, modifier: Modifier) {
    BoxWithConstraints(modifier) {
        val gap = 6.dp
        val cols = ((maxWidth + gap) / (48.dp + gap)).toInt().coerceAtLeast(1)
        val rows = ((maxHeight + gap) / (48.dp + gap)).toInt().coerceAtLeast(1)
        val cell = minOf((maxWidth - gap * (cols - 1)) / cols, (maxHeight - gap * (rows - 1)) / rows)
        // The photos after the one on show, wrapping round.
        val others = (1 until items.size).map { (current + it) % items.size }.take(cols * rows)
        Column(verticalArrangement = Arrangement.spacedBy(gap)) {
            others.chunked(cols).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
                    row.forEach { i ->
                        CollectorTile(
                            widgetId, items[i],
                            Modifier.size(cell).clickable(onClickLabel = "Show photo ${i + 1}") { onPick(i) },
                            RoundedCornerShape(12.dp),
                            thumbnail = true
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CollectorButton(icon: androidx.compose.ui.graphics.vector.ImageVector, label: String, onClick: () -> Unit) {
    val p = LocalWidgetPalette.current
    // 48dp tap area around a 32dp button.
    Box(
        Modifier.size(48.dp).clip(CircleShape)
            .clickable(onClickLabel = label, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Box(Modifier.size(32.dp).clip(CircleShape).background(p.accent), contentAlignment = Alignment.Center) {
            Icon(icon, contentDescription = label, tint = p.background, modifier = Modifier.size(18.dp))
        }
    }
}

/** Opens the full-size photo in the phone's image viewer. */
private fun openPhoto(context: Context, widgetId: String, name: String) {
    runCatching {
        val file = File(BuiltinWidgetRepository.widgetFilesDir(context, widgetId), name)
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        context.startActivity(
            Intent(Intent.ACTION_VIEW).setDataAndType(uri, "image/jpeg")
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    }
}

/**
 * Swipeable photo carousel. Moves on every [autoMs] ms (in random order when [shuffle]), or
 * only on swipe when null. Tap a photo to open it full size. With [details], shows the
 * photo number and the date it was added instead of dots.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun CollectorCarousel(
    widgetId: String,
    items: List<String>,
    pager: PagerState,
    autoMs: Long?,
    shuffle: Boolean,
    details: Boolean,
    showCount: Boolean = true
) {
    val context = LocalContext.current
    val p = LocalWidgetPalette.current
    val dragged by pager.interactionSource.collectIsDraggedAsState()
    val haptic = LocalHapticFeedback.current
    // Auto-advance, pausing while the user swipes. Restarts after each manual swipe.
    LaunchedEffect(items.size, dragged, pager.settledPage, autoMs, shuffle) {
        if (autoMs == null || items.size < 2 || dragged) return@LaunchedEffect
        delay(autoMs)
        val next = if (shuffle) {
            (items.indices - pager.currentPage).random()
        } else (pager.currentPage + 1) % items.size
        pager.animateScrollToPage(next, animationSpec = tween(700, easing = FastOutSlowInEasing))
    }
    // Tick as a swiped photo crosses halfway (not on auto-advance, and not after it settles).
    LaunchedEffect(pager) {
        snapshotFlow { pager.currentPage }.drop(1).collect {
            if (pager.isScrollInProgress && dragged) haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
        }
    }
    Box(Modifier.fillMaxSize()) {
        HorizontalPager(state = pager, modifier = Modifier.fillMaxSize(), key = { items[it] }) { page ->
            val offset = (pager.currentPage - page) + pager.currentPageOffsetFraction
            CollectorTile(
                widgetId, items[page],
                Modifier.fillMaxSize()
                    .graphicsLayer {
                        // Gentle depth: the leaving photo shrinks and fades slightly.
                        val f = 1f - (abs(offset) * 0.12f).coerceIn(0f, 0.12f)
                        scaleX = f
                        scaleY = f
                        alpha = 1f - (abs(offset) * 0.35f).coerceIn(0f, 0.35f)
                    }
                    .clickable(onClickLabel = "Open photo") { openPhoto(context, widgetId, items[page]) },
                RoundedCornerShape(0.dp)
            )
        }
        if (details) {
            val name = items.getOrNull(pager.currentPage)
            val added = remember(name) {
                name?.let { File(BuiltinWidgetRepository.widgetFilesDir(context, widgetId), it).lastModified() }
                    ?.takeIf { it > 0 }
                    ?.let { addedLabel(it) }
            }
            if (added != null) PhotoPill(added, Modifier.align(Alignment.BottomStart).padding(10.dp))
            if (showCount && items.size > 1) PhotoPill("${pager.currentPage + 1} / ${items.size}", Modifier.align(Alignment.TopEnd).padding(10.dp))
        } else if (items.size > 1) {
            Row(
                Modifier.align(Alignment.BottomStart).padding(12.dp)
                    .clip(CircleShape).background(p.background.copy(alpha = 0.55f))
                    .padding(horizontal = 8.dp, vertical = 5.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                val shown = items.size.coerceAtMost(MAX_DOTS)
                repeat(shown) { i ->
                    val selected = pager.currentPage % shown == i
                    val w by animateDpAsState(if (selected) 14.dp else 5.dp, spring(dampingRatio = 0.7f), label = "dot")
                    Box(
                        Modifier.height(5.dp).width(w).clip(CircleShape)
                            .background(if (selected) p.content else p.content.copy(alpha = 0.4f))
                    )
                }
            }
        }
    }
}

/** "Added today", "Added yesterday", "Added 2 Nov". */
private fun addedLabel(ms: Long): String {
    val date = Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()).toLocalDate()
    val today = LocalDate.now()
    return when (date) {
        today -> "Added today"
        today.minusDays(1) -> "Added yesterday"
        else -> "Added " + date.format(DateTimeFormatter.ofPattern(if (date.year == today.year) "d MMM" else "d MMM yyyy"))
    }
}

/** Small readable label over a photo. */
@Composable
private fun PhotoPill(text: String, modifier: Modifier) {
    val p = LocalWidgetPalette.current
    Box(modifier.clip(CircleShape).background(p.background.copy(alpha = 0.6f)).padding(horizontal = 9.dp, vertical = 4.dp)) {
        WidgetText(text, size = 11.sp, color = p.content)
    }
}

@Composable
private fun CollectorTile(widgetId: String, name: String, modifier: Modifier, shape: Shape, thumbnail: Boolean = false) {
    val p = LocalWidgetPalette.current
    // Thumbnails decode small so a grid of them stays light.
    val bitmap = rememberWidgetBitmap(widgetId, name, if (thumbnail) 192 else ITEM_MAX_PX)
    Box(modifier.clip(shape).background(p.track)) {
        if (bitmap != null) {
            Image(bitmap.asImageBitmap(), contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CollectorConfigDialog(state: BuiltinWidgetState, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val items = photoItems(state)
    val pick = rememberImageImporter(state.widget.id, pickLimit(), ITEM_MAX_PX) { names ->
        saveItems(state, names.reversed() + items)
    }
    val auto = autoAdvance(state)
    val interval = intervalSec(state)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Photos") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("${items.size} photo${if (items.size == 1) "" else "s"}")
                if (items.isNotEmpty()) {
                    LazyRow(Modifier.heightIn(max = 96.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(items, key = { it }) { name ->
                            Box(Modifier.size(72.dp)) {
                                CollectorTile(state.widget.id, name, Modifier.fillMaxSize(), RoundedCornerShape(12.dp))
                                IconButton(
                                    onClick = {
                                        deleteWidgetFiles(context, state.widget.id, listOf(name))
                                        saveItems(state, items - name)
                                    },
                                    modifier = Modifier.align(Alignment.TopEnd).size(28.dp)
                                ) { Icon(Icons.Outlined.Close, contentDescription = "Remove") }
                            }
                        }
                    }
                }
                OutlinedButton(onClick = pick, modifier = Modifier.fillMaxWidth()) {
                    Icon(Icons.Outlined.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Add from gallery")
                }
                OutlinedButton(
                    enabled = items.isNotEmpty(),
                    onClick = {
                        deleteWidgetFiles(context, state.widget.id, items)
                        saveItems(state, emptyList())
                    },
                    modifier = Modifier.fillMaxWidth()
                ) { Text("Remove all photos") }

                // Slideshow timing.
                Row(
                    Modifier.fillMaxWidth().toggleable(value = auto, role = Role.Switch) {
                        state.updateConfig(mapOf(KEY_AUTO to if (it) null else "0"))
                    }.padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Auto-advance", modifier = Modifier.weight(1f))
                    Switch(checked = auto, onCheckedChange = null)
                }
                if (auto) {
                    Text("Time per photo", style = MaterialTheme.typography.labelLarge)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        INTERVAL_CHOICES.forEach { (sec, label) ->
                            FilterChip(
                                selected = interval == sec,
                                onClick = { state.updateConfig(mapOf(KEY_INTERVAL to sec.toString())) },
                                label = { Text(label) }
                            )
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Done") } }
    )
}
