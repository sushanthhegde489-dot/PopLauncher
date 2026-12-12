package com.sushanth.poplauncher.home

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Widgets
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.unit.dp
import com.sushanth.poplauncher.widgets.GridEntry
import com.sushanth.poplauncher.widgets.ToolbarAction
import com.sushanth.poplauncher.widgets.WidgetEditToolbar
import com.sushanth.poplauncher.widgets.WidgetGridCanvas
import com.sushanth.poplauncher.widgets.WidgetLayers
import com.sushanth.poplauncher.widgets.WidgetLayout
import com.sushanth.poplauncher.widgets.WidgetManager
import com.sushanth.poplauncher.widgets.WidgetPlacement
import com.sushanth.poplauncher.widgets.WidgetSpanLimits
import com.sushanth.poplauncher.widgets.builtin.BuiltinWidget
import com.sushanth.poplauncher.widgets.builtin.BuiltinWidgetConfigDialog
import com.sushanth.poplauncher.widgets.builtin.BuiltinWidgetStyle
import com.sushanth.poplauncher.widgets.builtin.BuiltinWidgetView
import kotlin.math.roundToInt

/** Same column count as the widget page, so a widget keeps its shape when it moves between them. */
private const val HOME_COLUMNS = WidgetManager.GRID_COLUMNS
private const val MAX_HOME_ROWS = WidgetManager.GRID_ROWS
private val GAP = 5.dp

// Sizes saved by the old half/full-width home layout, read once to place existing widgets.
private const val LEGACY_FULL_WIDTH = "homeFullWidth"
private const val LEGACY_HEIGHT = "homeHeightDp"

/**
 * Built-in widgets on the home screen, on a free-form grid between the clock and the search
 * button. Long-press a widget and drag to move it; in edit mode drag the handles to resize,
 * switch style, configure it, send it to the widget page or remove it. Widgets here never
 * overlap (floating bubbles bounce off them). Reports each widget's rectangle on screen.
 */
