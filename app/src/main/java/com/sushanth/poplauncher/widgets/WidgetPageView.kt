package com.sushanth.poplauncher.widgets

import com.sushanth.poplauncher.ui.BubbleButton
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material3.Button
import android.app.Activity
import android.appwidget.AppWidgetHostView
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.Context
import android.content.ContextWrapper
import android.os.Build
import android.os.Bundle
import android.util.SizeF
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Palette
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Widgets
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.Dp
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.spring
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.zIndex
import androidx.compose.foundation.interaction.MutableInteractionSource
import com.sushanth.poplauncher.widgets.builtin.BuiltinWidget
import com.sushanth.poplauncher.widgets.builtin.BuiltinWidgetConfigDialog
import com.sushanth.poplauncher.widgets.builtin.BuiltinWidgetStyle
import com.sushanth.poplauncher.widgets.builtin.BuiltinWidgetView
import com.sushanth.poplauncher.widgets.custom.ActionType
import com.sushanth.poplauncher.widgets.custom.CustomWidget
import com.sushanth.poplauncher.widgets.custom.CustomWidgetCard
import kotlin.math.roundToInt

data class SelectedWidgetTarget(
    val key: String,
    val title: String,
    val isCustom: Boolean,
    val customWidget: CustomWidget? = null,
    val androidWidgetId: Int? = null,
    val isReconfigurable: Boolean = false,
    val providerInfo: AppWidgetProviderInfo? = null,
    val builtinWidget: BuiltinWidget? = null
)

