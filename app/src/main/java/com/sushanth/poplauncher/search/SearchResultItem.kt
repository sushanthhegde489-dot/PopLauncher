package com.sushanth.poplauncher.search

import android.content.ContentUris
import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.LauncherApps
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.drawable.Drawable
import android.media.ThumbnailUtils
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.util.LruCache
import android.util.Size
import android.widget.Toast
import android.provider.Settings
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowForward
import androidx.compose.material.icons.automirrored.outlined.Message
import androidx.compose.material.icons.outlined.AccessibilityNew
import androidx.compose.material.icons.outlined.AirplanemodeActive
import androidx.compose.material.icons.outlined.Apps
import androidx.compose.material.icons.outlined.TravelExplore
import androidx.compose.material.icons.outlined.BatteryStd
import androidx.compose.material.icons.outlined.Bluetooth
import androidx.compose.material.icons.outlined.BrightnessMedium
import androidx.compose.material.icons.outlined.BubbleChart
import androidx.compose.material.icons.outlined.Call
import androidx.compose.material.icons.outlined.Cast
import androidx.compose.material.icons.outlined.Code
import androidx.compose.material.icons.outlined.DataUsage
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.DoNotDisturb
import androidx.compose.material.icons.outlined.Emergency
import androidx.compose.material.icons.outlined.Folder
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Image
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Language
import androidx.compose.material.icons.outlined.LocationOn
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.ManageAccounts
import androidx.compose.material.icons.outlined.Nfc
import androidx.compose.material.icons.outlined.Nightlight
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.PrivacyTip
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Security
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Storage
import androidx.compose.material.icons.outlined.Videocam
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material.icons.automirrored.outlined.VolumeUp
import androidx.compose.material.icons.outlined.VpnKey
import androidx.compose.material.icons.outlined.Widgets
import androidx.compose.material.icons.outlined.Wifi
import androidx.compose.material.icons.outlined.WifiTethering
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.net.toUri
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.sushanth.poplauncher.MainActivity
import com.sushanth.poplauncher.data.model.AppEntity
import com.sushanth.poplauncher.data.model.AppGroupEntity
import com.sushanth.poplauncher.data.model.ConversationEntity
import com.sushanth.poplauncher.data.model.DeepSearchEntity
import com.sushanth.poplauncher.data.model.FileEntity
import com.sushanth.poplauncher.data.model.MediaEntity
import com.sushanth.poplauncher.data.model.PersonEntity
import com.sushanth.poplauncher.data.model.SearchEntity
import com.sushanth.poplauncher.data.model.WebOverviewEntity
import androidx.compose.ui.graphics.toArgb
import com.sushanth.poplauncher.ui.theme.LocalIsMonochromeTheme
import com.sushanth.poplauncher.util.drawableToBitmap
import com.sushanth.poplauncher.util.extractDominantColor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private val MonochromeComposeColorFilter = ColorFilter.colorMatrix(
    ColorMatrix().apply { setToSaturation(0f) }
)

@Composable
fun SearchResultItem(
    entity: SearchEntity,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    appIcon: Drawable? = null,
    getAppIcon: ((String) -> Drawable?)? = null,
    onSubActionClick: ((SearchEntity) -> Unit)? = null,
) {
    when (entity) {
        is WebOverviewEntity -> {
            WebOverviewCard(
                entity = entity,
                getAppIcon = getAppIcon,
                onClick = onClick,
                onSubActionClick = onSubActionClick ?: {},
                modifier = modifier
            )
        }
        is PersonEntity -> {
            PersonResultCard(
                person = entity,
                getAppIcon = getAppIcon,
                onPrimaryClick = onClick,
                onSubActionClick = onSubActionClick ?: {},
                modifier = modifier
            )
        }
        else -> {
            StandardResultRow(
                entity = entity,
                appIcon = appIcon,
                onClick = onClick,
                modifier = modifier
            )
        }
    }
}

