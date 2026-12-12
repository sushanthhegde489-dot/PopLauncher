package com.sushanth.poplauncher.widgets

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.FlipToBack
import androidx.compose.material.icons.outlined.FlipToFront
import androidx.compose.material.icons.outlined.KeyboardArrowDown
import androidx.compose.material.icons.outlined.KeyboardArrowUp
import androidx.compose.material.icons.outlined.Layers
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.roundToInt

/** One widget on a [WidgetGridCanvas]: its layout key and the spans it may take. */
data class GridEntry(val key: String, val limits: WidgetSpanLimits)

/** Size a widget is drawn at: live (animating) and final, in dp. */
data class GridItemSize(val widthDp: Float, val heightDp: Float, val targetWidthDp: Float, val targetHeightDp: Float)

/** Everything the edit toolbar of one widget can show. */
class GridEditContext(
    val layout: WidgetLayout,
    val limits: WidgetSpanLimits,
    /** 1-based place in the stack (1 = bottom) and the number of widgets. */
    val layerPosition: Int,
    val layerCount: Int,
    val moveLayer: (WidgetLayers.Move) -> Unit
)

private enum class EditGesture { NONE, MOVE, RESIZE }

private data class Proposal(val layout: WidgetLayout, val blocked: Boolean)

private const val Z_MOVING = 5_000f
private const val Z_TAP_CATCHER = 5_500f
private const val Z_OVERLAY = 6_000f
private const val Z_PREVIEW = 7_000f
private const val Z_TOOLBAR = 8_000f

/**
 * A free-form grid of widgets, shared by the home screen and the widget page.
 *
 * Long-press a widget to edit it and keep the finger down to drag it straight away. In edit
 * mode any widget can be dragged, the selected one shows resize handles, and a toolbar sits
 * next to it. Drops snap to cells; when overlap is off a drop on a taken spot slides to the
 * nearest free one, and resize handles stop at neighbours. With overlap on, widgets stack by
 * [WidgetLayout.z] and a widget dropped onto others comes to the front.
 */
