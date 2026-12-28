package com.personal.voidlauncher.shef

import kotlin.math.min

object ShefNormalizer {
    private val customAliases = mapOf(
        "qm" to "?",
        "tg" to "telegram",
        "insta" to "instagram",
        "ig" to "instagram",
        "yt" to "youtube",
        "wp" to "whatsapp",
        "wa" to "whatsapp",
        "gm" to "gemini",
        "cld" to "claude",
    )

    fun normalize(raw: String): String {
        val lower = raw.trim().lowercase()
            .replace('ə', 'e')
            .replace('ı', 'i')
            .replace('ö', 'o')
            .replace('ü', 'u')
            .replace('ğ', 'g')
            .replace('ş', 's')
            .replace('ç', 'c')
            .replace(Regex("""[^\p{L}\p{N}\s?!%:]"""), " ")
            .replace(Regex("""\s+"""), " ")
            .trim()

        return lower.split(" ")
            .filter { it.isNotBlank() }
            .joinToString(" ") { token -> customAliases[token] ?: token }
    }
}

object ShefFuzzyMatcher {
    fun levenshtein(a: String, b: String): Int {
        if (a == b) return 0
        if (a.isEmpty()) return b.length
        if (b.isEmpty()) return a.length

        val prev = IntArray(b.length + 1) { it }
        val curr = IntArray(b.length + 1)
        for (i in 1..a.length) {
            curr[0] = i
            for (j in 1..b.length) {
                val cost = if (a[i - 1] == b[j - 1]) 0 else 1
                curr[j] = min(min(curr[j - 1] + 1, prev[j] + 1), prev[j - 1] + cost)
            }
            curr.copyInto(prev)
        }
        return prev[b.length]
    }

    /** 0.0 (heç uyğun deyil) .. 1.0 (eyni) */
    fun similarity(rawA: String, rawB: String): Double {
        val a = ShefNormalizer.normalize(rawA)
        val b = ShefNormalizer.normalize(rawB)
        if (a.isEmpty() || b.isEmpty()) return 0.0
        if (a == b) return 1.0
        if (b.contains(a) || a.contains(b)) return 0.9
        val maxLen = maxOf(a.length, b.length)
        return 1.0 - levenshtein(a, b).toDouble() / maxLen.toDouble()
    }

    fun <T> bestMatch(
        query: String,
        items: List<T>,
        threshold: Double = 0.55,
        label: (T) -> String,
    ): T? {
        return items
            .map { it to similarity(query, label(it)) }
            .filter { it.second >= threshold }
            .maxByOrNull { it.second }
            ?.first
    }
}

/**
 * İnternetsiz (0 ms) işləyən əsas qaydalar mühərriki.
 * Mürəkkəb cümlələr üçün boş siyahı qaytarır ki, AI Brain işə düşsün.
 */