@Composable
private fun WebOverviewCard(
    entity: WebOverviewEntity,
    getAppIcon: ((String) -> Drawable?)?,
    onClick: () -> Unit,
    onSubActionClick: (SearchEntity) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f), RoundedCornerShape(18.dp))
            .padding(16.dp)
    ) {
        // Web Overview Main Clickable Header Card
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onClick)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f))
                ) {
                    Icon(
                        imageVector = Icons.Outlined.TravelExplore,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(16.dp)
                    )
                }
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = if (entity.isAiOverview) "AI Overview" else "Web search",
                    color = MaterialTheme.colorScheme.primary,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium
                )
                Spacer(modifier = Modifier.weight(1f))
                Icon(
                    imageVector = Icons.AutoMirrored.Outlined.ArrowForward,
                    contentDescription = "Open in browser",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(16.dp)
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            Text(
                text = entity.title,
                color = MaterialTheme.colorScheme.onBackground,
                fontSize = 16.sp,
                fontWeight = FontWeight.Medium
            )

            if (entity.isLoading) {
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.5f))
                        .padding(horizontal = 10.dp, vertical = 8.dp)
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(14.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Text(
                        text = "Writing overview…",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 12.sp
                    )
                }
            } else if (!entity.summaryText.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(8.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.7f))
                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f), RoundedCornerShape(10.dp))
                        .padding(12.dp)
                ) {
                    Text(
                        text = entity.summaryText,
                        color = MaterialTheme.colorScheme.onBackground,
                        fontSize = 14.sp,
                        lineHeight = 20.sp,
                        fontWeight = FontWeight.Normal
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "Tap to open full search results in browser",
                    color = MaterialTheme.colorScheme.primary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Normal
                )
            } else {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "Tap to view full web search results in your browser",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 12.sp,
                    lineHeight = 16.sp
                )
            }
        }

        // Deep App Search Options (Drive, Photos, YouTube, Spotify, Maps, etc.)
        if (entity.deepSearchOptions.isNotEmpty()) {
            Spacer(modifier = Modifier.height(14.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(1.dp)
                    .background(MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f))
            )
            Spacer(modifier = Modifier.height(12.dp))

            Text(
                text = "Search in installed apps",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 12.sp,
                fontWeight = FontWeight.Normal
            )

            Spacer(modifier = Modifier.height(8.dp))

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                val isMonochrome = LocalIsMonochromeTheme.current
                entity.deepSearchOptions.forEach { option ->
                    val optionIconDrawable = remember(option.appPackage, isMonochrome) {
                        getAppIcon?.invoke(option.appPackage)
                    }
                    val optionBitmap = remember(optionIconDrawable, isMonochrome) {
                        optionIconDrawable?.let { drawableToBitmap(it, isMonochrome) }
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.6f))
                            .border(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.2f), RoundedCornerShape(12.dp))
                            .clickable { onSubActionClick(option) }
                            .padding(horizontal = 12.dp, vertical = 8.dp)
                    ) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(26.dp)
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.surfaceVariant)
                        ) {
                            if ((optionBitmap != null) && (!optionBitmap.isRecycled)) {
                                Image(
                                    bitmap = optionBitmap.asImageBitmap(),
                                    contentDescription = option.source,
                                    modifier = Modifier
                                        .size(20.dp)
                                        .clip(CircleShape)
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Outlined.Search,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.size(14.dp)
                                )
                            }
                        }

                        Spacer(modifier = Modifier.width(10.dp))

                        Text(
                            text = option.title,
                            color = MaterialTheme.colorScheme.onBackground,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Normal,
                            modifier = Modifier.weight(1f)
                        )

                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.ArrowForward,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                            modifier = Modifier.size(14.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PersonResultCard(
    person: PersonEntity,
    getAppIcon: ((String) -> Drawable?)?,
    onPrimaryClick: () -> Unit,
    onSubActionClick: (SearchEntity) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val isMonochrome = LocalIsMonochromeTheme.current

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f), RoundedCornerShape(18.dp))
            .padding(14.dp)
    ) {
        // Main Contact Header (Tap to Call / View)
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onPrimaryClick)
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(42.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.6f))
            ) {
                if (!person.iconUri.isNullOrBlank()) {
                    val personPlaceholder = rememberVectorPainter(Icons.Outlined.Person)
                    AsyncImage(
                        model = ImageRequest.Builder(context)
                            .data(person.iconUri)
                            .crossfade(true)
                            .size(128, 128)
                            .build(),
                        contentDescription = person.title,
                        contentScale = ContentScale.Crop,
                        colorFilter = if (isMonochrome) MonochromeComposeColorFilter else null,
                        placeholder = personPlaceholder,
                        error = personPlaceholder,
                        fallback = personPlaceholder,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Icon(
                        imageVector = Icons.Outlined.Person,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = person.title,
                    color = MaterialTheme.colorScheme.onBackground,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Medium
                )
                if (!person.subtitle.isNullOrBlank()) {
                    Text(
                        text = person.subtitle,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 12.sp
                    )
                }
            }

            val primaryPhone = person.phoneNumbers.firstOrNull() ?: person.subtitle
            IconButton(
                onClick = {
                    com.sushanth.poplauncher.data.indexing.RecentContacts.markContacted(context, person.contactId)
                    if (!primaryPhone.isNullOrBlank()) {
                        val dialIntent = Intent(Intent.ACTION_DIAL).apply {
                            data = "tel:${Uri.encode(primaryPhone)}".toUri()
                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        }
                        try {
                            context.startActivity(dialIntent)
                        } catch (_: Exception) {
                            (context as? MainActivity)?.openDialer(primaryPhone)
                        }
                    } else {
                        onPrimaryClick()
                    }
                },
                modifier = Modifier.size(36.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.Call,
                    contentDescription = "Call",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(22.dp)
                )
            }
        }

        // Related aggregated conversations (WhatsApp, Telegram, Signal, Messages, Shortcuts)
        if (person.relatedConversations.isNotEmpty()) {
            Spacer(modifier = Modifier.height(10.dp))
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                person.relatedConversations.forEach { conv ->
                    val convAppDrawable = remember(conv.appPackage, isMonochrome) {
                        conv.appPackage?.let { getAppIcon?.invoke(it) }
                    }
                    val convAppBitmap = remember(convAppDrawable, isMonochrome) {
                        convAppDrawable?.let { drawableToBitmap(it, isMonochrome) }
                    }

                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.6f))
                            .clickable {
                                com.sushanth.poplauncher.data.indexing.RecentContacts.markContacted(context, person.contactId)
                                onSubActionClick(conv)
                            }
                            .padding(horizontal = 10.dp, vertical = 8.dp)
                    ) {
                        if (convAppBitmap != null && !convAppBitmap.isRecycled) {
                            Image(
                                bitmap = convAppBitmap.asImageBitmap(),
                                contentDescription = conv.source,
                                modifier = Modifier
                                    .size(20.dp)
                                    .clip(CircleShape)
                            )
                        } else {
                            Icon(
                                imageVector = Icons.AutoMirrored.Outlined.Message,
                                contentDescription = null,
                                tint = if (conv.source.contains("WhatsApp", ignoreCase = true)) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                        }

                        Spacer(modifier = Modifier.width(10.dp))

                        Text(
                            text = conv.title,
                            color = MaterialTheme.colorScheme.onBackground,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Normal,
                            modifier = Modifier.weight(1f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )

                        Icon(
                            imageVector = Icons.AutoMirrored.Outlined.ArrowForward,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                            modifier = Modifier.size(14.dp)
                        )
                    }
                }
            }
        }
    }
}

