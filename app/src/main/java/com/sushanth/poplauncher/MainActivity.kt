package com.sushanth.poplauncher

import android.content.ComponentCallbacks2
import coil.Coil
import coil.ImageLoader
import coil.memory.MemoryCache
import com.sushanth.poplauncher.util.IconUtils
import com.sushanth.poplauncher.search.clearThumbnailCache
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableIntStateOf
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.sushanth.poplauncher.ui.appMotionScale
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.platform.createLifecycleAwareWindowRecomposer
import androidx.compose.ui.InternalComposeUiApi
import android.Manifest
import android.app.ActivityOptions
import android.app.role.RoleManager
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Intent
import android.content.pm.LauncherApps
import android.content.pm.PackageManager
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Process
import android.os.UserHandle
import android.provider.Settings
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.core.content.ContextCompat
import androidx.core.graphics.drawable.toDrawable
import androidx.core.net.toUri
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.lifecycleScope
import com.sushanth.poplauncher.data.indexing.RecentContacts
import com.sushanth.poplauncher.data.model.AppEntity
import com.sushanth.poplauncher.data.model.ConversationEntity
import com.sushanth.poplauncher.data.model.PersonEntity
import com.sushanth.poplauncher.data.model.SearchEntity
import com.sushanth.poplauncher.data.model.SearchType
import com.sushanth.poplauncher.data.repository.AppRepository
import com.sushanth.poplauncher.data.repository.SearchRepository
import com.sushanth.poplauncher.data.repository.SettingsRepository
import com.sushanth.poplauncher.home.HomeScreen
import com.sushanth.poplauncher.settings.AppGroupsScreen
import com.sushanth.poplauncher.settings.ConversationAppsScreen
import com.sushanth.poplauncher.settings.FrictionAppsScreen
import com.sushanth.poplauncher.settings.HiddenAppsSetupScreen
import com.sushanth.poplauncher.settings.SettingsScreen
import com.sushanth.poplauncher.ui.theme.PopLauncherTheme
import com.sushanth.poplauncher.util.PrivateSpaceHelper
import com.sushanth.poplauncher.widgets.LauncherAppWidgetHost
import com.sushanth.poplauncher.widgets.VisualWidgetPickerScreen
import com.sushanth.poplauncher.widgets.WidgetManager
import com.sushanth.poplauncher.widgets.custom.CustomWidgetCatalogRepository
import com.sushanth.poplauncher.widgets.builtin.BuiltinWidgetRepository
import com.sushanth.poplauncher.widgets.custom.CustomWidgetRepository
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

enum class LauncherScreen {
    HOME,
    SETTINGS,
    FRICTION_APPS,
    HIDDEN_APPS_SETUP,
    CONVERSATION_APPS,
    APP_GROUPS,
    WIDGET_PICKER,
}

enum class FileAccessState {
    ALL_FILES,
    MEDIASTORE_ONLY,
    DENIED
}

enum class MediaAccessState {
    FULL,
    SELECTED_ONLY,
    DENIED
}

private var imageLoaderConfigured = false

class MainActivity : ComponentActivity() {

    private lateinit var appRepository: AppRepository
    private lateinit var settingsRepository: SettingsRepository
    private lateinit var searchRepository: SearchRepository
    private lateinit var widgetManager: WidgetManager
    private lateinit var launcherAppWidgetHost: LauncherAppWidgetHost
    private lateinit var appWidgetManager: AppWidgetManager
    private lateinit var customWidgetRepository: CustomWidgetRepository
    private lateinit var builtinWidgetRepository: BuiltinWidgetRepository
    private lateinit var customWidgetCatalogRepository: CustomWidgetCatalogRepository

    private var pendingWidgetId: Int = AppWidgetManager.INVALID_APPWIDGET_ID
    private var pendingWidgetInfo: AppWidgetProviderInfo? = null
    private var pendingPinItemRequest: LauncherApps.PinItemRequest? = null
    private var packageRefreshJob: Job? = null
    private val currentScreen = mutableStateOf(LauncherScreen.HOME)
    private val homePressCount = mutableIntStateOf(0)

