package com.sushanth.poplauncher.widgets

import com.sushanth.poplauncher.widgets.builtin.services.BatteryHistory
import com.sushanth.poplauncher.widgets.builtin.services.BatterySample
import com.sushanth.poplauncher.widgets.builtin.services.WeatherRepository
import com.sushanth.poplauncher.widgets.builtin.types.addToHours
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class WidgetDataTest {
    private val min = 60_000L
    private val hour = 60 * min

    @Test
    fun batteryRecordSkipsUnchangedReadingsWithin15Minutes() {
        val start = listOf(BatterySample(0, 80, false))
        assertSame(start, BatteryHistory.record(start, BatterySample(5 * min, 80, false)))
        assertEquals(2, BatteryHistory.record(start, BatterySample(5 * min, 79, false)).size)
        assertEquals(2, BatteryHistory.record(start, BatterySample(16 * min, 80, false)).size)
        assertEquals(2, BatteryHistory.record(start, BatterySample(1 * min, 80, true)).size)
    }

    @Test
    fun batteryRecordDropsOldSamplesButKeepsOneBeforeTheWindow() {
        val now = 30 * hour
        val samples = (0..29).map { BatterySample(it * hour, 100 - it, false) }
        val result = BatteryHistory.record(samples, BatterySample(now, 60, false))
        val cutoff = now - BatteryHistory.WINDOW_MS
        assertEquals(1, result.count { it.time < cutoff })
        assertEquals(now, result.last().time)
    }

    @Test
    fun batteryEstimateUsesDrainSinceUnplugged() {
        // 1% every 10 minutes for 2 hours, now at 50%: about 500 minutes left.
        val samples = (0..12).map { BatterySample(it * 10 * min, 62 - it, false) }
        val left = BatteryHistory.estimateRemainingMs(samples, 120 * min)!!
        assertTrue("got ${left / min} min", left / min in 490..510)
    }

    @Test
    fun batteryEstimateIsNullWhileChargingOrWithoutData() {
        assertNull(BatteryHistory.estimateRemainingMs(listOf(BatterySample(0, 50, true)), 0))
        assertNull(BatteryHistory.estimateRemainingMs(listOf(BatterySample(0, 50, false)), 0))
        // Tiny drop over a short time isn't enough to guess from.
        val short = listOf(BatterySample(0, 50, false), BatterySample(5 * min, 49, false))
        assertNull(BatteryHistory.estimateRemainingMs(short, 5 * min))
    }

    @Test
    fun batterySamplesRoundTrip() {
        val samples = listOf(BatterySample(1_000_000_000L, 55, false), BatterySample(1_000_900_000L, 56, true))
        assertEquals(samples, BatteryHistory.decode(BatteryHistory.encode(samples)))
        assertEquals(emptyList<BatterySample>(), BatteryHistory.decode("garbage;1:2"))
    }

    @Test
    fun addToHoursSplitsAcrossHourBoundaries() {
        val byHour = LongArray(24)
        addToHours(byHour, 0, 9 * hour + 50 * min, 11 * hour + 10 * min)
        assertEquals(10 * min, byHour[9])
        assertEquals(hour, byHour[10])
        assertEquals(10 * min, byHour[11])
        assertEquals(80 * min, byHour.sum())
    }

    @Test
    fun parsesFullForecast() {
        val body = """
            {"current":{"time":"2026-10-31T10:15","temperature_2m":11.2,"apparent_temperature":9.1,
              "relative_humidity_2m":92,"wind_speed_10m":7.4,"weather_code":2,"is_day":1},
             "hourly":{"time":["2026-10-31T09:00","2026-10-31T10:00","2026-10-31T11:00"],
               "temperature_2m":[10.0,11.0,12.0],"weather_code":[3,2,1],"precipitation_probability":[5,10,null]},
             "daily":{"time":["2026-10-31","2026-11-01"],"weather_code":[2,61],
               "temperature_2m_max":[15.0,14.0],"temperature_2m_min":[10.0,9.0],
               "sunrise":["2026-10-31T06:58","2026-11-01T07:00"],"sunset":["2026-10-31T16:32","2026-11-01T16:30"],
               "uv_index_max":[2.1,1.0],"precipitation_probability_max":[20,80]}}
        """.trimIndent()
        val d = assertNotNullAnd(WeatherRepository.parseForecast(body, 42L))
        assertEquals(11.2, d.temperatureC, 0.01)
        assertEquals(9.1, d.feelsLikeC!!, 0.01)
        assertEquals(92, d.humidity)
        assertEquals(20, d.rainChance)
        assertEquals("06:58", d.sunrise)
        assertEquals("16:32", d.sunset)
        // Hourly starts at the current hour, not midnight.
        assertEquals(listOf(10, 11), d.hourly.map { it.hour })
        assertNull(d.hourly[1].rainChance)
        assertEquals(2, d.daily.size)
        assertEquals(61, d.daily[1].code)
        assertEquals(42L, d.fetchedAt)
    }

    @Test
    fun parsesCurrentOnlyForecast() {
        val d = WeatherRepository.parseForecast("""{"current":{"temperature_2m":3.0,"weather_code":0}}""", 0)!!
        assertEquals(3.0, d.temperatureC, 0.01)
        assertTrue(d.hourly.isEmpty() && d.daily.isEmpty())
        assertNull(WeatherRepository.parseForecast("not json", 0))
    }

    private fun <T> assertNotNullAnd(value: T?): T {
        assertNotNull(value)
        return value!!
    }
}