private val MEDIA_EXTENSIONS = listOf(
    ".jpg", ".jpeg", ".png", ".webp", ".gif", ".heic", ".heif",
    ".mp4", ".mkv", ".mov", ".avi", ".3gp"
)
private val VIDEO_EXTENSIONS = listOf(".mp4", ".mkv", ".mov", ".avi", ".3gp", ".webm")
private val IMAGE_EXTENSIONS = listOf(".jpg", ".jpeg", ".png", ".webp", ".gif", ".heic", ".heif", ".bmp")

private fun getSystemSettingIcon(id: String): ImageVector = when (id) {
    "setting:wifi" -> Icons.Outlined.Wifi
    "setting:bluetooth" -> Icons.Outlined.Bluetooth
    "setting:display" -> Icons.Outlined.BrightnessMedium
    "setting:battery" -> Icons.Outlined.BatteryStd
    "setting:sound" -> Icons.AutoMirrored.Outlined.VolumeUp
    "setting:storage" -> Icons.Outlined.Storage
    "setting:apps", "setting:default_apps" -> Icons.Outlined.Apps
    "setting:notifications" -> Icons.Outlined.Notifications
    "setting:location" -> Icons.Outlined.LocationOn
    "setting:hotspot" -> Icons.Outlined.WifiTethering
    "setting:airplane" -> Icons.Outlined.AirplanemodeActive
    "setting:developer" -> Icons.Outlined.Code
    "setting:security" -> Icons.Outlined.Security
    "setting:privacy" -> Icons.Outlined.PrivacyTip
    "system:private_space" -> Icons.Outlined.Lock
    "system:hidden_apps" -> Icons.Outlined.VisibilityOff
    "setting:date" -> Icons.Outlined.Schedule
    "setting:language" -> Icons.Outlined.Language
    "setting:about" -> Icons.Outlined.Info
    "setting:accessibility" -> Icons.Outlined.AccessibilityNew
    "setting:nfc" -> Icons.Outlined.Nfc
    "setting:cast" -> Icons.Outlined.Cast
    "setting:vpn" -> Icons.Outlined.VpnKey
    "setting:accounts" -> Icons.Outlined.ManageAccounts
    "setting:data_usage" -> Icons.Outlined.DataUsage
    "setting:dnd" -> Icons.Outlined.DoNotDisturb
    "setting:home" -> Icons.Outlined.Home
    "setting:night_light" -> Icons.Outlined.Nightlight
    "setting:emergency" -> Icons.Outlined.Emergency
    else -> Icons.Outlined.Settings
}

