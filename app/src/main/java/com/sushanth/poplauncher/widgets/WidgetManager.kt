package com.sushanth.poplauncher.widgets

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.Context
import android.content.SharedPreferences
import android.os.Build
import androidx.core.content.edit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONObject

data class WidgetLayout(
    val key: String,
    val gridX: Int = 0,
    val gridY: Int = 0,
    val spanX: Int = WidgetManager.DEFAULT_SPAN_X,
    val spanY: Int = WidgetManager.DEFAULT_SPAN_Y,
    /** Stacking order when widgets overlap; higher draws on top. */
    val z: Int = 0
)

class WidgetManager(context: Context) {

    private val appContext = context.applicationContext
    private val appWidgetManager = AppWidgetManager.getInstance(appContext)

    private val prefs: SharedPreferences =
        appContext.getSharedPreferences(PREFS_WIDGETS, Context.MODE_PRIVATE)

    private val _pageWidgetIds = MutableStateFlow(loadPageWidgetIds())
    val pageWidgetIds: StateFlow<List<Int>> = _pageWidgetIds.asStateFlow()

    private val _widgetLayouts = MutableStateFlow<Map<String, WidgetLayout>>(loadWidgetLayouts())
    val widgetLayouts: StateFlow<Map<String, WidgetLayout>> = _widgetLayouts.asStateFlow()

    /** Widget page option: let widgets sit on top of each other (stacked with [WidgetLayout.z]). */
    private val _allowOverlap = MutableStateFlow(prefs.getBoolean(KEY_ALLOW_OVERLAP, false))
    val allowOverlap: StateFlow<Boolean> = _allowOverlap.asStateFlow()

    fun setAllowOverlap(allow: Boolean) {
        prefs.edit { putBoolean(KEY_ALLOW_OVERLAP, allow) }
        _allowOverlap.value = allow
    }

    private fun loadPageWidgetIds(): List<Int> {
        val raw = prefs.getString(KEY_PAGE_WIDGET_IDS, "") ?: ""
        if (raw.isEmpty()) return emptyList()
        val loadedIds = raw.split(",").asSequence().mapNotNull { it.trim().toIntOrNull() }.distinct().toList()
        
        // Clean up orphan widget IDs that no longer exist in the system to prevent crashes
        val validIds = loadedIds.filter { id ->
            appWidgetManager.getAppWidgetInfo(id) != null
        }
        
        if (validIds.size != loadedIds.size) {
            prefs.edit { putString(KEY_PAGE_WIDGET_IDS, validIds.joinToString(",")) }
        }
        
        return validIds
    }

    private fun loadWidgetLayouts(): Map<String, WidgetLayout> {
        val raw = prefs.getString(KEY_WIDGET_LAYOUTS, null) ?: return emptyMap()
        val gridVersion = prefs.getInt(KEY_GRID_VERSION, 1)
        val validAndroidKeys = _pageWidgetIds.value.mapTo(HashSet()) { "android:$it" }
        return runCatching {
            val json = JSONObject(raw)
            val map = mutableMapOf<String, WidgetLayout>()
            val keys = json.keys()
            val scale = if (gridVersion < CURRENT_GRID_VERSION) 2 else 1
            var prunedOrphans = false
            while (keys.hasNext()) {
                val k = keys.next()
                if (k.startsWith("android:") && !validAndroidKeys.contains(k)) {
                    prunedOrphans = true
                    continue
                }
                val obj = json.getJSONObject(k)
                map[k] = WidgetLayout(
                    key = k,
                    gridX = (obj.optInt("gridX", 0) * scale).coerceIn(0, GRID_COLUMNS - 1),
                    gridY = (obj.optInt("gridY", 0) * scale).coerceIn(0, GRID_ROWS - 1),
                    spanX = (obj.optInt("spanX", DEFAULT_SPAN_X / scale) * scale).coerceIn(1, GRID_COLUMNS),
                    spanY = (obj.optInt("spanY", DEFAULT_SPAN_Y / scale) * scale).coerceIn(1, GRID_ROWS),
                    z = obj.optInt("z", 0)
                )
            }
            if (gridVersion < CURRENT_GRID_VERSION || prunedOrphans) {
                prefs.edit { putInt(KEY_GRID_VERSION, CURRENT_GRID_VERSION) }
                saveWidgetLayouts(map)
            }
            map
        }.getOrDefault(emptyMap())
    }

    fun findBestFitSlot(
        spanX: Int = DEFAULT_SPAN_X,
        spanY: Int = DEFAULT_SPAN_Y,
        existingLayouts: Map<String, WidgetLayout> = _widgetLayouts.value,
        excludeKey: String? = null
    ): Pair<Int, Int> {
        return Companion.findBestFitSlot(spanX, spanY, existingLayouts, excludeKey)
    }

