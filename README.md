# VoidLauncher

A minimalist, relaxed-tactile Android Home Screen Launcher built in **Kotlin + Jetpack Compose + Material 3**, crafted for daily personal use on a **Redmi Note 15 Pro 4G (HyperOS / Android)**.

**Current Version:** `v4.7.0` (`versionCode = 20`) · **Package:** `com.personal.voidlauncher` · **SDK:** `minSdk 26` / `targetSdk 35` / `compileSdk 35`

---

## Features Overview

### 3-Page Minimal Layout (`HorizontalPager`)
- **Page 0 (Swipe Left) — Void Notes v2**
  - Three structured default sections: **Today**, **Tomorrow**, and **To Do** with interactive checkboxes
  - **Custom sections & 5-second hold-to-delete**: Tap **Add custom section** to create distinctive blocks (e.g., *Gym*, *BANM*, *5-Year Plan*), and press-and-hold any section title (including defaults) for 5 seconds with an animated progress bar to delete it
  - Bottom formatting bar (`B` / `I` / `U` / `H` highlight)
  - Built-in **Clock** block: system Alarm (`ACTION_SET_ALARM`), countdown Timer (`ACTION_SET_TIMER`), and live Stopwatch
  - Transparent **Draw Over Text** Canvas overlay (5 colors, Pen vs Highlighter, Undo, Clear)
  - **30-day Trash bin** with auto-purge, countdown (`Xd left`), Restore, Delete forever, and Empty Trash
  - **Rewards tab** linked to completed Today tasks
  - Offline-first **Firebase Firestore (`persistentLocalCache`)** with automatic local JSON fallback (and automatic v1 → v2 backup migration)
- **Page 1 (Center / Default) — Home Screen**
  - Live phone wallpaper behind a clean 36% dark scrim (`windowShowWallpaper = true`)
  - Minimal header clock & Settings button, zero clutter hint text
  - **Home Screen App Groups (Folders)**: 2×2 mini-icon preview tiles, long-press any pinned app to create a group or move between groups, tap a group to launch, rename, add/remove apps, or delete
  - Minimal up-arrow button + swipe-up gesture for the App Drawer
- **Page 2 (Swipe Right) — Notifications & Stealth Audio**
  - Mirrors **all** incoming app notifications cleanly
  - **Status-bar-only tap-to-open**: Tapping a notification opens its app only while it is still active/unread in the top status bar (indicated by a subtle accent dot)
  - Optional lock-screen allowlist toggle: **IG, WhatsApp & Gmail only on lock screen** while everything else stays inside the Swipe-Right panel
  - Built-in **Local Stealth Audio Player** (plus optional toggle for **Other Apps** title-free `MediaSession` controls)

### Shef — Hybrid Local Phone Agent (`shef/` + `ShefSheet`)
Accessible from the floating **Shef** pill in the bottom-right corner across all pages:
- **Offline Core (`ShefOfflineCore.kt`)**: Zero-latency Azerbaijani/English normalization (`ə→e`, `ı→i`, `qm→?`, aliases) + Levenshtein fuzzy matching for app launches, uninstall dialogs (`ACTION_DELETE`), flashlight, volume %, timers, settings shortcuts, and macros (*"dərs rejimi"*)
- **Full Notes Control (`ShefNotesController.kt`)**: Directly adds tasks, checks off checkboxes by fuzzy match, moves notes to Trash (with confirmation), and creates/deletes custom note sections
- **Hybrid AI Brain & Allowlist (`ShefAiBrain.kt`, `ShefModels.kt`)**: Optional Gemini Flash REST API fallback for complex/natural commands and background Q&A; prompt handoff into external apps is strictly allowlisted to **Gemini** (`com.google.android.apps.bard`) and **Claude** (`com.anthropic.claude`)
- **Accessibility Step Runner (`ShefStepRunner.kt`)**: Tracks foreground app (*"bu tətbiqi sil"*), reads screen text, automates prompt paste/send for allowlisted AI apps, and includes an emergency **STOP** button
- **Bluetooth Earbuds Volume Limiter (`ShefVolumeLimiter.kt`)**: Automatically caps media volume via `AudioDeviceCallback` when your target Bluetooth earbuds connect, with an in-sheet live volume readout & max % slider

### Card-Free Stealth Local Audio Player (`StealthAudioService`)
Designed specifically so Android / HyperOS **never draws a lock-screen media card**:
- Uses plain `MediaPlayer` + `PARTIAL_WAKE_LOCK` + `VISIBILITY_SECRET` silent foreground service (`IMPORTANCE_MIN`)
- **Zero `MediaSession` and zero `MediaStyle` notification**
- **Music-Only Filter** (default ON): scans `IS_MUSIC` tracks, skips audio over 15 minutes, and excludes audiobook/listening/podcast/recording/voice/WhatsApp/Telegram folders
- **Auto scan + Manual file picker** (`OpenMultipleDocuments`), with a **Rescan** button that keeps Favorites, hidden tracks, and lyrics intact
- **Song lengths displayed before playing** in every queue row (including manually picked files via `MediaMetadataRetriever`)
- **Controls**: Previous, `-10s`, Play/Pause, `+10s`, Next, Shuffle, seek slider, expandable queue
- **Privacy & organization**: Track names hidden by default (eye toggle), **Favorites** hearts + filter pill, **Hide/Remove from player** (non-destructive, with **Restore hidden**), and **offline collapsible Lyrics panel** directly below the player card (Open/Close + Edit)

