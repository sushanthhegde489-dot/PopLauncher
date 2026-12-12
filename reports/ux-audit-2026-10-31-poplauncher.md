# UX audit: PopLauncher (whole app)

2026-10-31 · Android 17 emulator (1080×2400, 420 dpi, Gboard in compact hardware-keyboard mode) · debug build `com.sushanth.poplauncher.debug` 0.2.1, `./gradlew assembleDebug`, installed with adb, set as default home.

## Product model
- **What:** a minimal, mindful Android launcher. No app grid: a clock, an optional music pill, widgets and a floating search button. Apps open from search. "Friction" apps open only when typed in full and popped as a floating bubble (hold 1/1.8/2.5 s, a maze, or three sums). Hidden apps and app groups appear as bubble bursts.
- **Who / goal:** people who want fewer impulsive opens of distracting apps, without losing quick access to everything else.
- **Core screens:** home, search overlay, bubble/challenge overlays. **Secondary:** Settings, widget picker, widget page. **Tertiary:** friction / hidden / conversation apps, app groups, wallpaper picker, onboarding.
- **Most frequent actions:** open search → type → launch; pop a friction bubble; glance at clock and widgets.

## Flow coverage
| Flow | Entry | States walked | Result | Evidence |
|---|---|---|---|---|
| Launch app from search | Search button | typical query, 1 result, many results | Complete | s03, r2; UI U9 (type scale) |
| Launch app shortcut from search | Search | typical | Fixed (F1, F2) | YouTube shortcut opened YouTube search; now listed under Shortcuts |
| Friction app: full name → bubble → challenge → open | Search | partial name, full name, wrong answer, right answers | Complete (after F1 closed the bypass) | s12–s15, YouTube resumed |
| Bubble challenge "Not now" | Math overlay | seen, not tapped | Complete (seen) | s15 |
| Long-press home menu | Home | typical | Fixed (F4, U6) | s16 |
| Change wallpaper | Long-press → Wallpaper | typical | Fixed (F4, F7) | r1 |
| Add built-in widget to home | Long-press → Add widget → Built-in | typical | Complete | s19 (Battery widget on home) |
| Android widget picker | Add widget → Android | typical | Complete | s17 |
| Widget page | Swipe left on home | 1 widget | Complete | r5 |
| Swipe-down gesture → search | Home | typical | Complete | dump shows search field |
| Settings: browse, search, toggle | Long-press → Settings | full scroll, search "friction"/"hidden" | Fixed (U1–U5, C1) | sheets a–d, r3 |
| Friction apps list + bulk actions | Settings → Friction apps | 0 and 1 friction apps, Clear + Undo | Fixed (F3, U7, C2) | prefs read back: set restored after Undo |
| Hidden apps from Settings | Settings → Hidden apps → Done | 0 hidden | Fixed (F5) | Done now returns to Settings |
| Conversation apps | Settings | all enabled | Fixed (C2, U8) | u3 |
| App groups | Settings | empty state | Fixed (C2, U8) | u4 |
| Onboarding (fresh install) | First launch | — | Not testable here | Needs `pm clear`, which would wipe the emulator's existing launcher setup and widgets; not done without asking |
| Contacts / files / photos search with permission denied | Search | — | Not walked | Providers were off or had no data on this emulator |
| Maze challenge, hold challenges | Bubble | — | Not walked | Only Math is selected; the others share the same bubble entry |
| AI Overview, Gemini key | Search | chip seen only | Product decision (P1) | see below |
| Quick Settings tiles, screen-off gesture | System | — | Not walked | Time; untouched code |

Totals: 20 flows. 6 complete, 9 fixed, 1 product decision, 4 not walked/not testable (reasons above).

## Flow issues
| # | Issue | Screen | Why it matters | Fix | P |
|---|---|---|---|---|---|
| F1 | Shortcuts, chats and deep links of **friction apps** appeared in search ("Search" for YouTube) and opened the app directly | Search | Bypasses the app's core promise | Filter friction-app conversation and shortcut results in `SearchRepository` | P0 |
| F2 | Every app shortcut was listed as a conversation: "Search — Direct chat on YouTube" | Search | Wrong section, false copy | Only shortcuts in the conversation category are chats; others become "YouTube shortcut" under Shortcuts & Actions with the app icon | P1 |
| F3 | "Clear", "Select all" and "Suggest" replaced the whole friction list with no way back | Friction apps | One tap removes all protection | Snackbar with Undo (verified in prefs) | P1 |
| F4 | No wallpaper entry on long-press (standard on Android launchers); only reachable deep in Settings | Home | Platform convention | Added "Wallpaper" to the menu, reusing `WallpaperSourceDialog` | P2 |
| F5 | Hidden apps opened from Settings: the on-screen back arrow and Done went to Home while system back went to Settings | Hidden apps | Unpredictable back | Return to wherever it was opened from | P2 |
| F6 | "Press depth" chooser listed maze and math, which aren't press depths; the friction row said "deliberate press" | Settings | Misleading labels | "Pop challenge: Hold 1s / 1.8s / 2.5s / Maze / Math"; "Apps you have to pop before they open" | P1 |
| F7 | Wallpaper picker listed "Wallpaper & style" twice | Wallpaper dialog | Duplicate rows | De-duplicate by label | P3 |

