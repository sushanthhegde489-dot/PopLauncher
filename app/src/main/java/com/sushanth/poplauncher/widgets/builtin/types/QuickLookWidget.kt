package com.sushanth.poplauncher.widgets.builtin.types

import com.sushanth.poplauncher.widgets.builtin.WidgetStack
import com.sushanth.poplauncher.widgets.builtin.StackItem
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.Box
import com.sushanth.poplauncher.widgets.builtin.WidgetHero
import android.Manifest
import android.content.ContentUris
import android.content.Context
import android.content.Intent
import android.provider.CalendarContract
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sushanth.poplauncher.widgets.builtin.BuiltinWidgetState
import com.sushanth.poplauncher.widgets.builtin.LocalWidgetPalette
import com.sushanth.poplauncher.widgets.builtin.scaled
import com.sushanth.poplauncher.widgets.builtin.WidgetLabel
import com.sushanth.poplauncher.widgets.builtin.WidgetText
import com.sushanth.poplauncher.widgets.builtin.WidgetValue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private data class NextEvent(val id: Long, val title: String, val begin: Long, val allDay: Boolean)

/** The next [limit] not-yet-finished events in the coming week, soonest first. Blocking. */
private fun loadEvents(context: Context, limit: Int): List<NextEvent> = runCatching {
    val now = System.currentTimeMillis()
    val end = LocalDate.now().plusDays(7).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
    val uri = CalendarContract.Instances.CONTENT_URI.buildUpon().also {
        ContentUris.appendId(it, now)
        ContentUris.appendId(it, end)
    }.build()
    context.contentResolver.query(
        uri,
        arrayOf(
            CalendarContract.Instances.EVENT_ID, CalendarContract.Instances.TITLE,
            CalendarContract.Instances.BEGIN, CalendarContract.Instances.END, CalendarContract.Instances.ALL_DAY
        ),
        "${CalendarContract.Instances.END} > ?",
        arrayOf(now.toString()),
        "${CalendarContract.Instances.BEGIN} ASC"
    )?.use { c ->
        val list = mutableListOf<NextEvent>()
        while (list.size < limit && c.moveToNext()) {
            list += NextEvent(c.getLong(0), c.getString(1).orEmpty().ifBlank { "Event" }, c.getLong(2), c.getInt(4) == 1)
        }
        list
    }.orEmpty()
}.getOrDefault(emptyList())

private fun eventTime(event: NextEvent): String {
    val zone = ZoneId.systemDefault()
    val date = Instant.ofEpochMilli(event.begin).atZone(zone)
    val day = date.toLocalDate()
    val dayLabel = when (day) {
        LocalDate.now() -> "Today"
        LocalDate.now().plusDays(1) -> "Tomorrow"
        else -> date.format(DateTimeFormatter.ofPattern("EEE"))
    }
    return if (event.allDay) dayLabel else "$dayLabel ${date.format(DateTimeFormatter.ofPattern("HH:mm"))}"
}