object ShefOfflineParser {
    fun parse(rawInput: String): List<ShefAction> {
        val text = ShefNormalizer.normalize(rawInput)
        if (text.isBlank()) return emptyList()

        // Birbaşa "settings apps" qısayolu (Settings-i əvvəl açmadan)
        if (text in setOf("settings apps", "app settings", "apps settings", "tetbiqler", "settings app", "apps")) {
            return listOf(ShefAction.OpenSettings(SettingsTarget.APP_INFO))
        }

        // Fənər
        if (text.contains("fener") || text.contains("flashlight")) {
            val off = text.contains("sondur") || text.contains("bagla") || text.contains("off")
            return listOf(ShefAction.SetFlashlight(!off))
        }

        // Stopwatch / saniyəölçən
        if (
            text.contains("stopwatch") ||
            text.contains("saniyeolcen") ||
            text.contains("saniye olcen") ||
            text.contains("xronometr")
        ) {
            return listOf(ShefAction.OpenStopwatch)
        }

        // Alarm: "07:30 alarm qur", "alarm 8:15", "saat 7 alarm"
        if (text.contains("alarm") || text.contains("zengli") || text.contains("budilnik")) {
            Regex("""(\d{1,2})\s*[:.]\s*(\d{2})""").find(text)?.let { m ->
                val h = m.groupValues[1].toInt().coerceIn(0, 23)
                val min = m.groupValues[2].toInt().coerceIn(0, 59)
                return listOf(ShefAction.SetAlarm(h, min))
            }
            Regex("""(?:saat|alarm|budilnik)\D{0,6}(\d{1,2})(?:\D+(\d{1,2}))?""").find(text)?.let { m ->
                val h = m.groupValues[1].toInt().coerceIn(0, 23)
                val min = m.groupValues[2].toIntOrNull()?.coerceIn(0, 59) ?: 0
                return listOf(ShefAction.SetAlarm(h, min))
            }
            Regex("""(\d{1,2})\s*(?:a|e|da|de)?\s*(?:alarm|budilnik)""").find(text)?.let { m ->
                val h = m.groupValues[1].toInt().coerceIn(0, 23)
                return listOf(ShefAction.SetAlarm(h, 0))
            }
        }

        // Taymer: "5 deqiqelik taymer qur", "taymer 25 deq", "timer 10 min", "30 saniye taymer"
        if (text.contains("taymer") || text.contains("timer")) {
            val secondsMatch = Regex("""(\d{1,4})\s*(?:san|saniye|saniyelik|sec|second)""").find(text)
            if (secondsMatch != null) {
                val secs = secondsMatch.groupValues[1].toInt().coerceIn(1, 36000)
                return listOf(ShefAction.SetTimer(secs))
            }
            val hoursMatch = Regex("""(\d{1,2})\s*(?:saat|saatliq|hour|hr)""").find(text)
            if (hoursMatch != null) {
                val secs = hoursMatch.groupValues[1].toInt().coerceIn(1, 24) * 3600
                return listOf(ShefAction.SetTimer(secs))
            }
            Regex("""(\d{1,3})""").find(text)?.let { m ->
                val mins = m.groupValues[1].toInt().coerceIn(1, 240)
                return listOf(ShefAction.SetTimer(mins * 60))
            }
        }

        // Səs faizi: "ses 40", "volume 35%"
        Regex("""(?:ses|volume|vol)\D{0,6}(\d{1,3})""").find(text)?.let { m ->
            val pct = m.groupValues[1].toInt().coerceIn(0, 100)
            return listOf(ShefAction.SetVolumePercent(pct))
        }

        // Ağıllı Mesaj (yalnız WhatsApp / Telegram — SMS yoxdur)
        parseSmartMessage(rawInput, text)?.let { return listOf(it) }

        // Qeyd əlavə et: "not ..." / "qeyd et ..." / "tomorrow ..."
        Regex("""^(?:not|qeyd|task)\s*(?:et|elave et)?\s+(.+)$""").find(text)?.let { m ->
            return listOf(ShefAction.NoteAdd(m.groupValues[1].trim(), sectionTitle = "Today"))
        }
        Regex("""^(?:sabah|tomorrow)\s*(?:ucun)?\s+(.+)$""").find(text)?.let { m ->
            return listOf(ShefAction.NoteAdd(m.groupValues[1].trim(), sectionTitle = "Tomorrow"))
        }

        // Checkbox işarələ: "<ad> eledim" / "<ad> bitdi" / "<ad> qus qoy"
        Regex("""^(.+?)\s+(?:eledim|etdim|bitdi|bitirdim|qus qoy|check)$""").find(text)?.let { m ->
            return listOf(ShefAction.NoteCheck(m.groupValues[1].trim(), true))
        }

        // Blok (section) əlavə et
        Regex("""^(?:blok|section)\s+(?:elave et|add|yarat)\s+(.+)$""").find(text)?.let { m ->
            return listOf(ShefAction.NoteAddSection(m.groupValues[1].trim()))
        }

        // Blok (section) sil
        Regex("""^(?:blok|bloku|section)\s+sil\s+(.+)$""").find(text)?.let { m ->
            return listOf(ShefAction.NoteDeleteSection(m.groupValues[1].trim()))
        }
        Regex("""^(.+?)\s+(?:bloku|blokunu|section)\s+sil$""").find(text)?.let { m ->
            return listOf(ShefAction.NoteDeleteSection(m.groupValues[1].trim()))
        }

        // Not sil
        Regex("""(?:notu|notunu|qeydi)\s+sil\s+(.+)$""").find(text)?.let { m ->
            return listOf(ShefAction.NoteDelete(m.groupValues[1].trim()))
        }
        Regex("""^(.+?)\s+(?:notu|notunu|qeydi)\s+sil$""").find(text)?.let { m ->
            return listOf(ShefAction.NoteDelete(m.groupValues[1].trim()))
        }

        // Tətbiq sil
        if (text == "bu tetbiqi sil" || text == "bunu sil" || text == "delete this app") {
            return listOf(ShefAction.UninstallApp("__FOREGROUND__"))
        }
        Regex("""^(?:uninstall|sil)\s+(.+)$""").find(text)?.let { m ->
            return listOf(ShefAction.UninstallApp(m.groupValues[1].trim()))
        }
        Regex("""^(.+?)\s+(?:sil|sill|silin)$""").find(text)?.let { m ->
            return listOf(ShefAction.UninstallApp(m.groupValues[1].trim()))
        }

        // Tətbiq aç
        Regex("""^(?:open|ac)\s+(.+)$""").find(text)?.let { m ->
            return listOf(ShefAction.LaunchApp(m.groupValues[1].trim()))
        }
        Regex("""^(.+?)\s+ac$""").find(text)?.let { m ->
            return listOf(ShefAction.LaunchApp(m.groupValues[1].trim()))
        }

        // Parametrlər
        when {
            text.contains("wifi") || text.contains("wi fi") ->
                return listOf(ShefAction.OpenSettings(SettingsTarget.WIFI))
            text.contains("bluetooth") || text.contains("blutuz") ->
                return listOf(ShefAction.OpenSettings(SettingsTarget.BLUETOOTH))
            text.contains("batareya") || text.contains("battery") ->
                return listOf(ShefAction.OpenSettings(SettingsTarget.BATTERY))
            text.contains("accessibility") || text.contains("elcatanliq") ->
                return listOf(ShefAction.OpenSettings(SettingsTarget.ACCESSIBILITY))
        }

        return emptyList()
    }

