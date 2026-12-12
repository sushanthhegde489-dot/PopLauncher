# Graph Report - PopLauncher  (2026-11-03)

## Corpus Check
- 135 files · ~119,495 words
- Verdict: corpus is large enough that graph structure adds value.
- Unclassified: 25 file(s) not represented in the graph (top: .xml 16, (none) 2, .bat 2)

## Summary
- 2135 nodes · 7209 edges · 115 communities (70 shown, 45 thin omitted)
- Extraction: 93% EXTRACTED · 7% INFERRED · 0% AMBIGUOUS · INFERRED: 498 edges (avg confidence: 0.85)
- Token cost: 164,728 input · 0 output

## Community Hubs (Navigation)
- Home Menus & Wallpaper Dialog
- Widget Pages & Bubble UI
- App Repository & Friction Search
- Built-in Widget UI Kit
- Audio Recorder Service
- Quick Settings & Math Challenge
- Accessibility & Device Vendor
- Search Result Entities
- Media Listener Service
- Haptics & Motion Scale
- Contact Search Provider
- Music Widget Playback
- Widget Layout Primitives
- Settings Repository Core
- Built-in Widget Host
- Search Results List
- Collector Widget & Photos
- Widget Manifest & Providers
- Custom Widget Catalog
- Deep App Search
- Settings Screen Dialogs
- File Search Provider
- Widget Z-Order Moves
- Widget Manager Grid
- Bubble Config Enums
- Widget Size Specs
- Settings Shortcut Search
- Weather & Web Overview Data
- Widget Support & Visualizer
- Search Item Bubbles & Icons
- Home Widget Area Editing
- Quick Settings Tiles
- Battery History
- Custom Widget Repository
- Conversation Search Provider
- Single Bubble Physics
- Gesture Config
- MainActivity Lifecycle
- Custom Widget Models & Groups
- Hidden Apps Setup
- Search Obstacle & Clock Music
- Weather & Quick Look Widgets
- Applet Action Types
- Math Questions & Obstacles
- Search & UX Feature Tests
- Widget Manifest Tests
- Visual Widget Picker Logic
- Built-in Widget Types
- Widget Resize & Clamping
- UX Audit Fixes
- Gravity Icon Physics
- Multi-Bubble Physics
- Onboarding & Ambient Bubbles
- Maze Challenge
- Gesture Action Types
- Search Index Repository
- App Groups & Friction Screens
- Multi-Bubble Physics Tests
- HSV Color Picker
- Widget Picker Rows
- Launcher Widget Host
- Custom Mini Applets Guide
- Launcher Icon Assets
- Floating Bubble Container
- Media Search Provider
- Recent Contacts
- Built-in Widget Model Tests
- Multi-App Bubble Motion
- Web Overview Provider
- Usage & Away Data
- Dedicated Widget Page
- Fix Log Summary
- Privacy Policy & Data
- Theme Palette Settings
- Notification Shade Receiver
- Search Field & Overlay
- Applet Math Parser
- Built-in Widget Storage
- Launcher Screen Routes
- Built-in Widget Styles
- Dot Matrix Text
- Play Store Release Runbook
- Pop Particles
- Pop Difficulty
- Built-in Widget Model
- Usage Data Tests
- Applet Element Colors
- Widget Gallery Entry
- Bubble Stages
- Home Context Menu
- Compass Widget
- Pedometer Widget
- Screen Time Widget
- Applet Text Sizes
- App Group Model
- Edge-to-Edge Row
- Battery Receiver
- File Access State
- Media Access State
- Widget Picker Modes
- Grid Edit Gestures
- Memory Trim & Caches

## God Nodes (most connected - your core abstractions)
1. `SettingsRepository` - 82 edges
2. `Column` - 77 edges
3. `Row` - 73 edges
4. `Text` - 72 edges
5. `Spacer` - 58 edges
6. `MainActivity` - 51 edges
7. `SearchEntity` - 49 edges
8. `WidgetText()` - 46 edges
9. `HomeScreen()` - 44 edges
10. `BuiltinWidgetState` - 44 edges

## Surprising Connections (you probably didn't know these)
- `Accessibility Service (screen off only)` --references--> `ScreenOffAccessibilityService`  [INFERRED]
  privacy-policy.html → app/src/main/java/com/sushanth/poplauncher/accessibility/ScreenOffAccessibilityService.kt
