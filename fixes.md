# Summary of Fixes & Code Optimizations

This document details all bugs fixed, performance and battery optimizations applied, memory leak resolutions, and documentation updates across the Pop Launcher project.

---

## 1. Test Failure & Asset Synchronization
- **Issue**: `CustomWidgetManifestTest.publishedCustomWidgetsManifestParsesSuccessfully` failed with `AssertionError: expected:<5> but was:<2>` because `assets/custom-widgets/manifest.json` only contained 2 widgets.
- **Fix**: Updated `app/src/main/assets/custom-widgets/manifest.json` to include all 5 published custom widgets (`hydration_tracker`, `todo_applet`, `calc_applet`, `api_weather_applet`, `notes_applet`) following schema version 1.
- **Verification**: All 59 unit tests passed (`app:testDebugUnitTest`).

---

## 2. Physics Engine, Animation & Battery Optimizations
- **`BubblePhysicsEngine.kt`**:
  - Replaced wall-clock `System.currentTimeMillis()` calls in frame update loops with frame time delta accumulator (`idleElapsedSeconds`).
  - Eliminates system clock lookups per physics tick, preventing jitter during NTP time updates and reducing CPU/battery usage.
- **`MultiBubblePhysicsEngine.kt`**:
  - Converted `BubbleBody` position properties (`posX`, `posY`) from Compose `mutableFloatStateOf` to plain float fields.
  - Eliminates Compose State invalidation and recomposition overhead on every physics frame tick.
- **`FloatingAppBubble.kt` & `MultiAppBubbleContainer.kt`**:
  - Added `kotlinx.coroutines.isActive` checks to `withFrameNanos` physics simulation while-loops.
  - Guarantees immediate cancellation of frame callbacks when composables are paused, stopped, or disposed.

---

## 3. Widget & UI Memory/Lifecycle Leak Fixes
- **`WidgetManager.kt`**:
  - Added orphan widget ID cleanup in `loadWidgetLayouts()` and `loadPageWidgetIds()` to prevent crashes from deleted or missing system widget IDs.
- **`WidgetPageView.kt`**:
  - Keyed `AndroidView` with `key(widgetId)` inside `WidgetHostCard` to ensure proper view host recycling and prevent memory retention of stale widget views.
- **`SearchResultItem.kt` & `SearchResultsList.kt`**:
  - Keyed `LazyColumn` items strictly by `entity.id`.
  - Maintained bounded 6 MB `LruCache` memory caching for media thumbnails.

---

## 4. Widget Setup Permission Denial Resolution
- **`MainActivity.kt`**:
  - Fixed `SecurityException: Permission Denial: starting Intent` when launching widget configuration activities (`ACTION_APPWIDGET_CONFIGURE`) for third-party unexported widget provider activities.
  - Wrapped `widgetConfigureLauncher.launch(configIntent)` in a graceful try-catch block so that if the configuration activity cannot be launched due to permission restrictions or unexported activity declarations, the bound widget is still added directly to the workspace without crashing or showing error toasts.

---

## 5. Robust Default Launcher Setup & HomeScreen Tap Gesture Fix
- **`MainActivity.kt`**:
  - **Issue**: On Android 10+ (API 29+), `RoleManager.createRequestRoleIntent(RoleManager.ROLE_HOME)` was previously launched with `FLAG_ACTIVITY_NEW_TASK` or without an `ActivityResultLauncher` contract. Android's system `PermissionController` automatically auto-canceled role dialog intents that were started with `FLAG_ACTIVITY_NEW_TASK`, causing the prompt to instantly dismiss or fail without opening.
  - **Fix**: Added a dedicated `defaultLauncherLauncher` `ActivityResultLauncher` in `MainActivity.kt`. It launches `roleManager.createRequestRoleIntent` as a valid activity result contract without `FLAG_ACTIVITY_NEW_TASK`, allowing the system "Set Pop Launcher as default Home app" dialog to render on screen.
- **`HomeScreen.kt`**:
  - **Issue**: The root full-screen `pointerInput` gesture listener on Page 0 was calling `awaitFirstDown(requireUnconsumed = false)`. This intercepted and swallowed touch down events before child composable elements (such as the "Set Pop Launcher as Default" banner card and "Grant File Access" card) could receive click events.
  - **Fix**: Updated `awaitFirstDown` to `requireUnconsumed = true`. Tap events on interactive banners and buttons are now consumed cleanly by child `.clickable` handlers, while empty workspace areas continue to respond to swipe-up, swipe-down, double-tap, and long-press gestures.
- **`SettingsScreen.kt` & `HomeScreen.kt`**:
  - Upgraded `requestSetDefaultLauncher()` to execute a multi-tier fallback chain across all Android versions (Android 8.0 to Android 16) and custom OEM skins (Samsung One UI, Xiaomi HyperOS/MIUI, Oppo ColorOS, Vivo FuntouchOS, etc.):
    1. Android 10+ `RoleManager.createRequestRoleIntent(RoleManager.ROLE_HOME)` via `ActivityResultLauncher`.
    2. `Settings.ACTION_HOME_SETTINGS`.
    3. `Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS`.
    4. `Settings.ACTION_APPLICATION_DETAILS_SETTINGS` (App Info page for Pop Launcher).
    5. Home Category Resolver (`Intent.CATEGORY_HOME`).
    6. Main System Settings.
  - Upgraded `isDefaultLauncher()` with `MATCH_DEFAULT_ONLY` resolution and `getPreferredActivities()` query fallback for 100% accurate status detection.

---

## 6. Search Providers & Data Indexing Optimization
- **`SearchRepository.kt`**:
  - Concurrency generation counter (`AtomicLong`) and `Job` cancellation prevent duplicate or stale search results during rapid typing.
- **`FileSearchProvider.kt` & `MediaSearchProvider.kt`**:
  - Safe ContentResolver cursor management in `use` blocks to prevent resource leaks.

---

## 7. AppWidget & Wallpaper Permissions in Manifest
- **`AndroidManifest.xml`**:
  - **Issue**: Launcher acting as an `AppWidgetHost` must hold `BIND_APPWIDGET` to bind app widgets. Without declaring `android.permission.BIND_APPWIDGET`, `appWidgetManager.bindAppWidgetIdIfAllowed` failed for third-party widgets and the system binding confirmation dialog could not grant widget binding permissions to Pop Launcher.
  - **Fix**: Added `<uses-permission android:name="android.permission.BIND_APPWIDGET" tools:ignore="ProtectedPermissions" />` and `<uses-permission android:name="android.permission.SET_WALLPAPER" />` to `AndroidManifest.xml`.

---

