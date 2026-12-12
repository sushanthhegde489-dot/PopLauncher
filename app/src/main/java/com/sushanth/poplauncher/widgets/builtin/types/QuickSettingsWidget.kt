package com.sushanth.poplauncher.widgets.builtin.types

import androidx.compose.material.icons.outlined.BatterySaver
import androidx.compose.material.icons.outlined.ScreenRotation
import androidx.compose.material.icons.outlined.AirplanemodeActive
import androidx.compose.material.icons.outlined.LocationOn
import android.os.PowerManager
import android.location.LocationManager
import androidx.compose.ui.unit.min
import androidx.compose.ui.unit.Dp
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.animation.core.tween
import androidx.compose.animation.animateColorAsState
import android.app.NotificationManager
import android.bluetooth.BluetoothManager
import android.content.Context
import android.content.Intent
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.net.wifi.WifiManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Bluetooth
import androidx.compose.material.icons.outlined.DoNotDisturbOn
import androidx.compose.material.icons.outlined.FlashlightOn
import androidx.compose.material.icons.outlined.Wifi
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sushanth.poplauncher.widgets.builtin.BuiltinWidgetState
import com.sushanth.poplauncher.widgets.builtin.LocalWidgetPalette
import com.sushanth.poplauncher.widgets.builtin.WidgetText
import kotlinx.coroutines.delay

private fun torchCameraId(cm: CameraManager): String? = runCatching {
    cm.cameraIdList.firstOrNull { id ->
        cm.getCameraCharacteristics(id).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
    }
}.getOrNull()

