package com.personal.voidlauncher.shef

/**
 * Yalnız bu AI tətbiqlərinə prompt ötürülməsinə icazə verilir.
 * Başqa heç bir tətbiqə (WhatsApp, Instagram, bank və s.) toxunulmur.
 */
object ShefAllowlist {
    val ALLOWED_AI_PACKAGES: Set<String> = setOf(
        "com.google.android.apps.bard", // Gemini
        "com.anthropic.claude",         // Claude
    )

    fun isAiAppAllowed(packageName: String): Boolean =
        packageName in ALLOWED_AI_PACKAGES
}

sealed interface ShefAction {
    data class LaunchApp(val query: String) : ShefAction
    data class UninstallApp(val query: String, val confirmRequired: Boolean = true) : ShefAction
    data class OpenSettings(val target: SettingsTarget) : ShefAction
    data class SetVolumePercent(val percent: Int) : ShefAction
    data class SetFlashlight(val enabled: Boolean) : ShefAction
    data class SetTimer(val seconds: Int, val label: String = "Shef") : ShefAction
    data class SetAlarm(val hour: Int, val minute: Int, val label: String = "Shef Alarm") : ShefAction
    data object OpenStopwatch : ShefAction

    // Ağıllı Mesaj (yalnız WhatsApp / Telegram — SMS yoxdur, AccessibilityService yoxdur)
    data class DraftMessage(
        val recipientName: String,
        val app: MessageApp,
        val rawText: String,
        val defaultTone: MessageTone = MessageTone.POLITE,
    ) : ShefAction

    // VoidLauncher Notes tam nəzarət
    data class NoteAdd(val text: String, val sectionTitle: String = "Today") : ShefAction
    data class NoteCheck(val query: String, val checked: Boolean = true) : ShefAction
    data class NoteDelete(val query: String, val confirmRequired: Boolean = true) : ShefAction
    data class NoteAddSection(val sectionTitle: String) : ShefAction
    data class NoteDeleteSection(val sectionTitle: String, val confirmRequired: Boolean = true) : ShefAction

    // Yalnız AI-lər üçün (tətbiqi açmadan API ilə)
    data class AskAiBackground(val prompt: String, val includeScreenText: Boolean = false) : ShefAction

    // Yalnız allowlist-dəki AI tətbiqini açıb prompt yazmaq
    data class SendPromptToAiApp(val targetPackage: String, val prompt: String) : ShefAction

    data class ReadScreenSummary(val question: String) : ShefAction
    data class Reply(val message: String) : ShefAction
}

enum class SettingsTarget {
    WIFI, BLUETOOTH, DISPLAY, SOUND, BATTERY, ACCESSIBILITY, APP_INFO
}

data class ShefResult(
    val ok: Boolean,
    val message: String,
    val needsConfirmation: Boolean = false,
    val pendingAction: ShefAction? = null,
    val messageDraft: SmartMessageDraft? = null,
)

data class ShefChatMessage(
    val id: Long = System.nanoTime(),
    val isUser: Boolean,
    val text: String,
    val isError: Boolean = false,
    val messageDraft: SmartMessageDraft? = null,
)
