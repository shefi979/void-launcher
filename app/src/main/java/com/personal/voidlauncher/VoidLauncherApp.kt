package com.personal.voidlauncher

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.os.Build
import android.util.Log
import com.google.firebase.FirebaseApp
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.firestoreSettings
import com.google.firebase.firestore.persistentCacheSettings

class VoidLauncherApp : Application() {

    var isFirebaseReady: Boolean = false
        private set

    override fun onCreate() {
        super.onCreate()
        createNotificationChannels()
        initFirebaseSafely()
    }

    private fun initFirebaseSafely() {
        isFirebaseReady = try {
            val app = FirebaseApp.initializeApp(this) ?: FirebaseApp.getApps(this).firstOrNull()
            if (app != null && !app.options.projectId.orEmpty().startsWith("replace-")) {
                val firestore = FirebaseFirestore.getInstance(app)
                // Enable offline-first disk cache (free Spark tier friendly)
                firestore.firestoreSettings = firestoreSettings {
                    setLocalCacheSettings(
                        persistentCacheSettings {
                            setSizeBytes(50L * 1024 * 1024) // 50 MB offline cache
                        }
                    )
                }
                true
            } else {
                Log.i(TAG, "Firebase not configured yet; using local offline JSON store.")
                false
            }
        } catch (e: Exception) {
            Log.w(TAG, "Firebase unavailable; falling back to local offline store.", e)
            false
        }
    }

    private fun createNotificationChannels() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                STEALTH_CHANNEL_ID,
                "Stealth Audio Indicator",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Optional minimal indicator shown when Stealth Music Mode hides track metadata."
                setShowBadge(false)
            }
            getSystemService(NotificationManager::class.java)?.createNotificationChannel(channel)
        }
    }

    companion object {
        private const val TAG = "VoidLauncherApp"
        const val STEALTH_CHANNEL_ID = "stealth_audio_channel"
    }
}