    /** Rough cell size before the widget page has been measured; the page re-clamps with real sizes. */
    private fun estimatedCellSizeDp(): Pair<Float, Float> {
        val config = appContext.resources.configuration
        val widthDp = (config.screenWidthDp - PAGE_PADDING_DP * 2).coerceAtLeast(200)
        val heightDp = (config.screenHeightDp - PAGE_PADDING_DP * 2 - SYSTEM_BARS_ESTIMATE_DP).coerceAtLeast(300)
        return Pair(widthDp.toFloat() / GRID_COLUMNS, heightDp.toFloat() / GRID_ROWS)
    }

    private fun computeInitialSpan(info: AppWidgetProviderInfo?): Pair<Int, Int> {
        if (info == null) return Pair(DEFAULT_SPAN_X, DEFAULT_SPAN_Y)
        val (cellW, cellH) = estimatedCellSizeDp()
        val limits = WidgetSizing.limitsFor(sizeSpecFor(info, appContext.resources.displayMetrics.density), cellW, cellH)
        return Pair(limits.defaultSpanX, limits.defaultSpanY)
    }

    fun addPageWidget(appWidgetId: Int) {
        val current = _pageWidgetIds.value.toMutableList()
        if (!current.contains(appWidgetId)) {
            current.add(appWidgetId)
            savePageWidgetIds(current)
            val key = "android:$appWidgetId"
            if (!_widgetLayouts.value.containsKey(key)) {
                val info = appWidgetManager.getAppWidgetInfo(appWidgetId)
                val (initialSpanX, initialSpanY) = computeInitialSpan(info)
                val pageLayouts = _widgetLayouts.value.filterKeys { !it.startsWith(HOME_PREFIX) }
                val (gx, gy) = findBestFitSlot(initialSpanX, initialSpanY, pageLayouts, excludeKey = key)
                updateWidgetLayout(key, gx, gy, initialSpanX, initialSpanY, z = WidgetLayers.topZ(pageLayouts.values))
            }
        }
    }

    fun removePageWidget(appWidgetId: Int, appWidgetHost: LauncherAppWidgetHost) {
        val current = _pageWidgetIds.value.toMutableList()
        if (current.remove(appWidgetId)) {
            try {
                appWidgetHost.deleteAppWidgetId(appWidgetId)
            } catch (_: Exception) {}
            savePageWidgetIds(current)
            removeLayout("android:$appWidgetId")
        }
    }

    fun updateWidgetLayout(key: String, gridX: Int, gridY: Int, spanX: Int, spanY: Int, z: Int? = null) {
        val current = _widgetLayouts.value.toMutableMap()
        current[key] = sanitized(WidgetLayout(key, gridX, gridY, spanX, spanY, z ?: current[key]?.z ?: 0))
        saveWidgetLayouts(current)
    }

    /** Saves several layouts at once (a move plus the layer renumbering it caused, for example). */
    fun updateLayouts(layouts: Collection<WidgetLayout>) {
        if (layouts.isEmpty()) return
        val current = _widgetLayouts.value.toMutableMap()
        layouts.forEach { current[it.key] = sanitized(it) }
        saveWidgetLayouts(current)
    }

    private fun sanitized(layout: WidgetLayout): WidgetLayout {
        val spanX = layout.spanX
        val spanY = layout.spanY
        val gridX = layout.gridX
        val gridY = layout.gridY
        val safeSpanX = spanX.coerceIn(1, GRID_COLUMNS)
        val safeSpanY = spanY.coerceIn(1, GRID_ROWS)
        val safeGridX = gridX.coerceIn(0, (GRID_COLUMNS - safeSpanX).coerceAtLeast(0))
        val safeGridY = gridY.coerceIn(0, (GRID_ROWS - safeSpanY).coerceAtLeast(0))
        return layout.copy(gridX = safeGridX, gridY = safeGridY, spanX = safeSpanX, spanY = safeSpanY)
    }

    fun removeLayout(key: String) {
        val current = _widgetLayouts.value.toMutableMap()
        if (current.remove(key) != null) {
            saveWidgetLayouts(current)
        }
    }

    private fun savePageWidgetIds(ids: List<Int>) {
        prefs.edit { putString(KEY_PAGE_WIDGET_IDS, ids.joinToString(",")) }
        _pageWidgetIds.value = ids
    }

    private fun saveWidgetLayouts(map: Map<String, WidgetLayout>) {
        val root = JSONObject()
        map.forEach { (k, layout) ->
            val obj = JSONObject().apply {
                put("gridX", layout.gridX)
                put("gridY", layout.gridY)
                put("spanX", layout.spanX)
                put("spanY", layout.spanY)
                put("z", layout.z)
            }
            root.put(k, obj)
        }
        prefs.edit { putString(KEY_WIDGET_LAYOUTS, root.toString()) }
        _widgetLayouts.value = map
    }

