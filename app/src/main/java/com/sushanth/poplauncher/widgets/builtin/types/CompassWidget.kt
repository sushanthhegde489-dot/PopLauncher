package com.sushanth.poplauncher.widgets.builtin.types

import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import com.sushanth.poplauncher.widgets.builtin.WidgetNotice
import androidx.compose.ui.unit.min
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.BoxWithConstraints
import com.sushanth.poplauncher.widgets.builtin.WidgetHero
import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.sushanth.poplauncher.widgets.builtin.BuiltinWidgetState
import com.sushanth.poplauncher.widgets.builtin.LocalWidgetPalette
import com.sushanth.poplauncher.widgets.builtin.WidgetLabel
import com.sushanth.poplauncher.widgets.builtin.WidgetText
import com.sushanth.poplauncher.widgets.builtin.WidgetValue
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

private val DIRECTIONS = listOf("N", "NE", "E", "SE", "S", "SW", "W", "NW")

/** Smoothed azimuth in degrees (0 = north), or null when the phone has no compass sensors. */
@Composable
private fun rememberAzimuth(): Float? {
    val context = LocalContext.current
    var azimuth by remember { mutableFloatStateOf(0f) }
    var available by remember { mutableStateOf(true) }
    DisposableEffect(context) {
        val sm = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
        val rotation = sm?.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
        val accel = sm?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        val magnet = sm?.getDefaultSensor(Sensor.TYPE_MAGNETIC_FIELD)
        val gravity = FloatArray(3)
        val geomagnetic = FloatArray(3)
        val matrix = FloatArray(9)
        val orientation = FloatArray(3)
        var hasGravity = false
        var hasMagnet = false

        fun publish(rawDeg: Float) {
            val target = (rawDeg + 360f) % 360f
            // Low-pass filter along the shortest way round the circle.
            var delta = target - azimuth
            if (delta > 180f) delta -= 360f
            if (delta < -180f) delta += 360f
            azimuth = (azimuth + delta * 0.15f + 360f) % 360f
        }

        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                when (event.sensor.type) {
                    Sensor.TYPE_ROTATION_VECTOR -> {
                        SensorManager.getRotationMatrixFromVector(matrix, event.values)
                        SensorManager.getOrientation(matrix, orientation)
                        publish(Math.toDegrees(orientation[0].toDouble()).toFloat())
                    }
                    Sensor.TYPE_ACCELEROMETER -> { System.arraycopy(event.values, 0, gravity, 0, 3); hasGravity = true }
                    Sensor.TYPE_MAGNETIC_FIELD -> { System.arraycopy(event.values, 0, geomagnetic, 0, 3); hasMagnet = true }
                }
                if (rotation == null && hasGravity && hasMagnet &&
                    SensorManager.getRotationMatrix(matrix, null, gravity, geomagnetic)
                ) {
                    SensorManager.getOrientation(matrix, orientation)
                    publish(Math.toDegrees(orientation[0].toDouble()).toFloat())
                }
            }

            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
        }

        when {
            sm == null -> available = false
            rotation != null -> sm.registerListener(listener, rotation, SensorManager.SENSOR_DELAY_UI)
            accel != null && magnet != null -> {
                sm.registerListener(listener, accel, SensorManager.SENSOR_DELAY_UI)
                sm.registerListener(listener, magnet, SensorManager.SENSOR_DELAY_UI)
            }
            else -> available = false
        }
        onDispose { runCatching { sm?.unregisterListener(listener) } }
    }
    return if (available) azimuth else null
}