- `Plain Float Physics Positions (no Compose State)` --references--> `MultiBubblePhysicsEngine`  [EXTRACTED]
  fixes.md → app/src/main/java/com/sushanth/poplauncher/bubble/MultiBubblePhysicsEngine.kt
- `Contacts & Conversations Search` --references--> `ContactSearchProvider`  [INFERRED]
  privacy-policy.html → app/src/main/java/com/sushanth/poplauncher/data/indexing/ContactSearchProvider.kt
- `Contacts & Conversations Search` --references--> `ConversationSearchProvider`  [INFERRED]
  privacy-policy.html → app/src/main/java/com/sushanth/poplauncher/data/indexing/ConversationSearchProvider.kt
- `Photos, Media & Files Search` --references--> `FileSearchProvider`  [INFERRED]
  privacy-policy.html → app/src/main/java/com/sushanth/poplauncher/data/indexing/FileSearchProvider.kt

## Import Cycles
- None detected.

## Hyperedges (group relationships)
- **Web Overview 3-tier synthesis & privacy** — fixes_three_tier_web_overview, app_src_main_java_com_sushanth_poplauncher_data_indexing_weboverviewprovider_weboverviewprovider, app_src_main_java_com_sushanth_poplauncher_data_repository_searchrepository_searchrepository, privacy_policy_web_overview_ai_search, fixes_ai_overview_history [INFERRED 0.85]
- **Friction app enforcement (bubble challenges, search-only, bypass closed)** — reports_ux_audit_2026_10_31_poplauncher_friction_apps, fixes_friction_search_only, fixes_friction_bypass_closed, reports_ux_audit_2026_10_31_poplauncher_f1_friction_bypass, app_src_main_java_com_sushanth_poplauncher_bubble_mazechallengeoverlay_mazechallengeoverlay, app_src_main_java_com_sushanth_poplauncher_bubble_mathchallengeoverlay_mathchallengeoverlay [INFERRED 0.85]
- **Custom widget catalog → validation → state → rendering pipeline** — custom_widgets_manifest_schema, app_src_main_java_com_sushanth_poplauncher_widgets_custom_customwidgetcatalog_customwidgetcatalogrepository_fetchtext, app_src_main_java_com_sushanth_poplauncher_widgets_custom_customwidgetcatalog_customwidgetcatalogrepository, app_src_main_java_com_sushanth_poplauncher_widgets_custom_customwidgetcatalog, app_src_main_java_com_sushanth_poplauncher_widgets_custom_customwidgetrepository_customwidgetrepository, app_src_main_java_com_sushanth_poplauncher_widgets_custom_customwidgetrenderer [INFERRED 0.85]
- **Launcher icon mipmap density variants (mdpi-xxxhdpi, square + round)** — app_src_main_res_mipmap_hdpi_ic_launcher, app_src_main_res_mipmap_hdpi_ic_launcher_round, app_src_main_res_mipmap_mdpi_ic_launcher, app_src_main_res_mipmap_mdpi_ic_launcher_round, app_src_main_res_mipmap_xhdpi_ic_launcher, app_src_main_res_mipmap_xhdpi_ic_launcher_round, app_src_main_res_mipmap_xxhdpi_ic_launcher, app_src_main_res_mipmap_xxhdpi_ic_launcher_round, app_src_main_res_mipmap_xxxhdpi_ic_launcher, app_src_main_res_mipmap_xxxhdpi_ic_launcher_round [INFERRED 0.95]

## Communities (115 total, 45 thin omitted)

### Community 2 - "App Repository & Friction Search"
Cohesion: 0.06
Nodes (6): AppRepository, InstalledApp, IconUtils, PrivateSpaceHelper, SearchFrictionLogicTest, SmartSearchAndFrictionTest

### Community 3 - "Built-in Widget UI Kit"
Cohesion: 0.08
Nodes (7): scaled(), WidgetDots(), WidgetHero(), WidgetPill(), WidgetSetupPrompt(), WidgetValue(), currentLocation()

### Community 4 - "Audio Recorder Service"
Cohesion: 0.06
Nodes (8): AudioRecorderService, Callback, Idle, RecorderMode, SYSTEM, SYSTEM_MIC, RecorderState, Recording

