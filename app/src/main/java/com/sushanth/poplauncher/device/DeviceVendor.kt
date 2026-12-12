package com.sushanth.poplauncher.device

import android.app.WallpaperManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.content.pm.ResolveInfo
import android.os.Build
import android.provider.AlarmClock

private const val SAMSUNG_CLOCK_PKG = "com.sec.android.app.clockpackage"
private const val SAMSUNG_GALLERY_PKG = "com.sec.android.gallery3d"

/** An app that can handle some intent, reduced to what preference ranking needs. */
data class AppCandidate(
    val packageName: String,
    val activityName: String,
    val isSystemApp: Boolean
)

/**
 * Phone maker detection plus the maker's own apps (clock, gallery, wallpaper, widgets) that we
 * prefer over generic defaults on that maker's phones.
 */
enum class DeviceVendor(
    val displayName: String,
    private val packagePrefixes: List<String>,
    /** The maker's clock app(s), most likely first. */
    val clockPackages: List<String> = emptyList(),
    val galleryPackages: List<String> = emptyList()
) {
    NOTHING("Nothing", listOf("com.nothing.", "com.nothingtech.")),
    SAMSUNG(
        "Samsung",
        listOf("com.sec.android.", "com.samsung.android.", "com.samsung."),
        clockPackages = listOf(SAMSUNG_CLOCK_PKG),
        galleryPackages = listOf(SAMSUNG_GALLERY_PKG)
    ),
    XIAOMI(
        "Xiaomi",
        listOf("com.miui.", "com.xiaomi.", "com.mi."),
        clockPackages = listOf("com.android.deskclock"),
        galleryPackages = listOf("com.miui.gallery")
    ),
    ONEPLUS(
        "OnePlus",
        listOf("com.oneplus.", "com.oplus.", "com.coloros.", "net.oneplus."),
        clockPackages = listOf("com.oneplus.deskclock", "com.coloros.alarmclock"),
        galleryPackages = listOf("com.oneplus.gallery", "com.coloros.gallery3d")
    ),
    OPPO(
        "OPPO",
        listOf("com.coloros.", "com.oplus.", "com.heytap.", "com.oppo.", "com.realme."),
        clockPackages = listOf("com.coloros.alarmclock"),
        galleryPackages = listOf("com.coloros.gallery3d")
    ),
    VIVO(
        "vivo",
        listOf("com.vivo.", "com.bbk.", "com.iqoo."),
        clockPackages = listOf("com.android.BBKClock"),
        galleryPackages = listOf("com.vivo.gallery")
    ),
    HUAWEI(
        "Huawei",
        listOf("com.huawei.", "com.hihonor.", "com.honor."),
        clockPackages = listOf("com.huawei.deskclock", "com.hihonor.deskclock", "com.android.deskclock"),
        galleryPackages = listOf("com.huawei.photos", "com.hihonor.photos")
    ),
    MOTOROLA("Motorola", listOf("com.motorola.")),
    OTHER("", emptyList());

    /** True when a package belongs to this maker's own apps. */
    fun ownsPackage(packageName: String): Boolean =
        packageName in clockPackages || packageName in galleryPackages ||
            packagePrefixes.any { packageName.startsWith(it) }

    /** Lower value = shown earlier. The maker's clock and gallery lead, then its other apps. */
    fun featuredRank(packageName: String): Int = when {
        packageName in clockPackages -> 0
        packageName in galleryPackages -> 1
        ownsPackage(packageName) -> 2
        else -> 3
    }

    /**
     * Picks the app to use for something the phone maker ships its own app for.
     * Order: the maker's known app > any other app by the maker > a preinstalled non-Google app.
     * Returns null when nothing beats the system default (e.g. on Pixels or stock-like phones).
     */
    fun pickPreferred(candidates: List<AppCandidate>, knownPackages: List<String> = emptyList()): AppCandidate? {
        if (this == OTHER || candidates.isEmpty()) return null
        knownPackages.forEach { pkg -> candidates.firstOrNull { it.packageName == pkg }?.let { return it } }
        candidates.firstOrNull { ownsPackage(it.packageName) }?.let { return it }
        return candidates.firstOrNull { it.isSystemApp && !isGenericPackage(it.packageName) }
    }

    /** The maker's own app, or something it preinstalled that isn't a stock Google/AOSP app. */
    fun isMakerApp(candidate: AppCandidate): Boolean =
        this != OTHER && (ownsPackage(candidate.packageName) ||
            (candidate.isSystemApp && !isGenericPackage(candidate.packageName)))

    companion object {
        const val SAMSUNG_CLOCK_PACKAGE = SAMSUNG_CLOCK_PKG
        const val SAMSUNG_GALLERY_PACKAGE = SAMSUNG_GALLERY_PKG

        val current: DeviceVendor by lazy { fromBuild(Build.MANUFACTURER, Build.BRAND) }

        fun fromBuild(manufacturer: String?, brand: String?): DeviceVendor {
            val text = "${manufacturer.orEmpty()} ${brand.orEmpty()}".lowercase()
            return when {
                "nothing" in text -> NOTHING
                "samsung" in text -> SAMSUNG
                "oneplus" in text -> ONEPLUS
                "oppo" in text || "realme" in text -> OPPO
                "xiaomi" in text || "redmi" in text || "poco" in text -> XIAOMI
                "vivo" in text || "iqoo" in text -> VIVO
                "huawei" in text || "honor" in text -> HUAWEI
                "motorola" in text -> MOTOROLA
                else -> OTHER
            }
        }

        /** Google / AOSP apps that are preinstalled everywhere, so they don't count as the maker's own. */
        fun isGenericPackage(pkg: String): Boolean =
            pkg.startsWith("com.google.") ||
                (pkg.startsWith("com.android.") && pkg != "com.android.deskclock" && pkg != "com.android.BBKClock")

        fun candidatesFor(context: Context, intent: Intent): List<AppCandidate> {
            val pm = context.packageManager
            val resolved: List<ResolveInfo> = runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    pm.queryIntentActivities(intent, PackageManager.ResolveInfoFlags.of(PackageManager.MATCH_DEFAULT_ONLY.toLong()))
                } else {
                    @Suppress("DEPRECATION")
                    pm.queryIntentActivities(intent, PackageManager.MATCH_DEFAULT_ONLY)
                }
            }.getOrDefault(emptyList())
            return resolved.mapNotNull { info ->
                val activity = info.activityInfo ?: return@mapNotNull null
                if (activity.packageName == context.packageName) return@mapNotNull null
                AppCandidate(
                    packageName = activity.packageName,
                    activityName = activity.name,
                    isSystemApp = (activity.applicationInfo.flags and ApplicationInfo.FLAG_SYSTEM) != 0
                )
            }.distinctBy { it.packageName to it.activityName }
        }

        private fun isInstalled(context: Context, pkg: String): Boolean = runCatching {
            context.packageManager.getApplicationInfo(pkg, 0)
            true
        }.getOrDefault(false)

        @Volatile
        private var galleryPackageCache: String? = null
        @Volatile
        private var galleryResolved = false

        /** The maker's gallery app if installed, else null (system default). */
        fun preferredGalleryPackage(context: Context): String? {
            if (!galleryResolved) {
                galleryPackageCache = current.galleryPackages.firstOrNull { isInstalled(context, it) }
                galleryResolved = true
            }
            return galleryPackageCache
        }

        /**
         * Opens the phone maker's own clock app (Samsung Clock, OnePlus Clock...), else the default alarms screen.
         * The maker's app is opened at its main screen: on Samsung the SHOW_ALARMS handler is a bare
         * alarm-list activity, not the Clock app.
         */
        fun clockIntent(context: Context): Intent {
            val vendor = current
            vendor.clockPackages.forEach { pkg ->
                context.packageManager.getLaunchIntentForPackage(pkg)?.let {
                    return it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
            }
            val showAlarms = Intent(AlarmClock.ACTION_SHOW_ALARMS)
            val preferred = vendor.pickPreferred(candidatesFor(context, showAlarms))
            if (preferred != null) {
                context.packageManager.getLaunchIntentForPackage(preferred.packageName)?.let {
                    return it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
            }
            return showAlarms.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }

        /** Pins a view intent to the maker's gallery if that app can handle it. */
        fun preferVendorGallery(context: Context, intent: Intent): Intent {
            val pkg = preferredGalleryPackage(context) ?: return intent
            val pinned = Intent(intent).setPackage(pkg)
            val resolves = runCatching {
                context.packageManager.resolveActivity(pinned, PackageManager.MATCH_DEFAULT_ONLY) != null
            }.getOrDefault(false)
            return if (resolves) pinned else intent
        }

        /**
         * The maker's own wallpaper / theme screens. These usually don't answer the generic
         * SET_WALLPAPER intent, so they are opened directly. Only the ones installed are shown.
         */
        fun makerWallpaperIntents(context: Context): List<Intent> {
            val actions = when (current) {
                // Samsung "Wallpaper and style"
                SAMSUNG -> listOf("com.samsung.intent.action.WALLPAPER_SETTING")
                else -> emptyList()
            }
            val themePackages = when (current) {
                SAMSUNG -> listOf("com.samsung.android.themestore")
                XIAOMI -> listOf("com.android.thememanager")
                ONEPLUS, OPPO -> listOf("com.oplus.wallpapers", "com.heytap.themestore", "com.oneplus.wallpaper")
                VIVO -> listOf("com.bbk.theme")
                HUAWEI -> listOf("com.huawei.android.thememanager", "com.hihonor.android.thememanager")
                NOTHING -> listOf("com.nothing.wallpaper")
                else -> emptyList()
            }
            val pm = context.packageManager
            val byAction = actions.map { Intent(it) }.filter {
                runCatching { pm.resolveActivity(it, PackageManager.MATCH_DEFAULT_ONLY) != null }.getOrDefault(false)
            }
            val byPackage = themePackages.mapNotNull { pm.getLaunchIntentForPackage(it) }
            return byAction + byPackage
        }

        /** Every app that can set a wallpaper, plus the live wallpaper picker. */
        fun wallpaperIntents(): List<Intent> = listOf(
            Intent(Intent.ACTION_SET_WALLPAPER),
            Intent(WallpaperManager.ACTION_LIVE_WALLPAPER_CHOOSER)
        )
    }
}