@Composable
fun CompassWidget(state: BuiltinWidgetState) {
    val p = LocalWidgetPalette.current
    val azimuth = rememberAzimuth()
    if (azimuth == null) {
        WidgetNotice("Compass", "Compass not available on this phone")
        return
    }
    val degrees = azimuth.roundToInt() % 360
    val direction = DIRECTIONS[((degrees + 22.5f) / 45f).toInt() % 8]

    if (state.isWide) {
        // Wide: dial on the left, a large heading readout beside it.
        Row(Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            CompassDial(azimuth, direction, showLetter = false, modifier = Modifier.fillMaxHeight().aspectRatio(1f))
            Column(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                WidgetLabel("Heading")
                WidgetHero(direction, Modifier.weight(1f).fillMaxWidth(), maxHeight = 56.dp)
                WidgetText("$degrees°", size = 14.sp, color = p.muted)
            }
        }
    } else {
        Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
            CompassDial(azimuth, direction, showLetter = true, modifier = Modifier.fillMaxWidth().weight(1f))
            WidgetLabel("$direction $degrees°")
        }
    }
}

/** The turning dial with a fixed needle. The heading letter in the middle scales with the dial. */
@Composable
private fun CompassDial(azimuth: Float, direction: String, showLetter: Boolean, modifier: Modifier) {
    val p = LocalWidgetPalette.current
    BoxWithConstraints(modifier, contentAlignment = Alignment.Center) {
        val dial = min(maxWidth, maxHeight)
        // Big dials get N / E / S / W letters that turn with the dial (the letters stay upright).
        val showCardinals = dial >= 140.dp
        val measurer = rememberTextMeasurer()
        val cardinalStyle = TextStyle(
            color = p.muted,
            fontSize = (dial.value * 0.075f).sp,
            fontFamily = if (p.isNothing) FontFamily.Monospace else null
        )
        val northStyle = cardinalStyle.copy(color = p.accent)
        Canvas(Modifier.fillMaxSize()) {
            val radius = kotlin.math.min(size.width, size.height) / 2f * 0.92f
            val c = center
            // The dial turns so north always points to real north.
            rotate(-azimuth, c) {
                if (p.isNothing) {
                    val dots = 36
                    repeat(dots) { i ->
                        val angle = Math.toRadians(i * 360.0 / dots - 90)
                        val pos = Offset(c.x + radius * cos(angle).toFloat(), c.y + radius * sin(angle).toFloat())
                        drawCircle(
                            color = if (i == 0) p.accent else if (i % 9 == 0) p.content else p.track,
                            radius = if (i == 0) radius * 0.07f else radius * 0.04f,
                            center = pos
                        )
                    }
                } else {
                    drawCircle(p.track, radius, c, style = Stroke(width = radius * 0.05f))
                    repeat(4) { i ->
                        val angle = Math.toRadians(i * 90.0 - 90)
                        val outer = Offset(c.x + radius * cos(angle).toFloat(), c.y + radius * sin(angle).toFloat())
                        val inner = Offset(c.x + radius * 0.8f * cos(angle).toFloat(), c.y + radius * 0.8f * sin(angle).toFloat())
                        drawLine(if (i == 0) p.accent else p.muted, inner, outer, radius * 0.06f, StrokeCap.Round)
                    }
                }
            }
            if (showCardinals) {
                listOf("N", "E", "S", "W").forEachIndexed { i, letter ->
                    val angle = Math.toRadians(i * 90.0 - 90 - azimuth)
                    val layout = measurer.measure(letter, if (i == 0) northStyle else cardinalStyle)
                    val pos = Offset(
                        c.x + radius * 0.7f * cos(angle).toFloat() - layout.size.width / 2f,
                        c.y + radius * 0.7f * sin(angle).toFloat() - layout.size.height / 2f
                    )
                    drawText(layout, topLeft = pos)
                }
            }
            // Fixed needle showing where the phone points.
            drawLine(
                p.accent,
                Offset(c.x, c.y - radius * 0.55f),
                Offset(c.x, c.y - radius * 0.2f),
                radius * 0.06f,
                StrokeCap.Round
            )
        }
        if (showLetter) WidgetValue(direction, height = dial * 0.16f, scaleWithWidget = false)
    }
}
