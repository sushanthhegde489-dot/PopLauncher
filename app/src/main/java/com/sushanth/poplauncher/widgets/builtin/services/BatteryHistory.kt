package com.sushanth.poplauncher.widgets.builtin.services

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import androidx.core.content.ContextCompat
import androidx.core.content.edit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** One battery reading. */
data class BatterySample(val time: Long, val level: Int, val charging: Boolean)

/**
 * Keeps the last 24 hours of battery level for the Battery widget's graph. Android has no
 * public battery history, so the launcher records it itself while it is running (a home app
 * almost always is). Samples stay on the phone.
 */
object BatteryHistory {
    private const val PREFS = "builtin_battery_history"
    private const val KEY = "samples"
    const val WINDOW_MS = 24 * 3_600_000L
    private const val MIN_GAP_MS = 15 * 60_000L
    private const val MAX_SAMPLES = 800

    private val _samples = MutableStateFlow<List<BatterySample>>(emptyList())
    val samples: StateFlow<List<BatterySample>> = _samples.asStateFlow()

    @Volatile private var started = false

    /** Starts recording (safe to call many times). */
    fun start(context: Context) {
        if (started) return
        synchronized(this) {
            if (started) return
            started = true
        }
        val app = context.applicationContext
        val prefs = app.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        _samples.value = decode(prefs.getString(KEY, null))
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(c: Context?, intent: Intent?) {
                intent ?: return
                val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
                val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, 100).coerceAtLeast(1)
                if (level < 0) return
                val status = intent.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
                val charging = status == BatteryManager.BATTERY_STATUS_CHARGING || status == BatteryManager.BATTERY_STATUS_FULL
                val next = record(_samples.value, BatterySample(System.currentTimeMillis(), level * 100 / scale, charging))
                if (next !== _samples.value) {
                    _samples.value = next
                    prefs.edit { putString(KEY, encode(next)) }
                }
            }
        }
        // The sticky broadcast delivers the current state straight away, then every change.
        runCatching {
            ContextCompat.registerReceiver(app, receiver, IntentFilter(Intent.ACTION_BATTERY_CHANGED), ContextCompat.RECEIVER_NOT_EXPORTED)
        }
    }

    /**
     * Adds [sample] when the level or charging state changed, or every 15 minutes, and drops
     * readings older than 24 hours (keeping one just before the window so the graph starts at
     * its left edge). Returns the same list when nothing was added.
     */
    fun record(samples: List<BatterySample>, sample: BatterySample): List<BatterySample> {
        val last = samples.lastOrNull()
        if (last != null && last.level == sample.level && last.charging == sample.charging &&
            sample.time - last.time < MIN_GAP_MS && sample.time >= last.time
        ) return samples
        val cutoff = sample.time - WINDOW_MS
        val kept = samples.filter { it.time <= sample.time }
        val firstInside = kept.indexOfFirst { it.time >= cutoff }
        val trimmed = when {
            firstInside < 0 -> kept.takeLast(1)
            firstInside > 0 -> kept.drop(firstInside - 1)
            else -> kept
        }
        return (trimmed + sample).takeLast(MAX_SAMPLES)
    }

    /**
     * Rough time left on battery, from how fast the level dropped since the phone was last
     * unplugged (looking back at most 6 hours). Null while charging or without enough data.
     */
    fun estimateRemainingMs(samples: List<BatterySample>, now: Long): Long? {
        val last = samples.lastOrNull() ?: return null
        if (last.charging) return null
        val since = now - 6 * 3_600_000L
        val run = samples.takeLastWhile { !it.charging && it.time >= since }
        if (run.size < 2) return null
        val first = run.first()
        val drop = first.level - last.level
        val elapsed = last.time - first.time
        if (drop < 2 || elapsed < 20 * 60_000L) return null
        val msPerPercent = elapsed.toDouble() / drop
        return (last.level * msPerPercent).toLong()
    }

    internal fun encode(list: List<BatterySample>): String =
        list.joinToString(";") { "${it.time / 1000}:${it.level}:${if (it.charging) 1 else 0}" }

    internal fun decode(raw: String?): List<BatterySample> =
        raw.orEmpty().split(';').mapNotNull { part ->
            val f = part.split(':')
            if (f.size != 3) return@mapNotNull null
            val t = f[0].toLongOrNull() ?: return@mapNotNull null
            val l = f[1].toIntOrNull() ?: return@mapNotNull null
            BatterySample(t * 1000, l.coerceIn(0, 100), f[2] == "1")
        }
}