@Composable
private fun AppActionDialog(
    app: AppEntity,
    appBitmap: Bitmap?,
    appColor: Color,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val onSurface = MaterialTheme.colorScheme.onSurface
    val onSurfaceVariant = MaterialTheme.colorScheme.onSurfaceVariant
    val errorColor = MaterialTheme.colorScheme.error

    // Built-in system apps can't be uninstalled; updated system apps can still roll back updates.
    val canUninstall = remember(app.packageName, app.userHandle) { isUninstallable(context, app) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
        shape = RoundedCornerShape(24.dp),
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(appColor.copy(alpha = 0.2f))
                        .border(1.5.dp, appColor.copy(alpha = 0.6f), CircleShape)
                ) {
                    if (appBitmap != null && !appBitmap.isRecycled) {
                        Image(
                            bitmap = appBitmap.asImageBitmap(),
                            contentDescription = app.title,
                            modifier = Modifier
                                .size(36.dp)
                                .clip(CircleShape)
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Outlined.Widgets,
                            contentDescription = null,
                            tint = appColor,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                }
                Spacer(modifier = Modifier.width(14.dp))
                Column {
                    Text(
                        text = app.title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Medium,
                        color = onSurface
                    )
                    Text(
                        text = app.packageName,
                        style = MaterialTheme.typography.bodySmall,
                        color = onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                AppActionRow(
                    icon = Icons.Outlined.Info,
                    title = "App info",
                    subtitle = "Storage & cache, permissions, notifications",
                    tint = appColor,
                    titleColor = onSurface,
                    background = appColor.copy(alpha = 0.12f),
                    borderColor = appColor.copy(alpha = 0.35f),
                    onClick = {
                        onDismiss()
                        if (!openAppInfo(context, app)) {
                            Toast.makeText(context, "Couldn't open App info", Toast.LENGTH_SHORT).show()
                        }
                    }
                )

                if (canUninstall) {
                    AppActionRow(
                        icon = Icons.Outlined.Delete,
                        title = "Uninstall",
                        subtitle = "Remove app from this device",
                        tint = errorColor,
                        titleColor = errorColor,
                        background = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.3f),
                        borderColor = errorColor.copy(alpha = 0.4f),
                        onClick = {
                            onDismiss()
                            if (!requestUninstall(context, app)) {
                                Toast.makeText(context, "Couldn't start uninstall", Toast.LENGTH_SHORT).show()
                            }
                        }
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Close", color = appColor, fontWeight = FontWeight.Medium)
            }
        }
    )
}

@Composable
private fun AppActionRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    tint: Color,
    titleColor: Color,
    background: Color,
    borderColor: Color,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        color = background,
        border = BorderStroke(1.dp, borderColor),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = tint,
                modifier = Modifier.size(22.dp)
            )
            Spacer(modifier = Modifier.width(14.dp))
            Column {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    color = titleColor
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

/** Opens the system App info page for the app's own profile (work profile, private space, clones). */
private fun openAppInfo(context: Context, app: AppEntity): Boolean {
    val launcherApps = context.getSystemService(LauncherApps::class.java)
    if (launcherApps != null && app.componentName != null && app.userHandle != null) {
        val opened = runCatching {
            launcherApps.startAppDetailsActivity(app.componentName, app.userHandle, null, null)
        }.isSuccess
        if (opened) return true
    }
    val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
        data = Uri.fromParts("package", app.packageName, null)
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    return runCatching { context.startActivity(intent) }.isSuccess
}

/** Shows the system uninstall prompt for the app in its own profile. */
private fun requestUninstall(context: Context, app: AppEntity): Boolean {
    val intent = Intent(Intent.ACTION_DELETE, Uri.fromParts("package", app.packageName, null)).apply {
        app.userHandle?.let { putExtra(Intent.EXTRA_USER, it) }
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_EXCLUDE_FROM_RECENTS)
    }
    return runCatching { context.startActivity(intent) }.isSuccess
}

private fun isUninstallable(context: Context, app: AppEntity): Boolean {
    val info = runCatching {
        val launcherApps = context.getSystemService(LauncherApps::class.java)
        if (launcherApps != null && app.userHandle != null) {
            launcherApps.getApplicationInfo(app.packageName, 0, app.userHandle)
        } else {
            context.packageManager.getApplicationInfo(app.packageName, 0)
        }
    }.getOrNull() ?: return true
    val isSystem = (info.flags and ApplicationInfo.FLAG_SYSTEM) != 0
    val isUpdatedSystem = (info.flags and ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) != 0
    return !isSystem || isUpdatedSystem
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun StandardResultRow(
    entity: SearchEntity,
    appIcon: Drawable?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isMonochrome = LocalIsMonochromeTheme.current
    val primaryColor = MaterialTheme.colorScheme.primary
    val bitmap = remember(appIcon, isMonochrome) {
        appIcon?.let { drawableToBitmap(it, isMonochrome) }
    }

    val haptic = LocalHapticFeedback.current
    var showAppActions by remember { mutableStateOf(false) }

    if (showAppActions && entity is AppEntity) {
        val appColor = remember(bitmap, primaryColor) {
            if (bitmap != null && !bitmap.isRecycled) {
                Color(extractDominantColor(bitmap, primaryColor.toArgb()))
            } else {
                primaryColor
            }
        }
        AppActionDialog(
            app = entity,
            appBitmap = bitmap,
            appColor = appColor,
            onDismiss = { showAppActions = false }
        )
    }

    val isMediaOrImageFile = entity is MediaEntity ||
            ((entity as? FileEntity)?.mimeType?.startsWith("image/") == true) ||
            ((entity as? FileEntity)?.mimeType?.startsWith("video/") == true) ||
            ((entity as? FileEntity)?.title?.lowercase()?.let { title ->
                MEDIA_EXTENSIONS.any { title.endsWith(it) }
            } == true)

    val isSystemSetting = entity is DeepSearchEntity &&
            (entity.source == "System Settings" || entity.id.startsWith("setting:") || entity.id.startsWith("system:"))

    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f), RoundedCornerShape(16.dp))
            .combinedClickable(
                onClick = onClick,
                onLongClickLabel = if (entity is AppEntity) "App options" else null,
                onLongClick = if (entity is AppEntity) {
                    {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        showAppActions = true
                    }
                } else null
            )
            .padding(horizontal = 14.dp, vertical = 8.dp)
    ) {
        if (isMediaOrImageFile) {
            MediaItemThumbnail(entity = entity)
        } else if ((entity is AppEntity || entity is ConversationEntity || (entity is DeepSearchEntity && !isSystemSetting)) && bitmap != null && !bitmap.isRecycled) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.size(40.dp)
            ) {
                Image(
                    bitmap = bitmap.asImageBitmap(),
                    contentDescription = null, // the title next to it is read instead
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                )
            }
        } else {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(40.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surface)
            ) {
                val vector: ImageVector = when {
                    entity is AppEntity -> Icons.Outlined.Widgets
                    entity is AppGroupEntity -> Icons.Outlined.Folder
                    entity is ConversationEntity -> Icons.AutoMirrored.Outlined.Message
                    entity is FileEntity -> Icons.Outlined.Description
                    isSystemSetting -> getSystemSettingIcon(entity.id)
                    entity is DeepSearchEntity -> Icons.Outlined.Search
                    else -> Icons.Outlined.Widgets
                }
                Icon(
                    imageVector = vector,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp)
                )
            }
        }

        Spacer(modifier = Modifier.width(14.dp))

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = entity.title,
                color = MaterialTheme.colorScheme.onBackground,
                fontSize = 16.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )

            if (!entity.subtitle.isNullOrBlank() || isSystemSetting) {
                // Settings results already sit under a "System Settings" header, so no per-row tag.
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = entity.subtitle ?: "System Setting",
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        if (entity is AppEntity && entity.isFrictionApp) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(26.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f))
            ) {
                Icon(
                    imageVector = Icons.Outlined.BubbleChart,
                    contentDescription = "Opens as a bubble",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(16.dp)
                )
            }
        } else if (entity is ConversationEntity) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(26.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f))
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Outlined.ArrowForward,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.secondary,
                    modifier = Modifier.size(13.dp)
                )
            }
        }
    }
}