    companion object {
        const val GRID_COLUMNS = 8
        const val GRID_ROWS = 12
        const val DEFAULT_SPAN_X = 8
        const val DEFAULT_SPAN_Y = 4

        private const val PREFS_WIDGETS = "pop_launcher_widgets_v2"
        private const val KEY_PAGE_WIDGET_IDS = "page_widget_ids"
        private const val KEY_WIDGET_LAYOUTS = "widget_layouts"
        private const val KEY_GRID_VERSION = "grid_version"
        private const val KEY_ALLOW_OVERLAP = "allow_overlap"

        /** Layout keys for widgets placed on the home screen grid (separate from the widget page). */
        const val HOME_PREFIX = "home:"
        fun homeKeyFor(builtinId: String) = "$HOME_PREFIX$builtinId"
        private const val CURRENT_GRID_VERSION = 2
        private const val PAGE_PADDING_DP = 12
        private const val SYSTEM_BARS_ESTIMATE_DP = 72

        /** Reads a provider's declared size rules (px) into dp values for [WidgetSizing]. */
        fun sizeSpecFor(info: AppWidgetProviderInfo, density: Float): WidgetSizeSpec {
            val d = density.coerceAtLeast(1f)
            val isS = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
            return WidgetSizeSpec(
                minWidthDp = info.minWidth / d,
                minHeightDp = info.minHeight / d,
                minResizeWidthDp = info.minResizeWidth / d,
                minResizeHeightDp = info.minResizeHeight / d,
                maxResizeWidthDp = if (isS) info.maxResizeWidth / d else 0f,
                maxResizeHeightDp = if (isS) info.maxResizeHeight / d else 0f,
                targetCellWidth = if (isS) info.targetCellWidth else 0,
                targetCellHeight = if (isS) info.targetCellHeight else 0,
                resizableHorizontally = (info.resizeMode and AppWidgetProviderInfo.RESIZE_HORIZONTAL) != 0,
                resizableVertically = (info.resizeMode and AppWidgetProviderInfo.RESIZE_VERTICAL) != 0
            )
        }

        fun findBestFitSlot(
            spanX: Int = DEFAULT_SPAN_X,
            spanY: Int = DEFAULT_SPAN_Y,
            existingLayouts: Map<String, WidgetLayout> = emptyMap(),
            excludeKey: String? = null
        ): Pair<Int, Int> {
            val safeSpanX = spanX.coerceIn(1, GRID_COLUMNS)
            val safeSpanY = spanY.coerceIn(1, GRID_ROWS)

            // 8x12 grid representing occupied cells
            val occupied = Array(GRID_COLUMNS) { BooleanArray(GRID_ROWS) }
            for ((key, layout) in existingLayouts) {
                if (key == excludeKey) continue
                val startX = layout.gridX.coerceIn(0, GRID_COLUMNS - 1)
                val startY = layout.gridY.coerceIn(0, GRID_ROWS - 1)
                val endX = (startX + layout.spanX).coerceAtMost(GRID_COLUMNS)
                val endY = (startY + layout.spanY).coerceAtMost(GRID_ROWS)
                for (x in startX until endX) {
                    for (y in startY until endY) {
                        occupied[x][y] = true
                    }
                }
            }

            val maxY = (GRID_ROWS - safeSpanY).coerceAtLeast(0)
            val maxX = (GRID_COLUMNS - safeSpanX).coerceAtLeast(0)

            // Find first completely free rectangle
            for (y in 0..maxY) {
                for (x in 0..maxX) {
                    var canFit = true
                    for (checkX in x until (x + safeSpanX)) {
                        for (checkY in y until (y + safeSpanY)) {
                            if (occupied[checkX][checkY]) {
                                canFit = false
                                break
                            }
                        }
                        if (!canFit) break
                    }
                    if (canFit) {
                        return Pair(x, y)
                    }
                }
            }

            // Fallback: least overlap slot
            var bestScore = Int.MAX_VALUE
            var bestCoord = Pair(0, 0)
            for (y in 0..maxY) {
                for (x in 0..maxX) {
                    var collisionCount = 0
                    for (checkX in x until (x + safeSpanX)) {
                        for (checkY in y until (y + safeSpanY)) {
                            if (occupied[checkX][checkY]) collisionCount++
                        }
                    }
                    if (collisionCount < bestScore) {
                        bestScore = collisionCount
                        bestCoord = Pair(x, y)
                    }
                }
            }
            return bestCoord
        }
    }
}
