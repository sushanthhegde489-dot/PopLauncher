package com.sushanth.poplauncher.widgets.builtin.types

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sushanth.poplauncher.widgets.builtin.BuiltinWidgetState
import com.sushanth.poplauncher.widgets.builtin.LocalWidgetPalette
import com.sushanth.poplauncher.widgets.builtin.StackItem
import com.sushanth.poplauncher.widgets.builtin.WidgetAxisLabels
import com.sushanth.poplauncher.widgets.builtin.WidgetDots
import com.sushanth.poplauncher.widgets.builtin.WidgetHero
import com.sushanth.poplauncher.widgets.builtin.WidgetLabel
import com.sushanth.poplauncher.widgets.builtin.WidgetLineChart
import com.sushanth.poplauncher.widgets.builtin.WidgetStack
import com.sushanth.poplauncher.widgets.builtin.WidgetStat
import com.sushanth.poplauncher.widgets.builtin.WidgetStatGrid
import com.sushanth.poplauncher.widgets.builtin.WidgetText
import com.sushanth.poplauncher.widgets.builtin.formatMinutes
import com.sushanth.poplauncher.widgets.builtin.scaled
import com.sushanth.poplauncher.widgets.builtin.services.BatteryHistory
import com.sushanth.poplauncher.widgets.builtin.services.BatterySample

private data class BatteryInfo(
    val percent: Int,
    val charging: Boolean,
    /** "USB", "Wireless", "Charger" or null on battery. */
    val source: String? = null,
    val temperatureC: Float? = null,
    val voltage: Float? = null,
    val health: String? = null,
    /** Android's own estimate of time to full, when charging (Android 9+). */
    val fullInMs: Long? = null
)

private fun healthLabel(code: Int): String? = when (code) {
    BatteryManager.BATTERY_HEALTH_GOOD -> "Good"
    BatteryManager.BATTERY_HEALTH_OVERHEAT -> "Hot"
    BatteryManager.BATTERY_HEALTH_COLD -> "Cold"
    BatteryManager.BATTERY_HEALTH_DEAD -> "Worn out"
    BatteryManager.BATTERY_HEALTH_OVER_VOLTAGE -> "Over voltage"
    else -> null
}

/** Live battery state from the sticky ACTION_BATTERY_CHANGED broadcast (no permission needed). */
@Composable
private fun rememberBatteryInfo(): BatteryInfo {
    val context = LocalContext.current
    var info by remember { mutableStateOf(BatteryInfo(0, false)) }
    DisposableEffect(context) {
        val bm = context.getSystemService(Context.BATTERY_SERVICE) as? BatteryManager
        fun read(intent: Intent?) {
            if (intent == null) return
            val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
            val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, 100).coerceAtLeast(1)
            val status = intent.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
            val charging = status == BatteryManager.BATTERY_STATUS_CHARGING || status == BatteryManager.BATTERY_STATUS_FULL
            val temp = intent.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, Int.MIN_VALUE)
            val mv = intent.getIntExtra(BatteryManager.EXTRA_VOLTAGE, -1)
            val fullIn = if (charging && Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                bm?.computeChargeTimeRemaining()?.takeIf { it > 0 }
            } else null
            info = BatteryInfo(
                percent = if (level >= 0) level * 100 / scale else 0,
                charging = charging,
                source = when (intent.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0)) {
                    BatteryManager.BATTERY_PLUGGED_USB -> "USB"
                    BatteryManager.BATTERY_PLUGGED_WIRELESS -> "Wireless"
                    BatteryManager.BATTERY_PLUGGED_AC -> "Charger"
                    0 -> null
                    else -> "Plugged in"
                },
                temperatureC = if (temp != Int.MIN_VALUE) temp / 10f else null,
                voltage = if (mv > 0) (if (mv > 100) mv / 1000f else mv.toFloat()) else null,
                health = healthLabel(intent.getIntExtra(BatteryManager.EXTRA_HEALTH, -1)),
                fullInMs = fullIn
            )
        }
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(c: Context?, intent: Intent?) = read(intent)
        }
        read(
            ContextCompat.registerReceiver(
                context, receiver, IntentFilter(Intent.ACTION_BATTERY_CHANGED), ContextCompat.RECEIVER_NOT_EXPORTED
            )
        )
        onDispose { runCatching { context.unregisterReceiver(receiver) } }
    }
    return info
}

