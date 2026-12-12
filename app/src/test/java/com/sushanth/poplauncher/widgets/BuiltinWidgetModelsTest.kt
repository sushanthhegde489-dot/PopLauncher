package com.sushanth.poplauncher.widgets

import com.sushanth.poplauncher.widgets.builtin.BuiltinWidget
import com.sushanth.poplauncher.widgets.builtin.BuiltinWidgetStyle
import com.sushanth.poplauncher.widgets.builtin.BuiltinWidgetType
import com.sushanth.poplauncher.widgets.builtin.DotMatrixFont
import com.sushanth.poplauncher.widgets.builtin.formatMinutes
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BuiltinWidgetModelsTest {

    @Test
    fun widgetListRoundTripsThroughJson() {
        val widgets = listOf(
            BuiltinWidget("a", BuiltinWidgetType.WEATHER, BuiltinWidgetStyle.STANDARD, mapOf("cityName" to "Bengaluru", "lat" to "12.97")),
            BuiltinWidget("b", BuiltinWidgetType.PEDOMETER, BuiltinWidgetStyle.NOTHING)
        )
        assertEquals(widgets, BuiltinWidget.listFromJson(BuiltinWidget.listToJson(widgets)))
    }

    @Test
    fun unknownTypesAndBadJsonAreSkipped() {
        assertEquals(emptyList<BuiltinWidget>(), BuiltinWidget.listFromJson("not json"))
        val raw = """[{"id":"x","type":"NOT_A_WIDGET"},{"id":"y","type":"BATTERY"}]"""
        val parsed = BuiltinWidget.listFromJson(raw)
        assertEquals(1, parsed.size)
        assertEquals(BuiltinWidgetStyle.NOTHING, parsed[0].style) // default style
    }

    @Test
    fun layoutKeysArePrefixed() {
        assertEquals("builtin:abc", BuiltinWidget.layoutKeyFor("abc"))
    }

    @Test
    fun spansFitTheGrid() {
        BuiltinWidgetType.entries.forEach {
            assertTrue(it.name, it.minSpanX in 1..it.defaultSpanX && it.defaultSpanX <= WidgetManager.GRID_COLUMNS)
            assertTrue(it.name, it.minSpanY in 1..it.defaultSpanY && it.defaultSpanY <= WidgetManager.GRID_ROWS)
        }
    }

    @Test
    fun dotMatrixGlyphsAreWellFormed() {
        val chars = "0123456789ABCDEFGHIJKLMNOPQRSTUVWXYZ:.,-+/%°!?' "
        chars.forEach { c ->
            val g = DotMatrixFont.glyph(c)
            assertEquals("rows for '$c'", DotMatrixFont.ROWS, g.size)
            g.forEach { row -> assertEquals("cols for '$c'", DotMatrixFont.COLS, row.length) }
        }
    }

    @Test
    fun minutesFormat() {
        assertEquals("42m", formatMinutes(42))
        assertEquals("3h 05m", formatMinutes(185))
        assertEquals("0m", formatMinutes(-5))
    }
}
