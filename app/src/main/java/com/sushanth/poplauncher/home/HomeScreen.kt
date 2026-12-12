package com.sushanth.poplauncher.home

import kotlinx.coroutines.flow.drop
import androidx.compose.runtime.snapshotFlow
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.graphics.Shadow
import androidx.compose.material3.TextButton
import androidx.compose.material3.IconButton
import androidx.compose.material.icons.outlined.Close
import androidx.compose.runtime.saveable.rememberSaveable
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.LauncherApps
import android.provider.Settings
import android.util.Log
import android.view.ViewConfiguration
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.width
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Rect
import com.sushanth.poplauncher.widgets.builtin.types.AudioVisualizerBars
import com.sushanth.poplauncher.widgets.builtin.types.rememberAudioBands
import com.sushanth.poplauncher.widgets.builtin.types.rememberNowPlaying
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.net.toUri
import androidx.compose.runtime.State
import androidx.lifecycle.Lifecycle
import com.sushanth.poplauncher.bubble.SearchObstacle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.sushanth.poplauncher.MainActivity
import com.sushanth.poplauncher.accessibility.ScreenOffAccessibilityService
import com.sushanth.poplauncher.settings.ScreenOffDisclosureDialog
import com.sushanth.poplauncher.device.DeviceVendor
import com.sushanth.poplauncher.bubble.FloatingAppBubbleContainer
import com.sushanth.poplauncher.bubble.MultiAppBubbleContainer
import com.sushanth.poplauncher.data.model.AiLaunchMode
import com.sushanth.poplauncher.data.model.AppEntity
import com.sushanth.poplauncher.data.model.AppGroup
import com.sushanth.poplauncher.data.model.AppGroupEntity
import com.sushanth.poplauncher.data.model.GestureActionType
import com.sushanth.poplauncher.data.model.GestureConfig
import com.sushanth.poplauncher.data.model.SearchEntity
import com.sushanth.poplauncher.data.model.SearchType
import com.sushanth.poplauncher.data.repository.AppRepository
import com.sushanth.poplauncher.data.repository.SearchRepository
import com.sushanth.poplauncher.data.repository.SettingsRepository
import com.sushanth.poplauncher.search.SearchOverlay
import com.sushanth.poplauncher.settings.isDefaultLauncher
import com.sushanth.poplauncher.settings.requestSetDefaultLauncher
import com.sushanth.poplauncher.util.PrivateSpaceHelper
import com.sushanth.poplauncher.widgets.DedicatedWidgetPage
import com.sushanth.poplauncher.widgets.LauncherAppWidgetHost
import com.sushanth.poplauncher.widgets.WidgetManager
import com.sushanth.poplauncher.widgets.custom.ActionType
import com.sushanth.poplauncher.widgets.builtin.BuiltinWidget
import com.sushanth.poplauncher.widgets.builtin.BuiltinWidgetRepository
import com.sushanth.poplauncher.widgets.custom.CustomWidgetRepository
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun HomeScreen(
    appRepository: AppRepository,
    searchRepository: SearchRepository,
    settingsRepository: SettingsRepository,
    widgetManager: WidgetManager,
    customWidgetRepository: CustomWidgetRepository,
    builtinWidgetRepository: BuiltinWidgetRepository,
    appWidgetHost: LauncherAppWidgetHost,
    onOpenSettings: () -> Unit,
    onOpenHiddenAppsSetup: () -> Unit,
    onAddWidgetClick: () -> Unit,
    onLaunchEntity: (SearchEntity, String) -> Unit,
    /** Page to open on: 0 = home, 1 = widget page (e.g. right after adding a widget there). */
    startPage: Int = 0,
    onStartPageShown: () -> Unit = {},
    /** Changes each time the Home button is pressed while the launcher is showing. */
    homePressCount: Int = 0
) {
    val searchState by searchRepository.searchState.collectAsStateWithLifecycle()
    val settings by settingsRepository.settings.collectAsStateWithLifecycle()
    val apps by appRepository.installedApps.collectAsStateWithLifecycle()
    val pageWidgetIds by widgetManager.pageWidgetIds.collectAsStateWithLifecycle()
    val widgetLayouts by widgetManager.widgetLayouts.collectAsStateWithLifecycle()
    val customWidgets by customWidgetRepository.customWidgets.collectAsStateWithLifecycle()
    val builtinWidgets by builtinWidgetRepository.widgets.collectAsStateWithLifecycle()
    val homeWidgets = remember(builtinWidgets) { builtinWidgets.filter { it.onHome } }
    val pageBuiltinWidgets = remember(builtinWidgets) { builtinWidgets.filterNot { it.onHome } }
    // On-screen rectangles of home widgets; floating bubbles bounce off them.
    var homeWidgetRects by remember { mutableStateOf<List<Rect>>(emptyList()) }
    val allowWidgetOverlap by widgetManager.allowOverlap.collectAsStateWithLifecycle()
    // While a widget is being moved or resized, page swipes would fight the drag.
    var homeWidgetEditing by remember { mutableStateOf(false) }
    var pageWidgetEditing by remember { mutableStateOf(false) }
    var homeBoxOrigin by remember { mutableStateOf(Offset.Zero) }

    var searchQuery by remember { mutableStateOf("") }
    var isSearchOpen by remember { mutableStateOf(false) }
    var isContextMenuOpen by remember { mutableStateOf(false) }
    var isHiddenAppsBubblesOpen by remember { mutableStateOf(false) }
    var activeGroupBubbles by remember { mutableStateOf<AppGroup?>(null) }

    val pagerState = rememberPagerState(initialPage = startPage) { 2 }
    // Only the first return lands on that page; later visits start on home again.
    LaunchedEffect(Unit) { onStartPageShown() }
    val haptic = LocalHapticFeedback.current
    val context = LocalContext.current
    val mainActivity = context as? MainActivity
    val lifecycleOwner = LocalLifecycleOwner.current
    var isAppResumed by remember { mutableStateOf(true) }
    var isDefault by remember { mutableStateOf(isDefaultLauncher(context)) }
    var fileAccessMissing by remember {
        mutableStateOf(mainActivity?.hasPermissionForProvider(SearchType.FILE) == false)
    }

    val scope = rememberCoroutineScope()
    val viewConfiguration = LocalViewConfiguration.current
    var lastTapTime by remember { mutableLongStateOf(0L) }
    var lastTapPos by remember { mutableStateOf(Offset.Zero) }
    var tapCount by remember { mutableIntStateOf(0) }
    var pendingTapJob by remember { mutableStateOf<Job?>(null) }
    var lastActionExecutionTime by remember { mutableLongStateOf(0L) }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                isAppResumed = true
                isDefault = isDefaultLauncher(context)
                fileAccessMissing = mainActivity?.hasPermissionForProvider(SearchType.FILE) == false
            } else if (event == Lifecycle.Event.ON_PAUSE || event == Lifecycle.Event.ON_STOP) {
                isAppResumed = false
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            pendingTapJob?.cancel()
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    // Home closes whatever is open on top of the home screen, like other launchers.
    // Only presses made while this screen is showing count; the value it was created with is old
    // (otherwise coming back to home, e.g. onto the widget page after adding a widget, would reset it).
    val initialHomePressCount = remember { homePressCount }
    LaunchedEffect(homePressCount) {
        if (homePressCount == initialHomePressCount) return@LaunchedEffect
        isSearchOpen = false
        searchQuery = ""
        isContextMenuOpen = false
        isHiddenAppsBubblesOpen = false
        activeGroupBubbles = null
        if (pagerState.currentPage != 0) pagerState.animateScrollToPage(0)
    }

    BackHandler(enabled = isSearchOpen || isContextMenuOpen || searchState.activeBubbleApp != null || isHiddenAppsBubblesOpen || activeGroupBubbles != null || pagerState.currentPage != 0) {
        if (searchState.activeBubbleApp != null) {
            searchQuery = ""
            searchRepository.clearSearch()
        } else if (activeGroupBubbles != null) {
            activeGroupBubbles = null
        } else if (isHiddenAppsBubblesOpen) {
            isHiddenAppsBubblesOpen = false
        } else if (isContextMenuOpen) {
            isContextMenuOpen = false
        } else if (isSearchOpen) {
            isSearchOpen = false
            searchQuery = ""
            searchRepository.clearSearch()
        } else if (pagerState.currentPage != 0) {
            scope.launch {
                pagerState.animateScrollToPage(0)
            }
        }
    }

    // Search button position for bubble collisions (not Compose state; see SearchObstacle).
    val searchObstacle = remember { SearchObstacle() }

    // A light tick the moment a page swipe crosses halfway, in step with the finger.
    LaunchedEffect(pagerState) {
        snapshotFlow { pagerState.currentPage }.drop(1).collect {
            haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
        }
    }

    // Soft shadow behind home text when it sits on a wallpaper, so it never gets lost.
    val legibleShadow = if (settings.showWallpaper) Shadow(Color.Black.copy(alpha = 0.6f), Offset(0f, 2f), 14f) else null
    val wantsMusic = settings.showClockMusicPlayer || (settings.showClock && settings.showClockVisualizer)
    val nowPlaying = rememberNowPlaying(enabled = wantsMusic && isAppResumed)

    val timePattern = if (settings.clock24Hour) "HH:mm" else "hh:mm a"
    val timeFormatter = remember(settings.clock24Hour) {
        DateTimeFormatter.ofPattern(timePattern, Locale.getDefault())
    }
    val dateFormatter = remember {
        DateTimeFormatter.ofPattern("EEEE, MMMM d", Locale.getDefault())
    }

    var currentTime by remember {
        mutableStateOf(LocalDateTime.now(ZoneId.systemDefault()).format(timeFormatter))
    }
    var currentDate by remember {
        mutableStateOf(LocalDateTime.now(ZoneId.systemDefault()).format(dateFormatter))
    }

    fun refreshClock() {
        val now = LocalDateTime.now(ZoneId.systemDefault())
        val formattedTime = now.format(timeFormatter)
        val formattedDate = now.format(dateFormatter)
        if (currentTime != formattedTime) currentTime = formattedTime
        if (currentDate != formattedDate) currentDate = formattedDate
    }

    LaunchedEffect(timeFormatter, dateFormatter) {
        refreshClock()
    }

    // Only tick clock when app is resumed and clock or date is visible on page 0
    val shouldTickClock = isAppResumed && (settings.showClock || settings.showDate)

    DisposableEffect(context, shouldTickClock) {
        if (!shouldTickClock) return@DisposableEffect onDispose {}
        refreshClock()
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_TIME_TICK)
            addAction(Intent.ACTION_TIME_CHANGED)
            addAction(Intent.ACTION_TIMEZONE_CHANGED)
        }
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(c: Context?, intent: Intent?) {
                refreshClock()
            }
        }
        context.registerReceiver(receiver, filter)
        onDispose {
            context.unregisterReceiver(receiver)
        }
    }

    LaunchedEffect(shouldTickClock) {
        if (!shouldTickClock) return@LaunchedEffect
        refreshClock()
        while (true) {
            val nowMs = System.currentTimeMillis()
            // The clock shows minutes only: wake once just after each minute boundary
            // (ACTION_TIME_TICK above also covers this; this is a backup).
            val millisUntilNextMinute = 60_000L - (nowMs % 60_000L) + 50L
            delay(millisUntilNextMinute)
            refreshClock()
        }
    }

    var showScreenOffSetup by remember { mutableStateOf(false) }
    if (showScreenOffSetup) {
        ScreenOffDisclosureDialog(
            onAgree = {
                showScreenOffSetup = false
                ScreenOffAccessibilityService.openAccessibilitySettings(context)
            },
            onDismiss = { showScreenOffSetup = false }
        )
    }

    fun executeGestureAction(config: GestureConfig) {
        val now = System.currentTimeMillis()
        if (now - lastActionExecutionTime < 400L) return
        lastActionExecutionTime = now

        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        when (config.actionType) {
            GestureActionType.OPEN_APP -> {
                val target = config.targetPackage
                if (!target.isNullOrBlank()) {
                    val matchingApp = apps.firstOrNull { it.matchesIdentifier(target) }
                    if (matchingApp != null && matchingApp.componentName != null && matchingApp.userHandle != null) {
                        val launcherApps = context.getSystemService(LauncherApps::class.java)
                        try {
                            launcherApps?.startMainActivity(matchingApp.componentName, matchingApp.userHandle, null, null)
                        } catch (_: Exception) {
                            val intent = matchingApp.launchIntent
                            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            runCatching { context.startActivity(intent) }
                        }
                    } else {
                        val pkg = target.substringBefore("#")
                        val intent = context.packageManager.getLaunchIntentForPackage(pkg)
                        if (intent != null) {
                            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            runCatching { context.startActivity(intent) }
                        }
                    }
                }
            }
            GestureActionType.OPEN_APP_GROUP -> {
                val groupId = config.targetPackage // Stored group ID
                val group = settings.appGroups.firstOrNull { it.id == groupId }
                if (group != null && group.packageNames.isNotEmpty()) {
                    activeGroupBubbles = group
                } else if (settings.appGroups.isNotEmpty()) {
                    activeGroupBubbles = settings.appGroups.first()
                }
            }
            GestureActionType.OPEN_SEARCH -> {
                isSearchOpen = true
            }
            GestureActionType.OPEN_SETTINGS -> {
                onOpenSettings()
            }
            GestureActionType.OPEN_NOTIFICATION_SHADE,
            @Suppress("DEPRECATION")
            GestureActionType.OPEN_NOTIFICATIONS -> {
                expandNotificationShade(context)
            }
            GestureActionType.OPEN_PRIVATE_SPACE -> {
                val opened = PrivateSpaceHelper.openPrivateSpace(context)
                if (!opened) {
                    Toast.makeText(context, "Private Space is not supported or set up on this device", Toast.LENGTH_SHORT).show()
                }
            }
            GestureActionType.OPEN_HIDDEN_APPS -> {
                if (!settings.hasSetupHiddenApps || settings.hiddenAppPackages.isEmpty()) {
                    onOpenHiddenAppsSetup()
                } else {
                    isHiddenAppsBubblesOpen = true
                }
            }
            GestureActionType.OPEN_DIGITAL_ASSISTANT -> {
                launchDigitalAssistant(context)
            }
            GestureActionType.TURN_SCREEN_OFF -> {
                when {
                    !ScreenOffAccessibilityService.isSupported ->
                        Toast.makeText(context, "Turning the screen off needs Android 9 or newer", Toast.LENGTH_SHORT).show()
                    ScreenOffAccessibilityService.turnScreenOff() -> Unit
                    !ScreenOffAccessibilityService.isEnabled(context) -> showScreenOffSetup = true
                    else -> Toast.makeText(context, "Couldn't turn the screen off. Try turning the PopLauncher screen off service off and on again.", Toast.LENGTH_LONG).show()
                }
            }
            @Suppress("DEPRECATION")
            GestureActionType.LOCK_SCREEN -> {
                // Device admin lock screen removed as requested
            }
            GestureActionType.NONE -> {}
        }
    }

    // Fast debounced search trigger (80ms for typing responsiveness, 0ms on clear)
    LaunchedEffect(searchQuery) {
        if (searchQuery.isNotEmpty()) {
            delay(80)
        }
        searchRepository.search(searchQuery)
    }

    // Dismiss search window when exact friction bubble pops up
    LaunchedEffect(searchState.activeBubbleApp) {
        if (searchState.activeBubbleApp != null) {
            isSearchOpen = false
        }
    }

    val bubbleConfig = remember(settings.bubbleSpeed, settings.bubbleBehavior, settings.popDifficulty) {
        settingsRepository.getBubbleConfig()
    }

    // The "set as default" banner can be dismissed; it stays hidden until the next app start.
    var defaultBannerDismissed by rememberSaveable { mutableStateOf(false) }
    val showDefaultLauncherBanner = settings.hasCompletedOnboarding && !isDefault && !defaultBannerDismissed
    var fileBannerDismissed by rememberSaveable { mutableStateOf(false) }
    val showFileAccessBanner = !fileBannerDismissed && settings.hasCompletedOnboarding &&
        settings.enabledProviders.contains(SearchType.FILE) && fileAccessMissing

    // Wallpaper / Transparent / Solid Background Main Scaffold
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                if (settings.showWallpaper) {
                    if (settings.wallpaperDim > 0f) Color.Black.copy(alpha = settings.wallpaperDim)
                    else Color.Transparent
                } else {
                    MaterialTheme.colorScheme.background
                }
            )
    ) {
        HorizontalPager(
            state = pagerState,
            userScrollEnabled = !homeWidgetEditing && !pageWidgetEditing,
            modifier = Modifier.fillMaxSize()
        ) { page ->
            when (page) {
                0 -> {
                    // =========================================================
                    // PAGE 0: MAIN HOME SCREEN (Ultra-minimal, calm, zero widgets)
                    // =========================================================
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            // On a wallpaper, a soft dark wash behind the clock keeps it readable.
                            .drawBehind {
                                if (settings.showWallpaper) {
                                    drawRect(
                                        Brush.verticalGradient(
                                            0f to Color.Black.copy(alpha = 0.38f),
                                            1f to Color.Transparent,
                                            endY = size.height * 0.45f
                                        ),
                                        size = androidx.compose.ui.geometry.Size(size.width, size.height * 0.45f)
                                    )
                                }
                            }
                            .onGloballyPositioned { homeBoxOrigin = it.positionInRoot() }
                            .pointerInput(settings) {
                                val touchSlop = viewConfiguration.touchSlop
                                val minSwipeDistance = 85.dp.toPx()
                                val maxTapRadius = 36.dp.toPx()
                                awaitEachGesture {
                                    val down = awaitFirstDown(requireUnconsumed = true)
                                    val downTime = System.currentTimeMillis()
                                    val startPos = down.position
                                    // Presses on a home widget belong to the widget (its own long-press edits it).
                                    val rootPos = startPos + homeBoxOrigin
                                    if (homeWidgetEditing || homeWidgetRects.any { it.contains(rootPos) }) return@awaitEachGesture
                                    var isDragDetected = false
                                    var dragConsumed = false
                                    var swipeTriggered = false

                                    val tapDistance = (startPos - lastTapPos).getDistance()
                                    if (downTime - lastTapTime < 320L && tapDistance <= maxTapRadius) {
                                        tapCount++
                                        pendingTapJob?.cancel()
                                    } else {
                                        tapCount = 1
                                        pendingTapJob?.cancel()
                                    }
                                    lastTapPos = startPos

                                    val longPressJob = scope.launch {
                                        delay(viewConfiguration.longPressTimeoutMillis)
                                        if (!isDragDetected) {
                                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                            isContextMenuOpen = true
                                            tapCount = 0
                                            lastTapTime = 0L
                                        }
                                    }

                                    while (true) {
                                        val event = awaitPointerEvent()
                                        val current = event.changes.firstOrNull() ?: break
                                        if (!current.pressed) {
                                            longPressJob.cancel()
                                            if (!isDragDetected && !current.isConsumed) {
                                                lastTapTime = System.currentTimeMillis()
                                                val currentTaps = tapCount
                                                val doubleTapTimeout = ViewConfiguration.getDoubleTapTimeout().toLong().coerceIn(180L, 240L)
                                                val hasDoubleTap = settings.gestureDoubleTap.actionType != GestureActionType.NONE
                                                val hasTripleTap = settings.gestureTripleTap.actionType != GestureActionType.NONE

                                                if (currentTaps >= 3) {
                                                    tapCount = 0
                                                    lastTapTime = 0L
                                                    executeGestureAction(settings.gestureTripleTap)
                                                } else if (currentTaps == 2) {
                                                    if (hasTripleTap) {
                                                        pendingTapJob = scope.launch {
                                                            delay(doubleTapTimeout)
                                                            tapCount = 0
                                                            lastTapTime = 0L
                                                            executeGestureAction(settings.gestureDoubleTap)
                                                        }
                                                    } else {
                                                        tapCount = 0
                                                        lastTapTime = 0L
                                                        executeGestureAction(settings.gestureDoubleTap)
                                                    }
                                                } else if (currentTaps == 1) {
                                                    if (hasDoubleTap || hasTripleTap) {
                                                        pendingTapJob = scope.launch {
                                                            delay(doubleTapTimeout)
                                                            tapCount = 0
                                                            lastTapTime = 0L
                                                            if (isContextMenuOpen) isContextMenuOpen = false
                                                        }
                                                    } else {
                                                        tapCount = 0
                                                        lastTapTime = 0L
                                                        if (isContextMenuOpen) isContextMenuOpen = false
                                                    }
                                                }
                                            } else {
                                                tapCount = 0
                                                lastTapTime = 0L
                                            }
                                            break
                                        }

                                        val dx = current.position.x - startPos.x
                                        val dy = current.position.y - startPos.y
                                        val absDx = abs(dx)
                                        val absDy = abs(dy)

                                        if (!isDragDetected && (absDy > touchSlop || absDx > touchSlop)) {
                                            isDragDetected = true
                                            longPressJob.cancel()
                                        }

                                        if (!swipeTriggered && absDy >= minSwipeDistance && absDy > absDx * 1.8f) {
                                            swipeTriggered = true
                                            dragConsumed = true
                                            current.consume()
                                            tapCount = 0
                                            lastTapTime = 0L
                                            if (dy > 0) {
                                                executeGestureAction(settings.gestureSwipeDown)
                                            } else {
                                                executeGestureAction(settings.gestureSwipeUp)
                                            }
                                        } else if (dragConsumed) {
                                            current.consume()
                                        }
                                    }
                                }
                            }
                            .then(if (!settings.hideStatusBarOnHomeScreen) Modifier.statusBarsPadding() else Modifier)
                            .navigationBarsPadding()
                            .padding(horizontal = 24.dp)
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            if (showDefaultLauncherBanner) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(16.dp))
                                        .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.85f))
                                        .clickable {
                                            mainActivity?.requestSetDefaultLauncher() ?: requestSetDefaultLauncher(context)
                                        }
                                        .padding(start = 16.dp, top = 10.dp, bottom = 10.dp, end = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(Modifier.weight(1f)) {
                                        Text(
                                            text = "Make PopLauncher your home screen",
                                            fontWeight = FontWeight.Medium,
                                            fontSize = 14.sp,
                                            color = MaterialTheme.colorScheme.onPrimaryContainer
                                        )
                                        Text(
                                            text = "Tap to choose your home app",
                                            fontSize = 12.sp,
                                            color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f)
                                        )
                                    }
                                    IconButton(onClick = { defaultBannerDismissed = true }) {
                                        Icon(
                                            Icons.Outlined.Close,
                                            contentDescription = "Dismiss",
                                            tint = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f),
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                }
                            }

                            if (showFileAccessBanner) {
                                if (showDefaultLauncherBanner) Spacer(modifier = Modifier.height(10.dp))
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(16.dp))
                                        .background(MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.85f))
                                        .clickable { mainActivity?.requestFileSearchAccess() }
                                        .padding(start = 16.dp, top = 10.dp, bottom = 10.dp, end = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(Modifier.weight(1f)) {
                                        Text(
                                            text = "Search your files",
                                            fontWeight = FontWeight.Medium,
                                            fontSize = 14.sp,
                                            color = MaterialTheme.colorScheme.onSecondaryContainer
                                        )
                                        Text(
                                            text = "Allow access to find documents and downloads",
                                            fontSize = 12.sp,
                                            lineHeight = 16.sp,
                                            color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.8f)
                                        )
                                    }
                                    TextButton(onClick = { mainActivity?.requestFileSearchAccess() }) {
                                        Text("Allow", color = MaterialTheme.colorScheme.onSecondaryContainer, fontWeight = FontWeight.Medium)
                                    }
                                    IconButton(onClick = { fileBannerDismissed = true }) {
                                        Icon(
                                            Icons.Outlined.Close,
                                            contentDescription = "Dismiss",
                                            tint = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.8f),
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                }
                            }

                            Spacer(modifier = Modifier.height(56.dp))

                            // 1. FLOATING CLOCK & DATE
                            if (settings.showClock) {
                                // The clock, flanked by two fixed "wings" of bars that dance while music
                                // plays. The wings keep their space when hidden so the time never shifts.
                                val wingsVisible = settings.showClockVisualizer && nowPlaying.isPlaying
                                val wingAlpha by animateFloatAsState(if (wingsVisible) 1f else 0f, tween(450), label = "wings")
                                // One Visualizer feeds both wings.
                                val wingBands = rememberAudioBands(
                                    enabled = settings.showClockVisualizer && wingsVisible && isAppResumed,
                                    bands = 6
                                )
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    if (settings.showClockVisualizer) {
                                        AudioVisualizerBars(
                                            playing = wingsVisible && isAppResumed,
                                            color = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.width(36.dp).height(50.dp).graphicsLayer { alpha = wingAlpha },
                                            bars = 6,
                                            nowPlaying = nowPlaying,
                                            sharedBands = { wingBands },
                                            mirrored = true,
                                            taper = true
                                        )
                                        Spacer(Modifier.width(14.dp))
                                    }
                                    Text(
                                        text = currentTime,
                                        color = MaterialTheme.colorScheme.onBackground,
                                        style = TextStyle(shadow = legibleShadow),
                                        fontSize = 68.sp,
                                        fontWeight = FontWeight.Medium,
                                        letterSpacing = (-2).sp,
                                        modifier = Modifier.clickable(
                                            interactionSource = remember { MutableInteractionSource() },
                                            indication = null
                                        ) {
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            runCatching { context.startActivity(DeviceVendor.clockIntent(context)) }
                                        }
                                    )
                                    if (settings.showClockVisualizer) {
                                        Spacer(Modifier.width(14.dp))
                                        AudioVisualizerBars(
                                            playing = wingsVisible && isAppResumed,
                                            color = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.width(36.dp).height(50.dp).graphicsLayer { alpha = wingAlpha },
                                            bars = 6,
                                            nowPlaying = nowPlaying,
                                            sharedBands = { wingBands },
                                            taper = true
                                        )
                                    }
                                }
                            }
                            if (settings.showDate) {
                                if (settings.showClock) {
                                    Spacer(modifier = Modifier.height(2.dp))
                                }
                                Text(
                                    text = currentDate,
                                    color = MaterialTheme.colorScheme.secondary.copy(alpha = 0.9f),
                                    style = TextStyle(shadow = legibleShadow),
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Normal,
                                    letterSpacing = 0.2.sp,
                                    modifier = Modifier.clickable(
                                        interactionSource = remember { MutableInteractionSource() },
                                        indication = null
                                    ) {
                                        val calIntent = Intent(Intent.ACTION_MAIN).apply {
                                            addCategory(Intent.CATEGORY_APP_CALENDAR)
                                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                        }
                                        runCatching { context.startActivity(calIntent) }
                                    }
                                )
                            }

                            if (settings.showClockMusicPlayer) {
                                Spacer(modifier = Modifier.height(4.dp))
                                ClockMusicPlayer(now = nowPlaying, onWallpaper = settings.showWallpaper)
                            }

                            // Home screen widgets (built-in widgets the user placed here); calm empty space otherwise.
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxWidth()
                                    .clipToBounds()
                                    .padding(top = 24.dp, bottom = 12.dp)
                            ) {
                                if (homeWidgets.isNotEmpty()) {
                                    HomeWidgetArea(
                                        widgets = homeWidgets,
                                        layouts = widgetLayouts,
                                        onUpdateLayouts = { widgetManager.updateLayouts(it) },
                                        onEditingChange = { homeWidgetEditing = it },
                                        onRemove = { id ->
                                            builtinWidgetRepository.remove(id)
                                            widgetManager.removeLayout(WidgetManager.homeKeyFor(id))
                                            widgetManager.removeLayout(BuiltinWidget.layoutKeyFor(id))
                                        },
                                        onSetStyle = { id, style -> builtinWidgetRepository.setStyle(id, style) },
                                        onUpdateConfig = { id, changes -> builtinWidgetRepository.updateConfig(id, changes) },
                                        onMoveToWidgetPage = { id ->
                                            // Fresh spot on the widget page instead of an old, possibly taken one.
                                            widgetManager.removeLayout(WidgetManager.homeKeyFor(id))
                                            widgetManager.removeLayout(BuiltinWidget.layoutKeyFor(id))
                                            builtinWidgetRepository.setOnHome(id, false)
                                            Toast.makeText(context, "Moved to the widget page", Toast.LENGTH_SHORT).show()
                                        },
                                        onBoundsChanged = { homeWidgetRects = it }
                                    )
                                } else {
                                    LaunchedEffect(Unit) { homeWidgetRects = emptyList() }
                                }
                            }

                            // 2. CONTINUOUS FLOATING MOVING CIRCULAR SEARCH BUTTON
                            val shouldAnimateSearchButton = settings.searchAnimationEnabled &&
                                isAppResumed &&
                                !isSearchOpen &&
                                pagerState.currentPage == 0

                            FloatingSearchButton(
                                animate = shouldAnimateSearchButton,
                                onClick = {
                                    pendingTapJob?.cancel()
                                    tapCount = 0
                                    lastTapTime = 0L
                                    haptic.performHapticFeedback(HapticFeedbackType.ContextClick)
                                    isSearchOpen = true
                                },
                                onLongClick = {
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    launchAiAssistant(context, settings)
                                },
                                obstacle = searchObstacle
                            )

                            Spacer(modifier = Modifier.height(44.dp))
                        }
                    }
                }
                1 -> {
                    // =========================================================
                    // PAGE 1: DEDICATED WIDGET PAGE (Swipe Right)
                    // =========================================================
                    DedicatedWidgetPage(
                        widgetIds = pageWidgetIds,
                        customWidgets = customWidgets,
                        widgetLayouts = widgetLayouts,
                        appWidgetHost = appWidgetHost,
                        widgetManager = widgetManager,
                        isCurrentPage = pagerState.currentPage == 1,
                        onRemoveWidget = { id ->
                            widgetManager.removePageWidget(id, appWidgetHost)
                        },
                        onReconfigureWidget = { id ->
                            (context as? MainActivity)?.reconfigureWidget(id)
                        },
                        onRemoveCustomWidget = { id ->
                            customWidgetRepository.deleteCustomWidget(id)
                            widgetManager.removeLayout("custom:$id")
                        },
                        builtinWidgets = pageBuiltinWidgets,
                        allowOverlap = allowWidgetOverlap,
                        onAllowOverlapChange = { widgetManager.setAllowOverlap(it) },
                        onEditingChange = { pageWidgetEditing = it },
                        onMoveBuiltinToHome = { id ->
                            widgetManager.removeLayout(BuiltinWidget.layoutKeyFor(id))
                            widgetManager.removeLayout(WidgetManager.homeKeyFor(id))
                            builtinWidgetRepository.setOnHome(id, true)
                            scope.launch { pagerState.animateScrollToPage(0) }
                        },
                        onRemoveBuiltinWidget = { id ->
                            builtinWidgetRepository.remove(id)
                            widgetManager.removeLayout(BuiltinWidget.layoutKeyFor(id))
                            widgetManager.removeLayout(WidgetManager.homeKeyFor(id))
                        },
                        onSetBuiltinStyle = { id, style -> builtinWidgetRepository.setStyle(id, style) },
                        onUpdateBuiltinConfig = { id, changes -> builtinWidgetRepository.updateConfig(id, changes) },
                        onUpdateLayouts = { widgetManager.updateLayouts(it) },
                        onActionCustomWidget = { widgetId, action, targetVar, param ->
                            when (action) {
                                ActionType.OPEN_APP -> {
                                    val pkg = param.ifBlank { targetVar }.trim()
                                    if (pkg.isNotEmpty()) {
                                        val matchingApp = apps.firstOrNull { it.matchesIdentifier(pkg) }
                                        if (matchingApp != null && matchingApp.componentName != null && matchingApp.userHandle != null) {
                                            val launcherApps = context.getSystemService(LauncherApps::class.java)
                                            try {
                                                launcherApps?.startMainActivity(matchingApp.componentName, matchingApp.userHandle, null, null)
                                            } catch (_: Exception) {
                                                val intent = matchingApp.launchIntent
                                                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                                runCatching { context.startActivity(intent) }
                                            }
                                        } else {
                                            val launchIntent = context.packageManager.getLaunchIntentForPackage(pkg.substringBefore("#"))
                                            if (launchIntent != null) {
                                                runCatching { context.startActivity(launchIntent) }
                                            }
                                        }
                                    }
                                }
                                ActionType.OPEN_SETTINGS -> {
                                    val settingType = param.ifBlank { targetVar }.trim().lowercase()
                                    val intent = when (settingType) {
                                        "wifi" -> Intent(Settings.ACTION_WIFI_SETTINGS)
                                        "bluetooth", "bt" -> Intent(Settings.ACTION_BLUETOOTH_SETTINGS)
                                        "display" -> Intent(Settings.ACTION_DISPLAY_SETTINGS)
                                        "battery" -> Intent(Settings.ACTION_BATTERY_SAVER_SETTINGS)
                                        "sound", "volume" -> Intent(Settings.ACTION_SOUND_SETTINGS)
                                        "apps", "applications" -> Intent(Settings.ACTION_APPLICATION_SETTINGS)
                                        else -> Intent(Settings.ACTION_SETTINGS)
                                    }
                                    runCatching {
                                        context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                                    }
                                }
                                ActionType.OPEN_URL -> {
                                    val url = param.ifBlank { targetVar }.trim()
                                    if (url.isNotEmpty()) {
                                        val formattedUrl = if (!url.startsWith("http://") && !url.startsWith("https://")) "https://$url" else url
                                        runCatching {
                                            context.startActivity(
                                                Intent(
                                                    Intent.ACTION_VIEW,
                                                    formattedUrl.toUri()
                                                ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                            )
                                        }
                                    }
                                }
                                ActionType.OPEN_LAUNCHER_SETTINGS -> {
                                    onOpenSettings()
                                }
                                else -> {
                                    customWidgetRepository.dispatchAction(widgetId, action, targetVar, param, context)
                                }
                            }
                        },
                        onLongPressEmpty = {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            isContextMenuOpen = true
                        },
                        onAddWidget = onAddWidgetClick
                    )
                }
            }
        }

        // Two-dot page indicator, shown while on (or swiping to) the widget page.
        val towardWidgets = (pagerState.currentPage + pagerState.currentPageOffsetFraction).coerceIn(0f, 1f)
        if (towardWidgets > 0.01f && !isSearchOpen) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(bottom = 16.dp)
                    .graphicsLayer { alpha = towardWidgets }
            ) {
                listOf(0, 1).forEach { page ->
                    val active = (page == 1) == (towardWidgets > 0.5f)
                    Box(
                        Modifier
                            .height(6.dp)
                            .width(if (active) 16.dp else 6.dp)
                            .clip(CircleShape)
                            .background(
                                if (active) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.onBackground.copy(alpha = 0.3f)
                            )
                    )
                }
            }
        }

        // =============================================================
        // SEARCH OVERLAY (Expands naturally from circular button)
        // =============================================================
        SearchOverlay(
            isVisible = isSearchOpen,
            searchQuery = searchQuery,
            onQueryChange = { searchQuery = it },
            searchState = searchState,
            onSubmitSearch = { query ->
                val isFriction = searchRepository.submitSearch(query)
                if (isFriction) {
                    isSearchOpen = false
                } else {
                    val first = searchState.standardResults.firstOrNull() ?: searchState.webOverview
                    if (first != null) {
                        val queryUsed = searchQuery
                        if (first is AppEntity && first.isFrictionApp) {
                            searchRepository.triggerFrictionBubble(first)
                            isSearchOpen = false
                        } else {
                            onLaunchEntity(first, queryUsed)
                            isSearchOpen = false
                            searchQuery = ""
                            searchRepository.clearSearch()
                        }
                    }
                }
            },
            onDismiss = {
                isSearchOpen = false
                searchQuery = ""
                searchRepository.clearSearch()
            },
            onLaunchEntity = { entity ->
                val queryUsed = searchQuery
                if (entity.id == "system:hidden_apps") {
                    isSearchOpen = false
                    searchQuery = ""
                    searchRepository.clearSearch()
                    if (!settings.hasSetupHiddenApps || settings.hiddenAppPackages.isEmpty()) {
                        onOpenHiddenAppsSetup()
                    } else {
                        isHiddenAppsBubblesOpen = true
                    }
                } else if (entity is AppGroupEntity) {
                    isSearchOpen = false
                    searchQuery = ""
                    searchRepository.clearSearch()
                    val group = settings.appGroups.firstOrNull { it.id == entity.groupId }
                    if (group != null) {
                        activeGroupBubbles = group
                    }
                } else if (entity is AppEntity && entity.isFrictionApp) {
                    searchRepository.triggerFrictionBubble(entity)
                    isSearchOpen = false
                } else {
                    onLaunchEntity(entity, queryUsed)
                    isSearchOpen = false
                    searchQuery = ""
                    searchRepository.clearSearch()
                }
            },
            getAppIcon = { pkg, userHandle -> appRepository.getAppIcon(pkg, settings.themePalette.isMonochrome, userHandle) },
            animationLevel = settings.animationLevel
        )

        // =============================================================
        // CONTEXTUAL LONG PRESS MENU
        // =============================================================
        HomeContextMenu(
            isVisible = isContextMenuOpen,
            onDismiss = { isContextMenuOpen = false },
            onAddWidget = onAddWidgetClick,
            onOpenSettings = onOpenSettings
        )

        // =============================================================
        // TWO-STAGE FLOATING APP BUBBLE & GRAVITY BOUNCE
        // =============================================================
        if (searchState.activeBubbleApp != null) {
            val bubbleApp = searchState.activeBubbleApp!!
            val icon = appRepository.getAppIcon(bubbleApp.packageName, settings.themePalette.isMonochrome, bubbleApp.userHandle)

            FloatingAppBubbleContainer(
                app = bubbleApp,
                iconDrawable = icon,
                bubbleConfig = bubbleConfig,
                modifier = Modifier.fillMaxSize(),
                searchObstacle = searchObstacle,
                widgetObstacles = homeWidgetRects,
                onDismiss = {
                    searchQuery = ""
                    searchRepository.clearSearch()
                },
                onAppLaunch = { launchedApp ->
                    val queryUsed = searchQuery
                    onLaunchEntity(launchedApp, queryUsed)
                    searchQuery = ""
                    searchRepository.clearSearch()
                }
            )
        }

        // =============================================================
        // MULTI-BUBBLE HIDDEN APPS OVERLAY
        // =============================================================
        if (isHiddenAppsBubblesOpen) {
            val hiddenAppsList = remember(apps, settings.hiddenAppPackages) {
                with(appRepository) {
                    apps.filter { it.isContainedIn(settings.hiddenAppPackages) }
                        .map { it.toSearchEntity(isFriction = false) }
                }
            }

            if (hiddenAppsList.isNotEmpty()) {
                MultiAppBubbleContainer(
                    apps = hiddenAppsList,
                    bubbleConfig = bubbleConfig,
                    getAppIcon = { pkg, userHandle -> appRepository.getAppIcon(pkg, settings.themePalette.isMonochrome, userHandle) },
                    modifier = Modifier.fillMaxSize(),
                    searchObstacle = searchObstacle,
                    widgetObstacles = homeWidgetRects,
                    onDismiss = { isHiddenAppsBubblesOpen = false },
                    onAppLaunch = { launchedApp ->
                        isHiddenAppsBubblesOpen = false
                        onLaunchEntity(launchedApp, "")
                    }
                )
            } else {
                LaunchedEffect(Unit) {
                    isHiddenAppsBubblesOpen = false
                    onOpenHiddenAppsSetup()
                }
            }
        }

        // =============================================================
        // MULTI-BUBBLE CUSTOM APP GROUP OVERLAY
        // =============================================================
        activeGroupBubbles?.let { group ->
            val groupAppsList = remember(apps, group.packageNames) {
                with(appRepository) {
                    apps.filter { it.isContainedIn(group.packageNames) }
                        .map { it.toSearchEntity(isFriction = false) }
                }
            }

            if (groupAppsList.isNotEmpty()) {
                MultiAppBubbleContainer(
                    apps = groupAppsList,
                    bubbleConfig = bubbleConfig,
                    getAppIcon = { pkg, userHandle -> appRepository.getAppIcon(pkg, settings.themePalette.isMonochrome, userHandle) },
                    modifier = Modifier.fillMaxSize(),
                    searchObstacle = searchObstacle,
                    widgetObstacles = homeWidgetRects,
                    onDismiss = { activeGroupBubbles = null },
                    onAppLaunch = { launchedApp ->
                        activeGroupBubbles = null
                        onLaunchEntity(launchedApp, "")
                    }
                )
            } else {
                LaunchedEffect(group.id) {
                    activeGroupBubbles = null
                }
            }
        }

        // =============================================================
        // FIRST-RUN ONBOARDING SEARCH PREFERENCES & PERMISSIONS OVERLAY
        // =============================================================
        if (!settings.hasCompletedOnboarding) {
            OnboardingSearchSetupOverlay(
                settingsRepository = settingsRepository,
                onComplete = {
                    searchRepository.triggerReindex()
                }
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun FloatingSearchButton(
    animate: Boolean,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null,
    obstacle: SearchObstacle? = null
) {
    // Animated values are read only inside graphicsLayer (draw phase), so the floating motion
    // never recomposes this button or the home screen.
    val motion: List<State<Float>>? = if (animate) {
        val infiniteTransition = rememberInfiniteTransition(label = "SearchIconMotion")
        listOf(
            infiniteTransition.animateFloat(
                initialValue = -45f, targetValue = 45f,
                animationSpec = infiniteRepeatable(tween(4400, easing = FastOutSlowInEasing), RepeatMode.Reverse),
                label = "SearchFloatX"
            ),
            infiniteTransition.animateFloat(
                initialValue = -26f, targetValue = 26f,
                animationSpec = infiniteRepeatable(tween(3300, easing = FastOutSlowInEasing), RepeatMode.Reverse),
                label = "SearchFloatY"
            ),
            infiniteTransition.animateFloat(
                initialValue = -5f, targetValue = 5f,
                animationSpec = infiniteRepeatable(tween(5100, easing = FastOutSlowInEasing), RepeatMode.Reverse),
                label = "SearchRotate"
            ),
            infiniteTransition.animateFloat(
                initialValue = 0.96f, targetValue = 1.04f,
                animationSpec = infiniteRepeatable(tween(3900, easing = FastOutSlowInEasing), RepeatMode.Reverse),
                label = "SearchScale"
            )
        )
    } else null

    // Plain (non-state) layout info, written during layout and read during draw.
    val base = remember { floatArrayOf(Float.NaN, 0f, 0f) } // centerX, centerY, radius

    DisposableEffect(obstacle) {
        onDispose { obstacle?.clear() }
    }

    val motionModifier = if (motion != null) {
        Modifier.graphicsLayer {
            val fx = motion[0].value
            val fy = motion[1].value
            translationX = fx
            translationY = fy
            rotationZ = motion[2].value
            val sc = motion[3].value
            scaleX = sc
            scaleY = sc
            if (!base[0].isNaN()) obstacle?.update(base[0] + fx, base[1] + fy, base[2])
        }
    } else {
        Modifier
    }

    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier
            .onGloballyPositioned { coordinates ->
                val rootPos = coordinates.positionInRoot()
                val w = coordinates.size.width.toFloat()
                val h = coordinates.size.height.toFloat()
                base[0] = rootPos.x + w / 2f
                base[1] = rootPos.y + h / 2f
                base[2] = minOf(w, h) / 2f
                val fx = motion?.get(0)?.value ?: 0f
                val fy = motion?.get(1)?.value ?: 0f
                obstacle?.update(base[0] + fx, base[1] + fy, base[2])
            }
            .then(motionModifier)
            .size(68.dp)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .border(1.dp, MaterialTheme.colorScheme.onSurface.copy(alpha = 0.10f), CircleShape)
            .combinedClickable(
                onClickLabel = "Open search",
                onLongClickLabel = "Open AI assistant",
                role = Role.Button,
                onClick = onClick,
                onLongClick = onLongClick
            )
    ) {
        Icon(
            imageVector = Icons.Outlined.Search,
            contentDescription = "Search apps and files",
            tint = MaterialTheme.colorScheme.secondary,
            modifier = Modifier.size(30.dp)
        )
    }
}

/**
 * Opens the system assistant (or voice command). Returns true if something opened.
 * With [webSearchFallback], falls back to a plain web search when no assistant is available.
 */
fun launchDigitalAssistant(context: Context, webSearchFallback: Boolean = true): Boolean {
    val pm = context.packageManager
    val assistIntent = Intent(Intent.ACTION_ASSIST).apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    if (assistIntent.resolveActivity(pm) != null) {
        if (runCatching { context.startActivity(assistIntent) }.isSuccess) return true
    }

    val voiceIntent = Intent(Intent.ACTION_VOICE_COMMAND).apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    if (voiceIntent.resolveActivity(pm) != null) {
        if (runCatching { context.startActivity(voiceIntent) }.isSuccess) return true
    }

    if (!webSearchFallback) return false
    val webSearchIntent = Intent(Intent.ACTION_WEB_SEARCH).apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    return runCatching { context.startActivity(webSearchIntent) }.isSuccess
}

fun launchAiAssistant(context: Context, settings: com.sushanth.poplauncher.data.model.LauncherSettings) {
    val pm = context.packageManager
    val targetPkg = settings.defaultAiAppPackage.trim()

    if (settings.defaultAiMode == AiLaunchMode.VOICE_DICTATION) {
        // Prioritize the system voice/assistant overlay ("Ok Google" dictation & text prompt)
        if (targetPkg.isEmpty() || targetPkg == "com.google.android.apps.bard" || targetPkg == "com.google.android.googlequicksearchbox") {
            // No assistant available: fall through and open the AI app itself below.
            if (launchDigitalAssistant(context, webSearchFallback = false)) return
        } else if (targetPkg == "com.openai.chatgpt") {
            val chatGptVoice = Intent(Intent.ACTION_MAIN).apply {
                setClassName("com.openai.chatgpt", "com.openai.voice.AssistantActivity")
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            if (chatGptVoice.resolveActivity(pm) != null) {
                if (runCatching { context.startActivity(chatGptVoice) }.isSuccess) return
            }
        } else {
            val appVoiceIntent = Intent(Intent.ACTION_VOICE_COMMAND).apply {
                setPackage(targetPkg)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            if (appVoiceIntent.resolveActivity(pm) != null) {
                if (runCatching { context.startActivity(appVoiceIntent) }.isSuccess) return
            }
        }
    }

    // Launch standalone app if explicitly configured or found
    val chosenPkg = targetPkg.ifBlank {
        listOf(
            "com.google.android.apps.bard", // Gemini
            "com.openai.chatgpt",           // ChatGPT
            "com.anthropic.claude",         // Claude
            "ai.perplexity.app.android",    // Perplexity
            "com.microsoft.copilot"         // Microsoft Copilot
        ).firstOrNull { pkg ->
            runCatching { pm.getPackageInfo(pkg, 0) }.isSuccess
        } ?: ""
    }

    if (chosenPkg.isNotBlank() && runCatching { pm.getPackageInfo(chosenPkg, 0) }.isSuccess) {
        val launchIntent = pm.getLaunchIntentForPackage(chosenPkg)?.apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        if (launchIntent != null) {
            runCatching { context.startActivity(launchIntent) }
            return
        }
    }

    if (targetPkg.isNotBlank()) {
        Toast.makeText(context, "Selected AI app is not installed", Toast.LENGTH_SHORT).show()
        val playStoreIntent = Intent(Intent.ACTION_VIEW, "market://details?id=$targetPkg".toUri()).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(playStoreIntent) }
        return
    }

    val systemAssistIntent = Intent(Intent.ACTION_ASSIST).apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    if (systemAssistIntent.resolveActivity(pm) != null) {
        if (runCatching { context.startActivity(systemAssistIntent) }.isSuccess) return
    }

    val voiceIntent = Intent(Intent.ACTION_VOICE_COMMAND).apply {
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    if (voiceIntent.resolveActivity(pm) != null) {
        runCatching { context.startActivity(voiceIntent) }
    } else {
        val webSearchIntent = Intent(Intent.ACTION_WEB_SEARCH).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(webSearchIntent) }
    }
}

private fun expandNotificationShade(context: Context) {
    try {
        val statusBarService = context.getSystemService("statusbar") ?: return
        val statusBarManager = Class.forName("android.app.StatusBarManager")
        val expandMethod = statusBarManager.getMethod("expandNotificationsPanel")
        expandMethod.invoke(statusBarService)
    } catch (e: Exception) {
        Log.w("HomeScreen", "Failed to expand notification panel via StatusBarManager", e)
    }
}
