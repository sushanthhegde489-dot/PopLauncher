package com.sushanth.poplauncher.widgets.builtin.types

import java.time.LocalTime
import com.sushanth.poplauncher.widgets.builtin.WidgetAxisLabels
import com.sushanth.poplauncher.widgets.builtin.WidgetBarChart
import com.sushanth.poplauncher.widgets.builtin.WidgetStack
import com.sushanth.poplauncher.widgets.builtin.StackItem
import androidx.compose.foundation.layout.BoxWithConstraints
import com.sushanth.poplauncher.widgets.builtin.LocalWidgetScale
import com.sushanth.poplauncher.widgets.builtin.WidgetHero
import android.graphics.Bitmap
import android.provider.Settings
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sushanth.poplauncher.util.drawableToBitmap
import com.sushanth.poplauncher.widgets.builtin.BuiltinWidgetState
import com.sushanth.poplauncher.widgets.builtin.LocalWidgetPalette
import com.sushanth.poplauncher.widgets.builtin.scaled
import com.sushanth.poplauncher.widgets.builtin.WidgetLabel
import com.sushanth.poplauncher.widgets.builtin.WidgetSetupPrompt
import com.sushanth.poplauncher.widgets.builtin.WidgetText
import com.sushanth.poplauncher.widgets.builtin.WidgetValue
import com.sushanth.poplauncher.widgets.builtin.formatMinutes
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

private data class AppUsageRow(val label: String, val icon: Bitmap?, val ms: Long)

@Composable
fun ScreenTimeWidget(state: BuiltinWidgetState) {
    val context = LocalContext.current
    val p = LocalWidgetPalette.current
    var hasAccess by remember { mutableStateOf(hasUsageAccess(context)) }
    var today by remember { mutableStateOf<ScreenTimeData?>(null) }
    var yesterdayMs by remember { mutableStateOf<Long?>(null) }
    var rows by remember { mutableStateOf<List<AppUsageRow>>(emptyList()) }

    LaunchedWhileVisible(Unit) {
        hasAccess = hasUsageAccess(context)
        var yesterdayFor = -1L
        while (hasAccess) {
            val dayStart = startOfTodayMillis()
            val data = withContext(Dispatchers.IO) { loadScreenTime(context, dayStart, System.currentTimeMillis()) }
            // Yesterday doesn't change: load it once per day.
            if (yesterdayFor != dayStart) {
                yesterdayMs = withContext(Dispatchers.IO) { loadScreenTime(context, dayStart - 86_400_000L, dayStart)?.totalMs }
                yesterdayFor = dayStart
            }
            if (data != null) {
                today = data
                rows = withContext(Dispatchers.IO) {
                    val pm = context.packageManager
                    data.topApps.map { (pkg, ms) ->
                        val info = runCatching { pm.getApplicationInfo(pkg, 0) }.getOrNull()
                        AppUsageRow(
                            label = info?.let { pm.getApplicationLabel(it).toString() } ?: pkg,
                            icon = info?.let { runCatching { drawableToBitmap(pm.getApplicationIcon(it), targetWidth = 64, targetHeight = 64) }.getOrNull() },
                            ms = ms
                        )
                    }
                }
            }
            delay(5 * 60_000L)
        }
    }

    if (!hasAccess) {
        WidgetSetupPrompt(
            "Screen time",
            "Allow usage access to see today's screen time. It stays on your phone.",
            "Open settings"
        ) { openSettingsScreen(context, Settings.ACTION_USAGE_ACCESS_SETTINGS) }
        return
    }

    val totalMs = today?.totalMs ?: 0L
    val value = formatMinutes(totalMs / 60_000)
    val compare: @Composable () -> Unit = {
        val parts = buildList {
            yesterdayMs?.let { y ->
                val diff = (totalMs - y) / 60_000
                add(if (diff >= 0) "${formatMinutes(diff)} more than yesterday" else "${formatMinutes(-diff)} less than yesterday")
            }
            today?.pickups?.takeIf { it > 0 }?.let { add(if (it == 1) "1 pickup" else "$it pickups") }
        }
        if (parts.isNotEmpty()) WidgetText(parts.joinToString(" · "), size = 12.sp, color = p.muted, maxLines = 2)
    }
    val chart: @Composable () -> Unit = {
        val byHour = today?.byHour.orEmpty()
        if (byHour.isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                val max = byHour.max().coerceAtLeast(15 * 60_000L).toFloat()
                WidgetBarChart(byHour.map { it / max }, height = 40.dp, highlight = LocalTime.now().hour)
                WidgetAxisLabels(listOf("0", "6", "12", "18", "24"))
            }
        }
    }

    if (state.widthDp >= 300f && state.heightDp < 220f) {
        // Wide and short: total on the left, the top apps beside it.
        Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            WidgetStack(
                listOf(
                    StackItem(0) { WidgetLabel("Screen time today") },
                    StackItem(0, fill = true, minHeight = 30.dp) { WidgetHero(value, Modifier.fillMaxSize(), maxHeight = 64.dp) },
                    StackItem(1) { compare() }
                ),
                Modifier.weight(0.4f).fillMaxHeight(),
                gap = 4.dp
            )
            AppUsageList(rows, iconsOnly = false, modifier = Modifier.weight(0.6f).fillMaxHeight())
        }
        return
    }
    WidgetStack(
        listOf(
            StackItem(0) { WidgetLabel(if (state.isNarrow) "Screen time" else "Screen time today") },
            StackItem(0) { WidgetValue(value, height = if (state.isLarge) 36.dp else 26.dp) },
            StackItem(2) { compare() },
            StackItem(3) { chart() },
            // The app list takes the rest: a bigger widget lists more apps.
            StackItem(1, fill = true, minHeight = 30.dp * state.scale.text) {
                AppUsageList(
                    rows,
                    iconsOnly = state.isNarrow,
                    columns = if (state.widthDp >= 320f) 2 else 1,
                    modifier = Modifier.fillMaxSize()
                )
            }
        ),
        Modifier.fillMaxSize(),
        gap = 8.dp
    )
}

