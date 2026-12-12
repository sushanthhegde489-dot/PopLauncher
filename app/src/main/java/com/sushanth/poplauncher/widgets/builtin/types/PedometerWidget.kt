package com.sushanth.poplauncher.widgets.builtin.types

import java.util.Locale
import java.time.format.TextStyle
import com.sushanth.poplauncher.widgets.builtin.WidgetAxisLabels
import com.sushanth.poplauncher.widgets.builtin.WidgetBarChart
import com.sushanth.poplauncher.widgets.builtin.WidgetStatGrid
import com.sushanth.poplauncher.widgets.builtin.WidgetStat
import com.sushanth.poplauncher.widgets.builtin.WidgetStack
import com.sushanth.poplauncher.widgets.builtin.StackItem
import com.sushanth.poplauncher.widgets.builtin.WidgetNotice
import com.sushanth.poplauncher.widgets.builtin.WidgetHero
import android.Manifest
import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.edit
import com.sushanth.poplauncher.widgets.builtin.BuiltinWidgetState
import com.sushanth.poplauncher.widgets.builtin.LocalWidgetPalette
import com.sushanth.poplauncher.widgets.builtin.WidgetDots
import com.sushanth.poplauncher.widgets.builtin.scaled
import com.sushanth.poplauncher.widgets.builtin.WidgetLabel
import com.sushanth.poplauncher.widgets.builtin.WidgetSetupPrompt
import com.sushanth.poplauncher.widgets.builtin.WidgetText
import com.sushanth.poplauncher.widgets.builtin.WidgetValue
import java.time.LocalDate

private const val KEY_GOAL = "goal"
private const val DEFAULT_GOAL = 8000

/**
 * Today's steps from the cumulative step counter. A per-widget baseline is stored at the
 * first reading each day (and after a reboot resets the counter).
 */
@Composable
private fun rememberStepsToday(widgetId: String, enabled: Boolean): Int? {
    val context = LocalContext.current
    var steps by remember { mutableStateOf<Int?>(0) }
    DisposableEffect(context, widgetId, enabled) {
        if (!enabled) return@DisposableEffect onDispose { }
        val sm = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
        val sensor = sm?.getDefaultSensor(Sensor.TYPE_STEP_COUNTER)
        if (sm == null || sensor == null) {
            steps = null
            return@DisposableEffect onDispose { }
        }
        val prefs = context.getSharedPreferences("builtin_pedometer", Context.MODE_PRIVATE)
        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                val counter = event.values.firstOrNull()?.toLong() ?: return
                val today = LocalDate.now().toEpochDay()
                val savedDay = prefs.getLong("$widgetId.day", -1)
                var baseline = prefs.getLong("$widgetId.base", -1)
                if (savedDay != today || baseline < 0 || counter < baseline) {
                    baseline = counter
                    prefs.edit {
                        putLong("$widgetId.day", today)
                        putLong("$widgetId.base", baseline)
                    }
                }
                steps = (counter - baseline).toInt().coerceAtLeast(0)
                // Keep a per-day total for the week chart (one small int per day).
                prefs.edit { putInt("$widgetId.s$today", steps ?: 0) }
            }

            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
        }
        sm.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_NORMAL)
        onDispose { runCatching { sm.unregisterListener(listener) } }
    }
    return steps
}

@Composable
fun PedometerWidget(state: BuiltinWidgetState) {
    val p = LocalWidgetPalette.current
    val permission = rememberPermission(Manifest.permission.ACTIVITY_RECOGNITION, Build.VERSION_CODES.Q)
    if (!permission.granted) {
        WidgetSetupPrompt("Pedometer", "Allow physical activity to count your steps", "Allow", permission.request)
        return
    }
    val steps = rememberStepsToday(state.widget.id, enabled = true)
    if (steps == null) {
        WidgetNotice("Pedometer", "No step sensor on this phone")
        return
    }
    val goal = state.config[KEY_GOAL]?.toIntOrNull()?.takeIf { it > 0 } ?: DEFAULT_GOAL
    val progress = (steps.toFloat() / goal).coerceIn(0f, 1f)
    val reached = steps >= goal

    val context = LocalContext.current
    val week = remember(steps) {
        val prefs = context.getSharedPreferences("builtin_pedometer", Context.MODE_PRIVATE)
        val today = LocalDate.now()
        (6 downTo 0).map { back ->
            val day = today.minusDays(back.toLong())
            day to if (back == 0) steps else prefs.getInt("${state.widget.id}.s${day.toEpochDay()}", 0)
        }
    }
    val progressBar: @Composable () -> Unit = {
        if (p.isNothing) {
            WidgetDots(total = 10, filled = (progress * 10).toInt(), color = if (reached) p.accent else p.content)
        } else {
            Box(Modifier.fillMaxWidth().height(8.dp.scaled()).clip(RoundedCornerShape(50)).background(p.track)) {
                Box(Modifier.fillMaxHeight().fillMaxWidth(progress).clip(RoundedCornerShape(50)).background(p.accent))
            }
        }
    }
    WidgetStack(
        listOf(
            StackItem(0) { WidgetLabel(if (reached) "Goal reached" else "Steps today") },
            StackItem(0, fill = true, minHeight = 28.dp) {
                WidgetHero("%,d".format(steps).replace(',', ' '), Modifier.fillMaxSize())
            },
            StackItem(1) { progressBar() },
            StackItem(2) {
                WidgetText("${(progress * 100).toInt()}% of ${"%,d".format(goal).replace(',', ' ')}", size = 11.sp, color = p.muted)
            },
            StackItem(4) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    val max = maxOf(goal, week.maxOf { it.second }).toFloat()
                    WidgetBarChart(week.map { it.second / max }, height = 40.dp, highlight = week.lastIndex)
                    WidgetAxisLabels(week.map { it.first.dayOfWeek.getDisplayName(TextStyle.NARROW, Locale.getDefault()) })
                }
            },
            StackItem(3) {
                WidgetStatGrid(
                    listOf(
                        // Average stride ~0.76 m, ~0.04 kcal per step.
                        WidgetStat("Distance", "%.1f km".format(steps * 0.000762)),
                        WidgetStat("Calories", "${(steps * 0.04).toInt()} kcal"),
                        WidgetStat("Week avg", "%,d".format(week.sumOf { it.second } / 7).replace(',', ' '))
                    ),
                    maxColumns = 3
                )
            }
        ),
        Modifier.fillMaxSize(),
        gap = 6.dp
    )
}

@Composable
fun PedometerConfigDialog(state: BuiltinWidgetState, onDismiss: () -> Unit) {
    var goal by remember { mutableStateOf(state.config[KEY_GOAL] ?: DEFAULT_GOAL.toString()) }
    val valid = goal.toIntOrNull()?.let { it in 100..200_000 } == true
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Daily step goal") },
        text = {
            OutlinedTextField(
                value = goal,
                onValueChange = { goal = it.filter(Char::isDigit).take(6) },
                label = { Text("Steps") },
                singleLine = true,
                isError = !valid,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
            )
        },
        confirmButton = {
            TextButton(enabled = valid, onClick = {
                state.updateConfig(mapOf(KEY_GOAL to goal))
                onDismiss()
            }) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}