### Community 6 - "Accessibility & Device Vendor"
Cohesion: 0.07
Nodes (11): ScreenOffAccessibilityService, DeviceVendor, HUAWEI, MOTOROLA, NOTHING, ONEPLUS, OPPO, OTHER (+3 more)

### Community 7 - "Search Result Entities"
Cohesion: 0.05
Nodes (4): AppEntity, isUninstallable(), openAppInfo(), requestUninstall()

### Community 8 - "Media Listener Service"
Cohesion: 0.07
Nodes (15): MediaListenerService, hasNotificationAccess(), isAnythingPlaying(), playViaMediaBrowser(), ConnectionCallback, playViaReceiverOrOpen(), QueueEntry, rememberAudioBands() (+7 more)

### Community 9 - "Haptics & Motion Scale"
Cohesion: 0.08
Nodes (12): AppMotionScale, HapticClock, HapticIndication, HapticIndicationNode, TrackingHapticFeedback, bestOnColor(), blend(), colorToHex() (+4 more)

### Community 10 - "Contact Search Provider"
Cohesion: 0.13
Nodes (10): ContactSearchProvider, RawContact, ConversationProvider, PackageCheckCache, SignalConversationProvider, SystemShortcutConversationProvider, TelegramConversationProvider, WhatsAppBusinessConversationProvider (+2 more)

### Community 11 - "Music Widget Playback"
Cohesion: 0.16
Nodes (16): NowPlaying, AccessHint(), formatTrackTime(), MediaButton(), MediaControlsRow(), MusicArt(), MusicHorizontal(), MusicLargeWide() (+8 more)

### Community 12 - "Widget Layout Primitives"
Cohesion: 0.16
Nodes (22): WidgetLabel(), WidgetNotice(), WidgetText(), AwayTimeWidget(), BatteryGraph(), BatteryInfo, BatteryWidget(), rememberBatteryInfo() (+14 more)

### Community 15 - "Built-in Widget Host"
Cohesion: 0.09
Nodes (19): BuiltinWidgetConfigDialog(), BuiltinWidgetView(), CompassDial(), CompassWidget(), rememberAzimuth(), CountdownConfigDialog(), defaultTarget(), targetOf() (+11 more)

### Community 16 - "Search Results List"
Cohesion: 0.10
Nodes (15): AnimatedSearchItem(), CategoryChip(), SearchCategoriesBar(), SearchResultCategory, AI_OVERVIEW, ALL, APPS, CONTACTS (+7 more)

### Community 17 - "Collector Widget & Photos"
Cohesion: 0.13
Nodes (21): BuiltinWidgetState, AddButtons(), addedLabel(), autoAdvance(), CollectorButton(), CollectorCarousel(), CollectorConfigDialog(), CollectorControls() (+13 more)

### Community 18 - "Widget Manifest & Providers"
Cohesion: 0.15
Nodes (3): schemaVersion, widgets, looksLikeChat()

### Community 19 - "Custom Widget Catalog"
Cohesion: 0.10
Nodes (14): CatalogStatus, ERROR, IDLE, LOADING, READY_BUNDLED, READY_CACHE, READY_NETWORK, CustomWidgetCatalogRepository (+6 more)

### Community 20 - "Deep App Search"
Cohesion: 0.12
Nodes (6): DeepAppSearchProvider, TargetSearchApp, ProviderDiagnostic, SearchRepository, SearchResultState, Search Layer (overlay, providers, repositories)

### Community 21 - "Settings Screen Dialogs"
Cohesion: 0.24
Nodes (23): PermissionPromptCard(), ColorPickerDialog(), AccentPreview(), AppGroupPickerDialog(), AppPickerDialog(), ContactDisclosureDialog(), GestureActionPickerDialog(), PaletteChoices() (+15 more)

### Community 22 - "File Search Provider"
Cohesion: 0.17
Nodes (3): FileSearchProvider, FileEntity, FileAndMediaSearchProviderTest

### Community 23 - "Widget Z-Order Moves"
Cohesion: 0.16
Nodes (8): Move, BACKWARD, FORWARD, TO_BACK, TO_FRONT, WidgetLayers, WidgetPlacement, WidgetPlacementTest