private const val GRID_COLUMNS = WidgetManager.GRID_COLUMNS
private const val GRID_ROWS = WidgetManager.GRID_ROWS

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun DedicatedWidgetPage(
    widgetIds: List<Int>,
    customWidgets: List<CustomWidget>,
    appWidgetHost: LauncherAppWidgetHost,
    onRemoveWidget: (Int) -> Unit,
    onRemoveCustomWidget: (String) -> Unit,
    onActionCustomWidget: (String, ActionType, String, String) -> Unit,
    onUpdateLayouts: (List<WidgetLayout>) -> Unit,
    onLongPressEmpty: () -> Unit,
    modifier: Modifier = Modifier,
    widgetLayouts: Map<String, WidgetLayout> = emptyMap(),
    widgetManager: WidgetManager? = null,
    isCurrentPage: Boolean = true,
    onReconfigureWidget: ((Int) -> Unit)? = null,
    builtinWidgets: List<BuiltinWidget> = emptyList(),
    onRemoveBuiltinWidget: (String) -> Unit = {},
    onSetBuiltinStyle: (String, BuiltinWidgetStyle) -> Unit = { _, _ -> },
    onUpdateBuiltinConfig: (String, Map<String, String?>) -> Unit = { _, _ -> },
    onMoveBuiltinToHome: ((String) -> Unit)? = null,
    onAddWidget: (() -> Unit)? = null,
    allowOverlap: Boolean = false,
    onAllowOverlapChange: (Boolean) -> Unit = {},
    onEditingChange: (Boolean) -> Unit = {}
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val appWidgetManager = remember { AppWidgetManager.getInstance(context) }

    // Edit mode: the widget being moved/resized, entered by long-pressing it.
    var editingKey by remember { mutableStateOf<String?>(null) }
    var targetToRemove by remember { mutableStateOf<SelectedWidgetTarget?>(null) }
    var builtinToConfigure by remember { mutableStateOf<String?>(null) }


    val distinctIds = remember(widgetIds) { widgetIds.distinct() }

    LaunchedEffect(isCurrentPage) {
        if (!isCurrentPage) editingKey = null
    }
    LaunchedEffect(editingKey) { onEditingChange(editingKey != null) }
    BackHandler(enabled = editingKey != null) { editingKey = null }

    targetToRemove?.let { target ->
        ConfirmRemoveDialog(
            title = "Remove widget?",
            message = "\"${target.title}\" will be removed from your widget page.",
            onConfirm = {
                if (target.builtinWidget != null) {
                    onRemoveBuiltinWidget(target.builtinWidget.id)
                } else if (target.isCustom && target.customWidget != null) {
                    onRemoveCustomWidget(target.customWidget.id)
                } else if (target.androidWidgetId != null) {
                    onRemoveWidget(target.androidWidgetId)
                }
                targetToRemove = null
                editingKey = null
            },
            onDismiss = { targetToRemove = null }
        )
    }

    builtinToConfigure?.let { id ->
        val widget = builtinWidgets.firstOrNull { it.id == id }
        if (widget == null) {
            builtinToConfigure = null
        } else {
            BuiltinWidgetConfigDialog(
                widget = widget,
                updateConfig = { changes -> onUpdateBuiltinConfig(id, changes) },
                onDismiss = { builtinToConfigure = null }
            )
        }
    }

    val isEmpty = distinctIds.isEmpty() && customWidgets.isEmpty() && builtinWidgets.isEmpty()
    val activity = remember(context) { context.findActivity() }

    DisposableEffect(isEmpty, isCurrentPage) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            try {
                activity?.window?.setBackgroundBlurRadius(if (isEmpty && isCurrentPage) 60 else 0)
            } catch (_: Throwable) {}
        }
        onDispose {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                try {
                    activity?.window?.setBackgroundBlurRadius(0)
                } catch (_: Throwable) {}
            }
        }
    }

    if (isEmpty) {
        Box(
            modifier = modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background.copy(alpha = 0.55f))
                .statusBarsPadding()
                .navigationBarsPadding()
                .combinedClickable(onClick = {}, onLongClick = onLongPressEmpty)
                .padding(32.dp),
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(28.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                    .border(
                        1.dp,
                        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
                        RoundedCornerShape(28.dp)
                    )
                    .padding(horizontal = 24.dp, vertical = 32.dp)
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    IconPlaceholder()
                    Text(
                        "Your widget page is empty",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Medium
                    )
                    Text(
                        "Add weather, music, photos and more",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                    if (onAddWidget != null) {
                        BubbleButton(
                            text = "Add widget",
                            onClick = onAddWidget,
                            icon = Icons.Outlined.Add,
                            modifier = Modifier.padding(top = 6.dp)
                        )
                    }
                }
            }
        }
        return
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 12.dp, vertical = 12.dp)
            .combinedClickable(
                indication = null,
                interactionSource = remember { MutableInteractionSource() },
                onClick = { editingKey = null },
                onLongClick = { if (editingKey == null) onLongPressEmpty() }
            )
    ) {
        val cellWidth = maxWidth / GRID_COLUMNS
        val cellHeight = maxHeight / GRID_ROWS
        // Space between neighbouring widgets grows with the cell size.
        val gap = (minOf(cellWidth, cellHeight) * 0.09f).coerceIn(3.dp, 7.dp)
        val density = LocalDensity.current.density

        val allItems = remember(customWidgets, distinctIds, builtinWidgets) {
            val list = mutableListOf<SelectedWidgetTarget>()
            builtinWidgets.forEach { w ->
                list.add(SelectedWidgetTarget(w.layoutKey, w.type.label, isCustom = false, builtinWidget = w))
            }
            customWidgets.forEach { w ->
                list.add(SelectedWidgetTarget("custom:${w.id}", w.title, true, customWidget = w))
            }
            distinctIds.forEach { id ->
                val info = appWidgetManager.getAppWidgetInfo(id) ?: return@forEach
                val label = info.loadLabel(context.packageManager) ?: "System Widget"
                val canReconfigure = info.configure != null &&
                    (Build.VERSION.SDK_INT < Build.VERSION_CODES.P ||
                        (info.widgetFeatures and AppWidgetProviderInfo.WIDGET_FEATURE_RECONFIGURABLE) != 0)
                list.add(
                    SelectedWidgetTarget(
                        "android:$id", label, false,
                        androidWidgetId = id,
                        isReconfigurable = canReconfigure,
                        providerInfo = info
                    )
                )
            }
            list
        }
        val itemsByKey = remember(allItems) { allItems.associateBy { it.key } }

        // Each widget's allowed spans, from the size rules its provider declares.
        val entries = remember(allItems, cellWidth, cellHeight, density) {
            allItems.map { item ->
                val info = item.providerInfo
                val builtin = item.builtinWidget
                val limits = if (builtin != null) {
                    WidgetSpanLimits(
                        minSpanX = builtin.type.minSpanX,
                        maxSpanX = GRID_COLUMNS,
                        minSpanY = builtin.type.minSpanY,
                        maxSpanY = GRID_ROWS,
                        defaultSpanX = builtin.type.defaultSpanX,
                        defaultSpanY = builtin.type.defaultSpanY
                    )
                } else if (info != null) {
                    WidgetSizing.limitsFor(WidgetManager.sizeSpecFor(info, density), cellWidth.value, cellHeight.value)
                } else {
                    WidgetSpanLimits.unconstrained()
                }
                GridEntry(item.key, limits)
            }
        }

        // Place new widgets at their natural size (on top of the stack) and pull stored layouts back within limits.
        LaunchedEffect(entries, widgetLayouts) {
            val working = widgetLayouts.filterKeys { key -> entries.any { it.key == key } }.toMutableMap()
            val changed = mutableListOf<WidgetLayout>()
            entries.forEach { entry ->
                val limits = entry.limits
                val existing = working[entry.key]
                val next = if (existing == null) {
                    val (gx, gy) = WidgetPlacement.findFreeSlot(
                        limits.defaultSpanX, limits.defaultSpanY, working.values, GRID_COLUMNS, GRID_ROWS, entry.key
                    ) ?: WidgetManager.findBestFitSlot(limits.defaultSpanX, limits.defaultSpanY, working, excludeKey = entry.key)
                    WidgetLayout(entry.key, gx, gy, limits.defaultSpanX, limits.defaultSpanY, WidgetLayers.topZ(working.values))
                } else {
                    WidgetSizing.clampLayout(existing, limits)
                }
                if (next != existing) {
                    working[entry.key] = next
                    changed += next
                }
            }
            if (changed.isNotEmpty()) onUpdateLayouts(changed)
        }

        WidgetGridCanvas(
            entries = entries,
            layouts = widgetLayouts,
            columns = GRID_COLUMNS,
            rows = GRID_ROWS,
            cellWidth = cellWidth,
            cellHeight = cellHeight,
            allowOverlap = allowOverlap,
            editingKey = editingKey,
            onEditingKeyChange = { editingKey = it },
            onCommit = onUpdateLayouts,
            toolbar = { key, edit ->
                val target = itemsByKey[key] ?: return@WidgetGridCanvas
                val builtin = target.builtinWidget
                val actions = buildList {
                    if (builtin != null) {
                        add(ToolbarAction(Icons.Outlined.Palette, "Switch style") {
                            val next = if (builtin.style == BuiltinWidgetStyle.NOTHING) BuiltinWidgetStyle.STANDARD else BuiltinWidgetStyle.NOTHING
                            onSetBuiltinStyle(builtin.id, next)
                        })
                        if (builtin.type.configurable) add(ToolbarAction(Icons.Outlined.Settings, "Configure widget") { builtinToConfigure = builtin.id })
                        if (onMoveBuiltinToHome != null) add(ToolbarAction(Icons.Outlined.Home, "Move to home screen") {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            editingKey = null
                            onMoveBuiltinToHome(builtin.id)
                        })
                    } else if (target.isReconfigurable && target.androidWidgetId != null && onReconfigureWidget != null) {
                        add(ToolbarAction(Icons.Outlined.Settings, "Configure widget") { onReconfigureWidget(target.androidWidgetId) })
                    }
                    add(ToolbarAction(Icons.Outlined.Delete, "Remove widget", danger = true) { targetToRemove = target })
                }
                WidgetEditToolbar(
                    edit = edit,
                    actions = actions,
                    onDone = { editingKey = null },
                    layers = LayerControls(allowOverlap, onAllowOverlapChange)
                )
            }
        ) { key, size ->
            val target = itemsByKey[key] ?: return@WidgetGridCanvas
            if (target.builtinWidget != null) {
                BuiltinWidgetView(
                    widget = target.builtinWidget,
                    widthDp = size.widthDp - gap.value * 2,
                    heightDp = size.heightDp - gap.value * 2,
                    updateConfig = { changes -> onUpdateBuiltinConfig(target.builtinWidget.id, changes) },
                    modifier = Modifier.fillMaxSize().padding(gap)
                )
            } else if (target.isCustom && target.customWidget != null) {
                CustomWidgetCard(
                    widget = target.customWidget,
                    onAction = onActionCustomWidget,
                    heightDp = size.heightDp.toInt(),
                    onLongClick = { if (editingKey != key) { haptic.performHapticFeedback(HapticFeedbackType.LongPress); editingKey = key } },
                    modifier = Modifier.fillMaxSize().padding(gap)
                )
            } else if (target.androidWidgetId != null && target.providerInfo != null) {
                // Tell the provider its final size, not every animation frame.
                Box(Modifier.fillMaxSize().padding(gap / 2)) {
                    WidgetHostCard(
                        info = target.providerInfo,
                        host = appWidgetHost,
                        widgetId = target.androidWidgetId,
                        widthDp = size.targetWidthDp - gap.value,
                        heightDp = size.targetHeightDp - gap.value
                    )
                }
            }
        }
    }
}

