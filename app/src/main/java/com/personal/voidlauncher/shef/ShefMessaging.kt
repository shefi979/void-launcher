package com.personal.voidlauncher.shef

import android.app.Notification
import android.app.RemoteInput
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.service.notification.StatusBarNotification
import java.util.concurrent.ConcurrentHashMap

enum class MessageApp(val label: String, val packages: List<String>) {
    WHATSAPP("WhatsApp", listOf("com.whatsapp", "com.whatsapp.w4b")),
    TELEGRAM("Telegram", listOf("org.telegram.messenger", "org.telegram.messenger.web")),
}

enum class MessageTone(val shortLabel: String) {
    POLITE("Mədəni"),
    CASUAL("Səmimi"),
    RAW("Raw"),
}

data class ReplyTarget(
    val packageName: String,
    val senderName: String,
    val action: Notification.Action,
    val remoteInputKey: String,
    val postedAtMs: Long,
)

data class SmartMessageDraft(
    val id: Long = System.nanoTime(),
    val recipientName: String,
    val app: MessageApp,
    val variants: Map<MessageTone, String>,
    val replyTarget: ReplyTarget? = null,
    val selectedTone: MessageTone = MessageTone.POLITE,
) {
    val canReplyDirectly: Boolean get() = replyTarget != null
    fun currentText(): String = variants[selectedTone] ?: variants[MessageTone.RAW].orEmpty()
}

/**
 * Rəsmi Android NotificationListenerService + RemoteInput saxlayıcısı.
 * Zero AccessibilityService, zero auto-click, zero bank-app error risk.
 */
object ShefNotificationReplyStore {
    private val supportedPackages: Set<String> =
        MessageApp.entries.flatMap { it.packages }.toSet()

    private val targets = ConcurrentHashMap<String, ReplyTarget>()

    fun capture(sbn: StatusBarNotification) {
        val pkg = sbn.packageName ?: return
        if (pkg !in supportedPackages) return

        val extras = sbn.notification?.extras ?: return
        val sender = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()?.trim().orEmpty()
        if (sender.isEmpty()) return

        val replyAction = sbn.notification.actions
            ?.firstOrNull { action ->
                action.remoteInputs?.any { it.allowFreeFormInput } == true
            } ?: return

        val remoteInputKey = replyAction.remoteInputs
            ?.firstOrNull { it.allowFreeFormInput }
            ?.resultKey ?: return

        targets["$pkg|${ShefNormalizer.normalize(sender)}"] = ReplyTarget(
            packageName = pkg,
            senderName = sender,
            action = replyAction,
            remoteInputKey = remoteInputKey,
            postedAtMs = sbn.postTime,
        )
    }

    fun findBestMatch(app: MessageApp, queryName: String): ReplyTarget? {
        val q = ShefNormalizer.normalize(queryName)
        if (q.isEmpty()) return null
        return targets.values
            .asSequence()
            .filter { it.packageName in app.packages }
            .filter {
                val s = ShefNormalizer.normalize(it.senderName)
                s == q || s.contains(q) || q.contains(s)
            }
            .maxByOrNull { it.postedAtMs }
    }
}

object ShefSmartMessageSender {

    fun sendDirectViaReply(context: Context, draft: SmartMessageDraft): ShefResult {
        val target = draft.replyTarget
            ?: return openPrefilled(
                context = context,
                draft = draft,
                customNote = "Aktiv bildiriş yoxdur — ${draft.app.label} mesajla açıldı."
            )

        return try {
            val fillIn = Intent()
            val bundle = Bundle().apply {
                putCharSequence(target.remoteInputKey, draft.currentText())
            }
            val remoteInputs = target.action.remoteInputs ?: emptyArray()
            RemoteInput.addResultsToIntent(remoteInputs, fillIn, bundle)
            target.action.actionIntent.send(context, 0, fillIn)
            ShefResult(true, "${draft.recipientName} üçün ${draft.app.label} mesajı birbaşa göndərildi.")
        } catch (e: Exception) {
            ShefResult(false, "Bildiriş cavabı göndərilmədi: ${e.message ?: "naməlum xəta"}")
        }
    }

    fun openPrefilled(
        context: Context,
        draft: SmartMessageDraft,
        customNote: String? = null,
    ): ShefResult {
        val pm = context.packageManager
        val installedPkg = draft.app.packages.firstOrNull { pkg ->
            pm.getLaunchIntentForPackage(pkg) != null
        } ?: return ShefResult(false, "${draft.app.label} telefonda quraşdırılmayıb.")

        return try {
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_TEXT, draft.currentText())
                setPackage(installedPkg)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            ShefResult(true, customNote ?: "${draft.app.label} mesajla açıldı.")
        } catch (e: Exception) {
            ShefResult(false, "${draft.app.label} açıla bilmədi: ${e.message ?: "xəta"}")
        }
    }
}