@Composable
fun WidgetGridCanvas(
    entries: List<GridEntry>,
    layouts: Map<String, WidgetLayout>,
    columns: Int,
    rows: Int,
    cellWidth: Dp,
    cellHeight: Dp,
    allowOverlap: Boolean,
    editingKey: String?,
    onEditingKeyChange: (String?) -> Unit,
    onCommit: (List<WidgetLayout>) -> Unit,
    modifier: Modifier = Modifier,
    onBoundsChanged: ((String, Rect) -> Unit)? = null,
    toolbar: @Composable (key: String, edit: GridEditContext) -> Unit,
    content: @Composable (key: String, size: GridItemSize) -> Unit
) {
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current
    val cellWidthPx = with(density) { cellWidth.toPx() }
    val cellHeightPx = with(density) { cellHeight.toPx() }

    var gestureKey by remember { mutableStateOf<String?>(null) }
    var gestureMode by remember { mutableStateOf(EditGesture.NONE) }
    var resizeEdges by remember { mutableStateOf(ResizeEdges()) }
    var gestureDx by remember { mutableFloatStateOf(0f) }
    var gestureDy by remember { mutableFloatStateOf(0f) }
    val releasePositions = remember { HashMap<String, Offset>() }
    var settleTick by remember { mutableIntStateOf(0) }

    // A widget can't be edited once it is gone (removed or moved to the other screen).
    LaunchedEffect(editingKey, entries) {
        if (editingKey != null && entries.none { it.key == editingKey }) onEditingKeyChange(null)
    }

    val liveLayouts = remember(entries, layouts, columns, rows) {
        entries.map { e ->
            WidgetSizing.clampLayout(layouts[e.key] ?: WidgetLayout(e.key), e.limits, columns, rows)
        }
    }
    val layoutByKey = remember(liveLayouts) { liveLayouts.associateBy { it.key } }
    val stack = remember(liveLayouts) { WidgetLayers.ordered(liveLayouts) }
    val stackIndex = remember(stack) { stack.withIndex().associate { (i, l) -> l.key to i } }

    val currentLayouts by rememberUpdatedState(layoutByKey)
    val currentStack by rememberUpdatedState(stack)
    val currentEntries by rememberUpdatedState(entries)
    val currentOverlap by rememberUpdatedState(allowOverlap)
    val currentCell by rememberUpdatedState(cellWidthPx to cellHeightPx)
    val currentCommit by rememberUpdatedState(onCommit)
    val currentEditChange by rememberUpdatedState(onEditingKeyChange)
    val currentEditingKey by rememberUpdatedState(editingKey)
    val currentColumns by rememberUpdatedState(columns)
    val currentRows by rememberUpdatedState(rows)

    fun layoutOf(key: String) = currentLayouts[key] ?: WidgetLayout(key)
    fun limitsOf(key: String) = currentEntries.firstOrNull { it.key == key }?.limits ?: WidgetSpanLimits.unconstrained(currentColumns, currentRows)
    fun othersOf(key: String) = currentLayouts.values.filter { it.key != key }

    fun proposal(): Proposal? {
        val key = gestureKey ?: return null
        val (cw, ch) = currentCell
        if (cw <= 0f || ch <= 0f) return null
        val start = layoutOf(key)
        val others = othersOf(key)
        return when (gestureMode) {
            EditGesture.MOVE -> {
                val raw = start.copy(
                    gridX = ((start.gridX * cw + gestureDx) / cw).roundToInt().coerceIn(0, (currentColumns - start.spanX).coerceAtLeast(0)),
                    gridY = ((start.gridY * ch + gestureDy) / ch).roundToInt().coerceIn(0, (currentRows - start.spanY).coerceAtLeast(0))
                )
                if (currentOverlap) Proposal(raw, false)
                else WidgetPlacement.nearestFree(raw, others, currentColumns, currentRows)?.let { Proposal(it, false) } ?: Proposal(raw, true)
            }
            EditGesture.RESIZE -> {
                val dx = (gestureDx / cw).roundToInt()
                val dy = (gestureDy / ch).roundToInt()
                val limits = limitsOf(key)
                val next = if (currentOverlap) WidgetSizing.resize(start, resizeEdges, dx, dy, limits, currentColumns, currentRows)
                else WidgetPlacement.resizeAvoiding(start, resizeEdges, dx, dy, limits, others, currentColumns, currentRows)
                Proposal(next, false)
            }
            EditGesture.NONE -> null
        }
    }

    fun startGesture(key: String, mode: EditGesture, edges: ResizeEdges = ResizeEdges()) {
        gestureKey = key
        gestureMode = mode
        resizeEdges = edges
        gestureDx = 0f
        gestureDy = 0f
    }

    fun commitGesture() {
        val key = gestureKey
        val p = proposal()
        if (key != null && gestureMode == EditGesture.MOVE) {
            val start = layoutOf(key)
            val (cw, ch) = currentCell
            releasePositions[key] = Offset(start.gridX * cw + gestureDx, start.gridY * ch + gestureDy)
        }
        if (key != null && p != null) {
            val start = layoutOf(key)
            if (p.blocked) {
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            } else if (p.layout != start) {
                var next = p.layout
                // Dropped onto other widgets: bring it to the front so it doesn't vanish behind them.
                if (currentOverlap && gestureMode == EditGesture.MOVE &&
                    WidgetLayers.isCovered(key, currentStack.map { if (it.key == key) next else it })
                ) {
                    next = next.copy(z = WidgetLayers.topZ(othersOf(key)))
                }
                currentCommit(listOf(next))
            }
        }
        gestureKey = null
        gestureMode = EditGesture.NONE
        gestureDx = 0f
        gestureDy = 0f
        settleTick++
    }

    val active = proposal()
    LaunchedEffect(active?.layout) {
        if (active != null) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
    }

    Box(modifier.width(cellWidth * columns).height(cellHeight * rows)) {
        // Cell corners as faint dots while editing, so it's clear where things will snap.
        if (editingKey != null) {
            val dotColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.28f)
            Canvas(Modifier.fillMaxSize()) {
                val r = 1.6.dp.toPx()
                for (c in 0..columns) for (rr in 0..rows) {
                    drawCircle(dotColor, r, Offset(c * cellWidthPx, rr * cellHeightPx))
                }
            }
            // Taps outside the selected widget: pick another widget, or leave edit mode.
            // Drags start moving whichever widget is under the finger.
            Box(
                Modifier
                    .fillMaxSize()
                    .zIndex(Z_TAP_CATCHER)
                    .pointerInput(columns, rows) {
                        awaitEachGesture {
                            val down = awaitFirstDown()
                            val (cw, ch) = currentCell
                            val hit = currentStack.lastOrNull { l ->
                                down.position.x >= l.gridX * cw && down.position.x < (l.gridX + l.spanX) * cw &&
                                    down.position.y >= l.gridY * ch && down.position.y < (l.gridY + l.spanY) * ch
                            }?.key
                            var dragging = false
                            while (true) {
                                val event = awaitPointerEvent()
                                val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                if (!change.pressed) break
                                if (!dragging && hit != null &&
                                    (change.position - down.position).getDistance() > viewConfiguration.touchSlop
                                ) {
                                    dragging = true
                                    currentEditChange(hit)
                                    startGesture(hit, EditGesture.MOVE)
                                    gestureDx = change.position.x - down.position.x
                                    gestureDy = change.position.y - down.position.y
                                } else if (dragging) {
                                    gestureDx += change.position.x - change.previousPosition.x
                                    gestureDy += change.position.y - change.previousPosition.y
                                }
                                change.consume()
                            }
                            if (dragging) commitGesture()
                            else currentEditChange(hit)
                        }
                    }
            )
        }

        entries.forEach { entry ->
            key(entry.key) {
                val itemKey = entry.key
                val stored = layoutByKey[itemKey] ?: WidgetLayout(itemKey)
                val isResizing = gestureKey == itemKey && gestureMode == EditGesture.RESIZE
                val isMoving = gestureKey == itemKey && gestureMode == EditGesture.MOVE
                // While resizing, the widget follows the snapped size so its content reflows live.
                val layout = if (isResizing && active != null) active.layout else stored
                val sizeSpring = spring<Dp>(dampingRatio = 0.8f, stiffness = 500f)
                val itemWidth by animateDpAsState(cellWidth * layout.spanX, sizeSpring, label = "gridW")
                val itemHeight by animateDpAsState(cellHeight * layout.spanY, sizeSpring, label = "gridH")
                val targetPos = Offset(layout.gridX * cellWidthPx, layout.gridY * cellHeightPx)
                val animPos = remember { Animatable(targetPos, Offset.VectorConverter) }
                LaunchedEffect(targetPos, settleTick) {
                    releasePositions.remove(itemKey)?.let { animPos.snapTo(it) }
                    animPos.animateTo(targetPos, spring(dampingRatio = 0.78f, stiffness = 450f))
                }
                val positionModifier = Modifier
                    .offset {
                        val moving = gestureKey == itemKey && gestureMode == EditGesture.MOVE
                        IntOffset(
                            (animPos.value.x + if (moving) gestureDx else 0f).roundToInt(),
                            (animPos.value.y + if (moving) gestureDy else 0f).roundToInt()
                        )
                    }
                    .width(itemWidth)
                    .height(itemHeight)

                Box(
                    positionModifier
                        .zIndex(if (isMoving) Z_MOVING else (stackIndex[itemKey] ?: 0).toFloat())
                        .graphicsLayer {
                            if (isMoving) {
                                scaleX = 1.04f
                                scaleY = 1.04f
                                alpha = 0.92f
                            }
                        }
                        .then(
                            if (onBoundsChanged != null) Modifier.onGloballyPositioned { onBoundsChanged(itemKey, it.boundsInRoot()) }
                            else Modifier
                        )
                        .widgetLongPress(
                            isEnabled = { currentEditingKey == null },
                            onLongPress = {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                currentEditChange(itemKey)
                                startGesture(itemKey, EditGesture.MOVE)
                            },
                            onDrag = { d ->
                                gestureDx += d.x
                                gestureDy += d.y
                            },
                            onDragEnd = { commitGesture() }
                        )
                ) {
                    content(
                        itemKey,
                        GridItemSize(
                            itemWidth.value, itemHeight.value,
                            (cellWidth * layout.spanX).value, (cellHeight * layout.spanY).value
                        )
                    )
                }

                // Handles sit above every widget so a widget lower in the stack can still be resized.
                if (editingKey == itemKey) {
                    WidgetEditOverlay(
                        modifier = positionModifier.zIndex(Z_OVERLAY),
                        limits = entry.limits,
                        blocked = gestureKey == itemKey && active?.blocked == true,
                        onGestureStart = { mode, edges -> startGesture(itemKey, mode, edges) },
                        onGestureDelta = { d ->
                            gestureDx += d.x
                            gestureDy += d.y
                        },
                        onGestureEnd = { commitGesture() }
                    )
                }
            }
        }

        // Where the widget will land.
        if (active != null) {
            val color = if (active.blocked) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
            val l = active.layout
            Box(
                Modifier
                    .offset { IntOffset((l.gridX * cellWidthPx).roundToInt(), (l.gridY * cellHeightPx).roundToInt()) }
                    .width(cellWidth * l.spanX)
                    .height(cellHeight * l.spanY)
                    .zIndex(Z_PREVIEW)
                    .padding(2.dp)
                    .background(color.copy(alpha = 0.14f), RoundedCornerShape(22.dp))
                    .border(1.5.dp, color, RoundedCornerShape(22.dp)),
                contentAlignment = Alignment.Center
            ) {
                Surface(shape = RoundedCornerShape(10.dp), color = MaterialTheme.colorScheme.surfaceContainerHighest) {
                    Text(
                        text = if (active.blocked) "No room" else "${l.spanX} × ${l.spanY}",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Medium,
                        color = color,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }
        }

        // Toolbar above the selected widget, or below it when there's no room above. Measured, so
        // the layer panel grows away from the widget instead of covering it.
        val editLayout = editingKey?.let { layoutByKey[it] }
        if (editLayout != null && gestureMode == EditGesture.NONE) {
            val topPx = editLayout.gridY * cellHeightPx
            val bottomPx = (editLayout.gridY + editLayout.spanY) * cellHeightPx
            val pagePx = rows * cellHeightPx
            val entry = entries.first { it.key == editLayout.key }
            Layout(
                modifier = Modifier.fillMaxSize().zIndex(Z_TOOLBAR),
                content = {
                    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
                toolbar(
                    editLayout.key,
                    GridEditContext(
                        layout = editLayout,
                        limits = entry.limits,
                        layerPosition = (stackIndex[editLayout.key] ?: 0) + 1,
                        layerCount = stack.size,
                        moveLayer = { move ->
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            currentCommit(WidgetLayers.move(editLayout.key, currentStack, move))
                        }
                    )
                )
                    }
                }
            ) { measurables, constraints ->
                val placeable = measurables.first().measure(constraints.copy(minHeight = 0, maxHeight = Constraints.Infinity))
                val h = placeable.height
                val y = when {
                    topPx >= h -> topPx - h
                    bottomPx + h <= pagePx -> bottomPx
                    else -> (pagePx - h).coerceAtLeast(0f).coerceAtMost(topPx)
                }
                // Full canvas size so the toolbar stays inside our bounds and receives touches.
                layout(constraints.maxWidth, pagePx.roundToInt()) { placeable.place(0, y.roundToInt()) }
            }
        }
    }
}