@Composable
fun QuickLookWidget(state: BuiltinWidgetState) {
    val context = LocalContext.current
    val p = LocalWidgetPalette.current
    val weather = rememberWeatherUi(state)
    val calendar = rememberPermission(Manifest.permission.READ_CALENDAR)
    var events by remember { mutableStateOf<List<NextEvent>>(emptyList()) }
    val event = events.firstOrNull()
    var today by remember { mutableStateOf(LocalDate.now()) }

    LaunchedWhileVisible(calendar.granted) {
        while (true) {
            today = LocalDate.now()
            events = if (calendar.granted) withContext(Dispatchers.IO) { loadEvents(context, 6) } else emptyList()
            delay(15 * 60_000L)
        }
    }

    val weatherLine: @Composable () -> Unit = {
        val d = weather.data
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (d != null) {
                if (!p.isNothing) {
                    Icon(weatherIcon(d.code, d.isDay), contentDescription = null, tint = p.accent, modifier = Modifier.size(18.dp.scaled()))
                    Spacer(Modifier.width(4.dp))
                }
                WidgetText("${weather.temp(d.temperatureC)} ${d.condition}", size = 13.sp)
            } else if (weather.needsLocationPermission) {
                WidgetText("Allow location", size = 12.sp, color = p.accent, modifier = Modifier.clickable(onClick = weather.requestLocation))
            } else if (weather.needsSetup) {
                WidgetText("Set a city in widget settings", size = 12.sp, color = p.muted)
            }
        }
    }
    val eventLine: @Composable (Boolean) -> Unit = { stacked ->
        val e = event
        when {
            !calendar.granted -> WidgetText(
                "Show your next event",
                size = 13.sp,
                color = p.accent,
                weight = FontWeight.Medium,
                modifier = Modifier.clickable(onClick = calendar.request)
            )
            e == null -> WidgetLabel("No upcoming events")
            else -> {
                val open = Modifier.clickable {
                    val intent = Intent(Intent.ACTION_VIEW)
                        .setData(ContentUris.withAppendedId(CalendarContract.Events.CONTENT_URI, e.id))
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    runCatching { context.startActivity(intent) }
                }
                if (stacked) {
                    Column(open) {
                        WidgetLabel(eventTime(e), color = p.accent)
                        WidgetText(e.title, size = 15.sp, weight = FontWeight.Medium, maxLines = 2)
                    }
                } else {
                    Row(open, verticalAlignment = Alignment.CenterVertically) {
                        WidgetLabel(eventTime(e), color = p.accent)
                        Spacer(Modifier.width(8.dp))
                        WidgetText(e.title, size = 14.sp, weight = FontWeight.Medium)
                    }
                }
            }
        }
    }

    if (state.heightDp >= 200f) {
        // Tall: weekday, a big date, then weather and the next events; more fit as it grows.
        WidgetStack(
            buildList {
                add(StackItem(0) { WidgetLabel(today.format(DateTimeFormatter.ofPattern("EEEE"))) })
                add(StackItem(0, fill = true, minHeight = 30.dp) {
                    WidgetHero(
                        today.format(DateTimeFormatter.ofPattern(if (p.isNothing) "d MMM" else "d MMMM")),
                        Modifier.fillMaxSize(),
                        maxHeight = 64.dp
                    )
                })
                add(StackItem(1) { weatherLine() })
                add(StackItem(4) { weather.data?.let { HourlyStrip(it, weather) } })
                add(StackItem(2) { Box(Modifier.fillMaxWidth().height(1.dp).background(p.track)) })
                add(StackItem(2) { eventLine(true) })
                events.drop(1).forEachIndexed { i, e ->
                    add(StackItem(5 + i) { EventRow(e) })
                }
            },
            Modifier.fillMaxSize(),
            gap = 6.dp
        )
    } else {
        Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.SpaceBetween) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                WidgetValue(
                    today.format(DateTimeFormatter.ofPattern(if (p.isNothing) "EEE d MMM" else "EEE, d MMM")),
                    height = if (state.isCompact) 16.dp else 20.dp,
                    modifier = Modifier.weight(1f, fill = false)
                )
                Spacer(Modifier.width(12.dp))
                weatherLine()
            }
            eventLine(false)
        }
    }
}

/** A later event, in one line: time then title. */
@Composable
private fun EventRow(e: NextEvent) {
    val context = LocalContext.current
    val p = LocalWidgetPalette.current
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.clickable {
            val intent = Intent(Intent.ACTION_VIEW)
                .setData(ContentUris.withAppendedId(CalendarContract.Events.CONTENT_URI, e.id))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            runCatching { context.startActivity(intent) }
        }
    ) {
        WidgetLabel(eventTime(e), color = p.muted)
        Spacer(Modifier.width(8.dp))
        WidgetText(e.title, size = 13.sp)
    }
}
