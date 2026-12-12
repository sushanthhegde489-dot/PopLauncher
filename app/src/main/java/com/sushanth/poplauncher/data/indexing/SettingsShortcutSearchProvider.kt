package com.sushanth.poplauncher.data.indexing

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.Settings
import com.sushanth.poplauncher.data.model.DeepSearchEntity
import com.sushanth.poplauncher.data.model.SearchEntity
import com.sushanth.poplauncher.data.model.SearchType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class SettingShortcutItem(
    val id: String,
    val title: String,
    val subtitle: String,
    val action: String,
    val keywords: List<String>
) {
    internal val lowerTitle: String = title.lowercase()
    internal val lowerSubtitle: String = subtitle.lowercase()
    internal val tokenizedKeywords: List<List<String>> = keywords.map { kw ->
        kw.lowercase().split(WHITESPACE_REGEX).filter { it.isNotBlank() }
    }

    companion object {
        internal val WHITESPACE_REGEX = Regex("\\s+")
    }
}

class SettingsShortcutSearchProvider : SearchProvider {

    override val type: SearchType = SearchType.APP
    override val displayName: String = "System Settings"

    @SuppressLint("InlinedApi")
    private val notificationAction = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        Settings.ACTION_ALL_APPS_NOTIFICATION_SETTINGS
    } else {
        "android.settings.NOTIFICATION_SETTINGS"
    }

    private val shortcuts = listOf(
        SettingShortcutItem("setting:wifi", "Wi-Fi & networks", "Configure wireless connections", Settings.ACTION_WIFI_SETTINGS, listOf("wifi", "network", "internet", "wireless", "wlan")),
        SettingShortcutItem("setting:bluetooth", "Bluetooth", "Pair headphones & devices", Settings.ACTION_BLUETOOTH_SETTINGS, listOf("bluetooth", "bt", "pair", "devices")),
        SettingShortcutItem("setting:display", "Display & brightness", "Dark mode, font size & wallpaper", Settings.ACTION_DISPLAY_SETTINGS, listOf("display", "brightness", "screen", "dark mode", "font", "theme")),
        SettingShortcutItem("setting:battery", "Battery & power", "Battery usage & power saver", Settings.ACTION_BATTERY_SAVER_SETTINGS, listOf("battery", "power", "charging", "battery saver", "energy")),
        SettingShortcutItem("setting:sound", "Sound & volume", "Ringtone, media volume & vibration", Settings.ACTION_SOUND_SETTINGS, listOf("sound", "volume", "ringtone", "vibrate", "audio", "mute")),
        SettingShortcutItem("setting:storage", "Storage & memory", "Device storage & free space", Settings.ACTION_INTERNAL_STORAGE_SETTINGS, listOf("storage", "memory", "sd card", "space", "disk")),
        SettingShortcutItem("setting:apps", "Apps & permissions", "Manage installed applications", Settings.ACTION_APPLICATION_SETTINGS, listOf("apps", "applications", "installed apps", "default apps", "permissions")),
        SettingShortcutItem("setting:notifications", "Notifications", "App notification preferences", notificationAction, listOf("notifications", "alerts", "notification history")),
        SettingShortcutItem("setting:location", "Location & GPS", "Location access & GPS settings", Settings.ACTION_LOCATION_SOURCE_SETTINGS, listOf("location", "gps", "position", "map")),
        SettingShortcutItem("setting:hotspot", "Hotspot & tethering", "Share mobile data via Wi-Fi", "android.settings.TETHER_SETTINGS", listOf("hotspot", "tethering", "share internet", "mobile hotspot")),
        SettingShortcutItem("setting:airplane", "Airplane mode", "Toggle all wireless radios", Settings.ACTION_AIRPLANE_MODE_SETTINGS, listOf("airplane", "flight mode", "offline")),
        SettingShortcutItem("setting:developer", "Developer options", "USB debugging & advanced tools", Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS, listOf("developer", "usb debugging", "adb", "dev options")),
        SettingShortcutItem("setting:security", "Security & lock screen", "PIN, password & device security", Settings.ACTION_SECURITY_SETTINGS, listOf("security", "lock screen", "password", "pin", "pattern")),
        SettingShortcutItem("setting:privacy", "Privacy & permissions", "App permissions & camera/mic access", Settings.ACTION_PRIVACY_SETTINGS, listOf("privacy", "permissions", "microphone", "camera")),
        SettingShortcutItem("system:private_space", "Private space", "Android Private Space • Tap to unlock or open", "poplauncher.action.OPEN_PRIVATE_SPACE", listOf("private space", "privatespace")),
        SettingShortcutItem("system:hidden_apps", "Hidden apps", "Launcher Hidden Apps • Tap to view or configure", "poplauncher.action.OPEN_HIDDEN_APPS", listOf("hidden apps", "hiddenapps")),
        SettingShortcutItem("setting:accessibility", "Accessibility", "Screen readers, display magnification & captions", Settings.ACTION_ACCESSIBILITY_SETTINGS, listOf("accessibility", "talkback", "screen reader", "captions", "magnification", "hearing", "dexterity")),
        SettingShortcutItem("setting:nfc", "NFC & contactless payments", "Tap to pay & contactless data sharing", Settings.ACTION_NFC_SETTINGS, listOf("nfc", "contactless", "tap to pay", "google pay", "wallet", "payments")),
        SettingShortcutItem("setting:cast", "Cast & screen sharing", "Stream screen or audio to external displays", Settings.ACTION_CAST_SETTINGS, listOf("cast", "screen mirroring", "chromecast", "wireless display", "smart view", "share screen")),
        SettingShortcutItem("setting:vpn", "VPN & secure networking", "Manage Virtual Private Networks", Settings.ACTION_VPN_SETTINGS, listOf("vpn", "virtual private network", "tunnel", "dns", "secure")),
        SettingShortcutItem("setting:accounts", "Passwords & accounts", "Google accounts, autofill & cloud sync", Settings.ACTION_SYNC_SETTINGS, listOf("accounts", "passwords", "sync", "google account", "autofill", "backup")),
        SettingShortcutItem("setting:data_usage", "Data usage & mobile network", "Monitor mobile cellular data & Wi-Fi usage", "android.settings.DATA_USAGE_SETTINGS", listOf("data usage", "mobile data", "data saver", "cellular", "sim", "network")),
        SettingShortcutItem("setting:dnd", "Do not disturb", "Silence notifications, calls & alerts", Settings.ACTION_ZEN_MODE_PRIORITY_SETTINGS, listOf("do not disturb", "dnd", "zen mode", "silence", "priority", "quiet time")),
        SettingShortcutItem("setting:default_apps", "Default apps", "Set default browser, phone & SMS app", Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS, listOf("default apps", "default browser", "default assistant", "defaults", "default phone")),
        SettingShortcutItem("setting:home", "Default home app", "Choose default launcher or home screen app", Settings.ACTION_HOME_SETTINGS, listOf("home app", "default launcher", "home screen", "launcher")),
        SettingShortcutItem("setting:night_light", "Night light & eye comfort", "Reduce blue light for night reading", "android.settings.NIGHT_DISPLAY_SETTINGS", listOf("night light", "blue light", "eye comfort", "reading mode", "warm display")),
        SettingShortcutItem("setting:emergency", "Emergency & safety", "Emergency SOS, alerts & medical info", "android.settings.EMERGENCY_SETTINGS", listOf("emergency", "sos", "safety", "medical info", "crisis alerts")),
        SettingShortcutItem("setting:date", "Date & time", "Automatic time & timezone", Settings.ACTION_DATE_SETTINGS, listOf("date", "time", "clock", "timezone")),
        SettingShortcutItem("setting:language", "Language & input", "System language & keyboard", Settings.ACTION_LOCALE_SETTINGS, listOf("language", "locale", "keyboard", "input")),
        SettingShortcutItem("setting:about", "About phone", "Android version, model & build", Settings.ACTION_DEVICE_INFO_SETTINGS, listOf("about", "about phone", "android version", "model", "build number")),
        SettingShortcutItem("setting:main", "Android system settings", "All device settings", Settings.ACTION_SETTINGS, listOf("settings", "system settings", "configure"))
    )

    private val prebuiltEntities: Map<String, SearchEntity> = shortcuts.associate { it.id to createEntity(it) }

    override suspend fun isAvailable(context: Context): Boolean = true

    override suspend fun index(context: Context): List<SearchEntity> =
        prebuiltEntities.values.toList()

    override suspend fun search(query: String, context: Context): List<SearchEntity> =
        withContext(Dispatchers.Default) {
            val q = query.trim().lowercase()
            if (q.isEmpty()) return@withContext emptyList()

            val queryWords = q.split(SettingShortcutItem.WHITESPACE_REGEX).filter { it.isNotBlank() }

            shortcuts.mapNotNull { item ->
                val matches = when (item.id) {
                    // Hidden apps and private space must work ONLY when fully searched by their name
                    "system:private_space" -> q == "private space" || q == "privatespace"
                    "system:hidden_apps" -> q == "hidden apps" || q == "hiddenapps"
                    else -> {
                        item.lowerTitle.contains(q) ||
                            item.lowerSubtitle.contains(q) ||
                            (queryWords.isNotEmpty() && item.tokenizedKeywords.any { kwWords ->
                                queryWords.all { qw -> kwWords.any { kw -> kw.startsWith(qw) } }
                            })
                    }
                }
                if (matches) prebuiltEntities[item.id] else null
            }
        }

    private fun createEntity(item: SettingShortcutItem): SearchEntity {
        val intent = Intent(item.action).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return DeepSearchEntity(
            id = item.id,
            title = item.title,
            subtitle = item.subtitle,
            source = "System Settings",
            appPackage = "com.android.settings",
            launchIntent = intent,
            searchableTerms = item.keywords + listOf(item.title, item.subtitle)
        )
    }
}
