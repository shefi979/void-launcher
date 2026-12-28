package com.personal.voidlauncher.shef

import android.app.Notification
import android.app.RemoteInput
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.service.notification.StatusBarNotification
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID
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

/**
 * Shef-in icazə verilən Kontakt və Qrup Havuzu.
 * Mesajlar YALNIZ bu siyahıda qeydiyyatda olan insanlara və qruplara göndərilir.
 *
 * WhatsApp: target = nömrə (məs: 994501234567) -> birbaşa söhbət açır.
 * Telegram: target = @username -> birbaşa söhbət açır.
 * Qruplar üçün: target boş qala bilər (aktiv bildirişdən RemoteInput cavabı üçün).
 */
data class ShefContact(
    val id: String = UUID.randomUUID().toString(),
    val name: String,
    val aliases: String = "",
    val app: MessageApp = MessageApp.WHATSAPP,
    val target: String = "",
    val isGroup: Boolean = false,
    val defaultTone: MessageTone = MessageTone.POLITE,
)

object ShefContactCodec {
    fun encode(contacts: List<ShefContact>): String {
        val arr = JSONArray()
        contacts.forEach { c ->
            arr.put(
                JSONObject()
                    .put("id", c.id)
                    .put("name", c.name)
                    .put("aliases", c.aliases)
                    .put("app", c.app.name)
                    .put("target", c.target)
                    .put("isGroup", c.isGroup)
                    .put("defaultTone", c.defaultTone.name)
            )
        }
        return arr.toString()
    }

    fun decode(raw: String?): List<ShefContact> {
        if (raw.isNullOrBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    val name = obj.optString("name").trim()
                    if (name.isEmpty()) continue
                    val app = runCatching { MessageApp.valueOf(obj.optString("app")) }
                        .getOrDefault(MessageApp.WHATSAPP)
                    val tone = runCatching { MessageTone.valueOf(obj.optString("defaultTone")) }
                        .getOrDefault(MessageTone.POLITE)
                    add(
                        ShefContact(
                            id = obj.optString("id").ifBlank { UUID.randomUUID().toString() },
                            name = name,
                            aliases = obj.optString("aliases"),
                            app = app,
                            target = obj.optString("target").trim(),
                            isGroup = obj.optBoolean("isGroup", false),
                            defaultTone = tone,
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    fun findInPool(query: String, pool: List<ShefContact>): ShefContact? {
        if (pool.isEmpty()) return null
        val q = ShefNormalizer.normalize(query)
        if (q.isEmpty()) return null

        pool.firstOrNull { c ->
            val names = buildList {
                add(ShefNormalizer.normalize(c.name))
                c.aliases.split(",").forEach { add(ShefNormalizer.normalize(it)) }
            }.filter { it.isNotEmpty() }
            names.any { it == q }
        }?.let { return it }

        return pool
            .mapNotNull { c ->
                val candidates = buildList {
                    add(c.name)
                    c.aliases.split(",").forEach { if (it.isNotBlank()) add(it.trim()) }
                }
                val bestScore = candidates.maxOfOrNull { ShefFuzzyMatcher.similarity(q, it) } ?: 0.0
                if (bestScore >= 0.55) c to bestScore else null
            }
            .maxByOrNull { it.second }
            ?.first
    }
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
    val target: String = "",
    val isGroup: Boolean = false,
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
                customNote = "Aktiv bildiriş yoxdur — ${draft.app.label} söhbəti açıldı."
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

    /**
     * Birbaşa həmin kontaktın söhbətini mesaj yazılmış halda açır (share picker olmadan).
     */
    fun openPrefilled(
        context: Context,
        draft: SmartMessageDraft,
        customNote: String? = null,
    ): ShefResult {
        val pm = context.packageManager
        val installedPkg = draft.app.packages.firstOrNull { pkg ->
            pm.getLaunchIntentForPackage(pkg) != null
        } ?: return ShefResult(false, "${draft.app.label} telefonda quraşdırılmayıb.")

        val text = draft.currentText()

        return try {
            val intent = when (draft.app) {
                MessageApp.WHATSAPP -> {
                    val digits = draft.target.filter { it.isDigit() }
                    if (digits.isNotEmpty()) {
                        val waUri = Uri.Builder()
                            .scheme("whatsapp")
                            .authority("send")
                            .appendQueryParameter("phone", digits)
                            .appendQueryParameter("text", text)
                            .build()
                        Intent(Intent.ACTION_VIEW, waUri).setPackage(installedPkg)
                    } else {
                        Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_TEXT, text)
                            setPackage(installedPkg)
                        }
                    }
                }
                MessageApp.TELEGRAM -> {
                    val username = draft.target.trim().removePrefix("@").trim()
                    if (username.isNotEmpty() && !username.contains(" ") && !username.contains("/")) {
                        val tgUri = Uri.Builder()
                            .scheme("tg")
                            .authority("resolve")
                            .appendQueryParameter("domain", username)
                            .appendQueryParameter("text", text)
                            .build()
                        Intent(Intent.ACTION_VIEW, tgUri).setPackage(installedPkg)
                    } else {
                        Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_TEXT, text)
                            setPackage(installedPkg)
                        }
                    }
                }
            }.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

            context.startActivity(intent)
            ShefResult(true, customNote ?: "${draft.recipientName} ilə ${draft.app.label} söhbəti açıldı.")
        } catch (e: Exception) {
            ShefResult(false, "${draft.app.label} açıla bilmədi: ${e.message ?: "xəta"}")
        }
    }
}