### Community 24 - "Widget Manager Grid"
Cohesion: 0.17
Nodes (3): Proposal, WidgetLayout, WidgetManager

### Community 26 - "Bubble Config Enums"
Cohesion: 0.11
Nodes (17): AiLaunchMode, TEXT_CHAT, VOICE_DICTATION, AnimationLevel, EXPRESSIVE, OFF, REDUCED, STANDARD (+9 more)

### Community 27 - "Widget Size Specs"
Cohesion: 0.19
Nodes (4): AppCandidate, WidgetSizeSpec, WidgetSizing, WidgetSizingTest

### Community 29 - "Settings Shortcut Search"
Cohesion: 0.21
Nodes (9): SettingShortcutItem, SettingsShortcutSearchProvider, AppGroupEntity, DeepSearchEntity, MediaEntity, PersonEntity, SearchEntity, WebOverviewEntity (+1 more)

### Community 30 - "Weather & Web Overview Data"
Cohesion: 0.15
Nodes (5): DayForecast, HourForecast, WeatherCity, WeatherData, WeatherRepository

### Community 31 - "Widget Support & Visualizer"
Cohesion: 0.12
Nodes (10): AudioVisualizerBars(), playerDrivenLevel(), rememberCameraCapture(), decodeSampled(), importImage(), LaunchedWhileVisible(), PermissionHandle, rememberPermission() (+2 more)

### Community 32 - "Search Item Bubbles & Icons"
Cohesion: 0.20
Nodes (14): PhysicalBubbleItem(), AppActionDialog(), AppActionRow(), decodeSampledBitmapFromFile(), getSystemSettingIcon(), MediaItemThumbnail(), PersonResultCard(), SearchResultItem() (+6 more)

### Community 33 - "Home Widget Area Editing"
Cohesion: 0.15
Nodes (13): HomeWidgetArea(), GridEditContext, GridEntry, GridItemSize, LayerButton(), LayerControls, LayerPanel(), ResizeHandle() (+5 more)

### Community 34 - "Quick Settings Tiles"
Cohesion: 0.13
Nodes (8): MonochromeTileService, WallpaperTileService, PopLauncher File Map & Architecture Overview, Bubble Physics & Floating UI Layer, Device Vendor Detection, Unified SearchEntity Hierarchy, Unit Test Suite, Quick Settings Tile / Settings Real-Time Sync

### Community 35 - "Battery History"
Cohesion: 0.19
Nodes (3): BatteryHistory, BroadcastReceiver, BatterySample

### Community 37 - "Conversation Search Provider"
Cohesion: 0.13
Nodes (10): ConversationSearchProvider, SearchProvider, SearchType, APP, CONVERSATION, FILE, GOOGLE_OVERVIEW, MEDIA (+2 more)

### Community 38 - "Single Bubble Physics"
Cohesion: 0.16
Nodes (3): BubblePhysicsEngine, BubblePhysicsEngineTest, Kinematic Search Obstacle Collider

### Community 39 - "Gesture Config"
Cohesion: 0.16
Nodes (7): GestureConfig, GestureType, DOUBLE_TAP, SWIPE_DOWN, SWIPE_UP, TRIPLE_TAP, NewFeaturesUnitTest

### Community 41 - "Custom Widget Models & Groups"
Cohesion: 0.17
Nodes (8): CustomWidget, CustomWidgetStyle, NOTHING_MINIMAL, ParseBudget, TextFont, BOLD, DOT_MATRIX, SYSTEM

### Community 42 - "Hidden Apps Setup"
Cohesion: 0.20
Nodes (13): HiddenAppsSetupScreen(), Button, Card, Chip, Divider, ItemList, ProgressBar, Slider (+5 more)

### Community 43 - "Search Obstacle & Clock Music"
Cohesion: 0.15
Nodes (8): SearchObstacle, ClockMusicPlayer(), SmallMediaIcon(), FloatingSearchButton(), HomeScreen(), isDefaultLauncher(), requestSetDefaultLauncher(), Default Launcher Multi-Tier Fallback Chain

### Community 44 - "Weather & Quick Look Widgets"
Cohesion: 0.24
Nodes (11): EventRow(), eventTime(), loadEvents(), NextEvent, QuickLookWidget(), DailyRows(), HourlyStrip(), rememberWeatherUi() (+3 more)

