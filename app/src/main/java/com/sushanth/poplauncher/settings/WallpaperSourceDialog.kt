package com.sushanth.poplauncher.settings

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.os.Build
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.sushanth.poplauncher.device.AppCandidate
import com.sushanth.poplauncher.device.DeviceVendor
import com.sushanth.poplauncher.util.drawableToBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private data class WallpaperSource(
    val label: String,
    val subtitle: String,
    val icon: Bitmap?,
    val intent: Intent,
    val isMakerApp: Boolean
)

/**
 * Lists every app that can set a wallpaper. On Nothing, Samsung and other brand phones the
 * maker's own wallpaper apps get their own section at the top instead of being mixed in.
 */
@Composable
fun WallpaperSourceDialog(onDismiss: () -> Unit) {
    val context = LocalContext.current
    val vendor = DeviceVendor.current
    var sources by remember { mutableStateOf<List<WallpaperSource>?>(null) }

    LaunchedEffect(Unit) {
        sources = withContext(Dispatchers.IO) { loadWallpaperSources(context, vendor) }
    }

    val loaded = sources
    if (loaded != null && loaded.isEmpty()) {
        // Nothing to list: hand over to the system chooser like before.
        LaunchedEffect(Unit) {
            runCatching {
                context.startActivity(
                    Intent.createChooser(Intent(Intent.ACTION_SET_WALLPAPER), "Select Wallpaper")
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                )
            }
            onDismiss()
        }
        return
    }

    val makerApps = loaded.orEmpty().filter { it.isMakerApp }
    val otherApps = loaded.orEmpty().filterNot { it.isMakerApp }

    AlertDialog(
        onDismissRequest = onDismiss,
        icon = { Icon(Icons.Outlined.Image, contentDescription = null) },
        title = { Text("Change wallpaper") },
        text = {
            if (loaded == null) {
                Text("Finding wallpaper apps…", color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else {
                LazyColumn(
                    modifier = Modifier.heightIn(max = 440.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    if (makerApps.isNotEmpty()) {
                        item(key = "maker-header") { SectionHeader("From ${vendor.displayName}") }
                        items(makerApps, key = { "m:" + it.intent.component?.flattenToString() }) { source ->
                            SourceRow(source) { open(context, source, onDismiss) }
                        }
                    }
                    if (otherApps.isNotEmpty()) {
                        if (makerApps.isNotEmpty()) item(key = "other-header") { SectionHeader("Other apps") }
                        items(otherApps, key = { "o:" + it.intent.component?.flattenToString() }) { source ->
                            SourceRow(source) { open(context, source, onDismiss) }
                        }
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
private fun SectionHeader(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.labelLarge,
        fontWeight = FontWeight.Medium,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(top = 8.dp, bottom = 4.dp)
    )
}

@Composable
private fun SourceRow(source: WallpaperSource, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (source.icon != null && !source.icon.isRecycled) {
            Image(source.icon.asImageBitmap(), contentDescription = null, modifier = Modifier.size(36.dp))
        } else {
            Icon(Icons.Outlined.Image, contentDescription = null, modifier = Modifier.size(36.dp))
        }
        Spacer(Modifier.width(14.dp))
        Column {
            Text(source.label, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
            Text(source.subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

private fun open(context: Context, source: WallpaperSource, onDismiss: () -> Unit) {
    runCatching { context.startActivity(Intent(source.intent).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
    onDismiss()
}

private fun loadWallpaperSources(context: Context, vendor: DeviceVendor): List<WallpaperSource> {
    val pm = context.packageManager
    val seen = HashSet<String>()
    val result = mutableListOf<WallpaperSource>()
    DeviceVendor.wallpaperIntents().forEach { baseIntent ->
        val isLive = baseIntent.action != Intent.ACTION_SET_WALLPAPER
        val resolved = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.queryIntentActivities(baseIntent, PackageManager.ResolveInfoFlags.of(PackageManager.MATCH_DEFAULT_ONLY.toLong()))
            } else {
                @Suppress("DEPRECATION")
                pm.queryIntentActivities(baseIntent, PackageManager.MATCH_DEFAULT_ONLY)
            }
        }.getOrDefault(emptyList())
        resolved.forEach { info ->
            val activity = info.activityInfo ?: return@forEach
            if (activity.packageName == context.packageName) return@forEach
            val component = ComponentName(activity.packageName, activity.name)
            if (!seen.add(component.flattenToString())) return@forEach
            val candidate = AppCandidate(
                activity.packageName,
                activity.name,
                (activity.applicationInfo.flags and ApplicationInfo.FLAG_SYSTEM) != 0
            )
            val appLabel = runCatching { pm.getApplicationLabel(activity.applicationInfo).toString() }.getOrDefault("")
            val activityLabel = runCatching { info.loadLabel(pm).toString() }.getOrDefault(appLabel)
            result += WallpaperSource(
                label = activityLabel.ifBlank { appLabel.ifBlank { activity.packageName } },
                subtitle = when {
                    isLive -> "Live wallpapers"
                    appLabel.isNotBlank() && appLabel != activityLabel -> appLabel
                    else -> "Wallpapers"
                },
                icon = runCatching { drawableToBitmap(info.loadIcon(pm), targetWidth = 96, targetHeight = 96) }.getOrNull(),
                intent = Intent(baseIntent).setComponent(component),
                isMakerApp = vendor.isMakerApp(candidate)
            )
        }
    }
    // The maker's own wallpaper screens (e.g. Samsung "Wallpaper and style"), opened directly.
    DeviceVendor.makerWallpaperIntents(context).forEach { makerIntent ->
        val info = runCatching { pm.resolveActivity(makerIntent, PackageManager.MATCH_DEFAULT_ONLY) }.getOrNull()
            ?: return@forEach
        val activity = info.activityInfo ?: return@forEach
        val component = ComponentName(activity.packageName, activity.name)
        if (!seen.add(component.flattenToString())) return@forEach
        val appLabel = runCatching { pm.getApplicationLabel(activity.applicationInfo).toString() }.getOrDefault("")
        val activityLabel = runCatching { info.loadLabel(pm).toString() }.getOrDefault(appLabel)
        result += WallpaperSource(
            label = activityLabel.ifBlank { appLabel.ifBlank { activity.packageName } },
            subtitle = if (appLabel.isNotBlank() && appLabel != activityLabel) appLabel else "${vendor.displayName} wallpapers & style",
            icon = runCatching { drawableToBitmap(info.loadIcon(pm), targetWidth = 96, targetHeight = 96) }.getOrNull(),
            intent = Intent(makerIntent).setComponent(component),
            isMakerApp = true
        )
    }
    // The same screen can be exposed by several activities or packages under one name; two identical
    // rows cannot be told apart, so keep the first (maker apps sort first below).
    return result.sortedWith(
        compareBy<WallpaperSource>({ !it.isMakerApp }, { it.label.lowercase() })
    ).distinctBy { it.label.lowercase() }
}