## UI issues
| # | Issue | Screen / component | Fix | P |
|---|---|---|---|---|
| U1 | Segmented and palette rows were 2 dp left of switch/nav rows | Settings | Same 2 dp inset everywhere (all titles now at x=89 px) | P2 |
| U2 | Gesture rows had an identical hand icon on each row, and "Long-press search button" didn't line up with them | Settings | Removed the repeated icon | P2 |
| U3 | Title Case drift: "Double Tap", "Gentle Float", "Open Hidden Apps", "Open Group:" | Settings | Sentence case | P3 |
| U4 | Animation chips "Off (Instant)", "Reduced (0.5x)" | Settings | "Off / Reduced / Standard / Expressive" | P3 |
| U5 | "1 apps", "1 groups", "Default Voice / Assistant" | Settings | Plurals, plain copy | P3 |
| U6 | Menu icons repeated their label for TalkBack; palette swatches had no names | Home menu, Settings | Decorative icons silent; swatches are named radio buttons | P2 (a11y) |
| U7 | Friction bulk buttons at 11 sp with a cramped "Suggest Distracting"; mixed colours | Friction apps | "Suggest / Select all / Clear" at 14 sp | P2 |
| U8 | Technical row subtitles: "Standard fuzzy search", "Installed Application", "Direct App Shortcuts" | Sub-screens | "Opens normally", "Shows in search", "Chats show in search" | P2 |
| U9 | 14 font sizes (11, 13, 15, 22…) | App-wide | Five sizes: 12/14/16/20/24; heroes: clock 68, math sum 44 | P2 |
| U10 | "PHOTOS" preview value repeated its label | Widget picker | "24 PICS" | P3 |

## Consistency issues
| # | Inconsistent component | Before | Canonical | P |
|---|---|---|---|---|
| C1 | Screen titles | Settings and picker at 24 sp, sub-screens 20–22 sp | 24 sp everywhere | P2 |
| C2 | Sub-screen headers | Four hand-built headers: icons on some, Title Case, accent vs grey summaries | One shared `SubScreenTitleRow` | P2 |

## Design system
Material 3 theme with custom palettes. No tokens added. `Type.kt`: `titleLarge` 22→20 sp, `labelSmall` 11→12 sp. Spacing and colours unchanged.

## Motion
No motion defects that justified changes. Search overlay (260 ms fade+slide, predictive back), menu scale-in, staggered result entry and bubble physics all felt intentional at normal speed. Judged from interaction, not a frame-by-frame recording.

## Needs a product decision
1. **Empty search shows nothing.** Most launchers show recent or suggested apps. For a mindful launcher, a blank screen may be the point. Recommendation: keep it blank, or show recent non-friction apps only.
2. **"AI Overview" card and chip appear with AI Overview turned off.** With no local match, the card says "AI Overview for …" and opens a Google search. Recommendation: call it "Search the web" when the feature is off.
3. **Chats in friction apps** (for example WhatsApp contacts) are now hidden from search like the app's other shortcuts. Keep that, or allow chats only?

## Not changed on purpose
- Bubble physics, challenge rules and timings (business logic).
- Settings card layout and the 2-row option chips (they wrap cleanly).
- The 3 lint errors (pre-existing: `remember` returning Unit in two bubble files, a WrongConstant in CollectorWidget); unrelated to UX and the bubble one needs care with spawn timing.

