package com.sushanth.poplauncher.widgets.builtin

import android.content.Context
import androidx.core.content.edit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.io.File
import java.util.UUID

/** Stores the built-in widgets placed on the widget page or the home screen. */
class BuiltinWidgetRepository(context: Context) {
    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    private val _widgets = MutableStateFlow(BuiltinWidget.listFromJson(prefs.getString(KEY_WIDGETS, null)))
    val widgets: StateFlow<List<BuiltinWidget>> = _widgets.asStateFlow()

    fun add(
        type: BuiltinWidgetType,
        style: BuiltinWidgetStyle,
        config: Map<String, String> = emptyMap(),
        onHome: Boolean = false
    ): BuiltinWidget {
        val widget = BuiltinWidget(UUID.randomUUID().toString(), type, style, config, onHome)
        save(_widgets.value + widget)
        return widget
    }

    fun remove(id: String) {
        save(_widgets.value.filterNot { it.id == id })
        // Photos copied in for Photos / Collector widgets live in a per-widget folder.
        runCatching { widgetFilesDir(appContext, id).deleteRecursively() }
    }

    fun setStyle(id: String, style: BuiltinWidgetStyle) = update(id) { it.copy(style = style) }

    /** Moves a widget between the home screen and the widget page. */
    fun setOnHome(id: String, onHome: Boolean) = update(id) { it.copy(onHome = onHome) }

    fun updateConfig(id: String, changes: Map<String, String?>) = update(id) { w ->
        val next = w.config.toMutableMap()
        changes.forEach { (k, v) -> if (v == null) next.remove(k) else next[k] = v }
        w.copy(config = next)
    }

    private fun update(id: String, transform: (BuiltinWidget) -> BuiltinWidget) {
        save(_widgets.value.map { if (it.id == id) transform(it) else it })
    }

    private fun save(list: List<BuiltinWidget>) {
        prefs.edit { putString(KEY_WIDGETS, BuiltinWidget.listToJson(list)) }
        _widgets.value = list
    }

    companion object {
        private const val PREFS = "pop_launcher_builtin_widgets"
        private const val KEY_WIDGETS = "widgets"

        /** Private folder for files a widget owns (copied photos). Removed with the widget. */
        fun widgetFilesDir(context: Context, widgetId: String): File =
            File(context.filesDir, "builtin_widgets/$widgetId").apply { mkdirs() }
    }
}