@Composable
fun QuickSettingsWidget(state: BuiltinWidgetState) {
    val context = LocalContext.current
    val cameraManager = remember { context.getSystemService(Context.CAMERA_SERVICE) as? CameraManager }
    val torchId = remember { cameraManager?.let(::torchCameraId) }
    val notificationManager = remember { context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager }

    var torchOn by remember { mutableStateOf(false) }
    var wifiOn by remember { mutableStateOf(false) }
    var bluetoothOn by remember { mutableStateOf(false) }
    var dndOn by remember { mutableStateOf(false) }
    var locationOn by remember { mutableStateOf(false) }
    var airplaneOn by remember { mutableStateOf(false) }
    var rotateOn by remember { mutableStateOf(false) }
    var saverOn by remember { mutableStateOf(false) }

    DisposableEffect(cameraManager, torchId) {
        val callback = object : CameraManager.TorchCallback() {
            override fun onTorchModeChanged(cameraId: String, enabled: Boolean) {
                if (cameraId == torchId) torchOn = enabled
            }
        }
        runCatching { cameraManager?.registerTorchCallback(callback, Handler(Looper.getMainLooper())) }
        onDispose { runCatching { cameraManager?.unregisterTorchCallback(callback) } }
    }

    // Wi-Fi / Bluetooth / DND have no simple listeners we can use without extra permissions; poll while visible.
    LaunchedWhileVisible(Unit) {
        while (true) {
            wifiOn = runCatching {
                (context.applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager).isWifiEnabled
            }.getOrDefault(false)
            bluetoothOn = runCatching {
                (context.getSystemService(Context.BLUETOOTH_SERVICE) as BluetoothManager).adapter?.isEnabled == true
            }.getOrDefault(false)
            dndOn = notificationManager.currentInterruptionFilter > NotificationManager.INTERRUPTION_FILTER_ALL
            locationOn = runCatching {
                val lm = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) lm.isLocationEnabled
                else lm.isProviderEnabled(LocationManager.GPS_PROVIDER) || lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER)
            }.getOrDefault(false)
            airplaneOn = Settings.Global.getInt(context.contentResolver, Settings.Global.AIRPLANE_MODE_ON, 0) == 1
            rotateOn = Settings.System.getInt(context.contentResolver, Settings.System.ACCELEROMETER_ROTATION, 0) == 1
            saverOn = (context.getSystemService(Context.POWER_SERVICE) as PowerManager).isPowerSaveMode
            delay(2_000)
        }
    }

    fun open(action: String) {
        runCatching { context.startActivity(Intent(action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    }

    val tiles = mutableListOf<@Composable (Dp, Boolean) -> Unit>().apply {
        if (torchId != null) add { size, labels ->
            QsTile("Torch", size, Icons.Outlined.FlashlightOn, torchOn, labels) {
                runCatching { cameraManager?.setTorchMode(torchId, !torchOn) }
            }
        }
        add { size, labels ->
            QsTile("Wi-Fi", size, Icons.Outlined.Wifi, wifiOn, labels) {
                open(if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) Settings.Panel.ACTION_INTERNET_CONNECTIVITY else Settings.ACTION_WIFI_SETTINGS)
            }
        }
        add { size, labels ->
            QsTile("Bluetooth", size, Icons.Outlined.Bluetooth, bluetoothOn, labels) { open(Settings.ACTION_BLUETOOTH_SETTINGS) }
        }
        add { size, labels ->
            QsTile("Do not disturb", size, Icons.Outlined.DoNotDisturbOn, dndOn, labels) {
                if (notificationManager.isNotificationPolicyAccessGranted) {
                    notificationManager.setInterruptionFilter(
                        if (dndOn) NotificationManager.INTERRUPTION_FILTER_ALL else NotificationManager.INTERRUPTION_FILTER_PRIORITY
                    )
                    dndOn = !dndOn
                } else {
                    open(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS)
                }
            }
        }
    }

    // Extra tiles for bigger widgets. Android doesn't let apps flip these directly, so they
    // show the live state and open the matching settings page.
    tiles.add { size, labels ->
        QsTile("Location", size, Icons.Outlined.LocationOn, locationOn, labels) { open(Settings.ACTION_LOCATION_SOURCE_SETTINGS) }
    }
    tiles.add { size, labels ->
        QsTile("Airplane", size, Icons.Outlined.AirplanemodeActive, airplaneOn, labels) { open(Settings.ACTION_AIRPLANE_MODE_SETTINGS) }
    }
    tiles.add { size, labels ->
        QsTile("Auto-rotate", size, Icons.Outlined.ScreenRotation, rotateOn, labels) { open(Settings.ACTION_DISPLAY_SETTINGS) }
    }
    tiles.add { size, labels ->
        QsTile("Battery saver", size, Icons.Outlined.BatterySaver, saverOn, labels) { open(Settings.ACTION_BATTERY_SAVER_SETTINGS) }
    }

    val s = state.scale
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val labelRoom = 20.dp * s.text
        // As many rows of ~80dp as fit (up to 4); one row packs tiles tighter than a grid.
        val rowsCount = (maxHeight / 80.dp).toInt().coerceIn(1, 4)
        val perRow = if (rowsCount == 1) (maxWidth / 36.dp).toInt().coerceIn(2, 4)
        else (maxWidth / 64.dp).toInt().coerceIn(2, 4)
        val shown = tiles.take(perRow * rowsCount)
        val usedRows = (shown.size + perRow - 1) / perRow
        val byWidth = maxWidth / perRow - 12.dp
        // Labels need room under each tile and enough width not to be cut off.
        val showLabels = maxHeight / usedRows >= 72.dp && byWidth >= 56.dp
        val byHeight = maxHeight / usedRows - (if (showLabels) labelRoom else 0.dp) - 8.dp
        val tileSize = min(byWidth, byHeight).coerceIn(30.dp, 72.dp * s.text)
        Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.SpaceEvenly) {
            shown.chunked(perRow).forEach { rowTiles ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
                    rowTiles.forEach { tile -> tile(tileSize, showLabels) }
                }
            }
        }
    }
}

@Composable
private fun QsTile(label: String, tileSize: androidx.compose.ui.unit.Dp, icon: ImageVector, active: Boolean, showLabel: Boolean, onClick: () -> Unit) {
    val p = LocalWidgetPalette.current
    val activeBg = if (p.isNothing) p.content else p.accent
    val activeFg = p.background
    val haptic = LocalHapticFeedback.current
    // Colours fade between on and off instead of snapping.
    val bg by animateColorAsState(if (active) activeBg else p.track, tween(180), label = "qsBg")
    val fg by animateColorAsState(if (active) activeFg else p.content, tween(180), label = "qsFg")
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(horizontal = 2.dp)) {
        Box(
            modifier = Modifier
                .size(tileSize)
                .clip(CircleShape)
                .background(bg)
                .clickable(role = Role.Switch, onClickLabel = label) {
                    haptic.performHapticFeedback(if (active) HapticFeedbackType.ToggleOff else HapticFeedbackType.ToggleOn)
                    onClick()
                },
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = label, tint = fg, modifier = Modifier.size(tileSize * 0.48f))
        }
        if (showLabel) WidgetText(label, size = 11.sp, color = p.muted, modifier = Modifier.padding(top = 4.dp).widthIn(max = tileSize + 24.dp))
    }
}
