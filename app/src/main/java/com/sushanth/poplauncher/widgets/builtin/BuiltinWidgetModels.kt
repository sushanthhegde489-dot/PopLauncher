package com.sushanth.poplauncher.widgets.builtin

import org.json.JSONArray
import org.json.JSONObject

/** Visual style for a built-in widget. Works on every phone, not only Nothing devices. */
enum class BuiltinWidgetStyle(val label: String) {
    NOTHING("Nothing style"),
    STANDARD("Standard style")
}

/**
 * Widgets drawn by PopLauncher itself (inspired by Nothing OS widgets).
 * Spans are on the launcher's 8x12 fine grid (2x2 fine cells = 1 standard launcher cell).
 */
enum class BuiltinWidgetType(
    val label: String,
    val description: String,
    val defaultSpanX: Int,
    val defaultSpanY: Int,
    val minSpanX: Int,
    val minSpanY: Int,
    /** True when the widget has a settings dialog (city, date, photos, mode...). */
    val configurable: Boolean = false,
    /** Kept only so widgets saved before a merge still load; not offered in the picker. */
    val hiddenFromPicker: Boolean = false
) {
    AWAY_TIME("Away time", "How long you've been away from your phone today", 4, 4, 4, 2),
    BATTERY("Battery", "Battery level and charging state", 4, 2, 2, 2),
    COLLECTOR("Photos", "Your photos as a slideshow: swipe, or let it move on by itself", 4, 4, 2, 2, configurable = true),
    COMPASS("Compass", "Live compass heading", 4, 4, 2, 2),
    COUNTDOWN("Countdown", "Days left until a date you choose", 4, 2, 2, 2, configurable = true),
    MUSIC("Music player", "Control what's playing", 8, 2, 4, 2),
    PEDOMETER("Pedometer", "Steps taken today", 4, 2, 2, 2, configurable = true),
    /** Old single-photo widget, merged into [COLLECTOR]. Saved ones render as the carousel. */
    PHOTOS("Photos", "Show photos you pick", 4, 4, 2, 2, configurable = true, hiddenFromPicker = true),
    QUICK_LOOK("Quick look", "Date, weather and your next event at a glance", 8, 2, 6, 2, configurable = true),
    QUICK_SETTINGS("Quick settings", "Flashlight, Wi-Fi, Bluetooth and Do not disturb", 8, 2, 4, 2),
    RECORDER("Recorder", "Record system audio, or system audio plus surroundings", 4, 2, 4, 2, configurable = true),
    SCREEN_TIME("Screen time", "Today's screen time and top apps", 4, 4, 4, 2),
    WEATHER("Weather", "Current weather and today's range", 4, 2, 2, 2, configurable = true);

    companion object {
        fun fromName(name: String?): BuiltinWidgetType? = entries.firstOrNull { it.name == name }
    }
}

data class BuiltinWidget(
    val id: String,
    val type: BuiltinWidgetType,
    val style: BuiltinWidgetStyle = BuiltinWidgetStyle.NOTHING,
    /** Small per-widget settings (city, target date, mode...). */
    val config: Map<String, String> = emptyMap(),
    /** True when placed on the home screen instead of the widget page. */
    val onHome: Boolean = false
) {
    val layoutKey: String get() = layoutKeyFor(id)

    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id)
        put("type", type.name)
        put("style", style.name)
        put("config", JSONObject(config as Map<*, *>))
        put("onHome", onHome)
    }

    companion object {
        const val LAYOUT_PREFIX = "builtin:"
        fun layoutKeyFor(id: String) = "$LAYOUT_PREFIX$id"

        fun fromJson(obj: JSONObject): BuiltinWidget? {
            val type = BuiltinWidgetType.fromName(obj.optString("type")) ?: return null
            val id = obj.optString("id").ifBlank { return null }
            val style = BuiltinWidgetStyle.entries.firstOrNull { it.name == obj.optString("style") }
                ?: BuiltinWidgetStyle.NOTHING
            val configObj = obj.optJSONObject("config")
            val config = buildMap {
                configObj?.keys()?.forEach { key -> put(key, configObj.optString(key)) }
            }
            return BuiltinWidget(id, type, style, config, onHome = obj.optBoolean("onHome", false))
        }

        fun listToJson(list: List<BuiltinWidget>): String =
            JSONArray().apply { list.forEach { put(it.toJson()) } }.toString()

        fun listFromJson(raw: String?): List<BuiltinWidget> {
            if (raw.isNullOrBlank()) return emptyList()
            return runCatching {
                val arr = JSONArray(raw)
                (0 until arr.length()).mapNotNull { i -> arr.optJSONObject(i)?.let(::fromJson) }
            }.getOrDefault(emptyList())
        }
    }
}
