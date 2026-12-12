package com.sushanth.poplauncher.widgets.builtin

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.sushanth.poplauncher.widgets.builtin.types.AwayTimeWidget
import com.sushanth.poplauncher.widgets.builtin.types.BatteryWidget
import com.sushanth.poplauncher.widgets.builtin.types.CollectorConfigDialog
import com.sushanth.poplauncher.widgets.builtin.types.CollectorWidget
import com.sushanth.poplauncher.widgets.builtin.types.CompassWidget
import com.sushanth.poplauncher.widgets.builtin.types.CountdownConfigDialog
import com.sushanth.poplauncher.widgets.builtin.types.CountdownWidget
import com.sushanth.poplauncher.widgets.builtin.types.MusicWidget
import com.sushanth.poplauncher.widgets.builtin.types.PedometerConfigDialog
import com.sushanth.poplauncher.widgets.builtin.types.PedometerWidget
import com.sushanth.poplauncher.widgets.builtin.types.QuickLookWidget
import com.sushanth.poplauncher.widgets.builtin.types.QuickSettingsWidget
import com.sushanth.poplauncher.widgets.builtin.types.RecorderConfigDialog
import com.sushanth.poplauncher.widgets.builtin.types.RecorderWidget
import com.sushanth.poplauncher.widgets.builtin.types.ScreenTimeWidget
import com.sushanth.poplauncher.widgets.builtin.types.WeatherConfigDialog
import com.sushanth.poplauncher.widgets.builtin.types.WeatherWidget

/** Renders one built-in widget, edge to edge in its grid cells. */
@Composable
fun BuiltinWidgetView(
    widget: BuiltinWidget,
    widthDp: Float,
    heightDp: Float,
    updateConfig: (Map<String, String?>) -> Unit,
    modifier: Modifier = Modifier
) {
    val state = BuiltinWidgetState(widget, widthDp, heightDp, updateConfig)
    val edgeToEdge = widget.type == BuiltinWidgetType.PHOTOS || widget.type == BuiltinWidgetType.COLLECTOR
    BuiltinWidgetCard(style = widget.style, modifier = modifier, contentPadding = if (edgeToEdge) 0.dp else 14.dp,
        scale = state.scale
    ) {
        when (widget.type) {
            BuiltinWidgetType.AWAY_TIME -> AwayTimeWidget(state)
            BuiltinWidgetType.BATTERY -> BatteryWidget(state)
            BuiltinWidgetType.COLLECTOR -> CollectorWidget(state)
            BuiltinWidgetType.COMPASS -> CompassWidget(state)
            BuiltinWidgetType.COUNTDOWN -> CountdownWidget(state)
            BuiltinWidgetType.MUSIC -> MusicWidget(state)
            BuiltinWidgetType.PEDOMETER -> PedometerWidget(state)
            BuiltinWidgetType.PHOTOS -> CollectorWidget(state) // merged into the carousel
            BuiltinWidgetType.QUICK_LOOK -> QuickLookWidget(state)
            BuiltinWidgetType.QUICK_SETTINGS -> QuickSettingsWidget(state)
            BuiltinWidgetType.RECORDER -> RecorderWidget(state)
            BuiltinWidgetType.SCREEN_TIME -> ScreenTimeWidget(state)
            BuiltinWidgetType.WEATHER -> WeatherWidget(state)
        }
    }
}

/** Settings dialog for widgets that have one (see [BuiltinWidgetType.configurable]). */
@Composable
fun BuiltinWidgetConfigDialog(
    widget: BuiltinWidget,
    updateConfig: (Map<String, String?>) -> Unit,
    onDismiss: () -> Unit
) {
    val state = BuiltinWidgetState(widget, 0f, 0f, updateConfig)
    when (widget.type) {
        BuiltinWidgetType.COLLECTOR -> CollectorConfigDialog(state, onDismiss)
        BuiltinWidgetType.COUNTDOWN -> CountdownConfigDialog(state, onDismiss)
        BuiltinWidgetType.PEDOMETER -> PedometerConfigDialog(state, onDismiss)
        BuiltinWidgetType.PHOTOS -> CollectorConfigDialog(state, onDismiss)
        BuiltinWidgetType.QUICK_LOOK, BuiltinWidgetType.WEATHER -> WeatherConfigDialog(state, onDismiss)
        BuiltinWidgetType.RECORDER -> RecorderConfigDialog(state, onDismiss)
        else -> LaunchedEffect(Unit) { onDismiss() }
    }
}