/**
 * Long-press detection that works on top of hosted widget views. Watches touches in the
 * Initial pass (before the widget sees them) without consuming, so taps and scrolls still
 * reach the widget. Once the press is held, it takes over the gesture so the user can drag
 * the widget straight away. Fires a little before the system long-press so the page's own
 * long-press menu doesn't open as well.
 */
internal fun Modifier.widgetLongPress(
    isEnabled: () -> Boolean,
    onLongPress: () -> Unit,
    onDrag: (Offset) -> Unit,
    onDragEnd: () -> Unit
): Modifier = pointerInput(Unit) {
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
        if (!isEnabled()) return@awaitEachGesture
        val timeout = (viewConfiguration.longPressTimeoutMillis * 0.85f).toLong()
        val endedEarly = withTimeoutOrNull(timeout) {
            while (true) {
                val event = awaitPointerEvent(PointerEventPass.Initial)
                val change = event.changes.firstOrNull { it.id == down.id }
                if (change == null || !change.pressed || event.changes.size > 1 ||
                    (change.position - down.position).getDistance() > viewConfiguration.touchSlop
                ) break
            }
            true
        }
        if (endedEarly == true) return@awaitEachGesture

        onLongPress()
        while (true) {
            val event = awaitPointerEvent(PointerEventPass.Initial)
            val change = event.changes.firstOrNull { it.id == down.id } ?: break
            // Consuming makes the hosted widget view receive a cancel instead of a click.
            event.changes.forEach { it.consume() }
            if (!change.pressed) break
            onDrag(change.position - change.previousPosition)
        }
        onDragEnd()
    }
}