### System-Wide Custom Volume Bar (`VolumeAccessibilityService`)
- Replaces the hardware volume bar **inside every app** using `TYPE_ACCESSIBILITY_OVERLAY` (no separate overlay permission required)
- Live style picker in Settings: **Vertical Pill** (`36dp × 148dp` right-edge capsule), **Top Bar**, **Compact %**, or **Phone Default**
- Dynamically matches the active theme palette colors
- Uses `canRetrieveWindowContent="true"` so **Shef** can inspect active AI app inputs and track foreground packages when enabled

### Full-Screen App Drawer & Instant Jumping
- Single unified opaque full-screen `Column` (no split modal header)
- **A–Z Edge Scrubber** along the right edge with haptic ticks and a floating letter bubble for sub-second app jumps
- **Initials search** (e.g., typing `gp` matches **Google Pay**)
- Auto-keyboard popup strictly disabled (`autoFocusSearch = false`, `stateAlwaysHidden|adjustResize`, explicit `forceHideKeyboard()`)

### Relaxed Tactile Design & 12 Themes
- **Design Feel** picker: **Relaxed (Soft & Tactile)** default (`24–32dp` corners, gentle spring press scale + subtle haptic tick) or **Default (Classic)**
- **Thin theme-matched borders**: Every app icon (all 4 styles: **Floating**, **Original**, **Soft Tint**, **Mono Box**) and every Home group tile carries a crisp `1.dp` accent border matching the active palette
- **12 built-in themes**:
  - Calm & Minimal: **Soft Clay** *(default)*, **Walnut & Amber**, **Forest Sage**, **Slate Copper**, **Midnight Ink**, **Full Dark** *(AMOLED `#000000`)*
  - Colorful & Abstract: **Electric Violet**, **Cyber Mint**, **Sunset Vapor**
  - Curated Extras: **Matcha Cream**, **Arctic Glass**, **Rosewood Gold**

---

## Project Structure

```text
app/src/main/java/com/personal/voidlauncher/
├── MainActivity.kt                        # Edge-to-edge host, keyboard guard, in-app volume bar
├── VoidLauncherApp.kt                     # App init & Firestore offline persistence
├── config/CustomIconConfig.kt             # Default pinned apps & minimal vector icon map
├── data/
│   ├── AppRepository.kt                   # Installed app loading & package receiver
│   ├── HomeFolder.kt                      # Home group model & JSON codec
│   ├── LauncherPreferences.kt             # DataStore preferences (incl. Shef & earbuds limiter)
│   ├── NoteModel.kt / NoteJsonCodec.kt    # Void Notes v2 schema & migration codec
│   └── NotesRepository.kt                 # Firestore + local JSON offline sync
├── shef/
│   ├── ShefModels.kt                      # Shared actions & strict Gemini/Claude allowlist
│   ├── ShefOfflineCore.kt                 # Normalizer (ə→e, qm→?), Levenshtein matcher, offline parser
│   ├── ShefNotesController.kt             # Direct Void Notes & custom section control
│   ├── ShefAiBrain.kt                     # Optional Gemini Flash REST planner
│   ├── ShefStepRunner.kt                  # Accessibility step runner + emergency STOP
│   ├── ShefVolumeLimiter.kt               # Bluetooth earbuds max % volume cap
│   └── ShefActionRouter.kt                # Unified offline-first command router
├── service/
│   ├── StealthAudioService.kt             # Card-free local MP3/audio player
│   ├── StealthMediaListenerService.kt     # Notification mirror & active status-bar tracking
│   └── VolumeAccessibilityService.kt      # System-wide custom volume overlay + Shef hooks
└── ui/
    ├── components/
    │   ├── AppIconView.kt                 # 4 icon styles + thin theme-matched borders
    │   ├── ClockHeader.kt                 # Minimal Home clock & Settings entry
    │   ├── StealthAudioPlayerCard.kt      # Local player, filters, queue, inline lyrics
    │   └── StealthMediaControlsCard.kt    # Title-free external MediaSession controls
    ├── screens/
    │   ├── HomeScreen.kt                  # Wallpaper Home, pinned apps, folders
    │   ├── AppDrawerSheet.kt              # Full-screen drawer + A–Z edge scrubber
    │   ├── NotesPanelScreen.kt            # Void Notes v2, Trash, Rewards
    │   ├── NoteEditorScreen.kt            # Formatting bar, clock block, custom sections, 5s delete
    │   ├── NotificationsPanelScreen.kt    # Mirrored notifications & status-bar-only tap-to-open
    │   ├── ShefSheet.kt                   # Floating Shef command UI, STOP, earbuds calibrator
    │   ├── SettingsSheet.kt               # Themes, feel, icons, volume, system shortcuts
    │   └── LauncherRoot.kt                # 3-page HorizontalPager & floating Shef pill
    ├── theme/Theme.kt                     # 12 reactive VoidPalettes & relaxedPressable()
    └── viewmodel/LauncherViewModel.kt     # State management, initials search, folders, Shef
```

