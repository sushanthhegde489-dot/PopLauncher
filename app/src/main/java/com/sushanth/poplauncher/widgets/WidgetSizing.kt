package com.sushanth.poplauncher.widgets

import kotlin.math.ceil
import kotlin.math.floor

/**
 * Size rules a widget provider declares, already converted to dp.
 * Plain values (no Android types) so the span math is unit-testable.
 */
data class WidgetSizeSpec(
    val minWidthDp: Float,
    val minHeightDp: Float,
    val minResizeWidthDp: Float = 0f,
    val minResizeHeightDp: Float = 0f,
    val maxResizeWidthDp: Float = 0f,
    val maxResizeHeightDp: Float = 0f,
    /** Android 12+ targetCellWidth/Height in standard launcher cells, 0 when absent. */
    val targetCellWidth: Int = 0,
    val targetCellHeight: Int = 0,
    val resizableHorizontally: Boolean = true,
    val resizableVertically: Boolean = true
)

/** Allowed spans on our fine grid for one widget. min == max on an axis means that axis is fixed. */
data class WidgetSpanLimits(
    val minSpanX: Int,
    val maxSpanX: Int,
    val minSpanY: Int,
    val maxSpanY: Int,
    val defaultSpanX: Int,
    val defaultSpanY: Int
) {
    val canResizeX: Boolean get() = maxSpanX > minSpanX
    val canResizeY: Boolean get() = maxSpanY > minSpanY
    val isFixedSize: Boolean get() = !canResizeX && !canResizeY

    fun clampSpanX(spanX: Int) = spanX.coerceIn(minSpanX, maxSpanX)
    fun clampSpanY(spanY: Int) = spanY.coerceIn(minSpanY, maxSpanY)

    companion object {
        /** No constraints: anything from 1 cell to the full grid. Used for custom JSON widgets. */
        fun unconstrained(
            columns: Int = WidgetManager.GRID_COLUMNS,
            rows: Int = WidgetManager.GRID_ROWS
        ) = WidgetSpanLimits(1, columns, 1, rows, WidgetManager.DEFAULT_SPAN_X, WidgetManager.DEFAULT_SPAN_Y)
    }
}

/** Which sides of a widget a resize drag moves. */
data class ResizeEdges(
    val left: Boolean = false,
    val top: Boolean = false,
    val right: Boolean = false,
    val bottom: Boolean = false
)

object WidgetSizing {
    /** Our grid uses 2x2 fine cells per standard launcher cell. */
    private const val FINE_CELLS_PER_STANDARD_CELL = 2

    /** Widgets declare sizes slightly under whole cells (e.g. 4n*... -16dp), so allow a little slack. */
    private const val SLACK_DP = 8f

    private fun cellsFor(sizeDp: Float, cellDp: Float): Int =
        if (sizeDp <= 0f || cellDp <= 0f) 1 else ceil((sizeDp - SLACK_DP).coerceAtLeast(1f) / cellDp).toInt()

    private fun cellsWithin(sizeDp: Float, cellDp: Float): Int =
        if (cellDp <= 0f) 1 else floor((sizeDp + SLACK_DP) / cellDp).toInt()

    fun limitsFor(
        spec: WidgetSizeSpec,
        cellWidthDp: Float,
        cellHeightDp: Float,
        columns: Int = WidgetManager.GRID_COLUMNS,
        rows: Int = WidgetManager.GRID_ROWS
    ): WidgetSpanLimits {
        // minResize larger than min is ignored by Android, mirror that.
        val minResizeW = spec.minResizeWidthDp.takeIf { it > 0f && it <= spec.minWidthDp } ?: spec.minWidthDp
        val minResizeH = spec.minResizeHeightDp.takeIf { it > 0f && it <= spec.minHeightDp } ?: spec.minHeightDp

        val naturalX = if (spec.targetCellWidth > 0) spec.targetCellWidth * FINE_CELLS_PER_STANDARD_CELL
        else cellsFor(spec.minWidthDp, cellWidthDp)
        val naturalY = if (spec.targetCellHeight > 0) spec.targetCellHeight * FINE_CELLS_PER_STANDARD_CELL
        else cellsFor(spec.minHeightDp, cellHeightDp)

        val (minX, maxX, defX) = axis(
            resizable = spec.resizableHorizontally,
            natural = naturalX,
            minSpan = cellsFor(minResizeW, cellWidthDp),
            maxDp = spec.maxResizeWidthDp,
            cellDp = cellWidthDp,
            gridSize = columns
        )
        val (minY, maxY, defY) = axis(
            resizable = spec.resizableVertically,
            natural = naturalY,
            minSpan = cellsFor(minResizeH, cellHeightDp),
            maxDp = spec.maxResizeHeightDp,
            cellDp = cellHeightDp,
            gridSize = rows
        )
        return WidgetSpanLimits(minX, maxX, minY, maxY, defX, defY)
    }

