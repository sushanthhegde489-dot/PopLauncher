package com.sushanth.poplauncher.widgets.builtin.types

import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.foundation.Canvas
import java.util.Locale
import java.time.format.TextStyle
import java.time.LocalDate
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import com.sushanth.poplauncher.widgets.builtin.services.DayForecast
import com.sushanth.poplauncher.widgets.builtin.WidgetStatGrid
import com.sushanth.poplauncher.widgets.builtin.WidgetStat
import com.sushanth.poplauncher.widgets.builtin.WidgetStack
import com.sushanth.poplauncher.widgets.builtin.StackItem
import androidx.compose.foundation.layout.fillMaxHeight
import com.sushanth.poplauncher.widgets.builtin.WidgetHero
import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.location.Location
import android.location.LocationManager
import android.os.Build
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AcUnit
import androidx.compose.material.icons.outlined.Bedtime
import androidx.compose.material.icons.outlined.Cloud
import androidx.compose.material.icons.outlined.Dehaze
import androidx.compose.material.icons.outlined.FlashOn
import androidx.compose.material.icons.outlined.MyLocation
import androidx.compose.material.icons.outlined.WaterDrop
import androidx.compose.material.icons.outlined.WbSunny
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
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
import com.sushanth.poplauncher.widgets.builtin.services.WeatherCity
import com.sushanth.poplauncher.widgets.builtin.services.WeatherData
import com.sushanth.poplauncher.widgets.builtin.services.WeatherRepository
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import kotlin.math.roundToInt

internal const val KEY_CITY = "cityName"
internal const val KEY_LAT = "lat"
internal const val KEY_LON = "lon"
internal const val KEY_USE_LOCATION = "useLocation"
internal const val KEY_UNIT = "unit"

/** What a weather-showing widget needs to draw. */
internal class WeatherUi(
    val data: WeatherData?,
    val place: String?,
    /** No city chosen and location not enabled. */
    val needsSetup: Boolean,
    val needsLocationPermission: Boolean,
    val requestLocation: () -> Unit,
    val fahrenheit: Boolean
) {
    fun wind(kmh: Double): String = if (fahrenheit) "${(kmh / 1.609).roundToInt()} mph" else "${kmh.roundToInt()} km/h"

    fun temp(c: Double?): String {
        if (c == null) return "--"
        val v = if (fahrenheit) c * 9 / 5 + 32 else c
        return "${v.roundToInt()}°"
    }
}

@SuppressLint("MissingPermission")
private suspend fun currentLocation(context: Context): Location? {
    val lm = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager ?: return null
    val last = listOf(LocationManager.NETWORK_PROVIDER, LocationManager.PASSIVE_PROVIDER, LocationManager.GPS_PROVIDER)
        .mapNotNull { runCatching { lm.getLastKnownLocation(it) }.getOrNull() }
        .maxByOrNull { it.time }
    if (last != null && System.currentTimeMillis() - last.time < 6 * 3_600_000L) return last
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
        val provider = if (runCatching { lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER) }.getOrDefault(false)) {
            LocationManager.NETWORK_PROVIDER
        } else LocationManager.GPS_PROVIDER
        val fresh = runCatching {
            suspendCancellableCoroutine<Location?> { cont ->
                lm.getCurrentLocation(provider, null, context.mainExecutor) { loc -> if (cont.isActive) cont.resume(loc) }
            }
        }.getOrNull()
        if (fresh != null) return fresh
    }
    return last
}

/** Loads (and refreshes every 30 min) the forecast for the widget's city or current location. */
@Composable
internal fun rememberWeatherUi(state: BuiltinWidgetState): WeatherUi {
    val context = LocalContext.current
    val config = state.config
    val useLocation = config[KEY_USE_LOCATION] == "true"
    val lat = config[KEY_LAT]?.toDoubleOrNull()
    val lon = config[KEY_LON]?.toDoubleOrNull()
    val permission = rememberPermission(Manifest.permission.ACCESS_COARSE_LOCATION)
    var data by remember { mutableStateOf<WeatherData?>(null) }

    LaunchedWhileVisible(useLocation, lat, lon, permission.granted) {
        while (true) {
            val coords = when {
                useLocation && permission.granted -> currentLocation(context)?.let { it.latitude to it.longitude }
                lat != null && lon != null -> lat to lon
                else -> null
            }
            if (coords != null) WeatherRepository.forecast(context, coords.first, coords.second)?.let { data = it }
            delay(30 * 60_000L)
        }
    }
    return WeatherUi(
        data = data,
        place = if (useLocation) "Current location" else config[KEY_CITY],
        needsSetup = !useLocation && (lat == null || lon == null),
        needsLocationPermission = useLocation && !permission.granted,
        requestLocation = permission.request,
        fahrenheit = config[KEY_UNIT] == "F"
    )
}

internal fun weatherIcon(code: Int, isDay: Boolean): ImageVector = when (code) {
    0, 1 -> if (isDay) Icons.Outlined.WbSunny else Icons.Outlined.Bedtime
    2, 3 -> Icons.Outlined.Cloud
    45, 48 -> Icons.Outlined.Dehaze
    in 51..67, in 80..82 -> Icons.Outlined.WaterDrop
    in 71..77, 85, 86 -> Icons.Outlined.AcUnit
    95, 96, 99 -> Icons.Outlined.FlashOn
    else -> Icons.Outlined.Cloud
}