## Result
- Found 22 (7 flow, 10 UI, 2 consistency, 3 decisions); fixed 19; 3 need a decision.
- Re-tested on the device after relaunch: shortcut search and launch, friction bypass closed, YouTube bubble → math → open, long-press menu and wallpaper picker, hidden apps back destination, Friction Clear → Undo (prefs read back), settings alignment via UI tree, sub-screen headers.
- Unit tests: 103/103 before and after (one test updated for the new "Double tap" labels). Lint: 3 errors, 22 warnings before and after.
- Files: `MainActivity.kt`, `data/model/{BubbleConfig,GestureConfig}.kt`, `data/indexing/ConversationSearchProvider.kt`, `data/repository/{SearchRepository,AppRepository}.kt`, `home/HomeContextMenu.kt`, `search/{SearchResultItem,SearchResultsList,SearchField}.kt`, `settings/{SettingsScreen,FrictionAppsScreen,HiddenAppsSetupScreen,ConversationAppsScreen,AppGroupsScreen,WallpaperSourceDialog,SubScreenTitleRow (new)}.kt`, `ui/theme/Type.kt`, `widgets/{VisualWidgetPicker,builtin/BuiltinWidgetPicker,custom/CustomWidgetRenderer}.kt`, `bubble/MultiAppBubbleContainer.kt`, test `NewFeaturesUnitTest.kt`.
- Not verified: small screens and large font scale, TalkBack walk-through, light theme, reduced motion, the full on-screen keyboard (emulator used Gboard's compact bar), fresh-install onboarding, real devices from other makers.

---

## Round 2: decisions, design critique, accessibility, copy, unslop (2026-10-31)

### Decisions applied
- **Web card with AI off:** card, chip and section now say "Web search", "Web" and "Search the web for …" when AI Overview is off. The "AI Overview" wording stays only when it's on.
- **Friction-app chats:** chats with people in friction apps show in search again. Plain app shortcuts and deep links of friction apps stay hidden, because they skipped the bubble.
- **Empty search:** left blank (no decision taken).

### Unslop direction (polish mode: the app had few slop signs)
- Product: a launcher that makes distracting apps slower to open and everything else instant
- Character: calm, deliberate, a little playful
- World: a dark desk at night; soap bubbles
- Moments: the bubble and its challenge; the dot-matrix widgets
- Signature: the floating bubble (already the product's own)

Audit found no emoji, gradient chrome, glows, exclamation marks or hype copy. The two gradients are functional (a clock scrim on wallpaper and a list edge fade) and stay. The drifting search button is a user setting, and the uppercase dot-matrix labels belong to the optional "Nothing" widget style, so both stay.

### Changes
| # | Finding | Source | Fix | P |
|---|---|---|---|---|
| R1 | Accent used as text was 2.8–3.4:1 on dark surfaces (WCAG AA needs 4.5:1): "Suggest", "Select all", "Not now", "Cancel"… | accessibility-review | The theme lightens any palette's accent until it reaches 4.5:1 on its lightest surface, with matching text on accent fills (Material dark-theme pattern). Works for all palettes | P1 |
| R2 | Pressing Home with search open left the search screen up with a stale "Search the web" card; Home also didn't close the menu or leave the widget page | design-critique (usability) | Home now closes search, the menu and bubble lists, and returns to the first page | P1 |
| R3 | Search overlay at 96% opacity let the clock, date and widgets show through the results | critique (hierarchy) | Opaque background | P2 |
| R4 | Every result icon sat in an accent circle and app icons had an accent ring, so the selected chip lost its emphasis | unslop (one accent) | Neutral icon circles in the secondary text colour; app icons without a ring; neutral section icons | P2 |
| R5 | A friction row signalled "on" four ways: filled card, accent border, shield icon and switch | unslop / common findings | Switch plus accent subtitle only | P2 |
| R6 | Menu: shadow on a dark surface, accent icons | unslop | Hairline only; icons in the text colour | P3 |
| R7 | One concept, several names: "Files" vs "Files & Documents", "Photos & videos" vs "Photos & Media", "Chats" vs "Conversations", "Applications" vs "Apps" | ux-copy (consistency) | Search headers use the Settings and chip names | P2 |
| R8 | Title Case drift in 31 system-setting titles and 12 more strings ("Search Access Required", "Select Application", "Widget Error"…) | ux-copy | Sentence case and plain verbs ("Allow access", "Choose an app", "Widget couldn't load"); AI modes "Voice" and "Text chat" | P3 |

### Accessibility summary (WCAG 2.1 AA)
| Pair | Before | After |
|---|---|---|
| Accent text on card surface | 2.82:1 ❌ | ≥4.5:1 ✅ |
| Accent text on page background | 3.41:1 ❌ | ≥4.5:1 ✅ |
| Secondary text on surface | 7.54:1 ✅ | unchanged |
| Date (rose) on background | 7.31:1 ✅ | unchanged |
Touch targets: menu rows ≥52dp, result rows ≥56dp, switches 48dp. Names: decorative icons are silent, palette swatches are named radio buttons. A TalkBack walk-through was not done.

### Verification
Unit tests 103/103 (two tests updated for the new copy: gesture names, AI mode names). Lint unchanged: 3 errors, 22 warnings (all pre-existing). Re-tested on the emulator after a cold start: search results look, Home closing search/menu/widget page, Friction list, long-press menu, YouTube bubble.