## 8. Multi-App Bubble Touch & Accessibility Alignment
- **`MultiAppBubbleContainer.kt`**:
  - **Issue**: A `.clickable(...)` modifier was placed immediately before `.pointerInput(body.app.id) { ... val down = awaitFirstDown(); down.consume() ... }`. Consuming down events inside `pointerInput` conflicted with Compose's internal `clickable` pointer gesture detector, causing swallowed touches and accessibility warnings.
  - **Fix**: Replaced `.clickable(...)` with `.semantics { role = Role.Button; contentDescription = ...; onClick(...) }`, perfectly matching `FloatingAppBubble.kt`. Drag-and-fling gesture tracking and tap-to-launch in `pointerInput` now operate smoothly without event interference while retaining full TalkBack and accessibility support.

---

## 9. Backward-Compatible ContentResolver Querying (API 26–28)
- **`FileSearchProvider.kt`**, **`MediaSearchProvider.kt`**, **`ContactSearchProvider.kt`**, & **`ConversationSearchProvider.kt`**:
  - **Issue**: Using `ContentResolver.QUERY_ARG_SQL_SELECTION` and `ContentResolver.QUERY_ARG_LIMIT` in a `Bundle` query argument is fully supported on Android 10+ (API 29+), but legacy OEM providers on Android 8.0–9.0 (API 26–28) throw `IllegalArgumentException` or ignore `queryArgs`.
  - **Fix**: Added version-safe branching. On Android 10+ (API 29+), `queryArgs` with `QUERY_ARG_LIMIT` is passed with a fallback `try-catch`; on Android 8.0–9.0 (API 26–28), standard `query(uri, projection, selection, selectionArgs, sortOrder)` is invoked directly with cursor iteration bounding.

---

## 10. Direct MainActivity Default Launcher Invocation
- **`HomeScreen.kt`**:
  - **Issue**: The "Set Pop Launcher as Default" banner previously performed a Context reflection crawl via `requestSetDefaultLauncher(context)` instead of calling the activity's direct handler.
  - **Fix**: Updated banner click listener to `mainActivity?.requestSetDefaultLauncher() ?: requestSetDefaultLauncher(context)`, ensuring uniform behavior with `mainActivity?.requestFileSearchAccess()`.

---

## 11. Search Categorization, AI Overviews, Animation Levels, Clock & UX Upgrades

