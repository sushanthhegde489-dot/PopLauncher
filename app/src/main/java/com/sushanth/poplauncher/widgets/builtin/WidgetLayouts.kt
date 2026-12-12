package com.sushanth.poplauncher.widgets.builtin

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.Placeable
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * One block of a [WidgetStack]. Lower [priority] numbers are kept first when space runs out.
 * A [fill] item (at most one) takes whatever height is left, but never less than [minHeight].
 */
class StackItem(
    val priority: Int,
    val fill: Boolean = false,
    val minHeight: Dp = 0.dp,
    val content: @Composable () -> Unit
)

/**
 * Stacks blocks top to bottom and shows only those that fit, most important first, so a bigger
 * widget automatically reveals more. Items keep their listed order on screen.
 */
@Composable
fun WidgetStack(items: List<StackItem>, modifier: Modifier = Modifier, gap: Dp = 8.dp) {
    Layout(
        contents = items.map { item -> @Composable { Box { item.content() } } },
        modifier = modifier
    ) { measurables, constraints ->
        val width = constraints.maxWidth
        val height = if (constraints.hasBoundedHeight) constraints.maxHeight else Int.MAX_VALUE / 2
        val gapPx = gap.roundToPx()
        val fillIndex = items.indexOfFirst { it.fill }
        val placeables = arrayOfNulls<Placeable>(items.size)
        var used = if (fillIndex >= 0) items[fillIndex].minHeight.roundToPx() else 0
        var shown = if (fillIndex >= 0) 1 else 0
        val loose = Constraints(minWidth = width, maxWidth = width, minHeight = 0, maxHeight = height)
        // Strictly by priority: once something doesn't fit, nothing less important is shown either.
        var full = false
        items.indices.filter { it != fillIndex }.sortedBy { items[it].priority }.forEach { i ->
            if (full) return@forEach
            val p = measurables[i].firstOrNull()?.measure(loose) ?: return@forEach
            if (p.height == 0) return@forEach
            val extra = p.height + if (shown > 0) gapPx else 0
            if (used + extra <= height) {
                placeables[i] = p
                used += extra
                shown++
            } else {
                full = true
            }
        }
        if (fillIndex >= 0) {
            val minFill = items[fillIndex].minHeight.roundToPx()
            val fillHeight = (height - (used - minFill)).coerceIn(0, height)
            placeables[fillIndex] = measurables[fillIndex].firstOrNull()?.measure(Constraints.fixed(width, fillHeight))
        }
        val totalHeight = if (constraints.hasBoundedHeight) height else used
        layout(width, totalHeight) {
            var y = 0
            placeables.forEach { p ->
                if (p != null) {
                    p.place(0, y)
                    y += p.height + gapPx
                }
            }
        }
    }
}

/** A small labelled number, for stat grids. */
data class WidgetStat(val label: String, val value: String)

/**
 * Stats laid out in equal columns (as many as the width allows, up to [maxColumns]) and
 * at most [maxRows] rows; anything beyond that is left out.
 */
@Composable
fun WidgetStatGrid(stats: List<WidgetStat>, modifier: Modifier = Modifier, maxColumns: Int = 4, maxRows: Int = 1) {
    if (stats.isEmpty()) return
    val p = LocalWidgetPalette.current
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val columns = (maxWidth / 72.dp).toInt().coerceIn(1, maxColumns.coerceAtMost(stats.size))
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            stats.take(columns * maxRows).chunked(columns).forEach { row ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    row.forEach { stat ->
                        Column(Modifier.weight(1f)) {
                            WidgetLabel(stat.label)
                            WidgetText(stat.value, size = 14.sp, weight = FontWeight.Medium, color = p.content)
                        }
                    }
                    repeat(columns - row.size) { Box(Modifier.weight(1f)) }
                }
            }
        }
    }
}

/**
 * Vertical bars for values 0..1 (one per hour or day). Nothing style draws stacks of dots,
 * Standard draws rounded bars. [highlight] marks the current slot; slots after it are faint.
 */