---

## One-Time Phone Setup (Xiaomi HyperOS)

1. **Install / Update APK**: If Google Play Protect blocks the sideloaded update due to `VolumeAccessibilityService`, temporarily toggle **Scan apps with Play Protect** off in Play Store, install, and turn it back on.
2. **Notification Access** (for Swipe-Right panel & lock-screen filter): Settings → **Grant Notification Access** → enable **VoidLauncher Notifications**.
3. **Accessibility Service** (for system-wide volume bar, Shef step runner & earbuds limiter): Settings → **Volume Bar Style → Enable Volume Bar in Other Apps** → **Accessibility → Downloaded apps → VoidLauncher Volume Bar** → toggle ON (if grayed out, open App Info → **Allow restricted settings** first).
4. **HyperOS Background Reliability**: Enable **Autostart**, set Battery saver to **No restrictions**, and lock VoidLauncher in Recents.
5. **In-App Version Check**: Scroll to the bottom of VoidLauncher **Settings** to confirm the installed version.

### Known HyperOS Platform Limits (No-Root)
- **Full-screen swipe gestures**: HyperOS blocks native swipe gestures for all third-party launchers (forced to 3-button navigation). Workaround: pair VoidLauncher with a gesture overlay app such as *Fluid Navigation Gestures* or *Edge Gestures*.
- **Third-party music lock-screen cards**: HyperOS SystemUI renders lock-screen media cards directly from active `MediaSession`s (and revoking `POST_NOTIFICATIONS` on Lark Player stops audio). Use VoidLauncher's built-in **Local Stealth** player to avoid lock-screen cards completely.

---

## Build & GitHub Actions

This repo includes `.github/workflows/build-apk.yml` so every push to `main` builds downloadable Debug & Release APKs on GitHub Actions (free tier, zero local Android Studio required).

- `VoidLauncher-debug-apk` uses `.debug` suffix so you can install it side-by-side without touching your main launcher or local notes.
- `VoidLauncher-release-apk` is the main launcher APK.

To build locally with Gradle:
```bash
./gradlew assembleRelease
```
Optional Firebase sync: place your own `google-services.json` at `app/google-services.json` (git-ignored by default) and publish `firestore.rules`.

---

## Changelog Highlights

- **v4.7.0 (`20`)**: Added **Shef** hybrid local phone agent (offline rules + fuzzy matching + optional Gemini Flash fallback + strict Gemini/Claude allowlist + Bluetooth earbuds volume limiter + floating `ShefSheet` UI), status-bar-only tap-to-open for mirrored notifications, custom note sections (**Add custom section**), 5-second hold-to-delete for any section header, and Shef section commands (`blok elave et` / `bloku sil`).
- **v4.5.1 (`16`)**: Auto-pause immediately when AirPods/Bluetooth/headphones disconnect (`ACTION_AUDIO_BECOMING_NOISY`) plus Android AudioFocus handling (pauses cleanly for calls/other media).
- **v4.5.0 (`15`)**: Added 6 new colorful/abstract/curated themes (12 total) + thin `1.dp` theme-matched borders around all app icons and Home group tiles.
- **v4.4.1 (`13`)**: Song durations shown in queue before tapping + collapsible inline lyrics panel below player.
- **v4.4.0 (`12`)**: Strict Music-Only filter (excludes audiobooks/listening books), Favorites, Hide/Remove from queue, offline lyrics, in-Settings version label.
- **v4.3.0 (`11`)**: Built-in card-free Local Stealth audio player (`StealthAudioService`).
- **v4.2.0 (`10`)**: System-wide `VolumeAccessibilityService`, Home Screen App Groups, A–Z drawer scrubber, initials search, Relaxed tactile design feel (`Soft Clay` & `Full Dark`).
- **v4.1.0 (`9`)**: Balanced vertical edge volume pill, unified full-screen App Drawer, 4 individual app icon styles.
- **v4.0.0 (`8`)**: Auto-keyboard popup fix, reactive theme palette system, custom in-launcher volume bar.
- **v3.x**: Live wallpaper Home, 3-page layout, Swipe-Right Notifications + IG/WhatsApp/Gmail lock-screen allowlist, title-free `MediaSession` controls, performance optimizations.
- **v2.0.0 (`2`)**: Void Notes v2 (Today/Tomorrow/To Do, formatting bar, Clock block, Draw Over Text, 30-day Trash, Rewards).
- **v1.0.0 (`1`)**: Initial launcher, custom icons, notes panel, Stealth Music Mode.
