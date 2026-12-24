package com.personal.voidlauncher.config

import com.personal.voidlauncher.R

/**
 * SINGLE CONFIG FILE for customizing your home screen:
 *
 * 1. Map any installed app package name to a minimal SVG/vector drawable in res/drawable/.
 *    To add a new icon:
 *      - In Android Studio: right-click res/drawable -> New -> Vector Asset -> Local SVG
 *      - Add one line below: "com.example.app" to R.drawable.ic_custom_example
 *
 * 2. Any app NOT listed here automatically uses its system icon with an optional
 *    clean monochrome tint (toggleable in Settings).
 */
object CustomIconConfig {

    val customIconMap: Map<String, Int> = mapOf(
        // Music & Audio
        "com.spotify.music" to R.drawable.ic_custom_spotify,

        // Messaging
        "com.whatsapp" to R.drawable.ic_custom_whatsapp,
        "org.telegram.messenger" to R.drawable.ic_custom_telegram,

        // Browsers
        "com.android.chrome" to R.drawable.ic_custom_browser,
        "org.mozilla.firefox" to R.drawable.ic_custom_browser,
        "com.brave.browser" to R.drawable.ic_custom_browser,

        // Camera (Redmi / HyperOS + Google Camera fallback)
        "com.android.camera" to R.drawable.ic_custom_camera,
        "com.google.android.GoogleCamera" to R.drawable.ic_custom_camera,

        // Dev & Notes
        "com.github.android" to R.drawable.ic_custom_github,
        "com.google.android.keep" to R.drawable.ic_custom_notes,
        "com.miui.notes" to R.drawable.ic_custom_notes,
    )

    /**
     * Default pinned apps shown on your clean home grid/dock.
     * You can also pin/unpin any app at runtime by long-pressing it in the App Drawer.
     */
    val defaultPinnedPackages: List<String> = listOf(
        "com.spotify.music",
        "com.whatsapp",
        "org.telegram.messenger",
        "com.android.chrome",
        "com.android.camera",
        "com.github.android",
    )

    /**
     * Packages whose media notifications are hidden/masked by Stealth Music Mode.
     * Add any other audio apps (e.g. YouTube Music, Apple Music, SoundCloud) here.
     */
    val stealthTargetPackages: Set<String> = setOf(
        "com.spotify.music",
        "com.google.android.apps.youtube.music",
        "com.apple.android.music",
        "com.soundcloud.android",
        "deezer.android.app",
    )

    /** Suggested quick tags shown in the Notes panel. */
    val defaultTags: List<String> = listOf("uni", "code", "ideas", "todo")
}
