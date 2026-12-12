package com.sushanth.poplauncher.widgets.builtin.types

import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.os.Build

// UsageEvents.Event constants (SCREEN_NON_INTERACTIVE / KEYGUARD_SHOWN API 28, DEVICE_SHUTDOWN API 29);
// on older versions these events never appear, so matching the raw values is safe.
private const val SCREEN_OFF_EVENT = 16
private const val KEYGUARD_SHOWN_EVENT = 17
private const val DEVICE_SHUTDOWN_EVENT = 26
private const val SCREEN_ON_EVENT = 15
private const val HOUR_MS = 3_600_000L

/** Adds the time between [from] and [to] to per-hour buckets counted from [dayStart]. */
internal fun addToHours(byHour: LongArray, dayStart: Long, from: Long, to: Long) {
    var t = from.coerceAtLeast(dayStart)
    while (t < to) {
        val h = ((t - dayStart) / HOUR_MS).toInt()
        if (h !in byHour.indices) break
        val hourEnd = dayStart + (h + 1) * HOUR_MS
        val until = minOf(hourEnd, to)
        byHour[h] += until - t
        t = until
    }
}

internal data class ScreenTimeData(
    val totalMs: Long,
    /** Most used apps first, up to 12. */
    val topApps: List<Pair<String, Long>>,
    /** Foreground time in each hour of the day (24 entries). */
    val byHour: List<Long> = List(24) { 0L },
    /** Times the screen was turned on (Android 9+). */
    val pickups: Int = 0
)

internal data class AwayData(
    val awayMs: Long,
    val longestBreakMs: Long,
    /** Fraction (0..1) of each elapsed hour today spent with the screen off. */
    val awayByHour: List<Float>,
    val pickups: Int = 0,
    /** Screen-off stretches of 15 minutes or more. */
    val longBreaks: Int = 0
)

private fun defaultHomePackage(context: Context): String? = runCatching {
    context.packageManager.resolveActivity(
        Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME), 0
    )?.activityInfo?.packageName
}.getOrNull()

/** Foreground time per app today, from resume/pause events. Blocking: call off the main thread. */
internal fun loadScreenTime(context: Context, start: Long, end: Long): ScreenTimeData? = runCatching {
    val usm = context.getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager
    val ignored = setOfNotNull(context.packageName, defaultHomePackage(context))
    val events = usm.queryEvents(start, end)
    val event = UsageEvents.Event()
    val totals = HashMap<String, Long>()
    @Suppress("DEPRECATION")
    val resumed = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) UsageEvents.Event.ACTIVITY_RESUMED else UsageEvents.Event.MOVE_TO_FOREGROUND
    @Suppress("DEPRECATION")
    val paused = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) UsageEvents.Event.ACTIVITY_PAUSED else UsageEvents.Event.MOVE_TO_BACKGROUND
    // Only one app is in front at a time. Resume/pause events are per activity and some never get
    // a matching pause, so track a single current app and close it on switch, pause or screen off.
    var currentPkg: String? = null
    var currentStart = 0L
    val byHour = LongArray(24)
    var pickups = 0
    fun close(at: Long) {
        val pkg = currentPkg ?: return
        totals[pkg] = (totals[pkg] ?: 0L) + (at - currentStart).coerceAtLeast(0)
        if (pkg !in ignored) addToHours(byHour, start, currentStart, at)
        currentPkg = null
    }
    while (events.hasNextEvent()) {
        events.getNextEvent(event)
        val pkg = event.packageName
        when (event.eventType) {
            resumed -> if (pkg != null && pkg != currentPkg) {
                close(event.timeStamp)
                currentPkg = pkg
                currentStart = event.timeStamp
            }
            paused -> if (pkg == currentPkg) close(event.timeStamp)
            SCREEN_OFF_EVENT, KEYGUARD_SHOWN_EVENT, DEVICE_SHUTDOWN_EVENT -> close(event.timeStamp)
            SCREEN_ON_EVENT -> pickups++
        }
    }
    close(end)
    val filtered = totals.filterKeys { it !in ignored }
    ScreenTimeData(
        totalMs = filtered.values.sum().coerceAtMost(end - start),
        topApps = filtered.entries.sortedByDescending { it.value }.take(12).map { it.key to it.value },
        byHour = byHour.toList(),
        pickups = pickups
    )
}.getOrNull()

/** Time today with the screen off, from screen on/off events (Android 9+). */
internal fun loadAwayTime(context: Context, start: Long, end: Long): AwayData? {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) return null
    return runCatching {
        val usm = context.getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager
        val events = usm.queryEvents(start, end)
        val event = UsageEvents.Event()
        // Collect screen-off intervals. If the first event of the day is "screen on", the phone was
        // off since midnight.
        val offIntervals = mutableListOf<LongRange>()
        var offSince: Long? = null
        var sawAny = false
        var pickups = 0
        while (events.hasNextEvent()) {
            events.getNextEvent(event)
            when (event.eventType) {
                UsageEvents.Event.SCREEN_NON_INTERACTIVE -> {
                    sawAny = true
                    if (offSince == null) offSince = event.timeStamp
                }
                UsageEvents.Event.SCREEN_INTERACTIVE -> {
                    pickups++
                    val from = offSince ?: if (!sawAny) start else null
                    sawAny = true
                    if (from != null) offIntervals += from until event.timeStamp
                    offSince = null
                }
            }
        }
        offSince?.let { offIntervals += it until end }

        val hours = ((end - start) / 3_600_000L + 1).toInt().coerceIn(1, 24)
        val awayByHour = List(hours) { h ->
            val hStart = start + h * 3_600_000L
            val hEnd = minOf(hStart + 3_600_000L, end)
            if (hEnd <= hStart) 0f else {
                val overlap = offIntervals.sumOf { r ->
                    (minOf(r.last, hEnd) - maxOf(r.first, hStart)).coerceAtLeast(0)
                }
                (overlap.toFloat() / (hEnd - hStart)).coerceIn(0f, 1f)
            }
        }
        AwayData(
            awayMs = offIntervals.sumOf { it.last - it.first },
            longestBreakMs = offIntervals.maxOfOrNull { it.last - it.first } ?: 0L,
            awayByHour = awayByHour,
            pickups = pickups,
            longBreaks = offIntervals.count { it.last - it.first >= 15 * 60_000L }
        )
    }.getOrNull()
}