/** "Full in 1h 05m", "About 6h 30m left" or "On battery". */
private fun statusLine(b: BatteryInfo, remainingMs: Long?): String = when {
    b.charging && b.percent >= 100 -> "Fully charged"
    b.charging && b.fullInMs != null -> listOfNotNull(b.source, "full in ${formatMinutes(b.fullInMs / 60_000)}").joinToString(" · ")
    b.charging -> b.source?.let { "Charging via $it" } ?: "Charging"
    remainingMs != null -> "About ${formatMinutes(remainingMs / 60_000)} left"
    else -> "On battery"
}

@Composable
fun BatteryWidget(state: BuiltinWidgetState) {
    val context = LocalContext.current
    val p = LocalWidgetPalette.current
    val battery = rememberBatteryInfo()
    DisposableEffect(Unit) { BatteryHistory.start(context); onDispose { } }
    val history by BatteryHistory.samples.collectAsStateWithLifecycle()
    val now = System.currentTimeMillis()
    val remaining = remember(history) { BatteryHistory.estimateRemainingMs(history, now) }
    val low = battery.percent <= 20 && !battery.charging
    val fillColor = if (low) p.accent else p.content

    val indicator: @Composable () -> Unit = {
        if (p.isNothing) {
            // Ten dots, one per 10%.
            WidgetDots(total = 10, filled = (battery.percent + 5) / 10, color = fillColor)
        } else {
            Box(Modifier.fillMaxWidth().height(10.dp.scaled()).clip(RoundedCornerShape(50)).background(p.track)) {
                Box(
                    Modifier.fillMaxHeight().fillMaxWidth(battery.percent / 100f)
                        .clip(RoundedCornerShape(50)).background(p.accent)
                )
            }
        }
    }
    val status: @Composable () -> Unit = {
        WidgetText(statusLine(battery, remaining), size = 12.sp, color = p.muted, maxLines = 1)
    }
    val graph: @Composable () -> Unit = { BatteryGraph(history, now) }
    val stats: @Composable () -> Unit = {
        WidgetStatGrid(
            listOfNotNull(
                battery.temperatureC?.let { WidgetStat("Temp", "%.0f°C".format(it)) },
                battery.voltage?.let { WidgetStat("Voltage", "%.2f V".format(it)) },
                battery.health?.let { WidgetStat("Health", it) }
            ),
            maxColumns = 3
        )
    }
    val label = if (battery.charging) "Charging" else "Battery"

    if (state.widthDp >= 300f && state.heightDp < 220f) {
        // Wide and short: level on the left, status and graph beside it.
        Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Column(Modifier.weight(0.42f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                WidgetLabel(label)
                WidgetHero("${battery.percent}%", Modifier.weight(1f).fillMaxWidth(), color = if (low) p.accent else null)
                indicator()
            }
            WidgetStack(
                listOf(
                    StackItem(1) { status() },
                    StackItem(2, fill = true, minHeight = 40.dp) { graph() },
                    StackItem(3) { stats() }
                ),
                Modifier.weight(0.58f).fillMaxHeight(),
                gap = 6.dp
            )
        }
        return
    }
    WidgetStack(
        listOf(
            StackItem(0) { WidgetLabel(label) },
            StackItem(0, fill = true, minHeight = 34.dp) {
                WidgetHero("${battery.percent}%", Modifier.fillMaxSize(), color = if (low) p.accent else null)
            },
            StackItem(1) { indicator() },
            StackItem(2) { status() },
            StackItem(3) { graph() },
            StackItem(4) { stats() }
        ),
        Modifier.fillMaxSize(),
        gap = 6.dp
    )
}

/** Battery level over the last 24 hours; charging stretches are marked in the accent colour. */
@Composable
private fun BatteryGraph(history: List<BatterySample>, now: Long) {
    val p = LocalWidgetPalette.current
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        val start = now - BatteryHistory.WINDOW_MS
        val visible = history.filter { it.time >= start - 3_600_000L }
        if (visible.size < 2) {
            WidgetLabel("Last 24 hours")
            WidgetText("The graph fills in as you use your phone", size = 11.sp, color = p.muted, maxLines = 2)
            return@Column
        }
        val points = visible.map { (((it.time - start).toFloat() / BatteryHistory.WINDOW_MS).coerceIn(0f, 1f)) to it.level / 100f }
        WidgetLineChart(
            points,
            height = 56.dp,
            pointColor = { i -> if (visible[i].charging) p.accent else null }
        )
        WidgetAxisLabels(listOf("24h ago", "12h", "Now"))
    }
}