    private fun axis(
        resizable: Boolean,
        natural: Int,
        minSpan: Int,
        maxDp: Float,
        cellDp: Float,
        gridSize: Int
    ): Triple<Int, Int, Int> {
        val safeNatural = natural.coerceIn(1, gridSize)
        if (!resizable) return Triple(safeNatural, safeNatural, safeNatural)
        val min = minSpan.coerceIn(1, safeNatural)
        val max = if (maxDp > 0f) cellsWithin(maxDp, cellDp).coerceIn(maxOf(min, 1), gridSize) else gridSize
        val default = safeNatural.coerceIn(min, max)
        return Triple(min, max, default)
    }

    /** Brings a stored layout within limits and the grid, keeping its position where possible. */
    fun clampLayout(
        layout: WidgetLayout,
        limits: WidgetSpanLimits,
        columns: Int = WidgetManager.GRID_COLUMNS,
        rows: Int = WidgetManager.GRID_ROWS
    ): WidgetLayout {
        val sx = limits.clampSpanX(layout.spanX).coerceIn(1, columns)
        val sy = limits.clampSpanY(layout.spanY).coerceIn(1, rows)
        return layout.copy(
            spanX = sx,
            spanY = sy,
            gridX = layout.gridX.coerceIn(0, (columns - sx).coerceAtLeast(0)),
            gridY = layout.gridY.coerceIn(0, (rows - sy).coerceAtLeast(0))
        )
    }

    /** True if the rectangle overlaps any other widget's layout. */
    fun overlapsOthers(
        key: String,
        gridX: Int,
        gridY: Int,
        spanX: Int,
        spanY: Int,
        layouts: Collection<WidgetLayout>
    ): Boolean = layouts.any { other ->
        other.key != key &&
            gridX < other.gridX + other.spanX && other.gridX < gridX + spanX &&
            gridY < other.gridY + other.spanY && other.gridY < gridY + spanY
    }

    /**
     * Applies a resize drag of whole cells to [start]. The opposite edge stays put, spans
     * respect [limits], and the widget never leaves the grid.
     */
    fun resize(
        start: WidgetLayout,
        edges: ResizeEdges,
        deltaCellsX: Int,
        deltaCellsY: Int,
        limits: WidgetSpanLimits,
        columns: Int = WidgetManager.GRID_COLUMNS,
        rows: Int = WidgetManager.GRID_ROWS
    ): WidgetLayout {
        var gx = start.gridX
        var sx = start.spanX
        var gy = start.gridY
        var sy = start.spanY
        if (limits.canResizeX) {
            if (edges.right) {
                sx = limits.clampSpanX(start.spanX + deltaCellsX).coerceAtMost(columns - start.gridX)
            } else if (edges.left) {
                val rightEdge = start.gridX + start.spanX
                sx = limits.clampSpanX(start.spanX - deltaCellsX).coerceAtMost(rightEdge)
                gx = rightEdge - sx
            }
        }
        if (limits.canResizeY) {
            if (edges.bottom) {
                sy = limits.clampSpanY(start.spanY + deltaCellsY).coerceAtMost(rows - start.gridY)
            } else if (edges.top) {
                val bottomEdge = start.gridY + start.spanY
                sy = limits.clampSpanY(start.spanY - deltaCellsY).coerceAtMost(bottomEdge)
                gy = bottomEdge - sy
            }
        }
        return start.copy(gridX = gx, gridY = gy, spanX = sx, spanY = sy)
    }
}

/** Placement helpers for a free-form grid of any size (home screen or widget page). */
object WidgetPlacement {
    private fun overlaps(a: WidgetLayout, b: WidgetLayout): Boolean =
        a.gridX < b.gridX + b.spanX && b.gridX < a.gridX + a.spanX &&
            a.gridY < b.gridY + b.spanY && b.gridY < a.gridY + a.spanY

    /** True if [layout] overlaps any of [others] (its own key is ignored). */
    fun collides(layout: WidgetLayout, others: Collection<WidgetLayout>): Boolean =
        others.any { it.key != layout.key && overlaps(layout, it) }

    /** First free top-left position (row by row) for a widget of this size, or null when it doesn't fit. */
    fun findFreeSlot(
        spanX: Int,
        spanY: Int,
        layouts: Collection<WidgetLayout>,
        columns: Int,
        rows: Int,
        excludeKey: String? = null
    ): Pair<Int, Int>? {
        if (spanX > columns || spanY > rows) return null
        val others = layouts.filter { it.key != excludeKey }
        for (y in 0..rows - spanY) for (x in 0..columns - spanX) {
            if (!collides(WidgetLayout("\u0000probe", x, y, spanX, spanY), others)) return x to y
        }
        return null
    }