@Composable
fun WidgetBarChart(
    values: List<Float>,
    modifier: Modifier = Modifier,
    height: Dp = 44.dp,
    highlight: Int? = null
) {
    val p = LocalWidgetPalette.current
    Canvas(modifier.fillMaxWidth().height(height)) {
        if (values.isEmpty()) return@Canvas
        val slot = size.width / values.size
        values.forEachIndexed { i, raw ->
            val v = raw.coerceIn(0f, 1f)
            val future = highlight != null && i > highlight
            val color = when {
                i == highlight -> p.accent
                future -> p.track
                else -> p.content.copy(alpha = if (p.isNothing) 1f else 0.85f)
            }
            if (p.isNothing) {
                val r = (minOf(slot * 0.3f, size.height / 14f)).coerceAtLeast(1f)
                val levels = (size.height / (r * 2.6f)).toInt().coerceAtLeast(1)
                val lit = if (future) 0 else (v * levels).toInt().coerceAtLeast(if (v > 0f) 1 else 0)
                for (l in 0 until levels) {
                    drawCircle(
                        if (l < lit) color else p.track,
                        r,
                        Offset(i * slot + slot / 2, size.height - r - l * r * 2.6f)
                    )
                }
            } else {
                val barH = (size.height * v).coerceAtLeast(size.height * 0.06f)
                drawRoundRect(
                    if (future) p.track else color,
                    topLeft = Offset(i * slot + slot * 0.18f, size.height - barH),
                    size = Size(slot * 0.64f, barH),
                    cornerRadius = CornerRadius(slot * 0.3f)
                )
            }
        }
    }
}

/** Small evenly spread captions under a chart ("0", "6", "12", "18" ...). */
@Composable
fun WidgetAxisLabels(labels: List<String>, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        labels.forEach { WidgetLabel(it) }
    }
}

/**
 * A line through points with x and y in 0..1. Nothing style draws dots; Standard draws a
 * line with a soft fill under it. [segmentsColor] can recolour a point (charging, for example).
 */
@Composable
fun WidgetLineChart(
    points: List<Pair<Float, Float>>,
    modifier: Modifier = Modifier,
    height: Dp = 64.dp,
    pointColor: (Int) -> Color? = { null }
) {
    val p = LocalWidgetPalette.current
    Canvas(modifier.fillMaxWidth().height(height)) {
        // Faint guide lines at 0, 50 and 100%.
        listOf(0f, 0.5f, 1f).forEach { g ->
            val y = size.height * (1f - g)
            drawLine(p.track, Offset(0f, y), Offset(size.width, y), 1.dp.toPx())
        }
        if (points.isEmpty()) return@Canvas
        fun at(pt: Pair<Float, Float>) = Offset(pt.first.coerceIn(0f, 1f) * size.width, (1f - pt.second.coerceIn(0f, 1f)) * size.height)
        if (p.isNothing) {
            // Even spacing of dots along the line, independent of how many samples there are.
            val r = 2.dp.toPx()
            val step = r * 3f
            var lastX = -step
            points.forEachIndexed { i, pt ->
                val o = at(pt)
                if (o.x - lastX >= step || i == points.lastIndex) {
                    drawCircle(pointColor(i) ?: p.content, if (i == points.lastIndex) r * 1.6f else r, o)
                    lastX = o.x
                }
            }
        } else {
            val line = Path()
            points.forEachIndexed { i, pt -> val o = at(pt); if (i == 0) line.moveTo(o.x, o.y) else line.lineTo(o.x, o.y) }
            val area = Path().apply {
                addPath(line)
                lineTo(at(points.last()).x, size.height)
                lineTo(at(points.first()).x, size.height)
                close()
            }
            drawPath(area, p.accent.copy(alpha = 0.14f))
            drawPath(line, p.accent, style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round))
            points.forEachIndexed { i, pt -> pointColor(i)?.let { c -> drawCircle(c, 2.5.dp.toPx(), at(pt)) } }
            drawCircle(p.accent, 3.5.dp.toPx(), at(points.last()))
        }
    }
}