### Community 45 - "Applet Action Types"
Cohesion: 0.12
Nodes (17): ActionType, ADD_TO_LIST, CLEAR_LIST, COMPUTE, COPY_TO_CLIPBOARD, DECREMENT, EVAL_SCRIPT, FETCH_API (+9 more)

### Community 46 - "Math Questions & Obstacles"
Cohesion: 0.24
Nodes (4): MathQuestion, collideCircleWithRects(), RectObstacle, NewBubbleBehaviourTest

### Community 49 - "Visual Widget Picker Logic"
Cohesion: 0.14
Nodes (13): categorizeWidget(), containsAny(), loadAllVisualWidgets(), VisualWidgetInfo, WidgetCategory, ALL, COMMUNICATION, DEVICE (+5 more)

### Community 51 - "Built-in Widget Types"
Cohesion: 0.13
Nodes (15): BuiltinWidgetType, AWAY_TIME, BATTERY, COLLECTOR, COMPASS, COUNTDOWN, MUSIC, PEDOMETER (+7 more)

### Community 53 - "UX Audit Fixes"
Cohesion: 0.16
Nodes (13): Friction Bypass Closed (shortcuts/deep links filtered), UX Audit Fixes (2026-10-31), WCAG AA Accent Contrast Raising, UX Audit: PopLauncher (2026-10-31), WCAG 2.1 AA Accessibility Summary, C2 Shared SubScreenTitleRow Header, F1 Friction-App Shortcut Bypass (P0), F3 Friction Bulk Actions Undo (+5 more)

### Community 56 - "Onboarding & Ambient Bubbles"
Cohesion: 0.23
Nodes (8): OnboardingProviderRow(), OnboardingSearchSetupOverlay(), AmbientBubble, AmbientBubbles(), BubbleButton(), BubbleChip(), bubbleFill(), rememberBubblePress()

### Community 57 - "Maze Challenge"
Cohesion: 0.21
Nodes (9): generateRandomMazeWaypoints(), MazeChallengeOverlay(), PathProjection, projectOntoPath(), triggerHeavyHaptic(), triggerLightHaptic(), triggerWallCollisionHaptic(), Drag Velocity Smoothing & Momentum Transfer (+1 more)

### Community 58 - "Gesture Action Types"
Cohesion: 0.15
Nodes (13): GestureActionType, LOCK_SCREEN, NONE, OPEN_APP, OPEN_APP_GROUP, OPEN_DIGITAL_ASSISTANT, OPEN_HIDDEN_APPS, OPEN_NOTIFICATION_SHADE (+5 more)

### Community 60 - "App Groups & Friction Screens"
Cohesion: 0.21
Nodes (6): AppGroupEditorDialog(), AppGroupsScreen(), ConversationAppsScreen(), FrictionAppRow(), FrictionAppsScreen(), SubScreenTitleRow()

### Community 62 - "HSV Color Picker"
Cohesion: 0.23
Nodes (5): Alignment(), Alignment, borderCircle(), HuePicker(), SaturationValuePicker()

### Community 63 - "Widget Picker Rows"
Cohesion: 0.32
Nodes (9): Spacer, CustomWidgetCatalogRow(), EmptyPickerState(), loadThumbnail(), PickerModeButton(), PickerSectionHeader(), PublishedWidgetIcon(), VisualWidgetPickerScreen() (+1 more)

### Community 66 - "Custom Mini Applets Guide"
Cohesion: 0.23
Nodes (10): Custom Mini Applets Guide, Mini Applet Action Reference, Example Applets (To-Do, Calculator, Weather, Notes), FETCH_API Action, Custom Widgets Manifest Schema (schemaVersion 1), Interactive Mini Applet, Reactive State Variables, Mini Applet UI Elements (input, list, slider, switch, chip, button, containers) (+2 more)