@Composable
private fun WidgetEditOverlay(
    modifier: Modifier,
    limits: WidgetSpanLimits,
    blocked: Boolean,
    onGestureStart: (EditGesture, ResizeEdges) -> Unit,
    onGestureDelta: (Offset) -> Unit,
    onGestureEnd: () -> Unit
) {
    val accent = if (blocked) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
    val shape = RoundedCornerShape(24.dp)
    Box(
        modifier
            .border(2.dp, accent, shape)
            .background(accent.copy(alpha = 0.06f), shape)
            // Dragging the body moves the widget; also keeps touches off it while editing.
            .pointerInput(Unit) {
                detectDragGestures(
                    onDragStart = { onGestureStart(EditGesture.MOVE, ResizeEdges()) },
                    onDragEnd = onGestureEnd,
                    onDragCancel = onGestureEnd,
                    onDrag = { change, amount ->
                        change.consume()
                        onGestureDelta(amount)
                    }
                )
            }
    ) {
        val x = limits.canResizeX
        val y = limits.canResizeY
        if (x) {
            ResizeHandle(Alignment.CenterStart, ResizeEdges(left = true), vertical = true, accent, onGestureStart, onGestureDelta, onGestureEnd)
            ResizeHandle(Alignment.CenterEnd, ResizeEdges(right = true), vertical = true, accent, onGestureStart, onGestureDelta, onGestureEnd)
        }
        if (y) {
            ResizeHandle(Alignment.TopCenter, ResizeEdges(top = true), vertical = false, accent, onGestureStart, onGestureDelta, onGestureEnd)
            ResizeHandle(Alignment.BottomCenter, ResizeEdges(bottom = true), vertical = false, accent, onGestureStart, onGestureDelta, onGestureEnd)
        }
        if (x && y) {
            ResizeHandle(Alignment.TopStart, ResizeEdges(left = true, top = true), null, accent, onGestureStart, onGestureDelta, onGestureEnd)
            ResizeHandle(Alignment.TopEnd, ResizeEdges(right = true, top = true), null, accent, onGestureStart, onGestureDelta, onGestureEnd)
            ResizeHandle(Alignment.BottomStart, ResizeEdges(left = true, bottom = true), null, accent, onGestureStart, onGestureDelta, onGestureEnd)
            ResizeHandle(Alignment.BottomEnd, ResizeEdges(right = true, bottom = true), null, accent, onGestureStart, onGestureDelta, onGestureEnd)
        }
    }
}