    /**
     * The free position closest to where [layout] was dropped, keeping its size.
     * Returns [layout] itself when that spot is free, or null when the grid has no room.
     */
    fun nearestFree(layout: WidgetLayout, others: Collection<WidgetLayout>, columns: Int, rows: Int): WidgetLayout? {
        if (layout.spanX > columns || layout.spanY > rows) return null
        if (!collides(layout, others)) return layout
        var best: WidgetLayout? = null
        var bestDist = Int.MAX_VALUE
        for (y in 0..rows - layout.spanY) for (x in 0..columns - layout.spanX) {
            val dx = x - layout.gridX
            val dy = y - layout.gridY
            val dist = dx * dx + dy * dy
            if (dist >= bestDist) continue
            val candidate = layout.copy(gridX = x, gridY = y)
            if (!collides(candidate, others)) {
                best = candidate
                bestDist = dist
            }
        }
        return best
    }

    /**
     * Resizes like [WidgetSizing.resize], but when the full drag would run into another widget
     * it stops at the largest size that still fits, so the handle feels like it hits a wall.
     */
    fun resizeAvoiding(
        start: WidgetLayout,
        edges: ResizeEdges,
        deltaCellsX: Int,
        deltaCellsY: Int,
        limits: WidgetSpanLimits,
        others: Collection<WidgetLayout>,
        columns: Int,
        rows: Int
    ): WidgetLayout {
        val full = WidgetSizing.resize(start, edges, deltaCellsX, deltaCellsY, limits, columns, rows)
        if (!collides(full, others)) return full
        var best = start
        var bestArea = -1
        val stepX = if (deltaCellsX >= 0) 1 else -1
        val stepY = if (deltaCellsY >= 0) 1 else -1
        var dx = 0
        while (true) {
            var dy = 0
            while (true) {
                val candidate = WidgetSizing.resize(start, edges, dx, dy, limits, columns, rows)
                if (!collides(candidate, others)) {
                    val area = candidate.spanX * candidate.spanY
                    if (area > bestArea) {
                        best = candidate
                        bestArea = area
                    }
                }
                if (dy == deltaCellsY) break
                dy += stepY
            }
            if (dx == deltaCellsX) break
            dx += stepX
        }
        return best
    }
}

/** Stacking order for widgets that are allowed to overlap. Higher [WidgetLayout.z] draws on top. */
object WidgetLayers {
    enum class Move { TO_FRONT, FORWARD, BACKWARD, TO_BACK }

    /** Back-to-front order; ties keep the order of [layouts]. */
    fun ordered(layouts: List<WidgetLayout>): List<WidgetLayout> = layouts.sortedBy { it.z }

    /** Position of [key] in the stack, 0 = bottom. */
    fun indexOf(key: String, layouts: List<WidgetLayout>): Int = ordered(layouts).indexOfFirst { it.key == key }

    /** Next z for a widget that should land on top of everything. */
    fun topZ(layouts: Collection<WidgetLayout>): Int = (layouts.maxOfOrNull { it.z } ?: -1) + 1

    /**
     * Moves [key] in the stack and renumbers z as 0..n-1. Forward/backward step past the next
     * widget that actually overlaps this one, so a click always changes what you see.
     * Returns only the layouts whose z changed.
     */
    fun move(key: String, layouts: List<WidgetLayout>, move: Move): List<WidgetLayout> {
        val stack = ordered(layouts).toMutableList()
        val from = stack.indexOfFirst { it.key == key }
        if (from < 0) return emptyList()
        val target = stack[from]
        fun overlapsTarget(o: WidgetLayout) = o.key != key && WidgetPlacement.collides(target, listOf(o))
        val to = when (move) {
            Move.TO_FRONT -> stack.lastIndex
            Move.TO_BACK -> 0
            Move.FORWARD -> ((from + 1..stack.lastIndex).firstOrNull { overlapsTarget(stack[it]) }
                ?: (from + 1).coerceAtMost(stack.lastIndex))
            Move.BACKWARD -> ((from - 1 downTo 0).firstOrNull { overlapsTarget(stack[it]) }
                ?: (from - 1).coerceAtLeast(0))
        }
        stack.removeAt(from)
        stack.add(to, target)
        return stack.mapIndexedNotNull { i, l -> if (l.z != i) l.copy(z = i) else null }
    }

    /** True if some other widget overlaps [key] and sits above it. */
    fun isCovered(key: String, layouts: List<WidgetLayout>): Boolean {
        val stack = ordered(layouts)
        val i = stack.indexOfFirst { it.key == key }
        if (i < 0) return false
        return stack.drop(i + 1).any { WidgetPlacement.collides(stack[i], listOf(it)) }
    }
}
