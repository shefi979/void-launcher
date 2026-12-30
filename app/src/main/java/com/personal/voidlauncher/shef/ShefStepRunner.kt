package com.personal.voidlauncher.shef

import android.accessibilityservice.AccessibilityService
import android.os.Bundle
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo

/**
 * VolumeAccessibilityService-in içindən çağırılır.
 * - Son ön plandakı tətbiqi izləyir ("bu tətbiqi sil" üçün)
 * - Yalnız allowlist-dəki AI tətbiqlərinə (Gemini / Claude) prompt yazıb göndərir
 * - Ekran mətnini yalnız lazım olanda (on-demand) oxuyur — batareya sərfiyyatı yoxdur.
 */
object ShefStepRunner {
    @Volatile
    var lastForegroundPackage: String? = null
        private set

    @Volatile
    var lastScreenText: String = ""
        private set

    @Volatile
    private var serviceRef: AccessibilityService? = null

    private sealed interface Step {
        data class WaitForPackage(val pkg: String, val deadlineMs: Long) : Step
        data class PasteAndSend(val pkg: String, val prompt: String, val deadlineMs: Long) : Step
    }

    private val queue = ArrayDeque<Step>()

    fun attach(service: AccessibilityService) {
        serviceRef = service
    }

    fun detach() {
        serviceRef = null
        stop()
    }

    /** On-demand screen read (only called when user asks a screen-aware question). */
    fun readCurrentScreenText(maxChars: Int = 3500): String {
        val svc = serviceRef ?: return lastScreenText
        val text = runCatching { extractScreenText(svc, maxChars) }.getOrDefault("")
        if (text.isNotBlank()) lastScreenText = text
        return text
    }

    fun queuePromptToAiApp(targetPackage: String, prompt: String, timeoutMs: Long = 10_000L): Boolean {
        if (!ShefAllowlist.isAiAppAllowed(targetPackage)) return false
        val deadline = System.currentTimeMillis() + timeoutMs
        synchronized(queue) {
            queue.clear()
            queue.addLast(Step.WaitForPackage(targetPackage, deadline))
            queue.addLast(Step.PasteAndSend(targetPackage, prompt, deadline))
        }
        return true
    }

    fun isRunningStep(): Boolean = synchronized(queue) { queue.isNotEmpty() }

    /** Təcili dayandırma (STOP düyməsi) */
    fun stop() {
        synchronized(queue) { queue.clear() }
    }

    fun onEvent(service: AccessibilityService, event: AccessibilityEvent?) {
        serviceRef = service
        val pkg = event?.packageName?.toString()
        if (!pkg.isNullOrBlank() && pkg != service.packageName) {
            lastForegroundPackage = pkg
        }

        val step = synchronized(queue) { queue.firstOrNull() } ?: return
        val now = System.currentTimeMillis()

        when (step) {
            is Step.WaitForPackage -> {
                if (now > step.deadlineMs) {
                    stop()
                    return
                }
                if (pkg == step.pkg) {
                    synchronized(queue) { queue.removeFirstOrNull() }
                }
            }

            is Step.PasteAndSend -> {
                if (now > step.deadlineMs || !ShefAllowlist.isAiAppAllowed(step.pkg)) {
                    stop()
                    return
                }
                val root = service.rootInActiveWindow ?: return
                if (root.packageName?.toString() != step.pkg) return

                val inputNode = findEditableNode(root) ?: return
                val args = Bundle().apply {
                    putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, step.prompt)
                }
                if (!inputNode.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)) return

                findSendButton(root)?.performAction(AccessibilityNodeInfo.ACTION_CLICK)
                synchronized(queue) { queue.removeFirstOrNull() }
            }
        }
    }

    fun extractScreenText(service: AccessibilityService, maxChars: Int = 3500): String {
        val root = service.rootInActiveWindow ?: return ""
        val sb = StringBuilder()
        fun walk(node: AccessibilityNodeInfo?) {
            if (node == null || sb.length >= maxChars) return
            node.text?.toString()?.takeIf { it.isNotBlank() }?.let { sb.append(it).append('\n') }
            for (i in 0 until node.childCount) walk(node.getChild(i))
        }
        walk(root)
        return sb.toString().trim()
    }

    private fun findEditableNode(root: AccessibilityNodeInfo): AccessibilityNodeInfo? {
        if (root.isEditable && root.className?.contains("EditText") == true) return root
        for (i in 0 until root.childCount) {
            val child = root.getChild(i) ?: continue
            findEditableNode(child)?.let { return it }
        }
        return null
    }

    private fun findSendButton(root: AccessibilityNodeInfo): AccessibilityNodeInfo? {
        val keywords = listOf("send", "submit", "göndər", "gonder")
        val desc = root.contentDescription?.toString()?.lowercase()
        val text = root.text?.toString()?.lowercase()
        if (root.isClickable && keywords.any { desc?.contains(it) == true || text?.contains(it) == true }) {
            return root
        }
        for (i in 0 until root.childCount) {
            val child = root.getChild(i) ?: continue
            findSendButton(child)?.let { return it }
        }
        return null
    }
}
