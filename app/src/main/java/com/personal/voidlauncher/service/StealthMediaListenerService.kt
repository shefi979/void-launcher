package com.personal.voidlauncher.service

import android.app.Notification
import android.app.PendingIntent
import android.content.ComponentName
import android.content.Context
import android.provider.Settings
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import com.personal.voidlauncher.data.LauncherPreferences
import com.personal.voidlauncher.shef.ShefNotificationReplyStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class CapturedNotification(
    val key: String,
    val packageName: String,
    val appName: String,
    val title: String,
    val text: String,
    val timestamp: Long,
    val contentIntent: PendingIntent?,
    val isActiveInStatusBar: Boolean = true,
)

class StealthMediaListenerService : NotificationListenerService() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private lateinit var prefs: LauncherPreferences

    @Volatile
    private var priorityOnlyOnLockScreen: Boolean = false

    override fun onCreate() {
        super.onCreate()
        prefs = LauncherPreferences(this)
        _isConnected.value = true

        scope.launch {
            prefs.stealthMusicEnabled.collect { enabled ->
                priorityOnlyOnLockScreen = enabled
            }
        }
    }

    override fun onListenerConnected() {
        super.onListenerConnected()
        _isConnected.value = true
        refreshActiveNotifications()
    }

    override fun onListenerDisconnected() {
        super.onListenerDisconnected()
        _isConnected.value = false
    }

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        if (sbn == null || sbn.packageName == packageName) return
        ShefNotificationReplyStore.capture(sbn)
        if (!isNoiseNotification(sbn)) {
            toCaptured(sbn, active = true)?.let { upsertCaptured(it) }
        }

        // Everything stays inside the Swipe-Right panel.
        // Only cancel non-priority apps from the lock screen/shade when toggle is ON.
        if (priorityOnlyOnLockScreen && sbn.packageName !in LOCKSCREEN_ALLOWED_PACKAGES) {
            val n = sbn.notification
            val isMedia = n?.category == Notification.CATEGORY_TRANSPORT ||
                n?.extras?.containsKey(Notification.EXTRA_MEDIA_SESSION) == true
            if (!sbn.isOngoing || isMedia) {
                runCatching { cancelNotification(sbn.key) }
            }
        }
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification?) {
        if (sbn == null) return
        // Keep suppressed non-priority notifications visible in the Swipe-Right panel,
        // but mark them inactive so tapping them won't open the app after leaving the status bar.
        if (priorityOnlyOnLockScreen && sbn.packageName !in LOCKSCREEN_ALLOWED_PACKAGES) {
            markInactiveByKey(sbn.key)
        } else {
            removeByKey(sbn.key)
        }
    }

    private fun refreshActiveNotifications() {
        runCatching {
            val liveKeys = mutableSetOf<String>()
            val active = activeNotifications?.mapNotNull { sbn ->
                if (sbn.packageName == packageName) null
                else {
                    ShefNotificationReplyStore.capture(sbn)
                    if (isNoiseNotification(sbn)) null
                    else {
                        liveKeys.add(sbn.key)
                        toCaptured(sbn, active = true)
                    }
                }
            }.orEmpty()

            val existing = _notifications.value.map { item ->
                if (item.key in liveKeys) item
                else item.copy(isActiveInStatusBar = false)
            }
            val merged = (active + existing)
                .distinctBy { it.key }
                .sortedByDescending { it.timestamp }
                .take(100)
            _notifications.value = merged
        }
    }

    private fun isNoiseNotification(sbn: StatusBarNotification): Boolean {
        val n = sbn.notification ?: return true
        if ((n.flags and Notification.FLAG_GROUP_SUMMARY) != 0) return true
        val title = n.extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
        val text = n.extras.getCharSequence(Notification.EXTRA_TEXT)?.toString().orEmpty()
        return title.isBlank() && text.isBlank()
    }

    private fun toCaptured(sbn: StatusBarNotification, active: Boolean): CapturedNotification? {
        val n = sbn.notification ?: return null
        val extras = n.extras
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()?.trim().orEmpty()
        val bigText = extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString()?.trim().orEmpty()
        val shortText = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString()?.trim().orEmpty()
        val body = bigText.ifBlank { shortText }
        if (title.isBlank() && body.isBlank()) return null

        val appName = when (sbn.packageName) {
            "com.instagram.android" -> "Instagram"
            "com.whatsapp", "com.whatsapp.w4b" -> "WhatsApp"
            "com.google.android.gm" -> "Gmail"
            else -> runCatching {
                val ai = packageManager.getApplicationInfo(sbn.packageName, 0)
                packageManager.getApplicationLabel(ai).toString()
            }.getOrDefault(sbn.packageName.substringAfterLast("."))
        }

        return CapturedNotification(
            key = sbn.key,
            packageName = sbn.packageName,
            appName = appName,
            title = title.ifBlank { appName },
            text = body,
            timestamp = sbn.postTime,
            contentIntent = n.contentIntent,
            isActiveInStatusBar = active,
        )
    }

    override fun onDestroy() {
        _isConnected.value = false
        scope.cancel()
        super.onDestroy()
    }

    companion object {
        // Allowed on Lock Screen when priority toggle is ON
        val LOCKSCREEN_ALLOWED_PACKAGES = setOf(
            "com.instagram.android",
            "com.whatsapp",
            "com.whatsapp.w4b",
            "com.google.android.gm",
        )

        private val _isConnected = MutableStateFlow(false)
        val isConnected: StateFlow<Boolean> = _isConnected.asStateFlow()

        private val _notifications = MutableStateFlow<List<CapturedNotification>>(emptyList())
        val notifications: StateFlow<List<CapturedNotification>> = _notifications.asStateFlow()

        private fun upsertCaptured(item: CapturedNotification) {
            val next = (listOf(item) + _notifications.value.filterNot { it.key == item.key })
                .sortedByDescending { it.timestamp }
                .take(100)
            _notifications.value = next
        }

        private fun markInactiveByKey(key: String) {
            _notifications.value = _notifications.value.map { item ->
                if (item.key == key) item.copy(isActiveInStatusBar = false) else item
            }
        }

        fun removeByKey(key: String) {
            _notifications.value = _notifications.value.filterNot { it.key == key }
        }

        fun clearAll() {
            _notifications.value = emptyList()
        }

        fun isNotificationAccessGranted(context: Context): Boolean {
            val flat = Settings.Secure.getString(
                context.contentResolver,
                "enabled_notification_listeners"
            ) ?: return false
            val target = ComponentName(context, StealthMediaListenerService::class.java).flattenToString()
            return flat.split(":").any { it.equals(target, ignoreCase = true) }
        }
    }
}