/** A 44dp touch target with a small visible knob: a pill on edges, a dot on corners. */
@Composable
private fun BoxScope.ResizeHandle(
    alignment: Alignment,
    edges: ResizeEdges,
    vertical: Boolean?,
    accent: Color,
    onGestureStart: (EditGesture, ResizeEdges) -> Unit,
    onGestureDelta: (Offset) -> Unit,
    onGestureEnd: () -> Unit
) {
    Box(
        Modifier
            .align(alignment)
            .size(44.dp)
            .pointerInput(edges) {
                detectDragGestures(
                    onDragStart = { onGestureStart(EditGesture.RESIZE, edges) },
                    onDragEnd = onGestureEnd,
                    onDragCancel = onGestureEnd,
                    onDrag = { change, amount ->
                        change.consume()
                        onGestureDelta(amount)
                    }
                )
            },
        contentAlignment = alignment
    ) {
        val knob = when (vertical) {
            true -> Modifier.width(6.dp).height(26.dp)
            false -> Modifier.width(26.dp).height(6.dp)
            null -> Modifier.size(14.dp)
        }
        Box(
            Modifier
                .padding(4.dp)
                .then(knob)
                .background(MaterialTheme.colorScheme.surface, CircleShape)
                .border(2.dp, accent, CircleShape)
        )
    }
}

/** One icon button in the edit toolbar. */
class ToolbarAction(val icon: ImageVector, val label: String, val danger: Boolean = false, val onClick: () -> Unit)

/** Layer controls for the toolbar, shown when the grid lets widgets overlap (or can). */
class LayerControls(val allowOverlap: Boolean, val onAllowOverlapChange: (Boolean) -> Unit)

/**
 * Flat toolbar for the widget being edited: size readout, actions, Done, and (on the widget
 * page) a Layers panel with stacking order and the overlap switch.
 */