/** Drops cached media thumbnails when the system is low on memory. */
internal fun clearThumbnailCache() = thumbnailMemoryCache.evictAll()

// Bounded memory cache in KB (max 6 MB) for media thumbnails
private val thumbnailMemoryCache = object : LruCache<String, Bitmap>(6 * 1024) {
    override fun sizeOf(key: String, value: Bitmap): Int {
        return (value.allocationByteCount / 1024).coerceAtLeast(1)
    }
}

private fun decodeSampledBitmapFromFile(filePath: String, reqWidth: Int, reqHeight: Int): Bitmap? {
    return try {
        val options = BitmapFactory.Options().apply {
            inJustDecodeBounds = true
        }
        BitmapFactory.decodeFile(filePath, options)
        var inSampleSize = 1
        if (options.outHeight > reqHeight || options.outWidth > reqWidth) {
            val halfHeight = options.outHeight / 2
            val halfWidth = options.outWidth / 2
            while ((halfHeight / inSampleSize) >= reqHeight && (halfWidth / inSampleSize) >= reqWidth) {
                inSampleSize *= 2
            }
        }
        options.inJustDecodeBounds = false
        options.inSampleSize = inSampleSize
        BitmapFactory.decodeFile(filePath, options)
    } catch (_: Throwable) {
        null
    }
}