/** Hosts a system widget edge to edge with no card behind it, and tells it its real size. */
@Composable
private fun WidgetHostCard(
    info: AppWidgetProviderInfo,
    host: LauncherAppWidgetHost,
    widgetId: Int,
    widthDp: Float,
    heightDp: Float
) {
    val context = LocalContext.current
    val hostViewHolder = remember(widgetId) { mutableStateOf<AppWidgetHostView?>(null) }

    LaunchedEffect(widgetId, widthDp, heightDp, hostViewHolder.value) {
        try {
            val view = hostViewHolder.value
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && view != null) {
                // Lets responsive (Android 12+) widgets pick the layout that fills this size.
                view.updateAppWidgetSize(Bundle(), listOf(SizeF(widthDp, heightDp)))
            } else {
                val w = widthDp.toInt()
                val h = heightDp.toInt()
                val options = AppWidgetManager.getInstance(context).getAppWidgetOptions(widgetId).apply {
                    putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, w)
                    putInt(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH, w)
                    putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, h)
                    putInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, h)
                }
                AppWidgetManager.getInstance(context).updateAppWidgetOptions(widgetId, options)
            }
        } catch (_: Exception) {}
    }

    key(widgetId) {
        AndroidView(
            factory = { ctx ->
                host.createView(ctx, widgetId, info).apply {
                    // createView already binds the widget; drop the default system padding so it fills its cells.
                    setPadding(0, 0, 0, 0)
                    hostViewHolder.value = this
                }
            },
            update = { view -> view.setPadding(0, 0, 0, 0) },
            modifier = Modifier.fillMaxSize()
        )
    }
}

@Composable
private fun ConfirmRemoveDialog(
    title: String,
    message: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title, fontWeight = FontWeight.Medium) },
        text = { Text(message) },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text(
                    text = "Remove",
                    color = MaterialTheme.colorScheme.error,
                    fontWeight = FontWeight.Medium
                )
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}

@Composable
private fun IconPlaceholder() {
    Icon(
        imageVector = Icons.Outlined.Widgets,
        contentDescription = null,
        tint = MaterialTheme.colorScheme.primary,
        modifier = Modifier.size(40.dp)
    )
}

private fun Context.findActivity(): Activity? {
    var ctx = this
    while (ctx is ContextWrapper) {
        if (ctx is Activity) return ctx
        ctx = ctx.baseContext
    }
    return null
}
