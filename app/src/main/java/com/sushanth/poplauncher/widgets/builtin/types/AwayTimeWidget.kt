package com.sushanth.poplauncher.widgets.builtin.types

import com.sushanth.poplauncher.widgets.builtin.WidgetStatGrid
import com.sushanth.poplauncher.widgets.builtin.WidgetStat
import com.sushanth.poplauncher.widgets.builtin.WidgetStack
import com.sushanth.poplauncher.widgets.builtin.StackItem
import com.sushanth.poplauncher.widgets.builtin.WidgetNotice
import com.sushanth.poplauncher.widgets.builtin.WidgetHero
import android.os.Build
import android.provider.Settings
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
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
import java.time.LocalTime

@Composable
fun AwayTimeWidget(state: BuiltinWidgetState) {
    val context = LocalContext.current
    val p = LocalWidgetPalette.current
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) {
        WidgetNotice("Away time", "Needs Android 9 or newer")
        return
    }
    var hasAccess by remember { mutableStateOf(hasUsageAccess(context)) }
    var data by remember { mutableStateOf<AwayData?>(null) }

    LaunchedWhileVisible(Unit) {
        hasAccess = hasUsageAccess(context)
        while (hasAccess) {
            data = withContext(Dispatchers.IO) { loadAwayTime(context, startOfTodayMillis(), System.currentTimeMillis()) }
            delay(60_000L)
        }
    }

    if (!hasAccess) {
        WidgetSetupPrompt(
            "Away time",
            "Allow usage access to measure time away from your phone. It stays on your phone.",
            "Open settings"
        ) { openSettingsScreen(context, Settings.ACTION_USAGE_ACCESS_SETTINGS) }
        return
    }

    val d = data
    val awayMs = d?.awayMs ?: 0L
    val onMs = (System.currentTimeMillis() - startOfTodayMillis() - awayMs).coerceAtLeast(0)
    WidgetStack(
        listOf(
            StackItem(0) { WidgetLabel("Away today") },
            StackItem(0, fill = true, minHeight = 28.dp) {
                WidgetHero(formatMinutes(awayMs / 60_000), Modifier.fillMaxSize(), maxHeight = 72.dp)
            },
            StackItem(1) {
                WidgetText(
                    "Longest break ${formatMinutes((d?.longestBreakMs ?: 0L) / 60_000)}",
                    size = 12.sp,
                    color = p.muted,
                    maxLines = if (state.widthDp < 200f) 2 else 1
                )
            },
            StackItem(2) {
                Column {
            // One mark per hour of the day: filled = mostly away, current hour highlighted.
            val currentHour = LocalTime.now().hour
            val byHour = d?.awayByHour.orEmpty()
            Canvas(Modifier.fillMaxWidth().height((if (p.isNothing) 22.dp else 18.dp).scaled())) {
                val slot = size.width / 24f
                for (h in 0 until 24) {
                    val color = when {
                        h == currentHour -> p.accent
                        h > currentHour -> p.track
                        (byHour.getOrNull(h) ?: 0f) >= 0.5f -> p.content
                        else -> p.muted.copy(alpha = 0.45f)
                    }
                    if (p.isNothing) {
                        val r = minOf(slot * 0.32f, size.height / 2f)
                        drawCircle(color, r, Offset(h * slot + slot / 2, size.height / 2))
                    } else {
                        val fraction = if (h > currentHour) 0.25f else (byHour.getOrNull(h) ?: 0f).coerceAtLeast(0.15f)
                        val barH = size.height * fraction
                        drawRoundRect(
                            color,
                            topLeft = Offset(h * slot + slot * 0.2f, size.height - barH),
                            size = Size(slot * 0.6f, barH),
                            cornerRadius = CornerRadius(slot * 0.3f)
                        )
                    }
                }
            }
                        }
            },
            StackItem(3) {
                WidgetStatGrid(
                    listOfNotNull(
                        d?.pickups?.let { WidgetStat("Pickups", it.toString()) },
                        d?.longBreaks?.let { WidgetStat("Breaks 15m+", it.toString()) },
                        WidgetStat("Screen on", formatMinutes(onMs / 60_000))
                    ),
                    maxColumns = 3
                )
            }
        ),
        Modifier.fillMaxSize(),
        gap = 6.dp
    )
}