@Composable
fun WeatherWidget(state: BuiltinWidgetState) {
    val p = LocalWidgetPalette.current
    val weather = rememberWeatherUi(state)
    var showConfig by remember { mutableStateOf(false) }
    if (showConfig) WeatherConfigDialog(state) { showConfig = false }

    when {
        weather.needsSetup -> {
            WidgetSetupPrompt("Weather", "Choose a city or use your location", "Set up") { showConfig = true }
            return
        }
        weather.needsLocationPermission -> {
            WidgetSetupPrompt("Weather", "Allow approximate location for local weather", "Allow", weather.requestLocation)
            return
        }
    }
    val d = weather.data
    val header: @Composable () -> Unit = {
        Row(verticalAlignment = Alignment.CenterVertically) {
            WidgetLabel(weather.place ?: "Weather", modifier = Modifier.weight(1f))
            if (!p.isNothing && d != null && !state.isLarge) {
                Icon(weatherIcon(d.code, d.isDay), contentDescription = null, tint = p.accent, modifier = Modifier.size(20.dp.scaled()))
            }
        }
    }
    val hero: @Composable () -> Unit = {
        Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
            WidgetHero(weather.temp(d?.temperatureC), Modifier.weight(1f).fillMaxHeight(), maxHeight = 84.dp)
            // Roomy Standard cards get a large condition icon beside the temperature.
            if (!p.isNothing && d != null && state.isLarge) {
                Icon(weatherIcon(d.code, d.isDay), contentDescription = null, tint = p.accent, modifier = Modifier.size(44.dp.scaled()))
            }
        }
    }
    val summary: @Composable () -> Unit = {
        WidgetText(
            text = when {
                d == null -> "Loading…"
                state.isCompact || (state.widthDp < 260f && state.heightDp < 150f) -> d.condition
                // Narrow cards get the range on its own line instead of being cut off.
                state.widthDp < 260f -> "${d.condition}\nH ${weather.temp(d.highC)}  L ${weather.temp(d.lowC)}"
                else -> "${d.condition} · H ${weather.temp(d.highC)} L ${weather.temp(d.lowC)}"
            },
            size = 12.sp,
            color = p.muted,
            maxLines = 2
        )
    }
    val mainStats = d?.let {
        listOfNotNull(
            it.feelsLikeC?.let { v -> WidgetStat("Feels", weather.temp(v)) },
            it.humidity?.let { v -> WidgetStat("Humidity", "$v%") },
            it.windKmh?.let { v -> WidgetStat("Wind", weather.wind(v)) },
            it.rainChance?.let { v -> WidgetStat("Rain", "$v%") }
        )
    }.orEmpty()
    val moreStats = d?.let {
        listOfNotNull(
            it.uvMax?.let { v -> WidgetStat("UV", "%.0f".format(v)) },
            it.sunrise?.let { v -> WidgetStat("Sunrise", v) },
            it.sunset?.let { v -> WidgetStat("Sunset", v) }
        )
    }.orEmpty()

    if (state.widthDp >= 300f && state.heightDp < 220f) {
        // Wide and short: temperature on the left, the next hours and details beside it.
        Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Column(Modifier.weight(0.4f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                header()
                Box(Modifier.weight(1f).fillMaxWidth()) { hero() }
                summary()
            }
            WidgetStack(
                listOf(
                    StackItem(1) { if (d != null) HourlyStrip(d, weather) },
                    StackItem(2) { WidgetStatGrid(mainStats) }
                ),
                Modifier.weight(0.6f).fillMaxHeight()
            )
        }
        return
    }
    WidgetStack(
        listOf(
            StackItem(0) { header() },
            StackItem(0, fill = true, minHeight = 34.dp) { hero() },
            StackItem(1) { summary() },
            StackItem(2) { if (d != null) HourlyStrip(d, weather) },
            StackItem(3) { WidgetStatGrid(mainStats) },
            StackItem(4) { if (d != null) DailyRows(d.daily.take(4), weather) },
            StackItem(5) { WidgetStatGrid(moreStats) },
            StackItem(6) { if (d != null) DailyRows(d.daily.drop(4).take(3), weather, rangeOf = d.daily.take(7)) }
        ),
        Modifier.fillMaxSize(),
        gap = 8.dp
    )
}

/** The next hours: time, icon and temperature, as many as fit the width. */
@Composable
internal fun HourlyStrip(d: WeatherData, weather: WeatherUi) {
    val p = LocalWidgetPalette.current
    if (d.hourly.isEmpty()) return
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val count = (maxWidth / 44.dp).toInt().coerceIn(3, 8).coerceAtMost(d.hourly.size)
        // Spread the slots over the next 12 hours when there's room for fewer than 12.
        val step = (minOf(12, d.hourly.size) / count).coerceAtLeast(1)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            (0 until count).map { d.hourly[(it * step).coerceAtMost(d.hourly.lastIndex)] }.forEachIndexed { i, h ->
                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    WidgetLabel(if (i == 0) "Now" else "%02d".format(h.hour))
                    Icon(
                        weatherIcon(h.code, h.hour in 6..19),
                        contentDescription = null,
                        tint = if (p.isNothing) p.content else p.accent,
                        modifier = Modifier.size(18.dp.scaled())
                    )
                    WidgetText(weather.temp(h.tempC), size = 12.sp)
                }
            }
        }
    }
}