### Community 67 - "Launcher Icon Assets"
Cohesion: 0.35
Nodes (11): Default Android Studio launcher icon (white Android robot head on green grid background; placeholder, not custom branding), ic_launcher.webp (hdpi) - default Android robot on green grid, square, ic_launcher_round.webp (hdpi) - default Android robot on green grid, round, ic_launcher.webp (mdpi) - default Android robot on green grid, square, ic_launcher_round.webp (mdpi) - default Android robot on green grid, round, ic_launcher.webp (xhdpi) - default Android robot on green grid, square, ic_launcher_round.webp (xhdpi) - default Android robot on green grid, round, ic_launcher.webp (xxhdpi) - default Android robot on green grid, square (+3 more)

### Community 68 - "Floating Bubble Container"
Cohesion: 0.22
Nodes (5): FloatingAppBubbleContainer(), triggerHeavyHaptic(), triggerLightHaptic(), AnswerCircle(), MathChallengeOverlay()

### Community 73 - "Multi-App Bubble Motion"
Cohesion: 0.20
Nodes (4): BubbleMotion, MultiAppBubbleContainer(), Dominant-Color Bubble Gradients, isActive checks in withFrameNanos loops

### Community 74 - "Web Overview Provider"
Cohesion: 0.40
Nodes (3): WebOverviewProvider, 3-Tier Web Overview Fallback (Gemini → DuckDuckGo → Wikipedia), Web Overview & AI Search (optional)

### Community 75 - "Usage & Away Data"
Cohesion: 0.33
Nodes (5): AwayData, defaultHomePackage(), loadAwayTime(), loadScreenTime(), ScreenTimeData

### Community 76 - "Dedicated Widget Page"
Cohesion: 0.29
Nodes (5): ConfirmRemoveDialog(), DedicatedWidgetPage(), IconPlaceholder(), SelectedWidgetTarget, WidgetHostCard()

### Community 77 - "Fix Log Summary"
Cohesion: 0.24
Nodes (8): Summary of Fixes & Code Optimizations, Search Button Long-Press AI Assistant, AI Overview History (last 10), AnimationLevel Enum (OFF/REDUCED/STANDARD/EXPRESSIVE), OPEN_DIGITAL_ASSISTANT Gesture, Orphan Widget ID / Layout Pruning, Play Store Compliance & Production Readiness, Search Generation Counter & Job Cancellation

### Community 78 - "Privacy Policy & Data"
Cohesion: 0.20
Nodes (8): Backup Rules Excluding Widget Host IDs, Pop Launcher Privacy Policy, Accessibility Service (screen off only), On-Device Data, Backups & Deletion, Built-in Widgets Data Use, Contacts & Conversations Search, Open-Meteo Weather API, Private Space & Work Profiles

### Community 80 - "Notification Shade Receiver"
Cohesion: 0.25
Nodes (4): expandNotificationShade(), BroadcastReceiver, launchAiAssistant(), launchDigitalAssistant()

### Community 84 - "Launcher Screen Routes"
Cohesion: 0.25
Nodes (8): LauncherScreen, APP_GROUPS, CONVERSATION_APPS, FRICTION_APPS, HIDDEN_APPS_SETUP, HOME, SETTINGS, WIDGET_PICKER

### Community 85 - "Built-in Widget Styles"
Cohesion: 0.32
Nodes (7): BuiltinWidgetStyle, NOTHING, STANDARD, BuiltinWidgetCard(), rememberWidgetPalette(), WidgetPalette, WidgetScale

### Community 87 - "Play Store Release Runbook"
Cohesion: 0.32
Nodes (7): PopLauncher Release Runbook, Release Bundle Build (bundleRelease AAB), Pre-Upload Checklist, QUERY_ALL_PACKAGES Declaration, Target API 36 Requirement, Play Upload Keystore Configuration, Installed Apps Access (QUERY_ALL_PACKAGES)

### Community 88 - "Pop Particles"
Cohesion: 0.43
Nodes (3): Particle, ParticlePool, PopExplosion()

### Community 89 - "Pop Difficulty"
Cohesion: 0.29
Nodes (6): PopDifficulty, EASY, HARD, MATH, MAZE, NORMAL

### Community 92 - "Applet Element Colors"
Cohesion: 0.29
Nodes (7): ElementColor, ACCENT, AMBER, CYAN, DEFAULT, MUTED, RED

### Community 94 - "Bubble Stages"
Cohesion: 0.33
Nodes (6): BubbleStage, FLOATING_BUBBLE, GRAVITY_FALLING_ICON, MATH_CHALLENGE, MAZE_CHALLENGE, POPPING