    private fun parseSmartMessage(rawInput: String, normalized: String): ShefAction.DraftMessage? {
        // Explicit trigger: "yaz", "yazki", "yaz ki", "mesaj yaz", "mesaj at"
        val hasMessageVerb = Regex("""\b(?:yazki|yaz|mesaj at|mesaj yaz)\b""").containsMatchIn(normalized)
        if (!hasMessageVerb) return null

        val app = when {
            normalized.contains("telegram") -> MessageApp.TELEGRAM
            else -> MessageApp.WHATSAPP
        }

        val defaultTone = when {
            normalized.contains("raw") -> MessageTone.RAW
            normalized.contains("semimi") -> MessageTone.CASUAL
            else -> MessageTone.POLITE
        }

        val cleanedRaw = rawInput.trim()
        val splitRegex = Regex("""(?i)\b(?:yaz\s*ki|yazki|mesaj\s+yaz|mesaj\s+at|yaz)\b""")
        val match = splitRegex.find(cleanedRaw) ?: return null

        val before = cleanedRaw.substring(0, match.range.first).trim()
        val after = cleanedRaw.substring(match.range.last + 1).trim()
            .removePrefix(":")
            .removePrefix("-")
            .trim()
        if (after.isBlank()) return null

        val recipientRaw = before
            .replace(Regex("""(?i)\b(?:whatsapp|whats app|wp|wa|telegram|tg)(?:da|de|-da|-de)?\b"""), " ")
            .replace(Regex("""(?i)\b(?:raw|mədəni|medeni|səmimi|semimi|birbaşa|birbasa)\b"""), " ")
            .replace(Regex("""\s+"""), " ")
            .trim()

        val recipient = cleanRecipientDisplay(recipientRaw)
        if (recipient.isBlank()) return null

        return ShefAction.DraftMessage(
            recipientName = recipient,
            app = app,
            rawText = after,
            defaultTone = defaultTone,
        )
    }

    private fun cleanRecipientDisplay(raw: String): String {
        var r = raw.trim().trimEnd(',', '.', ':', '-')
        val lower = r.lowercase()
        // Sadə Azərbaycan yönlük halı sonluqlarını təmizləmək: "adəmə" -> "Adəm", "anama" -> "Ana"
        when {
            lower == "anama" -> return "Ana"
            lower == "atama" -> return "Ata"
            lower == "qardasima" || lower == "qardaşıma" -> return "Qardaş"
            lower == "bacima" || lower == "bacıma" -> return "Bacı"
        }
        r = r.replace(Regex("""(?i)(?:yə|ya|ə|a)$"""), "").trim()
        return r.ifBlank { raw }.replaceFirstChar { it.uppercase() }
    }
}
