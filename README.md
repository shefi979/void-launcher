# VoidLauncher

I built **VoidLauncher** for my own phone because I wanted a calmer home screen without clutter, lock-screen media cards, or bloated menus. It combines a 3-page Android launcher (Notes, Home, Notifications) with a local audio player that supports synced lyrics and **Shef**, a lightweight hybrid assistant for quick phone actions. Built with **Kotlin**, **Jetpack Compose**, and **Material 3** — **Gemini ilə hazırlanıb**.

**Version:** `v5.0.1` (`versionCode = 26`) · **Package:** `com.personal.voidlauncher` · **SDK:** `minSdk 26` / `targetSdk 35` / `compileSdk 35`

## Screenshots

<!-- Add 2-3 phone screenshots into docs/screenshots/ and uncomment or keep the filenames below -->
<p align="center">
  <img src="docs/screenshots/home.png" width="240" alt="Home screen" />
  <img src="docs/screenshots/notes.png" width="240" alt="Void Notes" />
  <img src="docs/screenshots/audio.png" width="240" alt="Audio player and synced lyrics" />
</p>

## What It Does

- **Home (Center):** Wallpaper-backed home screen with pinned apps, 2×2 app folders, 12 themes, and a full-screen App Drawer with A–Z edge scrubber and initials search.
- **Void Notes (Swipe Left):** Daily sheets (`Today` / `Tomorrow` / `To Do` + custom sections), long-press drag-to-reorder, formatting bar, drawing overlay, alarm/timer/stopwatch blocks, 30-day Trash, and offline-first storage (optional Firebase Firestore sync).
- **Notifications & Audio (Swipe Right):** Notification mirror (optional — everything else works without Notification Access) plus a local audio player that skips lock-screen media cards and auto-fetches synced LRC lyrics via LRCLIB with tap-to-seek.
- **Shef (Floating Pill):** Offline-first Azerbaijani/English commands (local music playback & favorites, device status, calculator, apps, flashlight, relative/exact volume, timers, built-in stopwatch, notes overview/edit, WhatsApp/Telegram Contact Pool drafts) with optional **Gemini API** (`gemini-3.5-flash-lite`) fallback for natural-language planning.

## Privacy

- **Gemini API (Shef):** If you add your own Gemini API key in Shef settings, natural-language commands are sent to the Google Gemini API. **In some commands that use Accessibility context or background Q&A, visible text from the current screen can also be sent to Gemini.** Without an API key, only offline commands run locally on the device.
- **LRCLIB:** When a local audio track has no saved lyrics, the player sends its title/artist/duration to `lrclib.net` to look up synced lyrics, then saves them offline.
- **No SMS / No Calls:** Shef does not request SMS or phone call permissions. Messages only go through WhatsApp/Telegram deep links or official notification `RemoteInput` replies.

## Build & Signing

Every push to `main` builds Debug and Release APKs via `.github/workflows/build-apk.yml`.

> **Important (APK signing):** By default, `release` falls back to the ephemeral debug keystore if no signing secrets are set. On GitHub Actions that key can change across runners, which prevents a new Release APK from installing directly over an older one.

To keep a permanent signing key on GitHub Actions, generate a keystore once locally and add these repository secrets:
- `KEYSTORE_BASE64` — base64-encoded `.jks`/`.keystore` file
- `KEYSTORE_PASSWORD`
- `KEY_ALIAS`
- `KEY_PASSWORD`

Run unit tests locally with:
```bash
gradle testDebugUnitTest
```

Optional Firebase sync: place your own `google-services.json` at `app/google-services.json` (git-ignored) and publish `firestore.rules`.

## License

Licensed under the [MIT License](LICENSE).