### 1. Search Results Categorization & Unified List
- **Files**: [`SearchResultsList.kt`](file:///home/sushanth/AndroidStudioProjects/PopLauncher/app/src/main/java/com/sushanth/poplauncher/search/SearchResultsList.kt), [`SearchOverlay.kt`](file:///home/sushanth/AndroidStudioProjects/PopLauncher/app/src/main/java/com/sushanth/poplauncher/search/SearchOverlay.kt)
- **Features**:
  - Added horizontal category filter chips row (`All`, `Apps`, `Contacts`, `Chats`, `Files`, `Photos & Videos`, `Shortcuts`, `AI Overview`) with dynamic counts.
  - Added categorized section headers with distinct Material icons, labels, and badges to group search results cleanly while preserving the unified list view.
  - Tapping a chip filters results instantly; tapping "All" displays all categories unified in one continuous scrollable list.

### 2. Multi-Word AI Overviews & Wikipedia Fallback Engine
- **Files**: [`WebOverviewProvider.kt`](file:///home/sushanth/AndroidStudioProjects/PopLauncher/app/src/main/java/com/sushanth/poplauncher/data/indexing/WebOverviewProvider.kt), [`SearchRepository.kt`](file:///home/sushanth/AndroidStudioProjects/PopLauncher/app/src/main/java/com/sushanth/poplauncher/data/repository/SearchRepository.kt)
- **Issue**: DuckDuckGo's Instant Answer API only returns abstracts for single headwords/proper nouns and gave up on natural sentences or multi-word queries. Furthermore, overview generation was previously suppressed whenever local results were found.
- **Fix**:
  - Implemented Wikipedia Search Extract endpoint (`generator=search`, `prop=extracts`, `explaintext=1`, `exsentences=4`) that returns multi-sentence encyclopedic summaries for arbitrary multi-word queries without requiring API keys.
  - Established a 3-tier fallback engine: Google Gemini API (if key supplied) -> DuckDuckGo Instant Answer -> Wikipedia Search Extracts.
  - Removed local-match suppression in `SearchRepository.kt` so web/AI overviews trigger reliably for all queries when enabled.

### 3. Settings Screen Scroll Position Retention
- **Files**: [`MainActivity.kt`](file:///home/sushanth/AndroidStudioProjects/PopLauncher/app/src/main/java/com/sushanth/poplauncher/MainActivity.kt), [`SettingsScreen.kt`](file:///home/sushanth/AndroidStudioProjects/PopLauncher/app/src/main/java/com/sushanth/poplauncher/settings/SettingsScreen.kt)
- **Issue**: In `MainActivity.kt`, screen navigation is handled by switching `screenState` inside `Crossfade`. When navigating to sub-screens (`FRICTION_APPS`, `CONVERSATION_APPS`, `APP_GROUPS`, `HIDDEN_APPS_SETUP`), `SettingsScreen` was unmounted, causing its local `rememberScrollState()` to reset to 0 upon returning.
- **Fix**: Hoisted `settingsScrollState = rememberScrollState()` at the `MainActivity.LauncherApp` level and passed `scrollState = settingsScrollState` to `SettingsScreen`. `SettingsScreen` now retains its exact scroll position when returning from any sub-screen.

### 4. Global Animation Levels with User Toggle
- **Files**: [`BubbleConfig.kt`](file:///home/sushanth/AndroidStudioProjects/PopLauncher/app/src/main/java/com/sushanth/poplauncher/data/model/BubbleConfig.kt), [`SettingsRepository.kt`](file:///home/sushanth/AndroidStudioProjects/PopLauncher/app/src/main/java/com/sushanth/poplauncher/data/repository/SettingsRepository.kt), [`SearchResultsList.kt`](file:///home/sushanth/AndroidStudioProjects/PopLauncher/app/src/main/java/com/sushanth/poplauncher/search/SearchResultsList.kt), [`SearchOverlay.kt`](file:///home/sushanth/AndroidStudioProjects/PopLauncher/app/src/main/java/com/sushanth/poplauncher/search/SearchOverlay.kt), [`SettingsScreen.kt`](file:///home/sushanth/AndroidStudioProjects/PopLauncher/app/src/main/java/com/sushanth/poplauncher/settings/SettingsScreen.kt)
- **Features**:
  - Added `AnimationLevel` enum (`OFF` (0.0x), `REDUCED` (0.5x), `STANDARD` (1.0x), `EXPRESSIVE` (1.5x)) persisted in `SettingsRepository`.
  - Scaled search item entrance animations (`AnimatedSearchItem`) and overlay fade/slide transitions by `animationLevel.scale` (instant rendering when `OFF`).
  - Added user-facing SegmentedPreference in `SettingsScreen` under Appearance.

### 5. Home Screen Status Bar Hiding Option
- **Files**: [`BubbleConfig.kt`](file:///home/sushanth/AndroidStudioProjects/PopLauncher/app/src/main/java/com/sushanth/poplauncher/data/model/BubbleConfig.kt), [`SettingsRepository.kt`](file:///home/sushanth/AndroidStudioProjects/PopLauncher/app/src/main/java/com/sushanth/poplauncher/data/repository/SettingsRepository.kt), [`HomeScreen.kt`](file:///home/sushanth/AndroidStudioProjects/PopLauncher/app/src/main/java/com/sushanth/poplauncher/home/HomeScreen.kt), [`MainActivity.kt`](file:///home/sushanth/AndroidStudioProjects/PopLauncher/app/src/main/java/com/sushanth/poplauncher/MainActivity.kt), [`SettingsScreen.kt`](file:///home/sushanth/AndroidStudioProjects/PopLauncher/app/src/main/java/com/sushanth/poplauncher/settings/SettingsScreen.kt)
- **Features**:
  - Added `hideStatusBarOnHomeScreen` boolean in `LauncherSettings` and `SettingsRepository`.
  - Added `DisposableEffect(screenState, settings.hideStatusBarOnHomeScreen)` in `MainActivity.kt` using `WindowCompat.getInsetsController(window, window.decorView)` to hide status bars with transient swipe behavior exclusively on `HomeScreen`.
  - Conditionally removed `statusBarsPadding()` in `HomeScreen.kt` for an edge-to-edge layout.
  - Added toggle preference under Home Screen settings in `SettingsScreen.kt`.

### 6. Search Button Long-Press to Open AI Assistant (Gemini, ChatGPT, Claude)
- **Files**: [`BubbleConfig.kt`](file:///home/sushanth/AndroidStudioProjects/PopLauncher/app/src/main/java/com/sushanth/poplauncher/data/model/BubbleConfig.kt), [`SettingsRepository.kt`](file:///home/sushanth/AndroidStudioProjects/PopLauncher/app/src/main/java/com/sushanth/poplauncher/data/repository/SettingsRepository.kt), [`HomeScreen.kt`](file:///home/sushanth/AndroidStudioProjects/PopLauncher/app/src/main/java/com/sushanth/poplauncher/home/HomeScreen.kt), [`SettingsScreen.kt`](file:///home/sushanth/AndroidStudioProjects/PopLauncher/app/src/main/java/com/sushanth/poplauncher/settings/SettingsScreen.kt)
- **Features**:
  - Upgraded `FloatingSearchButton` to `@OptIn(ExperimentalFoundationApi::class) combinedClickable` supporting `onLongClick`.
  - Created `launchAiAssistant` supporting target AI packages: Google Gemini (`com.google.android.apps.bard`), OpenAI ChatGPT (`com.openai.chatgpt`), Anthropic Claude (`com.anthropic.claude`), Perplexity (`ai.perplexity.app.android`), Microsoft Copilot (`com.microsoft.copilot`), or any custom installed app.
  - Added `AiLaunchMode` support (`VOICE_DICTATION` for voice dictation box vs `TEXT_CHAT` for standard text chat).
  - Added interactive AI Assistant picker dialog in `SettingsScreen.kt`.

### 7. Reactive Clock, Calendar Deep-Links & Independent Toggles
- **Files**: [`HomeScreen.kt`](file:///home/sushanth/AndroidStudioProjects/PopLauncher/app/src/main/java/com/sushanth/poplauncher/home/HomeScreen.kt), [`SettingsScreen.kt`](file:///home/sushanth/AndroidStudioProjects/PopLauncher/app/src/main/java/com/sushanth/poplauncher/settings/SettingsScreen.kt)
- **Features**:
  - Replaced the fixed 60-second delay loop with `timeTick` and `remember(timeTick, timeFormatter)` so switching between 12-hour and 24-hour formats updates immediately.
  - Clock text tap opens system Alarms (`AlarmClock.ACTION_SHOW_ALARMS`).
  - Date text tap opens system Calendar (`Intent.CATEGORY_APP_CALENDAR`).
  - Unnested "Show date" from "Show clock" in `SettingsScreen.kt` so users can independently control date and time display.

### 8. AI Overview Search History (Last 10 Searches)
- **Files**: [`BubbleConfig.kt`](file:///home/sushanth/AndroidStudioProjects/PopLauncher/app/src/main/java/com/sushanth/poplauncher/data/model/BubbleConfig.kt), [`SettingsRepository.kt`](file:///home/sushanth/AndroidStudioProjects/PopLauncher/app/src/main/java/com/sushanth/poplauncher/data/repository/SettingsRepository.kt), [`SearchRepository.kt`](file:///home/sushanth/AndroidStudioProjects/PopLauncher/app/src/main/java/com/sushanth/poplauncher/data/repository/SearchRepository.kt), [`SettingsScreen.kt`](file:///home/sushanth/AndroidStudioProjects/PopLauncher/app/src/main/java/com/sushanth/poplauncher/settings/SettingsScreen.kt), [`SearchAndUxFeaturesTest.kt`](file:///home/sushanth/AndroidStudioProjects/PopLauncher/app/src/test/java/com/sushanth/poplauncher/SearchAndUxFeaturesTest.kt)
- **Features**:
  - Created `AiOverviewHistoryItem` data model storing query, summary, and timestamp.
  - Added persistent LRU storage in `SettingsRepository` automatically capped at 10 items with deduplication.
  - Automatically records generated summaries in `SearchRepository.kt`.
  - Added "AI Overview History" preference and dialog in `SettingsScreen.kt` showing formatted timestamps, search queries, generated summaries, and a "Clear History" button.

---

## 12. Google Play Store Compliance & Production Readiness

### 1. Sensitive Permissions & Prominent Disclosures
- **Opt-in Contacts Search**: Removed `SearchType.PERSON` from out-of-the-box defaults in [`BubbleConfig.kt`](file:///home/sushanth/AndroidStudioProjects/PopLauncher/app/src/main/java/com/sushanth/poplauncher/data/model/BubbleConfig.kt) and [`SettingsRepository.kt`](file:///home/sushanth/AndroidStudioProjects/PopLauncher/app/src/main/java/com/sushanth/poplauncher/data/repository/SettingsRepository.kt). Contacts search now strictly requires explicit user opt-in accompanied by the in-app `ContactDisclosureDialog` prominent disclosure before the `READ_CONTACTS` system dialog is requested.
- **Eliminated Repetitive Permission Prompts on Launch**: Removed automatic `requestSearchPermissions()` invocation from `MainActivity.onCreate()` lifecycle block. Permissions are now requested exclusively upon intentional user action (onboarding finish or settings toggle), preventing permission spamming and policy warnings.
- **Restricted Permissions Audit**: Confirmed zero usage of restricted `READ_SMS`, `READ_CALL_LOG`, and `MANAGE_EXTERNAL_STORAGE` permissions. Scoped storage (`READ_EXTERNAL_STORAGE` capped with `maxSdkVersion="32"`, plus modern media store permissions) is cleanly implemented.
- **Launcher Package Query Exception**: `QUERY_ALL_PACKAGES` is declared with explicit home launcher categories (`CATEGORY_HOME` and `CATEGORY_LAUNCHER`), fully compliant with Google Play's Home screen replacement policy exception.

### 2. Network Security & Data Safety
- **Cleartext Traffic Disabled**: `android:usesCleartextTraffic="false"` strictly enforced in [`AndroidManifest.xml`](file:///home/sushanth/AndroidStudioProjects/PopLauncher/app/src/main/AndroidManifest.xml).
- **100% HTTPS Endpoints**: All external communications (Wikipedia extracts, DuckDuckGo instant answers, Google Gemini API, and custom widgets manifest) use secure TLS/HTTPS.
- **Zero Third-Party Trackers**: No advertising SDKs, analytics frameworks, or remote profiling services.
- **Exported Component Security**: All activities and services declare `android:exported` explicitly; Quick Settings tiles are protected by `android.permission.BIND_QUICK_SETTINGS_TILE`.
- **Created Production Privacy Policy**: Generated [`privacy-policy.html`](file:///home/sushanth/AndroidStudioProjects/PopLauncher/privacy-policy.html) in the root directory covering all Play Store User Data disclosures, local processing guarantees, and user data deletion instructions.

### 3. Release Build & R8 Minification Verification
- **`assembleRelease` & `bundleRelease`**: Successfully built with R8 code minification, resource shrinking, and `lintVitalRelease` checks passing with 0 errors. Verified generation of release artifact [`app-release.aab`](file:///home/sushanth/AndroidStudioProjects/PopLauncher/app/build/outputs/bundle/release/app-release.aab).

---

## 13. UX, Physics Collider, Search Ergonomics & Assistant Enhancements

### 1. Clock Synchronization & Zero Lag
- **Issue**: Clock on the home screen displayed inaccurate time and took up to a minute to update upon waking or resuming the app.
- **Fix**: Added dynamic `BroadcastReceiver` in [`HomeScreen.kt`](file:///home/sushanth/AndroidStudioProjects/PopLauncher/app/src/main/java/com/sushanth/poplauncher/home/HomeScreen.kt) listening for `Intent.ACTION_TIME_TICK`, `Intent.ACTION_TIME_CHANGED`, and `Intent.ACTION_TIMEZONE_CHANGED`. Implemented immediate clock update on resume and registration, along with a 1-second resolution check loop, guaranteeing instant synchronization.

### 2. Direct Home-Screen Minimalistic Dots Maze Friction Challenge
- **Issue**: Maze challenge opened a separate modal dialog card with grey corridor corridors.
- **Fix**: Rebuilt [`MazeChallengeOverlay.kt`](file:///home/sushanth/AndroidStudioProjects/PopLauncher/app/src/main/java/com/sushanth/poplauncher/bubble/MazeChallengeOverlay.kt) to render directly on the home screen with a transparent scrim and a minimalist top prompt pill. Replaced grey corridor paths with sampled minimalistic interactive dots that light up and produce progressive haptic feedback as the user traces the app icon to the finish target.

### 3. Search Results Entrance & Placement Animations
- **Issue**: Search results appeared abruptly without entrance animation.
- **Fix**: Implemented `AnimatedSearchItem` in [`SearchResultsList.kt`](file:///home/sushanth/AndroidStudioProjects/PopLauncher/app/src/main/java/com/sushanth/poplauncher/search/SearchResultsList.kt) featuring staggered spring bounce, scaling (0.95 to 1.0), and alpha fade-in keyed by item index. Enabled `Modifier.animateItem()` on all `LazyColumn` items for smooth layout transitions.

### 4. On-Demand AI Overview in Search Categories
- **Issue**: AI overview was suppressed or inaccessible via category filter chips when device matches existed.
- **Fix**: Added `SearchResultCategory.AI_OVERVIEW` chip in `SearchCategoriesBar` within [`SearchResultsList.kt`](file:///home/sushanth/AndroidStudioProjects/PopLauncher/app/src/main/java/com/sushanth/poplauncher/search/SearchResultsList.kt) whenever the search query is non-empty. Users can tap the AI Overview chip anytime to view web synthesis regardless of device match count.

### 5. Back Button Navigation to Home
- **Issue**: Pressing back on the search overlay or widget screen (page 1) did not consistently return to the home screen (page 0).
- **Fix**: Integrated `BackHandler` in [`HomeScreen.kt`](file:///home/sushanth/AndroidStudioProjects/PopLauncher/app/src/main/java/com/sushanth/poplauncher/home/HomeScreen.kt) handling open bubble dismissal, search overlay exit, and `pagerState.animateScrollToPage(0)` when on the dedicated widget page.

### 6. Dynamic App Group Bubble Gradients
- **Issue**: Group bubbles used flat monochromatic colors without reflecting individual app branding.
- **Fix**: Implemented `extractDominantColor()` in [`IconUtils.kt`](file:///home/sushanth/AndroidStudioProjects/PopLauncher/app/src/main/java/com/sushanth/poplauncher/util/IconUtils.kt) using saturation-weighted color sampling. Integrated radial and linear gradient rendering in [`MultiAppBubbleContainer.kt`](file:///home/sushanth/AndroidStudioProjects/PopLauncher/app/src/main/java/com/sushanth/poplauncher/bubble/MultiAppBubbleContainer.kt) blending each app's dominant icon color with the launcher's accent color.

### 7. Bubble Boundary Protection & Solid Kinematic Search Obstacle Collider
- **Issue**: Bubble labels clipped near screen edges, and the search button lacked physical presence to deflect bouncing app bubbles.
- **Fix**:
  - Adjusted boundary margins in [`FloatingAppBubble.kt`](file:///home/sushanth/AndroidStudioProjects/PopLauncher/app/src/main/java/com/sushanth/poplauncher/bubble/FloatingAppBubble.kt) and [`MultiAppBubbleContainer.kt`](file:///home/sushanth/AndroidStudioProjects/PopLauncher/app/src/main/java/com/sushanth/poplauncher/bubble/MultiAppBubbleContainer.kt) to prevent label clipping.
  - Implemented rigid kinematic obstacle collision in [`BubblePhysicsEngine.kt`](file:///home/sushanth/AndroidStudioProjects/PopLauncher/app/src/main/java/com/sushanth/poplauncher/bubble/BubblePhysicsEngine.kt) and [`MultiBubblePhysicsEngine.kt`](file:///home/sushanth/AndroidStudioProjects/PopLauncher/app/src/main/java/com/sushanth/poplauncher/bubble/MultiBubblePhysicsEngine.kt) via `updateObstacle` and elastic deflection physics.
  - Streamed real-time search button coordinates, radius, and velocity from `FloatingSearchButton` in [`HomeScreen.kt`](file:///home/sushanth/AndroidStudioProjects/PopLauncher/app/src/main/java/com/sushanth/poplauncher/home/HomeScreen.kt) into bubble physics containers.

### 8. Ergonomic Bottom-Anchored Search Layout
- **Issue**: Search field was at the top of the screen, distant from one-handed thumb reach and keyboard.
- **Fix**: Reordered [`SearchOverlay.kt`](file:///home/sushanth/AndroidStudioProjects/PopLauncher/app/src/main/java/com/sushanth/poplauncher/search/SearchOverlay.kt) Column layout: Search Results at the top (`weight(1f)`), Search Categories bar in the middle, and Search Field at the bottom with `.imePadding()` so it rests directly above the soft keyboard.

### 9. Assistant Voice & Text Overlay Intent on Search Button Long-Press
- **Issue**: Long-pressing the search button launched the full standalone AI app activity instead of summoning the assistant ("Ok Google") dictation & text prompt sheet.
- **Fix**: Updated `launchAiAssistant()` in [`HomeScreen.kt`](file:///home/sushanth/AndroidStudioProjects/PopLauncher/app/src/main/java/com/sushanth/poplauncher/home/HomeScreen.kt) under `AiLaunchMode.VOICE_DICTATION` to invoke `Intent(Intent.ACTION_ASSIST)` and `Intent(Intent.ACTION_VOICE_COMMAND)`, cleanly triggering the system assistant voice and text prompt overlay.

---

## 14. Settings In-App Search, System Settings Showcase, Widget Screen Blur, App Search Actions & Drag Physics

### 1. In-App Settings Search & Dynamic Section Filtering
- **Issue**: Navigating the extensive settings screen to locate specific preferences required manual scrolling across 8 distinct configuration sections.
- **Fix**: Added a persistent, debounced search bar inside [`SettingsTopBar`](file:///home/sushanth/AndroidStudioProjects/PopLauncher/app/src/main/java/com/sushanth/poplauncher/settings/SettingsScreen.kt) with an instant clear button. Implemented flexible, punctuation- and hyphen-insensitive matching (`matchesSearch`) dynamically filtering all 8 settings sections (Appearance, Wallpaper, Home Screen, Gestures, Launcher Defaults, App Interaction & Groups, Search, Privacy & Diagnostics). Added a polished "No settings match" empty state with search icon and query display when no settings match the filter.

### 2. Comprehensive System Settings Indexing & Showcase
- **Issue**: System settings shortcuts were limited to basic network and battery toggles, lacked visual distinction from generic shortcuts, and lacked dedicated search category filtering.
- **Fix**:
  - Expanded [`SettingsShortcutSearchProvider.kt`](file:///home/sushanth/AndroidStudioProjects/PopLauncher/app/src/main/java/com/sushanth/poplauncher/data/indexing/SettingsShortcutSearchProvider.kt) with 22+ direct-intent Android settings actions: Accessibility, NFC & Payments, Cast & Mirroring, VPN, Accounts & Sync, Data Usage, Do Not Disturb, Default Apps, Default Home App, Night Light, Emergency SOS, Wi-Fi, Bluetooth, Battery, Display, Sound, Storage, Apps, Notifications, Security, Privacy, and Location.
  - Added `SearchResultCategory.SETTINGS` ("Settings") category filter chip in `SearchCategoriesBar` in [`SearchResultsList.kt`](file:///home/sushanth/AndroidStudioProjects/PopLauncher/app/src/main/java/com/sushanth/poplauncher/search/SearchResultsList.kt).
  - Added a dedicated "System Settings" section header with count and `Icons.Outlined.Settings` in [`SearchResultsList.kt`](file:///home/sushanth/AndroidStudioProjects/PopLauncher/app/src/main/java/com/sushanth/poplauncher/search/SearchResultsList.kt).
  - Added contextual Material icons (`getSystemSettingIcon`) and a subtle "System" pill badge next to each system setting result in [`SearchResultItem.kt`](file:///home/sushanth/AndroidStudioProjects/PopLauncher/app/src/main/java/com/sushanth/poplauncher/search/SearchResultItem.kt).

### 3. Native Window Background Blur on Empty Widget Screen
- **Issue**: When no widgets were placed on the dedicated widget page (Page 1), the screen displayed a flat empty state without depth or wallpaper immersion.
- **Fix**: In [`WidgetPageView.kt`](file:///home/sushanth/AndroidStudioProjects/PopLauncher/app/src/main/java/com/sushanth/poplauncher/widgets/WidgetPageView.kt), implemented dynamic native window background blur on Android 12+ (API 31+) using `activity.window.setBackgroundBlurRadius(60)` via `DisposableEffect(isEmpty)`, automatically clearing blur on page change or disposal. Added a translucent frosted backdrop scrim (`alpha = 0.55f`) with an elevated glass card highlighting widget setup actions.

### 4. Themed Long-Press App Action Dialog in Search Results
- **Issue**: Long-pressing an app search result had no effect, preventing quick app management without opening the app or navigating to system settings.
- **Fix**: In [`SearchResultItem.kt`](file:///home/sushanth/AndroidStudioProjects/PopLauncher/app/src/main/java/com/sushanth/poplauncher/search/SearchResultItem.kt), wrapped standard rows in `Modifier.combinedClickable(onClick, onLongClick)` to summon `AppActionDialog` on long-press. The dialog dynamically extracts the dominant logo color from the app icon using `IconUtils.extractDominantColor()` to tint headers, icon containers, and button accents. Provides three direct actions: App Info (`Settings.ACTION_APPLICATION_DETAILS_SETTINGS`), Clear Cache (navigating directly to the app's internal storage settings), and Uninstall (`Intent.ACTION_DELETE`).

### 5. Smooth Drag Physics for Maze Challenge & Multi-App Bubbles
- **Issue**:
  - In the friction maze challenge, dragging off-path caused abrupt resets to start, frustrating users on minor touch jitter.
  - In app group bubbles, dragged bubbles had zero dynamic velocity, lacked collision momentum transfer to neighboring bubbles, and felt stiff when flicked.
- **Fix**:
  - Re-architected [`MazeChallengeOverlay.kt`](file:///home/sushanth/AndroidStudioProjects/PopLauncher/app/src/main/java/com/sushanth/poplauncher/bubble/MazeChallengeOverlay.kt) with continuous polyline projection (`projectOntoPath`), smooth rail following, and elastic corridor clamping. Wall collisions trigger subtle haptic pulses without resetting progress, and reaching the destination target smoothly awards win completion.
  - In [`MultiBubblePhysicsEngine.kt`](file:///home/sushanth/AndroidStudioProjects/PopLauncher/app/src/main/java/com/sushanth/poplauncher/bubble/MultiBubblePhysicsEngine.kt), updated `updateDrag` to track real-time velocity using exponential smoothing, and updated `resolvePairCollisions` to impart momentum and separation impulses onto nearby bubbles when dragged into them. Smoothed fling velocity release scaling in `releaseDrag`.

---

## 15. Comprehensive Codebase Audit: Widgets, Permissions, Privacy/Friction, Physics & UX Fixes

### 1. Widget Permissions, Cross-Profile Binding, Optional Config & Reconfiguration
- **Files**: [`MainActivity.kt`](file:///home/sushanth/AndroidStudioProjects/PopLauncher/app/src/main/java/com/sushanth/poplauncher/MainActivity.kt), [`WidgetManager.kt`](file:///home/sushanth/AndroidStudioProjects/PopLauncher/app/src/main/java/com/sushanth/poplauncher/widgets/WidgetManager.kt), [`WidgetPageView.kt`](file:///home/sushanth/AndroidStudioProjects/PopLauncher/app/src/main/java/com/sushanth/poplauncher/widgets/WidgetPageView.kt), [`HomeScreen.kt`](file:///home/sushanth/AndroidStudioProjects/PopLauncher/app/src/main/java/com/sushanth/poplauncher/home/HomeScreen.kt)
- **Fixes**:
  - **Unexported Widget Configure Activities (Android 12+)**: Updated `proceedAfterWidgetBound()` and `reconfigureWidget()` in [`MainActivity.kt`](file:///home/sushanth/AndroidStudioProjects/PopLauncher/app/src/main/java/com/sushanth/poplauncher/MainActivity.kt) to launch widget configuration screens via `LauncherAppWidgetHost.startAppWidgetConfigureActivityForResult(...)` with Android 14+ background activity start allowance (`ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED`), preventing `SecurityException` on third-party widgets with `android:exported="false"`.
  - **Cross-Profile (Work/Clone) Widget Binding**: Passed `info.profile` to `appWidgetManager.bindAppWidgetIdIfAllowed(allocatedId, info.profile, info.provider, null)` and included `AppWidgetManager.EXTRA_APPWIDGET_PROVIDER_PROFILE` in `ACTION_APPWIDGET_BIND` intents.
  - **Optional Widget Configuration (`WIDGET_FEATURE_CONFIGURATION_OPTIONAL`)**: Updated `handleWidgetConfigurationResult()` in [`MainActivity.kt`](file:///home/sushanth/AndroidStudioProjects/PopLauncher/app/src/main/java/com/sushanth/poplauncher/MainActivity.kt) so Android 12+ widgets with optional configuration are still added if the user backs out of the initial configuration screen.
  - **Reconfigurable Widgets (`WIDGET_FEATURE_RECONFIGURABLE`)**: Added `"Configure Widget"` to `WidgetOptionsDialog` in [`WidgetPageView.kt`](file:///home/sushanth/AndroidStudioProjects/PopLauncher/app/src/main/java/com/sushanth/poplauncher/widgets/WidgetPageView.kt) when a placed widget supports reconfiguration.
  - **Accurate Initial Widget Sizing & Orphan Layout Pruning**: Added `computeInitialSpan(info)` in [`WidgetManager.kt`](file:///home/sushanth/AndroidStudioProjects/PopLauncher/app/src/main/java/com/sushanth/poplauncher/widgets/WidgetManager.kt) using `targetCellWidth`/`targetCellHeight` (API 31+) and dp dimension formulas instead of hardcoding `8x4`, and pruned orphaned `android:<id>` entries from `widgetLayouts` on startup.
  - **Shortcut Pinning (`ACTION_CONFIRM_PIN_SHORTCUT`)**: Implemented `LauncherApps.PinItemRequest.REQUEST_TYPE_SHORTCUT` handling in `MainActivity.handlePinItemRequest()` to accept pinned shortcuts from external apps and immediately refresh search results.
  - **Widget Page Blur Isolation**: Scoped `window.setBackgroundBlurRadius(60)` in [`WidgetPageView.kt`](file:///home/sushanth/AndroidStudioProjects/PopLauncher/app/src/main/java/com/sushanth/poplauncher/widgets/WidgetPageView.kt) to `isEmpty && isCurrentPage` so pre-composition by `HorizontalPager` never blurs Home Screen Page 0.

### 2. Runtime Permission Accuracy & Lifecycle Synchronization
- **Files**: [`MainActivity.kt`](file:///home/sushanth/AndroidStudioProjects/PopLauncher/app/src/main/java/com/sushanth/poplauncher/MainActivity.kt), [`SettingsRepository.kt`](file:///home/sushanth/AndroidStudioProjects/PopLauncher/app/src/main/java/com/sushanth/poplauncher/data/repository/SettingsRepository.kt), [`MonochromeTileService.kt`](file:///home/sushanth/AndroidStudioProjects/PopLauncher/app/src/main/java/com/sushanth/poplauncher/tiles/MonochromeTileService.kt), [`WallpaperTileService.kt`](file:///home/sushanth/AndroidStudioProjects/PopLauncher/app/src/main/java/com/sushanth/poplauncher/tiles/WallpaperTileService.kt)
- **Fixes**:
  - **Photos & Videos Permission Scoping**: Removed `Manifest.permission.READ_MEDIA_AUDIO` from `getMissingPermissionsForProvider(SearchType.MEDIA)` so enabling "Photos & Videos" only requests `READ_MEDIA_IMAGES` and `READ_MEDIA_VIDEO` (while `SearchType.FILE` still requests audio/media permissions as needed).
  - **Immediate Search Refresh on Permission Grant**: Updated `permissionLauncher` callback and `onResume()` in [`MainActivity.kt`](file:///home/sushanth/AndroidStudioProjects/PopLauncher/app/src/main/java/com/sushanth/poplauncher/MainActivity.kt) to track `FileAccessState`, `MediaAccessState`, and `READ_CONTACTS` changes and call both `searchRepository.triggerReindex()` and `searchRepository.refreshCurrentQuery()`.
  - **Quick Settings Tile & Activity Real-Time Sync**: Added a strong `SharedPreferences.OnSharedPreferenceChangeListener` and `reload()` method in [`SettingsRepository.kt`](file:///home/sushanth/AndroidStudioProjects/PopLauncher/app/src/main/java/com/sushanth/poplauncher/data/repository/SettingsRepository.kt) and invoked `reload()` in [`MonochromeTileService.kt`](file:///home/sushanth/AndroidStudioProjects/PopLauncher/app/src/main/java/com/sushanth/poplauncher/tiles/MonochromeTileService.kt) and [`WallpaperTileService.kt`](file:///home/sushanth/AndroidStudioProjects/PopLauncher/app/src/main/java/com/sushanth/poplauncher/tiles/WallpaperTileService.kt) so tile toggles and in-app settings stay in sync immediately.

### 3. Contact Conversations & Friction Isolation to Search Bar Only
- **Files**: [`HomeScreen.kt`](file:///home/sushanth/AndroidStudioProjects/PopLauncher/app/src/main/java/com/sushanth/poplauncher/home/HomeScreen.kt), [`ContactSearchProvider.kt`](file:///home/sushanth/AndroidStudioProjects/PopLauncher/app/src/main/java/com/sushanth/poplauncher/data/indexing/ContactSearchProvider.kt), [`ConversationSearchProvider.kt`](file:///home/sushanth/AndroidStudioProjects/PopLauncher/app/src/main/java/com/sushanth/poplauncher/data/indexing/ConversationSearchProvider.kt), [`DeepAppSearchProvider.kt`](file:///home/sushanth/AndroidStudioProjects/PopLauncher/app/src/main/java/com/sushanth/poplauncher/data/indexing/DeepAppSearchProvider.kt), [`WebOverviewProvider.kt`](file:///home/sushanth/AndroidStudioProjects/PopLauncher/app/src/main/java/com/sushanth/poplauncher/data/indexing/WebOverviewProvider.kt)
- **Fixes**:
  - **Show Friction App Conversations in Contacts**: Updated [`ContactSearchProvider.kt`](file:///home/sushanth/AndroidStudioProjects/PopLauncher/app/src/main/java/com/sushanth/poplauncher/data/indexing/ContactSearchProvider.kt) and [`ConversationSearchProvider.kt`](file:///home/sushanth/AndroidStudioProjects/PopLauncher/app/src/main/java/com/sushanth/poplauncher/data/indexing/ConversationSearchProvider.kt) to only exclude `hiddenAppPackages` and NOT `frictionAppPackages`. Contact cards now display direct messaging actions (WhatsApp, WhatsApp Business, Telegram, Signal, SMS) even if the underlying messaging app is configured as a friction app.
  - **Direct Launch Everywhere Outside Search Bar**: Friction challenges (maze & bubble) are now strictly reserved for searching or submitting the app in the search bar. In [`HomeScreen.kt`](file:///home/sushanth/AndroidStudioProjects/PopLauncher/app/src/main/java/com/sushanth/poplauncher/home/HomeScreen.kt), launching an app from Home Screen gestures (`GestureActionType.OPEN_APP`), custom widgets (`ActionType.OPEN_APP`), custom App Groups, or Hidden Apps multi-bubble overlays directly launches the app without friction.
  - **WhatsApp Business & Signal Contact Chats**: Added WhatsApp Business (`com.whatsapp.w4b`) and Signal (`org.thoughtcrime.securesms`) contact chat generation in [`ConversationSearchProvider.kt`](file:///home/sushanth/AndroidStudioProjects/PopLauncher/app/src/main/java/com/sushanth/poplauncher/data/indexing/ConversationSearchProvider.kt) for full parity with `ConversationProvider.kt` and `ConversationAppsScreen.kt`.
  - **Gemini Model Upgrade & Header Auth**: Updated [`WebOverviewProvider.kt`](file:///home/sushanth/AndroidStudioProjects/PopLauncher/app/src/main/java/com/sushanth/poplauncher/data/indexing/WebOverviewProvider.kt) from retired `gemini-1.5-flash` to `gemini-2.5-flash` (with `gemini-2.0-flash` fallback) and passed the API key exclusively via the `x-goog-api-key` HTTP header rather than URL query parameters.

### 4. Light Mode Contrast, Multi-Bubble Physics Loop, Settings UX & Backup Rules
- **Files**: [`FloatingAppBubble.kt`](file:///home/sushanth/AndroidStudioProjects/PopLauncher/app/src/main/java/com/sushanth/poplauncher/bubble/FloatingAppBubble.kt), [`MultiAppBubbleContainer.kt`](file:///home/sushanth/AndroidStudioProjects/PopLauncher/app/src/main/java/com/sushanth/poplauncher/bubble/MultiAppBubbleContainer.kt), [`MultiBubblePhysicsEngine.kt`](file:///home/sushanth/AndroidStudioProjects/PopLauncher/app/src/main/java/com/sushanth/poplauncher/bubble/MultiBubblePhysicsEngine.kt), [`SettingsScreen.kt`](file:///home/sushanth/AndroidStudioProjects/PopLauncher/app/src/main/java/com/sushanth/poplauncher/settings/SettingsScreen.kt), [`OnboardingSearchSetupOverlay.kt`](file:///home/sushanth/AndroidStudioProjects/PopLauncher/app/src/main/java/com/sushanth/poplauncher/home/OnboardingSearchSetupOverlay.kt), [`backup_rules.xml`](file:///home/sushanth/AndroidStudioProjects/PopLauncher/app/src/main/res/xml/backup_rules.xml), [`data_extraction_rules.xml`](file:///home/sushanth/AndroidStudioProjects/PopLauncher/app/src/main/res/xml/data_extraction_rules.xml)
- **Fixes**:
  - **Light Mode Bubble Label Contrast**: Replaced hardcoded white `DarkOnBackground` text on `primaryContainer` label pills in [`FloatingAppBubble.kt`](file:///home/sushanth/AndroidStudioProjects/PopLauncher/app/src/main/java/com/sushanth/poplauncher/bubble/FloatingAppBubble.kt) and [`MultiAppBubbleContainer.kt`](file:///home/sushanth/AndroidStudioProjects/PopLauncher/app/src/main/java/com/sushanth/poplauncher/bubble/MultiAppBubbleContainer.kt) with `MaterialTheme.colorScheme.onPrimaryContainer`.
  - **Continuous Multi-Bubble Physics & Frame Invalidation**: Fixed zero-velocity recovery in `BubbleBehavior.CONTINUOUS` inside [`MultiBubblePhysicsEngine.kt`](file:///home/sushanth/AndroidStudioProjects/PopLauncher/app/src/main/java/com/sushanth/poplauncher/bubble/MultiBubblePhysicsEngine.kt) and added frame-driven `frameTick` observation in `PhysicalBubbleItem`'s `graphicsLayer` in [`MultiAppBubbleContainer.kt`](file:///home/sushanth/AndroidStudioProjects/PopLauncher/app/src/main/java/com/sushanth/poplauncher/bubble/MultiAppBubbleContainer.kt) without prematurely freezing the physics loop.
  - **Gesture & Settings Search Improvements**: Enabled `GestureActionType.OPEN_SETTINGS` ("Open Launcher Settings") in `GestureActionPickerDialog` and added `"AI Assistant"`, `"Dictation"`, `"Voice dictation"`, and `"Long-press Search"` keywords to `showSearchSection` in [`SettingsScreen.kt`](file:///home/sushanth/AndroidStudioProjects/PopLauncher/app/src/main/java/com/sushanth/poplauncher/settings/SettingsScreen.kt).
  - **Backup Rules**: Excluded host-specific `pop_launcher_widgets_v2.xml` from [`backup_rules.xml`](file:///home/sushanth/AndroidStudioProjects/PopLauncher/app/src/main/res/xml/backup_rules.xml) and [`data_extraction_rules.xml`](file:///home/sushanth/AndroidStudioProjects/PopLauncher/app/src/main/res/xml/data_extraction_rules.xml) so invalid `appWidgetId`s are not restored across devices.

---

## 16. Search Shadow All-Around, Settings Explanations, AI App Filtering & Digital Assistant Integration

### 1. 360° Omnidirectional All-Around Search Shadow
- **Files**: [`HomeScreen.kt`](file:///home/sushanth/AndroidStudioProjects/PopLauncher/app/src/main/java/com/sushanth/poplauncher/home/HomeScreen.kt), [`SearchField.kt`](file:///home/sushanth/AndroidStudioProjects/PopLauncher/app/src/main/java/com/sushanth/poplauncher/search/SearchField.kt)
- **Fixes**:
  - Replaced bottom-only directional RenderNode spot shadows on the floating search button with balanced `ambientColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.65f)` and `spotColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.65f)`.
  - Added a 360° radial gradient halo glow (`drawBehind` with `Brush.radialGradient` extending 8dp past the button boundaries) for a luminous, uniform all-around halo effect on the floating search button.
  - Added omnidirectional ambient + spot shadow (`.shadow(10.dp, CircleShape, ambientColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.35f), spotColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.35f))`) to the main search pill in `SearchField.kt`.

### 2. Comprehensive Explanations Throughout Settings
- **File**: [`SettingsScreen.kt`](file:///home/sushanth/AndroidStudioProjects/PopLauncher/app/src/main/java/com/sushanth/poplauncher/settings/SettingsScreen.kt)
- **Fixes**:
  - Added subtitle support to `SegmentedPreference` composables.
  - Provided clear, user-facing explanations for every setting option across all 8 preference sections:
    - **Animation level**: *"Controls physics springiness, transition speed, and home screen motion effects."*
    - **Wallpaper dimming**: *"Dim background wallpaper to enhance text and bubble readability."*
    - **Preset color palettes**: *"Pick a curated color theme for bubbles, gestures, and active accents."*
    - **Bubble speed**: *"Adjust how quickly floating bubbles drift, repel, and respond to motion."*
    - **Bubble behavior**: *"Select physics mode: Floating, Bouncing, Magnetic, or Orbital dynamics."*
    - **Press depth**: *"Set how long to hold or press down on a bubble before popping."*

### 3. Filter Out Uninstalled AI Apps from Long-Press Assistant Picker
- **File**: [`SettingsScreen.kt`](file:///home/sushanth/AndroidStudioProjects/PopLauncher/app/src/main/java/com/sushanth/poplauncher/settings/SettingsScreen.kt)
- **Fixes**:
  - Dynamically filtered the list of AI assistant options (`allAiOptions.filter { (pkg, _, _) -> pkg.isEmpty() || apps.any { it.matchesIdentifier(pkg) } }`).
  - Uninstalled third-party AI apps (such as ChatGPT, Claude, Perplexity, or Copilot when not present on device) are hidden from the picker dialog, preventing clutter and unlaunchable options.

### 4. System Digital Assistant / Quick Search Integration
- **Files**: [`GestureConfig.kt`](file:///home/sushanth/AndroidStudioProjects/PopLauncher/app/src/main/java/com/sushanth/poplauncher/data/model/GestureConfig.kt), [`HomeScreen.kt`](file:///home/sushanth/AndroidStudioProjects/PopLauncher/app/src/main/java/com/sushanth/poplauncher/home/HomeScreen.kt), [`SettingsScreen.kt`](file:///home/sushanth/AndroidStudioProjects/PopLauncher/app/src/main/java/com/sushanth/poplauncher/settings/SettingsScreen.kt), [`SearchAndUxFeaturesTest.kt`](file:///home/sushanth/AndroidStudioProjects/PopLauncher/app/src/test/java/com/sushanth/poplauncher/SearchAndUxFeaturesTest.kt)
- **Fixes**:
  - Added `GestureActionType.OPEN_DIGITAL_ASSISTANT("Open Digital Assistant")` to gesture configuration options with descriptive title and subtitle in `GestureActionPickerDialog`.
  - Added `launchDigitalAssistant(context)` helper in [`HomeScreen.kt`](file:///home/sushanth/AndroidStudioProjects/PopLauncher/app/src/main/java/com/sushanth/poplauncher/home/HomeScreen.kt) which directly launches `Intent(Intent.ACTION_ASSIST)` (Google Assistant, system digital assistant overlay, or quick search with voice dictation & text prompts), with fallbacks to `Intent(Intent.ACTION_VOICE_COMMAND)` and `Intent(Intent.ACTION_WEB_SEARCH)`.
  - Clarified the default option in the long-press search assistant dialog as `"System Digital Assistant / Quick Search"` (*"Launches system voice dictation, quick search & device actions"*).
  - Added unit test validation in `SearchAndUxFeaturesTest.kt` verifying `OPEN_DIGITAL_ASSISTANT` availability and AI app filtering.



---

## 17. UX Audit Fixes (2026-10-31)
- **Friction bypass closed**: search no longer shows shortcuts, chats or deep links of friction apps, which opened them without the bubble (`SearchRepository.kt`).
- **App shortcuts vs chats**: plain app shortcuts (e.g. YouTube "Search") move from Conversations to Shortcuts & Actions as "YouTube shortcut", with the app icon (`ConversationSearchProvider.kt`, `SearchResultsList.kt`).
- **Settings copy and layout**: "Pop challenge" (Hold 1s / 1.8s / 2.5s / Maze / Math), sentence case, plurals, aligned rows, named palette swatches.
- **Sub-screens**: one shared header (`SubScreenTitleRow.kt`), plain row subtitles, Undo for friction bulk actions, Hidden apps returns to where it was opened.
- **Home menu**: new "Wallpaper" entry; wallpaper picker de-duplicated.
- **Type scale**: 12/14/16/20/24 sp (clock and math sum are hero sizes).
- **Verification**: 103/103 unit tests; lint unchanged from baseline. Full report: `reports/ux-audit-2026-10-31-poplauncher.md`.

---

## 18. UI Polish, Accessibility & Copy (2026-10-31)
- **Contrast**: the theme raises any palette's accent to WCAG AA 4.5:1 when it is used as text (`Theme.kt`, `readableOn` in `Color.kt`).
- **Home button**: closes search, the menu and bubble lists, and returns to the first page (`MainActivity.kt`, `HomeScreen.kt`).
- **Search**: opaque overlay, neutral result icons, "Web search" wording when AI Overview is off, section names match Settings; friction-app chats searchable again (shortcuts stay hidden).
- **Copy**: sentence case for system-setting titles and remaining labels.
- **Verification**: 103/103 unit tests; lint unchanged. Details in `reports/ux-audit-2026-10-31-poplauncher.md` (Round 2).