@Composable
private fun MediaItemThumbnail(
    entity: SearchEntity,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val isMonochrome = LocalIsMonochromeTheme.current
    val initialCached = remember(entity.id) {
        thumbnailMemoryCache.get(entity.id)?.takeIf { !it.isRecycled }
    }
    var thumbnailBitmap by remember(entity.id) { mutableStateOf(initialCached) }
    var loadAttempted by remember(entity.id) { mutableStateOf(initialCached != null) }

    val isVideo = (entity as? MediaEntity)?.isVideo == true ||
            (entity as? FileEntity)?.mimeType?.startsWith("video/") == true ||
            (entity as? FileEntity)?.title?.lowercase()?.let { title ->
                VIDEO_EXTENSIONS.any { title.endsWith(it) }
            } == true

    val isImage = entity is MediaEntity ||
            (entity as? FileEntity)?.mimeType?.startsWith("image/") == true ||
            (entity as? FileEntity)?.title?.lowercase()?.let { title ->
                IMAGE_EXTENSIONS.any { title.endsWith(it) }
            } == true

    LaunchedEffect(entity.id) {
        if (thumbnailBitmap != null) return@LaunchedEffect
        val loaded = withContext(Dispatchers.IO) {
            try {
                val bitmap: Bitmap? = when (entity) {
                    is MediaEntity -> {
                        val uriStr = entity.iconUri
                        if (!uriStr.isNullOrBlank()) {
                            val uri = uriStr.toUri()
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                                try {
                                    context.contentResolver.loadThumbnail(uri, Size(160, 160), null)
                                } catch (_: Exception) { null }
                            } else {
                                val id = ContentUris.parseId(uri)
                                if (entity.isVideo) {
                                    @Suppress("DEPRECATION")
                                    MediaStore.Video.Thumbnails.getThumbnail(
                                        context.contentResolver, id, MediaStore.Video.Thumbnails.MINI_KIND, null
                                    )
                                } else {
                                    @Suppress("DEPRECATION")
                                    MediaStore.Images.Thumbnails.getThumbnail(
                                        context.contentResolver, id, MediaStore.Images.Thumbnails.MINI_KIND, null
                                    )
                                }
                            }
                        } else null
                    }
                    is FileEntity -> {
                        val fileUri = entity.launchIntent?.data
                        fileUri?.let { uri ->
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                                try {
                                    context.contentResolver.loadThumbnail(uri, Size(160, 160), null)
                                } catch (_: Exception) { null }
                            } else if (uri.scheme == "file" && uri.path != null) {
                                val filePath = uri.path!!
                                if (isVideo) {
                                    @Suppress("DEPRECATION")
                                    ThumbnailUtils.createVideoThumbnail(
                                        filePath, MediaStore.Images.Thumbnails.MINI_KIND
                                    )
                                } else if (isImage) {
                                    decodeSampledBitmapFromFile(filePath, 160, 160)
                                } else null
                            } else null
                        }
                    }
                    else -> null
                }
                if (bitmap != null && !bitmap.isRecycled) {
                    thumbnailMemoryCache.put(entity.id, bitmap)
                }
                bitmap?.takeIf { !it.isRecycled }
            } catch (_: Exception) {
                null
            }
        }
        thumbnailBitmap = loaded
        loadAttempted = true
    }

    Box(
        contentAlignment = Alignment.Center,
        modifier = modifier
            .size(44.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f))
    ) {
        val currentBitmap = thumbnailBitmap
        if (currentBitmap != null && !currentBitmap.isRecycled) {
            Image(
                bitmap = currentBitmap.asImageBitmap(),
                contentDescription = entity.title,
                contentScale = ContentScale.Crop,
                colorFilter = if (isMonochrome) MonochromeComposeColorFilter else null,
                modifier = Modifier.fillMaxSize()
            )
            if (isVideo) {
                VideoBadgeOverlay()
            }
        } else {
            val mediaUri = (entity as? MediaEntity)?.iconUri ?: (entity as? FileEntity)?.launchIntent?.data?.toString()
            if (loadAttempted && !mediaUri.isNullOrBlank()) {
                val placeholderPainter = rememberVectorPainter(if (isVideo) Icons.Outlined.Videocam else Icons.Outlined.Image)
                AsyncImage(
                    model = ImageRequest.Builder(context)
                        .data(mediaUri)
                        .crossfade(true)
                        .size(160, 160)
                        .build(),
                    contentDescription = entity.title,
                    contentScale = ContentScale.Crop,
                    colorFilter = if (isMonochrome) MonochromeComposeColorFilter else null,
                    placeholder = placeholderPainter,
                    error = placeholderPainter,
                    fallback = placeholderPainter,
                    modifier = Modifier.fillMaxSize()
                )
                if (isVideo) {
                    VideoBadgeOverlay()
                }
            } else {
                val vector = if (isVideo) Icons.Outlined.Videocam else Icons.Outlined.Image
                Icon(
                    imageVector = vector,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(22.dp)
                )
            }
        }
    }
}

@Composable
private fun VideoBadgeOverlay() {
    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .size(20.dp)
            .clip(CircleShape)
            .background(Color.Black.copy(alpha = 0.55f))
    ) {
        Icon(
            imageVector = Icons.Outlined.PlayArrow,
            contentDescription = "Video",
            tint = Color.White,
            modifier = Modifier.size(13.dp)
        )
    }
}