/** One row per day: name, icon, low, a bar showing the day's range, high. */
@Composable
private fun DailyRows(days: List<DayForecast>, weather: WeatherUi, rangeOf: List<DayForecast> = days) {
    val p = LocalWidgetPalette.current
    if (days.isEmpty()) return
    val min = rangeOf.minOf { it.lowC }
    val max = rangeOf.maxOf { it.highC }.coerceAtLeast(min + 1)
    val today = LocalDate.now()
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        days.forEach { day ->
            val date = runCatching { LocalDate.parse(day.date) }.getOrNull()
            val name = when (date) {
                null -> day.date
                today -> "Today"
                else -> date.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.getDefault())
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                WidgetText(name, size = 12.sp, modifier = Modifier.width(52.dp))
                Icon(
                    weatherIcon(day.code, true),
                    contentDescription = null,
                    tint = if (p.isNothing) p.content else p.accent,
                    modifier = Modifier.size(16.dp)
                )
                WidgetText(weather.temp(day.lowC), size = 12.sp, color = p.muted, textAlign = TextAlign.End, modifier = Modifier.width(36.dp))
                Spacer(Modifier.width(6.dp))
                val start = ((day.lowC - min) / (max - min)).toFloat().coerceIn(0f, 1f)
                val end = ((day.highC - min) / (max - min)).toFloat().coerceIn(start, 1f)
                val barColor = if (p.isNothing) p.content else p.accent
                Canvas(Modifier.weight(1f).height(4.dp)) {
                    val r = CornerRadius(size.height / 2)
                    drawRoundRect(p.track, cornerRadius = r)
                    drawRoundRect(
                        barColor,
                        topLeft = Offset(size.width * start, 0f),
                        size = Size((size.width * (end - start)).coerceAtLeast(size.height), size.height),
                        cornerRadius = r
                    )
                }
                Spacer(Modifier.width(6.dp))
                WidgetText(weather.temp(day.highC), size = 12.sp, modifier = Modifier.width(32.dp))
            }
        }
    }
}

/** City search + "use my location" + unit. Shared by Weather and Quick look. */
@Composable
fun WeatherConfigDialog(state: BuiltinWidgetState, onDismiss: () -> Unit) {
    var query by remember { mutableStateOf(state.config[KEY_CITY].orEmpty()) }
    var results by remember { mutableStateOf<List<WeatherCity>>(emptyList()) }
    var searching by remember { mutableStateOf(false) }
    var fahrenheit by remember { mutableStateOf(state.config[KEY_UNIT] == "F") }
    val permission = rememberPermission(Manifest.permission.ACCESS_COARSE_LOCATION)
    val unit = if (fahrenheit) "F" else "C"

    LaunchedEffect(query) {
        if (query.trim().length < 2) { results = emptyList(); return@LaunchedEffect }
        delay(400)
        searching = true
        results = WeatherRepository.searchCity(query)
        searching = false
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Weather location") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = {
                        permission.request()
                        state.updateConfig(mapOf(KEY_USE_LOCATION to "true", KEY_UNIT to unit))
                        onDismiss()
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Outlined.MyLocation, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Use my location")
                }
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it.take(40) },
                    label = { Text("Search city") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                if (searching) Text("Searching…", style = MaterialTheme.typography.bodySmall)
                LazyColumn(Modifier.heightIn(max = 220.dp)) {
                    items(results, key = { "${it.lat},${it.lon}" }) { city ->
                        Column(
                            Modifier.fillMaxWidth()
                                .clickable {
                                    state.updateConfig(
                                        mapOf(
                                            KEY_CITY to city.name,
                                            KEY_LAT to city.lat.toString(),
                                            KEY_LON to city.lon.toString(),
                                            KEY_USE_LOCATION to "false",
                                            KEY_UNIT to unit
                                        )
                                    )
                                    onDismiss()
                                }
                                .padding(vertical = 8.dp)
                        ) {
                            Text(city.name, style = MaterialTheme.typography.bodyLarge)
                            if (city.region.isNotBlank()) Text(city.region, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = !fahrenheit, onClick = { fahrenheit = false }, label = { Text("°C") })
                    FilterChip(selected = fahrenheit, onClick = { fahrenheit = true }, label = { Text("°F") })
                }
                Text(
                    "Forecasts come from Open-Meteo. Only the city or an approximate location is sent.",
                    style = MaterialTheme.typography.bodySmall
                )
            }
        },
        confirmButton = {
            TextButton(onClick = {
                state.updateConfig(mapOf(KEY_UNIT to unit))
                onDismiss()
            }) { Text("Done") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}