@Composable
fun WidgetEditToolbar(
    edit: GridEditContext,
    actions: List<ToolbarAction>,
    onDone: () -> Unit,
    layers: LayerControls? = null
) {
    var layersOpen by remember { mutableStateOf(false) }
    val scheme = MaterialTheme.colorScheme
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = scheme.surfaceContainerHighest,
        border = BorderStroke(1.dp, scheme.outlineVariant.copy(alpha = 0.6f)),
        modifier = Modifier.padding(vertical = 4.dp).widthIn(max = 420.dp)
    ) {
        Column {
            Row(
                Modifier.padding(start = 14.dp, end = 6.dp, top = 4.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        "${edit.layout.spanX} × ${edit.layout.spanY}",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Medium,
                        color = scheme.primary
                    )
                    Text(
                        text = when {
                            edit.limits.isFixedSize -> "Fixed size"
                            !edit.limits.canResizeX -> "Height only"
                            !edit.limits.canResizeY -> "Width only"
                            else -> "Drag to move"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = scheme.onSurfaceVariant
                    )
                }
                Spacer(Modifier.width(6.dp))
                if (layers != null) {
                    val tint = if (layersOpen) scheme.primary else scheme.onSurfaceVariant
                    IconButton(onClick = { layersOpen = !layersOpen }) {
                        Icon(Icons.Outlined.Layers, contentDescription = "Layers", tint = tint)
                    }
                }
                actions.forEach { a ->
                    IconButton(onClick = a.onClick) {
                        Icon(a.icon, contentDescription = a.label, tint = if (a.danger) scheme.error else scheme.onSurfaceVariant)
                    }
                }
                FilledIconButton(onClick = onDone, modifier = Modifier.size(40.dp)) {
                    Icon(Icons.Outlined.Check, contentDescription = "Done editing")
                }
            }
            if (layers != null) {
                AnimatedVisibility(
                    visible = layersOpen,
                    enter = fadeIn() + expandVertically(),
                    exit = fadeOut() + shrinkVertically()
                ) {
                    LayerPanel(edit, layers)
                }
            }
        }
    }
}

@Composable
private fun LayerPanel(edit: GridEditContext, layers: LayerControls) {
    val scheme = MaterialTheme.colorScheme
    Column(Modifier.padding(start = 14.dp, end = 10.dp, bottom = 10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Box(Modifier.fillMaxWidth().height(1.dp).background(scheme.outlineVariant.copy(alpha = 0.5f)))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Allow overlap", style = MaterialTheme.typography.bodyMedium, color = scheme.onSurface)
                Text(
                    if (layers.allowOverlap) "Widgets can sit on top of each other" else "Widgets keep their own space",
                    style = MaterialTheme.typography.labelSmall,
                    color = scheme.onSurfaceVariant
                )
            }
            Switch(checked = layers.allowOverlap, onCheckedChange = layers.onAllowOverlapChange)
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                "Layer ${edit.layerPosition} of ${edit.layerCount}",
                style = MaterialTheme.typography.labelMedium,
                color = scheme.onSurfaceVariant,
                modifier = Modifier.weight(1f)
            )
            val atBottom = edit.layerPosition <= 1
            val atTop = edit.layerPosition >= edit.layerCount
            LayerButton(Icons.Outlined.FlipToBack, "Send to back", !atBottom) { edit.moveLayer(WidgetLayers.Move.TO_BACK) }
            LayerButton(Icons.Outlined.KeyboardArrowDown, "Send backward", !atBottom) { edit.moveLayer(WidgetLayers.Move.BACKWARD) }
            LayerButton(Icons.Outlined.KeyboardArrowUp, "Bring forward", !atTop) { edit.moveLayer(WidgetLayers.Move.FORWARD) }
            LayerButton(Icons.Outlined.FlipToFront, "Bring to front", !atTop) { edit.moveLayer(WidgetLayers.Move.TO_FRONT) }
        }
    }
}

@Composable
private fun LayerButton(icon: ImageVector, label: String, enabled: Boolean, onClick: () -> Unit) {
    FilledTonalIconButton(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier.padding(start = 4.dp).size(38.dp),
        colors = IconButtonDefaults.filledTonalIconButtonColors()
    ) {
        Icon(icon, contentDescription = label, modifier = Modifier.size(20.dp))
    }
}