/**
 * As many top-app rows as fit the space, split into [columns] when wide; narrow widgets
 * show icon, bar and time only.
 */
@Composable
private fun AppUsageList(rows: List<AppUsageRow>, iconsOnly: Boolean, modifier: Modifier, columns: Int = 1) {
    val s = LocalWidgetScale.current
    BoxWithConstraints(modifier, contentAlignment = Alignment.TopStart) {
        val rowHeight = 30.dp * s.text
        val perColumn = (maxHeight / rowHeight).toInt()
        if (rows.isEmpty() || perColumn <= 0) return@BoxWithConstraints
        val shown = rows.take(perColumn * columns)
        val max = rows.maxOf { it.ms }.coerceAtLeast(1)
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            val groups = shown.chunked(perColumn)
            groups.forEach { group ->
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp * s.text)) {
                    group.forEach { row -> AppUsageRowView(row, max, iconsOnly) }
                }
            }
            // Keep columns the same width when the last one isn't needed.
            repeat(columns - groups.size) { Box(Modifier.weight(1f)) }
        }
    }
}

@Composable
private fun AppUsageRowView(row: AppUsageRow, max: Long, iconsOnly: Boolean) {
    val p = LocalWidgetPalette.current
    Row(verticalAlignment = Alignment.CenterVertically) {
        if (row.icon != null) {
            Image(row.icon.asImageBitmap(), contentDescription = row.label, modifier = Modifier.size(18.dp.scaled()))
            Spacer(Modifier.width(8.dp))
        }
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (iconsOnly) Spacer(Modifier.weight(1f))
                else WidgetText(row.label, size = 12.sp, modifier = Modifier.weight(1f))
                WidgetText(formatMinutes(row.ms / 60_000), size = 12.sp, color = p.muted)
            }
            Box(Modifier.fillMaxWidth().height(4.dp).clip(RoundedCornerShape(2.dp)).background(p.track)) {
                Box(
                    Modifier.fillMaxHeight().fillMaxWidth(row.ms.toFloat() / max)
                        .clip(RoundedCornerShape(2.dp))
                        .background(if (p.isNothing) p.content else p.accent)
                )
            }
        }
    }
}