@Composable
fun HomeWidgetArea(
    widgets: List<BuiltinWidget>,
    layouts: Map<String, WidgetLayout>,
    onUpdateLayouts: (List<WidgetLayout>) -> Unit,
    onRemove: (String) -> Unit,
    onSetStyle: (String, BuiltinWidgetStyle) -> Unit,
    onUpdateConfig: (String, Map<String, String?>) -> Unit,
    onMoveToWidgetPage: (String) -> Unit,
    onBoundsChanged: (List<Rect>) -> Unit,
    modifier: Modifier = Modifier,
    onEditingChange: (Boolean) -> Unit = {}
) {
    var editingKey by remember { mutableStateOf<String?>(null) }
    var configuringId by remember { mutableStateOf<String?>(null) }
    var removingId by remember { mutableStateOf<String?>(null) }
    val bounds = remember { mutableStateMapOf<String, Rect>() }

    BackHandler(enabled = editingKey != null) { editingKey = null }
    LaunchedEffect(editingKey) { onEditingChange(editingKey != null) }
    DisposableEffect(Unit) { onDispose { onEditingChange(false) } }

    // Only widgets still on the home screen count as obstacles.
    val keys = widgets.map { WidgetManager.homeKeyFor(it.id) }.toSet()
    val rectList = bounds.filterKeys { it in keys }.values.toList()
    DisposableEffect(rectList) {
        onBoundsChanged(rectList)
        onDispose { }
    }
    DisposableEffect(Unit) { onDispose { onBoundsChanged(emptyList()) } }

    configuringId?.let { id ->
        val w = widgets.firstOrNull { it.id == id }
        if (w == null) configuringId = null else BuiltinWidgetConfigDialog(
            widget = w,
            updateConfig = { onUpdateConfig(id, it) },
            onDismiss = { configuringId = null }
        )
    }
    removingId?.let { id ->
        val w = widgets.firstOrNull { it.id == id }
        AlertDialog(
            onDismissRequest = { removingId = null },
            title = { Text("Remove widget?") },
            text = { Text("\"${w?.type?.label ?: "Widget"}\" will be removed from your home screen.") },
            confirmButton = {
                TextButton(onClick = {
                    onRemove(id)
                    removingId = null
                    editingKey = null
                }) { Text("Remove", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { removingId = null }) { Text("Cancel") } }
        )
    }

    BoxWithConstraints(modifier.fillMaxSize()) {
        val cellWidth = maxWidth / HOME_COLUMNS
        // Cells a little taller than wide, like the widget page; as many rows as fit.
        val rows = (maxHeight / (cellWidth * 1.25f)).toInt().coerceIn(2, MAX_HOME_ROWS)
        val cellHeight = maxHeight / rows

        val byKey = remember(widgets) { widgets.associateBy { WidgetManager.homeKeyFor(it.id) } }
        val entries = remember(widgets, rows) {
            widgets.map { w ->
                GridEntry(
                    WidgetManager.homeKeyFor(w.id),
                    WidgetSpanLimits(
                        minSpanX = w.type.minSpanX.coerceAtMost(HOME_COLUMNS),
                        maxSpanX = HOME_COLUMNS,
                        minSpanY = w.type.minSpanY.coerceAtMost(rows),
                        maxSpanY = rows,
                        defaultSpanX = w.type.defaultSpanX,
                        defaultSpanY = w.type.defaultSpanY.coerceAtMost(rows)
                    )
                )
            }
        }

        // Give widgets that have no home layout yet a free spot (keeping old saved sizes).
        LaunchedEffect(entries, layouts, rows) {
            val working = layouts.filterKeys { it in byKey }.toMutableMap()
            val added = mutableListOf<WidgetLayout>()
            entries.forEach { entry ->
                if (working.containsKey(entry.key)) return@forEach
                val w = byKey[entry.key] ?: return@forEach
                val limits = entry.limits
                val legacyFull = w.config[LEGACY_FULL_WIDTH]?.toBooleanStrictOrNull()
                val legacyHeight = w.config[LEGACY_HEIGHT]?.toFloatOrNull()
                val wantX = (if (legacyFull == null) limits.defaultSpanX else if (legacyFull) HOME_COLUMNS else HOME_COLUMNS / 2)
                    .coerceIn(limits.minSpanX, limits.maxSpanX)
                val wantY = (legacyHeight?.let { (it / cellHeight.value).roundToInt() } ?: limits.defaultSpanY)
                    .coerceIn(limits.minSpanY, limits.maxSpanY)
                // Shrink towards the minimum size until it fits; overlap only as a last resort.
                var placed: WidgetLayout? = null
                var sx = wantX
                var sy = wantY
                while (placed == null) {
                    WidgetPlacement.findFreeSlot(sx, sy, working.values, HOME_COLUMNS, rows, entry.key)?.let { (x, y) ->
                        placed = WidgetLayout(entry.key, x, y, sx, sy, WidgetLayers.topZ(working.values))
                    }
                    if (placed != null) break
                    when {
                        sy > limits.minSpanY -> sy--
                        sx > limits.minSpanX -> sx--
                        else -> placed = WidgetLayout(entry.key, 0, 0, sx, sy, WidgetLayers.topZ(working.values))
                    }
                }
                working[entry.key] = placed!!
                added += placed!!
            }
            if (added.isNotEmpty()) onUpdateLayouts(added)
        }

        WidgetGridCanvas(
            entries = entries,
            layouts = layouts,
            columns = HOME_COLUMNS,
            rows = rows,
            cellWidth = cellWidth,
            cellHeight = cellHeight,
            allowOverlap = false,
            editingKey = editingKey,
            onEditingKeyChange = { editingKey = it },
            onCommit = onUpdateLayouts,
            onBoundsChanged = { key, rect -> bounds[key] = rect },
            toolbar = { key, edit ->
                val widget = byKey[key] ?: return@WidgetGridCanvas
                WidgetEditToolbar(
                    edit = edit,
                    actions = buildList {
                        add(ToolbarAction(Icons.Outlined.Palette, "Switch style") {
                            val next = if (widget.style == BuiltinWidgetStyle.NOTHING) BuiltinWidgetStyle.STANDARD else BuiltinWidgetStyle.NOTHING
                            onSetStyle(widget.id, next)
                        })
                        if (widget.type.configurable) add(ToolbarAction(Icons.Outlined.Settings, "Configure widget") { configuringId = widget.id })
                        add(ToolbarAction(Icons.Outlined.Widgets, "Move to widget page") {
                            editingKey = null
                            onMoveToWidgetPage(widget.id)
                        })
                        add(ToolbarAction(Icons.Outlined.Delete, "Remove widget", danger = true) { removingId = widget.id })
                    },
                    onDone = { editingKey = null }
                )
            }
        ) { key, size ->
            val widget = byKey[key] ?: return@WidgetGridCanvas
            BuiltinWidgetView(
                widget = widget,
                widthDp = size.widthDp - GAP.value * 2,
                heightDp = size.heightDp - GAP.value * 2,
                updateConfig = { onUpdateConfig(widget.id, it) },
                modifier = Modifier.fillMaxSize().padding(GAP)
            )
        }
    }
}