    // Widget Bind Launcher (For permission dialog when bindAppWidgetIdIfAllowed returns false)
    private val widgetBindLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == RESULT_OK && pendingWidgetId != AppWidgetManager.INVALID_APPWIDGET_ID) {
            val widgetId = pendingWidgetId
            val info = pendingWidgetInfo
            val pinRequest = pendingPinItemRequest
            if (pinRequest != null) {
                try {
                    val accepted = pinRequest.accept(Bundle().apply {
                        putInt(AppWidgetManager.EXTRA_APPWIDGET_ID, widgetId)
                    })
                    if (!accepted) {
                        launcherAppWidgetHost.deleteAppWidgetId(widgetId)
                        pendingWidgetId = AppWidgetManager.INVALID_APPWIDGET_ID
                        pendingWidgetInfo = null
                        pendingPinItemRequest = null
                        Toast.makeText(this, "Widget pin request was rejected", Toast.LENGTH_SHORT).show()
                        return@registerForActivityResult
                    }
                } catch (e: Exception) {
                    launcherAppWidgetHost.deleteAppWidgetId(widgetId)
                    pendingWidgetId = AppWidgetManager.INVALID_APPWIDGET_ID
                    pendingWidgetInfo = null
                    pendingPinItemRequest = null
                    Toast.makeText(this, "Could not accept widget pin request: ${e.localizedMessage}", Toast.LENGTH_SHORT).show()
                    return@registerForActivityResult
                }
                pendingPinItemRequest = null
            }
            if (info != null) {
                proceedAfterWidgetBound(widgetId, info)
            } else {
                widgetManager.addPageWidget(widgetId)
                pendingWidgetId = AppWidgetManager.INVALID_APPWIDGET_ID
                pendingWidgetInfo = null
            }
        } else if (pendingWidgetId != AppWidgetManager.INVALID_APPWIDGET_ID) {
            launcherAppWidgetHost.deleteAppWidgetId(pendingWidgetId)
            pendingWidgetId = AppWidgetManager.INVALID_APPWIDGET_ID
            pendingWidgetInfo = null
            pendingPinItemRequest = null
        }
    }

    // Widget Configure Launcher (fallback if AppWidgetHost.startAppWidgetConfigureActivityForResult is unavailable)
    private val widgetConfigureLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        handleWidgetConfigurationResult(result.resultCode)
    }

    private fun handleWidgetConfigurationResult(resultCode: Int) {
        val widgetId = pendingWidgetId
        val info = pendingWidgetInfo
        if (widgetId != AppWidgetManager.INVALID_APPWIDGET_ID) {
            val isConfigOptional = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                info != null &&
                (info.widgetFeatures and AppWidgetProviderInfo.WIDGET_FEATURE_CONFIGURATION_OPTIONAL) != 0
            if (resultCode == RESULT_OK || isConfigOptional) {
                widgetManager.addPageWidget(widgetId)
            } else {
                launcherAppWidgetHost.deleteAppWidgetId(widgetId)
            }
        }
        pendingWidgetId = AppWidgetManager.INVALID_APPWIDGET_ID
        pendingWidgetInfo = null
    }

    // Permission launcher for local search (Contacts, Files, Photos/Media)
    private val permissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) {
        searchRepository.triggerReindex()
    }

    // Default Launcher Role/Settings Launcher
    private val defaultLauncherLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) {
        searchRepository.triggerReindexIfDue()
    }

    fun requestSetDefaultLauncher() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val roleManager = getSystemService(RoleManager::class.java)
            if (roleManager?.isRoleAvailable(RoleManager.ROLE_HOME) == true && !roleManager.isRoleHeld(RoleManager.ROLE_HOME)) {
                val intent = roleManager.createRequestRoleIntent(RoleManager.ROLE_HOME)
                try {
                    // Do NOT add FLAG_ACTIVITY_NEW_TASK for RoleManager.
                    // RoleManager requires being launched via startActivityForResult or ActivityResultLauncher without FLAG_ACTIVITY_NEW_TASK!
                    defaultLauncherLauncher.launch(intent)
                    return
                } catch (_: Exception) {}
            }
        }

        // Fallback 1: Settings.ACTION_HOME_SETTINGS
        try {
            val intent = Intent(Settings.ACTION_HOME_SETTINGS)
            defaultLauncherLauncher.launch(intent)
            return
        } catch (_: Exception) {}

        // Fallback 2: Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS
        try {
            val intent = Intent(Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS)
            defaultLauncherLauncher.launch(intent)
            return
        } catch (_: Exception) {}

        // Fallback 3: Settings.ACTION_APPLICATION_DETAILS_SETTINGS
        try {
            val intent = Intent(
                Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                "package:$packageName".toUri()
            )
            defaultLauncherLauncher.launch(intent)
            return
        } catch (_: Exception) {}

        // Fallback 4: Intent.CATEGORY_HOME
        try {
            val homeIntent = Intent(Intent.ACTION_MAIN).apply {
                addCategory(Intent.CATEGORY_HOME)
                flags = Intent.FLAG_ACTIVITY_NEW_TASK
            }
            startActivity(homeIntent)
        } catch (_: Exception) {
            try {
                val settingsIntent = Intent(Settings.ACTION_SETTINGS).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                startActivity(settingsIntent)
            } catch (_: Exception) {}
        }
    }

    fun openDialer(phoneNumber: String) {
        if (phoneNumber.isBlank()) return
        try {
            val dialIntent = Intent(Intent.ACTION_DIAL).apply {
                data = "tel:${Uri.encode(phoneNumber)}".toUri()
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            startActivity(dialIntent)
        } catch (_: Exception) {}
    }

    fun getFileAccessState(): FileAccessState {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val hasImg = ContextCompat.checkSelfPermission(this, Manifest.permission.READ_MEDIA_IMAGES) == PackageManager.PERMISSION_GRANTED
            val hasVid = ContextCompat.checkSelfPermission(this, Manifest.permission.READ_MEDIA_VIDEO) == PackageManager.PERMISSION_GRANTED
            val hasAud = ContextCompat.checkSelfPermission(this, Manifest.permission.READ_MEDIA_AUDIO) == PackageManager.PERMISSION_GRANTED
            val hasVisual = Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE &&
                    ContextCompat.checkSelfPermission(this, Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED) == PackageManager.PERMISSION_GRANTED
            return if (hasImg || hasVid || hasAud || hasVisual) FileAccessState.MEDIASTORE_ONLY else FileAccessState.DENIED
        }
        val hasStorage = ContextCompat.checkSelfPermission(this, Manifest.permission.READ_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED
        return if (hasStorage) FileAccessState.ALL_FILES else FileAccessState.DENIED
    }

    fun getMediaAccessState(): MediaAccessState {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val hasImg = ContextCompat.checkSelfPermission(this, Manifest.permission.READ_MEDIA_IMAGES) == PackageManager.PERMISSION_GRANTED
            val hasVid = ContextCompat.checkSelfPermission(this, Manifest.permission.READ_MEDIA_VIDEO) == PackageManager.PERMISSION_GRANTED
            val hasVisual = Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE &&
                    ContextCompat.checkSelfPermission(this, Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED) == PackageManager.PERMISSION_GRANTED
            return when {
                hasImg || hasVid -> MediaAccessState.FULL
                hasVisual -> MediaAccessState.SELECTED_ONLY
                else -> MediaAccessState.DENIED
            }
        }
        val hasStorage = ContextCompat.checkSelfPermission(this, Manifest.permission.READ_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED
        return if (hasStorage) MediaAccessState.FULL else MediaAccessState.DENIED
    }

    /**
     * Request permissions for enabled search providers.
     */
    fun requestSearchPermissions() {
        val enabled = settingsRepository.settings.value.enabledProviders
        requestPermissionsForProviders(enabled)
    }

    /**
     * Request standard runtime storage/media permissions for file search.
     */
    fun requestFileSearchAccess() {
        requestPermissionsForProviders(setOf(SearchType.FILE))
    }

    /**
     * Requests ONLY the specific permissions required for the provided set of SearchTypes.
     */
    fun requestPermissionsForProviders(providers: Set<SearchType>) {
        val neededPermissions = mutableSetOf<String>()

        for (provider in providers) {
            neededPermissions.addAll(getMissingPermissionsForProvider(provider))
        }

        if (neededPermissions.isNotEmpty()) {
            permissionLauncher.launch(neededPermissions.toTypedArray())
        }
    }

    /**
     * Returns the specific missing permissions for a given SearchType provider.
     */
    fun getMissingPermissionsForProvider(provider: SearchType): List<String> {
        val missing = mutableListOf<String>()
        when (provider) {
            SearchType.PERSON -> {
                if (ContextCompat.checkSelfPermission(this, Manifest.permission.READ_CONTACTS) != PackageManager.PERMISSION_GRANTED) {
                    missing.add(Manifest.permission.READ_CONTACTS)
                }
            }
            SearchType.FILE -> {
                if (getFileAccessState() == FileAccessState.DENIED) {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        missing.add(Manifest.permission.READ_MEDIA_IMAGES)
                        missing.add(Manifest.permission.READ_MEDIA_VIDEO)
                        missing.add(Manifest.permission.READ_MEDIA_AUDIO)
                    } else {
                        missing.add(Manifest.permission.READ_EXTERNAL_STORAGE)
                    }
                }
            }
            SearchType.MEDIA -> {
                if (getMediaAccessState() == MediaAccessState.DENIED) {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        missing.add(Manifest.permission.READ_MEDIA_IMAGES)
                        missing.add(Manifest.permission.READ_MEDIA_VIDEO)
                    } else {
                        missing.add(Manifest.permission.READ_EXTERNAL_STORAGE)
                    }
                }
            }
            else -> {}
        }
        return missing
    }

    /**
     * Checks if permissions for a given SearchType provider are granted on the device.
     */
    fun hasPermissionForProvider(provider: SearchType): Boolean {
        return when (provider) {
            SearchType.FILE -> getFileAccessState() != FileAccessState.DENIED
            SearchType.MEDIA -> getMediaAccessState() != MediaAccessState.DENIED
            else -> getMissingPermissionsForProvider(provider).isEmpty()
        }
    }

    /**
     * Requests ONLY the specific permissions required for the specified provider.
     */
    fun requestPermissionForProvider(provider: SearchType) {
        if (provider == SearchType.FILE) {
            requestPermissionsForProviders(setOf(SearchType.FILE))
            return
        }
        val missing = getMissingPermissionsForProvider(provider)
        if (missing.isNotEmpty()) {
            permissionLauncher.launch(missing.toTypedArray())
        }
    }

    /** Coil keeps up to 25% of app memory for images by default; search thumbnails need far less. */
    private fun configureImageLoader() {
        if (imageLoaderConfigured) return
        imageLoaderConfigured = true
        val appContext = applicationContext
        Coil.setImageLoader {
            ImageLoader.Builder(appContext)
                .memoryCache { MemoryCache.Builder(appContext).maxSizePercent(0.10).build() }
                .build()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        configureImageLoader()
        // Battery widget graph: record levels from launch, even before the widget is shown.
        com.sushanth.poplauncher.widgets.builtin.services.BatteryHistory.start(this)

        appRepository = AppRepository(this)
        settingsRepository = SettingsRepository(this)
        searchRepository = SearchRepository(this, appRepository, settingsRepository)
        widgetManager = WidgetManager(this)
        launcherAppWidgetHost = LauncherAppWidgetHost(this)
        appWidgetManager = AppWidgetManager.getInstance(this)
        customWidgetRepository = CustomWidgetRepository(this)
        builtinWidgetRepository = BuiltinWidgetRepository(this)
        customWidgetCatalogRepository = CustomWidgetCatalogRepository(
            this,
            getString(R.string.custom_widgets_manifest_url)
        )

        lifecycleScope.launch {
            val apps = appRepository.refreshApps()
            if (apps.isNotEmpty()) {
                settingsRepository.cleanupUninstalled(apps.mapTo(HashSet()) { it.packageName })
            }
        }

        // Listen for app installs/removals for the whole activity lifetime. Registering only while
        // started missed apps installed or uninstalled while the user was in another app.
        try {
            getSystemService(LauncherApps::class.java)?.registerCallback(launcherAppsCallback)
        } catch (_: Exception) {}

        handlePinItemRequest(intent)

        window.addFlags(WindowManager.LayoutParams.FLAG_SHOW_WALLPAPER)
        window.setBackgroundDrawable(Color.TRANSPARENT.toDrawable())

        // One speed knob for every Compose animation, driven by Settings > Animation level.
        // Same lifecycle-aware recomposer Compose would create, plus the motion scale.
        appMotionScale.refreshSystemScale(this)
        @OptIn(InternalComposeUiApi::class)
        val recomposer = window.decorView.createLifecycleAwareWindowRecomposer(appMotionScale, lifecycle)
        setContent(parent = recomposer) {
            val settings by settingsRepository.settings.collectAsStateWithLifecycle()
            SideEffect { appMotionScale.appScale = settings.animationLevel.scale }
            PopLauncherTheme(palette = settings.themePalette) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = if (settings.showWallpaper) androidx.compose.ui.graphics.Color.Transparent else MaterialTheme.colorScheme.background
                ) {
                    LauncherApp()
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handlePinItemRequest(intent)
        // Reset to Home screen when user presses physical or gesture Home button
        if (intent.action == Intent.ACTION_MAIN) {
            if (currentScreen.value != LauncherScreen.HOME) {
                currentScreen.value = LauncherScreen.HOME
            }
            searchRepository.clearSearch()
            homePressCount.intValue++
        }
    }

    private fun handlePinItemRequest(targetIntent: Intent?) {
        if (targetIntent == null) return
        val launcherApps = getSystemService(LauncherApps::class.java) ?: return
        val pinItemRequest = try {
            launcherApps.getPinItemRequest(targetIntent)
        } catch (_: Exception) {
            null
        } ?: return

        if (pinItemRequest.requestType == LauncherApps.PinItemRequest.REQUEST_TYPE_SHORTCUT) {
            try {
                val accepted = pinItemRequest.accept()
                if (accepted) {
                    val label = pinItemRequest.shortcutInfo?.shortLabel ?: "Shortcut"
                    Toast.makeText(this, "Pinned \"$label\" to search", Toast.LENGTH_SHORT).show()
                    if (::searchRepository.isInitialized) {
                        searchRepository.refreshCurrentQuery()
                    }
                } else {
                    Toast.makeText(this, "Shortcut pin request was rejected", Toast.LENGTH_SHORT).show()
                }
            } catch (e: Exception) {
                Toast.makeText(this, "Could not pin shortcut: ${e.localizedMessage}", Toast.LENGTH_SHORT).show()
            }
            return
        }

        if (pinItemRequest.requestType == LauncherApps.PinItemRequest.REQUEST_TYPE_APPWIDGET) {
            val providerInfo = pinItemRequest.getAppWidgetProviderInfo(this)
            if (providerInfo != null) {
                try {
                    val allocatedId = launcherAppWidgetHost.allocateAppWidgetId()
                    val canBind = appWidgetManager.bindAppWidgetIdIfAllowed(
                        allocatedId,
                        providerInfo.profile,
                        providerInfo.provider,
                        null
                    )
                    if (canBind) {
                        val bundle = Bundle().apply {
                            putInt(AppWidgetManager.EXTRA_APPWIDGET_ID, allocatedId)
                        }
                        val accepted = pinItemRequest.accept(bundle)
                        if (!accepted) {
                            launcherAppWidgetHost.deleteAppWidgetId(allocatedId)
                            Toast.makeText(this, "Widget pin request was rejected", Toast.LENGTH_SHORT).show()
                            return
                        }
                        pendingWidgetId = allocatedId
                        pendingWidgetInfo = providerInfo
                        pendingPinItemRequest = null
                        proceedAfterWidgetBound(allocatedId, providerInfo)
                    } else {
                        pendingWidgetId = allocatedId
                        pendingWidgetInfo = providerInfo
                        pendingPinItemRequest = pinItemRequest
                        val bindIntent = Intent(AppWidgetManager.ACTION_APPWIDGET_BIND).apply {
                            putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, allocatedId)
                            putExtra(AppWidgetManager.EXTRA_APPWIDGET_PROVIDER, providerInfo.provider)
                            putExtra(AppWidgetManager.EXTRA_APPWIDGET_PROVIDER_PROFILE, providerInfo.profile)
                        }
                        widgetBindLauncher.launch(bindIntent)
                    }
                } catch (e: Exception) {
                    Toast.makeText(this, "Could not pin widget: ${e.localizedMessage}", Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    private var lastFileAccessState: FileAccessState? = null
    private var lastMediaAccessState: MediaAccessState? = null
    private var lastContactsGranted: Boolean? = null

    override fun onResume() {
        super.onResume()
        // The system animation scale can change while we're away (Developer options / Accessibility).
        appMotionScale.refreshSystemScale(this)
        val fileAccess = getFileAccessState()
        val mediaAccess = getMediaAccessState()
        val contactsGranted = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.READ_CONTACTS
        ) == PackageManager.PERMISSION_GRANTED

        val fileChanged = lastFileAccessState != null && lastFileAccessState != fileAccess
        val mediaChanged = lastMediaAccessState != null && lastMediaAccessState != mediaAccess
        val contactsChanged = lastContactsGranted != null && lastContactsGranted != contactsGranted

        lastFileAccessState = fileAccess
        lastMediaAccessState = mediaAccess
        lastContactsGranted = contactsGranted

        if (fileChanged || mediaChanged || contactsChanged) {
            searchRepository.triggerReindex()
        } else {
            searchRepository.triggerReindexIfDue()
        }
    }

    private fun schedulePackageRefresh(cleanupUninstalled: Boolean = false) {
        packageRefreshJob?.cancel()
        packageRefreshJob = lifecycleScope.launch {
            delay(150L)
            val apps = appRepository.refreshApps()
            if (cleanupUninstalled && apps.isNotEmpty()) {
                settingsRepository.cleanupUninstalled(apps.mapTo(HashSet()) { it.packageName })
            }
            searchRepository.refreshCurrentQuery()
        }
    }

    private val launcherAppsCallback = object : LauncherApps.Callback() {
        override fun onPackageRemoved(packageName: String, user: UserHandle) {
            schedulePackageRefresh(cleanupUninstalled = true)
        }
        override fun onPackageAdded(packageName: String, user: UserHandle) {
            schedulePackageRefresh()
        }
        override fun onPackageChanged(packageName: String, user: UserHandle) {
            schedulePackageRefresh()
        }
        override fun onPackagesAvailable(packageNames: Array<out String>, user: UserHandle, replacing: Boolean) {
            schedulePackageRefresh()
        }
        override fun onPackagesUnavailable(packageNames: Array<out String>, user: UserHandle, replacing: Boolean) {
            schedulePackageRefresh(cleanupUninstalled = !replacing)
        }
        override fun onPackagesSuspended(packageNames: Array<out String>, user: UserHandle) {
            schedulePackageRefresh()
        }
        override fun onPackagesUnsuspended(packageNames: Array<out String>, user: UserHandle) {
            schedulePackageRefresh()
        }
    }

    override fun onStart() {
        super.onStart()
        try {
            launcherAppWidgetHost.startListening()
        } catch (_: Exception) {}
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        // Under memory pressure, drop bitmap caches that are cheap to rebuild. A smaller
        // launcher is less likely to be killed, which saves a slow, battery-heavy cold start.
        if (level >= ComponentCallbacks2.TRIM_MEMORY_BACKGROUND ||
            level == ComponentCallbacks2.TRIM_MEMORY_RUNNING_CRITICAL
        ) {
            IconUtils.clearCache()
            clearThumbnailCache()
            if (::appRepository.isInitialized) appRepository.trimMemory()
            Coil.imageLoader(this).memoryCache?.clear()
        }
    }

    override fun onStop() {
        super.onStop()
        try {
            launcherAppWidgetHost.stopListening()
        } catch (_: Exception) {}
    }

    override fun onDestroy() {
        try {
            getSystemService(LauncherApps::class.java)?.unregisterCallback(launcherAppsCallback)
        } catch (_: Exception) {}
        packageRefreshJob?.cancel()
        if (::searchRepository.isInitialized) {
            searchRepository.close()
        }
        if (::customWidgetRepository.isInitialized) {
            customWidgetRepository.close()
        }
        super.onDestroy()
    }

    private fun handleWidgetSelection(info: AppWidgetProviderInfo) {
        try {
            val allocatedId = launcherAppWidgetHost.allocateAppWidgetId()
            pendingWidgetId = allocatedId
            pendingWidgetInfo = info

            val canBind = appWidgetManager.bindAppWidgetIdIfAllowed(
                allocatedId,
                info.profile,
                info.provider,
                null
            )
            if (canBind) {
                proceedAfterWidgetBound(allocatedId, info)
            } else {
                val bindIntent = Intent(AppWidgetManager.ACTION_APPWIDGET_BIND).apply {
                    putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, allocatedId)
                    putExtra(AppWidgetManager.EXTRA_APPWIDGET_PROVIDER, info.provider)
                    putExtra(AppWidgetManager.EXTRA_APPWIDGET_PROVIDER_PROFILE, info.profile)
                }
                widgetBindLauncher.launch(bindIntent)
            }
        } catch (e: Exception) {
            Toast.makeText(this, "Could not add widget: ${e.localizedMessage}", Toast.LENGTH_SHORT).show()
        }
    }

    @Suppress("DEPRECATION")
    private fun createWidgetConfigOptionsBundle(): Bundle? {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            val options = ActivityOptions.makeBasic()
            options.setPendingIntentBackgroundActivityStartMode(
                ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED
            )
            return options.toBundle()
        }
        return null
    }

    fun reconfigureWidget(appWidgetId: Int) {
        if (appWidgetId == AppWidgetManager.INVALID_APPWIDGET_ID) return
        val info = appWidgetManager.getAppWidgetInfo(appWidgetId) ?: return
        if (info.configure == null) return
        try {
            launcherAppWidgetHost.startAppWidgetConfigureActivityForResult(
                this,
                appWidgetId,
                0,
                REQUEST_CODE_RECONFIGURE_WIDGET,
                createWidgetConfigOptionsBundle()
            )
        } catch (_: Exception) {
            try {
                val configIntent = Intent(AppWidgetManager.ACTION_APPWIDGET_CONFIGURE).apply {
                    component = info.configure
                    putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
                }
                startActivity(configIntent)
            } catch (e: Exception) {
                Toast.makeText(this, "Could not configure widget: ${e.localizedMessage}", Toast.LENGTH_SHORT).show()
            }
        }
    }

    @Suppress("DEPRECATION")
    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        when (requestCode) {
            REQUEST_CODE_CONFIGURE_WIDGET -> {
                handleWidgetConfigurationResult(resultCode)
            }
            REQUEST_CODE_RECONFIGURE_WIDGET -> {
                // Reconfigured an already-placed widget; no allocation cleanup needed
            }
        }
    }

    private fun proceedAfterWidgetBound(id: Int, info: AppWidgetProviderInfo) {
        try {
            val appWidgetInfo = appWidgetManager.getAppWidgetInfo(id) ?: info
            // Widgets that mark setup as optional (common for Samsung Clock and Nothing widgets) go straight on the page.
            val configurationOptional = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                (appWidgetInfo.widgetFeatures and AppWidgetProviderInfo.WIDGET_FEATURE_CONFIGURATION_OPTIONAL) != 0
            if (appWidgetInfo.configure != null && !configurationOptional) {
                try {
                    launcherAppWidgetHost.startAppWidgetConfigureActivityForResult(
                        this,
                        id,
                        0,
                        REQUEST_CODE_CONFIGURE_WIDGET,
                        createWidgetConfigOptionsBundle()
                    )
                } catch (_: Exception) {
                    val configIntent = Intent(AppWidgetManager.ACTION_APPWIDGET_CONFIGURE).apply {
                        component = appWidgetInfo.configure
                        putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)
                    }
                    try {
                        widgetConfigureLauncher.launch(configIntent)
                    } catch (_: Exception) {
                        // Fallback for third-party widgets whose configure activity cannot be launched
                        widgetManager.addPageWidget(id)
                        pendingWidgetId = AppWidgetManager.INVALID_APPWIDGET_ID
                        pendingWidgetInfo = null
                    }
                }
            } else {
                widgetManager.addPageWidget(id)
                pendingWidgetId = AppWidgetManager.INVALID_APPWIDGET_ID
                pendingWidgetInfo = null
            }
        } catch (_: Exception) {
            if (id != AppWidgetManager.INVALID_APPWIDGET_ID) {
                widgetManager.addPageWidget(id)
            }
            pendingWidgetId = AppWidgetManager.INVALID_APPWIDGET_ID
            pendingWidgetInfo = null
        }
    }

    companion object {
        private const val REQUEST_CODE_CONFIGURE_WIDGET = 1001
        private const val REQUEST_CODE_RECONFIGURE_WIDGET = 1002
    }

    private fun launchSearchEntity(entity: SearchEntity, query: String = "") {
        if (query.isNotBlank()) {
            lifecycleScope.launch {
                try {
                    searchRepository.searchIndexRepository.recordLaunch(query, entity.id)
                } catch (_: Exception) {}
            }
        }
        try {
            if (entity.id.startsWith("system:private_space")) {
                val opened = PrivateSpaceHelper.openPrivateSpace(this)
                if (!opened) {
                    Toast.makeText(this, "Private Space is not available on this device", Toast.LENGTH_SHORT).show()
                }
                return
            }

            if (entity is PersonEntity) RecentContacts.markContacted(this, entity.contactId)
            if (entity.id.startsWith("sms_conv:")) {
                RecentContacts.markContacted(this, entity.id.removePrefix("sms_conv:"))
            }

            if (entity is PersonEntity) {
                val primaryPhone = entity.phoneNumbers.firstOrNull() ?: entity.subtitle
                if (!primaryPhone.isNullOrBlank()) {
                    openDialer(primaryPhone)
                    return
                }
            }

            if (entity is AppEntity && entity.componentName != null && entity.userHandle != null) {
                val launcherApps = getSystemService(LauncherApps::class.java)
                if (launcherApps != null) {
                    try {
                        launcherApps.startMainActivity(entity.componentName, entity.userHandle, null, null)
                        return
                    } catch (_: Exception) {}
                }
            }

            val shortcutPackage = entity.launchIntent?.getStringExtra("shortcut_package")
                ?: (entity as? ConversationEntity)?.appPackage
            val shortcutId = entity.launchIntent?.getStringExtra("shortcut_id")
            if (!shortcutPackage.isNullOrBlank() && !shortcutId.isNullOrBlank()) {
                val launcherApps = getSystemService(LauncherApps::class.java)
                if (launcherApps != null && launcherApps.hasShortcutHostPermission()) {
                    try {
                        launcherApps.startShortcut(shortcutPackage, shortcutId, null, null, Process.myUserHandle())
                        return
                    } catch (_: Exception) {}
                }
                // Direct fallback to launching the target app — NEVER display system App Chooser dialog
                val appIntent = packageManager.getLaunchIntentForPackage(shortcutPackage)
                if (appIntent != null) {
                    appIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
                    startActivity(appIntent)
                    return
                }
            }

            val rawIntent = entity.launchIntent
            val isDummyShortcutIntent = rawIntent?.action == "com.sushanth.poplauncher.ACTION_LAUNCH_SHORTCUT"

            val intent = if (isDummyShortcutIntent) {
                null
            } else {
                rawIntent
            } ?: (entity as? AppEntity)?.packageName?.let {
                packageManager.getLaunchIntentForPackage(it)
            } ?: (entity as? ConversationEntity)?.appPackage?.let {
                packageManager.getLaunchIntentForPackage(it)
            }

            if (intent != null) {
                try {
                    // If it's a conversation entity with a target app package, guarantee package is set
                    (entity as? ConversationEntity)?.appPackage?.let { targetPkg ->
                        if (intent.`package`.isNullOrBlank() && intent.component == null) {
                            intent.setPackage(targetPkg)
                        }
                    }

                    if (intent.component == null && !intent.`package`.isNullOrBlank()) {
                        try {
                            val resolve = packageManager.resolveActivity(intent, PackageManager.MATCH_DEFAULT_ONLY)
                            if (resolve?.activityInfo != null) {
                                intent.component =
                                    ComponentName(resolve.activityInfo.packageName, resolve.activityInfo.name)
                            }
                        } catch (_: Exception) {}
                    }
                    intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    if (intent.action == Intent.ACTION_MAIN) {
                        intent.addFlags(Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
                    }
                    startActivity(intent)
                } catch (e: Exception) {
                    Toast.makeText(this, "Cannot launch application: ${e.localizedMessage}", Toast.LENGTH_SHORT).show()
                }
            } else {
                Toast.makeText(this, "Cannot launch ${entity.title}", Toast.LENGTH_SHORT).show()
            }
        } catch (_: ActivityNotFoundException) {
            Toast.makeText(this, "Application not found or disabled", Toast.LENGTH_SHORT).show()
        } catch (_: SecurityException) {
            Toast.makeText(this, "Permission denied to open ${entity.title}", Toast.LENGTH_SHORT).show()
        } catch (e: Exception) {
            Toast.makeText(this, "Failed to launch: ${e.localizedMessage ?: "Unknown error"}", Toast.LENGTH_SHORT).show()
        }
    }

    @Composable
    private fun LauncherApp() {
        var screenState by currentScreen
        // After adding a widget to the widget page, come back to that page so it's visible.
        var homeStartPage by remember { mutableIntStateOf(0) }
        // Hidden apps can be opened from Settings or from home; go back to wherever it came from.
        var hiddenAppsReturnTo by remember { mutableStateOf(LauncherScreen.HOME) }
        val settings by settingsRepository.settings.collectAsStateWithLifecycle()
        val settingsScrollState = rememberScrollState()

        DisposableEffect(screenState, settings.hideStatusBarOnHomeScreen) {
            val insetsController = WindowCompat.getInsetsController(window, window.decorView)
            if (screenState == LauncherScreen.HOME && settings.hideStatusBarOnHomeScreen) {
                insetsController.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                insetsController.hide(WindowInsetsCompat.Type.statusBars())
            } else {
                insetsController.show(WindowInsetsCompat.Type.statusBars())
            }
            onDispose {
                insetsController.show(WindowInsetsCompat.Type.statusBars())
            }
        }

        BackHandler(enabled = screenState != LauncherScreen.HOME) {
            when (screenState) {
                LauncherScreen.FRICTION_APPS -> screenState = LauncherScreen.SETTINGS
                LauncherScreen.HIDDEN_APPS_SETUP -> screenState = hiddenAppsReturnTo
                LauncherScreen.CONVERSATION_APPS -> screenState = LauncherScreen.SETTINGS
                LauncherScreen.APP_GROUPS -> screenState = LauncherScreen.SETTINGS
                LauncherScreen.SETTINGS -> screenState = LauncherScreen.HOME
                LauncherScreen.WIDGET_PICKER -> screenState = LauncherScreen.HOME
                LauncherScreen.HOME -> { /* Launcher does not exit on back press */ }
            }
        }

        Crossfade(targetState = screenState, label = "ScreenTransition") { screen ->
            when (screen) {
                LauncherScreen.HOME -> {
                    HomeScreen(
                        appRepository = appRepository,
                        searchRepository = searchRepository,
                        settingsRepository = settingsRepository,
                        widgetManager = widgetManager,
                        customWidgetRepository = customWidgetRepository,
                        builtinWidgetRepository = builtinWidgetRepository,
                        appWidgetHost = launcherAppWidgetHost,
                        onOpenSettings = { screenState = LauncherScreen.SETTINGS },
                        onOpenHiddenAppsSetup = {
                            hiddenAppsReturnTo = LauncherScreen.HOME
                            screenState = LauncherScreen.HIDDEN_APPS_SETUP
                        },
                        onAddWidgetClick = { screenState = LauncherScreen.WIDGET_PICKER },
                        onLaunchEntity = { entity, query -> launchSearchEntity(entity, query) },
                        startPage = homeStartPage,
                        onStartPageShown = { homeStartPage = 0 },
                        homePressCount = homePressCount.intValue
                    )
                }
                LauncherScreen.SETTINGS -> {
                    SettingsScreen(
                        settingsRepository = settingsRepository,
                        appRepository = appRepository,
                        onBackClick = { screenState = LauncherScreen.HOME },
                        onOpenFrictionApps = { screenState = LauncherScreen.FRICTION_APPS },
                        onOpenConversationApps = { screenState = LauncherScreen.CONVERSATION_APPS },
                        onOpenHiddenApps = {
                            hiddenAppsReturnTo = LauncherScreen.SETTINGS
                            screenState = LauncherScreen.HIDDEN_APPS_SETUP
                        },
                        onOpenAppGroups = { screenState = LauncherScreen.APP_GROUPS },
                        scrollState = settingsScrollState
                    )
                }
                LauncherScreen.FRICTION_APPS -> {
                    FrictionAppsScreen(
                        appRepository = appRepository,
                        settingsRepository = settingsRepository,
                        onBackClick = { screenState = LauncherScreen.SETTINGS }
                    )
                }
                LauncherScreen.HIDDEN_APPS_SETUP -> {
                    HiddenAppsSetupScreen(
                        appRepository = appRepository,
                        settingsRepository = settingsRepository,
                        onComplete = {
                            settingsRepository.setHasSetupHiddenApps(completed = true)
                            screenState = hiddenAppsReturnTo
                        }
                    )
                }
                LauncherScreen.CONVERSATION_APPS -> {
                    ConversationAppsScreen(
                        appRepository = appRepository,
                        settingsRepository = settingsRepository,
                        onBackClick = { screenState = LauncherScreen.SETTINGS }
                    )
                }
                LauncherScreen.APP_GROUPS -> {
                    AppGroupsScreen(
                        appRepository = appRepository,
                        settingsRepository = settingsRepository,
                        onBackClick = { screenState = LauncherScreen.SETTINGS }
                    )
                }
                LauncherScreen.WIDGET_PICKER -> {
                    VisualWidgetPickerScreen(
                        customWidgetRepository = customWidgetRepository,
                        customWidgetCatalogRepository = customWidgetCatalogRepository,
                        onWidgetSelected = { info ->
                            homeStartPage = 1
                            screenState = LauncherScreen.HOME
                            handleWidgetSelection(info)
                        },
                        onBuiltinWidgetSelected = { type, style, onHome ->
                            builtinWidgetRepository.add(type, style, onHome = onHome)
                            homeStartPage = if (onHome) 0 else 1
                            screenState = LauncherScreen.HOME
                            val where = if (onHome) "home screen" else "widget page"
                            Toast.makeText(this@MainActivity, "${type.label} added to the $where", Toast.LENGTH_SHORT).show()
                        },
                        onDismiss = { screenState = LauncherScreen.HOME }
                    )
                }
            }
        }
    }
}