### Community 98 - "Screen Time Widget"
Cohesion: 0.47
Nodes (3): AppUsageList(), AppUsageRow, AppUsageRowView()

### Community 99 - "Applet Text Sizes"
Cohesion: 0.33
Nodes (6): TextSize, BIG_NUMBER, BODY, HERO, LABEL, TITLE

### Community 103 - "File Access State"
Cohesion: 0.50
Nodes (4): FileAccessState, ALL_FILES, DENIED, MEDIASTORE_ONLY

### Community 104 - "Media Access State"
Cohesion: 0.50
Nodes (4): MediaAccessState, DENIED, FULL, SELECTED_ONLY

### Community 105 - "Widget Picker Modes"
Cohesion: 0.50
Nodes (4): PickerMode, ANDROID, BUILTIN, CUSTOM

### Community 106 - "Grid Edit Gestures"
Cohesion: 0.50
Nodes (4): EditGesture, MOVE, NONE, RESIZE

## Knowledge Gaps
- **161 isolated node(s):** `HOME`, `SETTINGS`, `FRICTION_APPS`, `HIDDEN_APPS_SETUP`, `CONVERSATION_APPS` (+156 more)
  These have ≤1 connection - possible missing edges or undocumented components. (Counts symbols only; 483 node(s) total have ≤1 connection when file, concept and rationale nodes are included.)
- **45 thin communities (<3 nodes) omitted from report** — run `graphify query` to explore isolated nodes.

## Suggested Questions
_Questions this graph is uniquely positioned to answer:_

- **Why does `SettingsRepository` connect `Settings Repository Core` to `Home Menus & Wallpaper Dialog`, `Contact Search Provider`, `Widget Manifest & Providers`, `Deep App Search`, `Settings Screen Dialogs`, `MainActivity Composition`, `Bubble Config Enums`, `Home Screen Shell`, `Quick Settings Tiles`, `Conversation Search Provider`, `Gesture Config`, `MainActivity Lifecycle`, `Hidden Apps Setup`, `Search Obstacle & Clock Music`, `Image Loader & Widget Binding`, `Onboarding & Ambient Bubbles`, `App Groups & Friction Screens`, `Multi-Bubble Physics Tests`, `Media Search Provider`, `Fix Log Summary`, `Theme Palette Settings`, `Built-in Widget Storage`, `Pop Difficulty`, `App Group Model`?**
  _High betweenness centrality (0.059) - this node is a cross-community bridge._
- **Are the 75 inferred relationships involving `Column` (e.g. with `.onCreate()` and `FloatingAppBubbleContainer()`) actually correct?**
  _`Column` has 75 INFERRED edges - model-reasoned connections that need verification._
- **What connects `HOME`, `SETTINGS`, `FRICTION_APPS` to the rest of the system?**
  _161 weakly-connected nodes found - possible documentation gaps or missing edges._
- **Should `Home Menus & Wallpaper Dialog` be split into smaller, more focused modules?**
  _Cohesion score 0.0812171127888355 - nodes in this community are weakly interconnected._
- **Why does `Text` connect `Settings Screen Dialogs` to `Built-in Widget Host`, `Search Results List`, `Collector Widget & Photos`, `Search Item Bubbles & Icons`, `Home Widget Area Editing`, `Custom Widget Models & Groups`, `Hidden Apps Setup`, `Search Obstacle & Clock Music`, `Onboarding & Ambient Bubbles`, `Maze Challenge`, `App Groups & Friction Screens`, `Widget Picker Rows`, `Floating Bubble Container`, `Dedicated Widget Page`, `Search Field & Overlay`, `Applet Element Colors`, `Widget Gallery Entry`, `Home Context Menu`, `Applet Text Sizes`?**
  _High betweenness centrality (0.034) - this node is a cross-community bridge._
- **Are the 71 inferred relationships involving `Row` (e.g. with `MathChallengeOverlay()` and `ClockMusicPlayer()`) actually correct?**
  _`Row` has 71 INFERRED edges - model-reasoned connections that need verification._
- **Should `Widget Pages & Bubble UI` be split into smaller, more focused modules?**
  _Cohesion score 0.0582731889869019 - nodes in this community are weakly interconnected._