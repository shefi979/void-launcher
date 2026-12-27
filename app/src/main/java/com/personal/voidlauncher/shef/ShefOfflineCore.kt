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
            .replace(Regex("""[^\p{L}\p{N}\s?!%]"""), " ")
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

        // Hazır makro: "ders rejimi" / "study mode"
        if (text.contains("ders rejimi") || text.contains("study mode")) {
            return listOf(
                ShefAction.SetVolumePercent(20),
                ShefAction.SetTimer(45 * 60, "Study"),
                ShefAction.Reply("Dərs rejimi aktivdir: səs 20%, 45 dəq taymer."),
            )
        }

        // Fənər
        if (text.contains("fener") || text.contains("flashlight")) {
            val off = text.contains("sondur") || text.contains("bagla") || text.contains("off")
            return listOf(ShefAction.SetFlashlight(!off))
        }

        // Səs faizi: "ses 40", "volume 35%"
        Regex("""(?:ses|volume|vol)\D{0,6}(\d{1,3})""").find(text)?.let { m ->
            val pct = m.groupValues[1].toInt().coerceIn(0, 100)
            return listOf(ShefAction.SetVolumePercent(pct))
        }

        // Taymer: "taymer 25 deq" / "timer 10 min"
        Regex("""(?:taymer|timer)\D{0,6}(\d{1,3})""").find(text)?.let { m ->
            val mins = m.groupValues[1].toInt().coerceIn(1, 240)
            return listOf(ShefAction.SetTimer(mins * 60))
        }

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

        // Blok (section) əlavə et: "blok elave et: Gym" / "section add Projects"
        Regex("""^(?:blok|section)\s+(?:elave et|add|yarat)\s+(.+)$""").find(text)?.let { m ->
            return listOf(ShefAction.NoteAddSection(m.groupValues[1].trim()))
        }

        // Blok (section) sil: "Today blokunu sil" / "blok sil Tomorrow" / "section sil Gym"
        Regex("""^(?:blok|bloku|section)\s+sil\s+(.+)$""").find(text)?.let { m ->
            return listOf(ShefAction.NoteDeleteSection(m.groupValues[1].trim()))
        }
        Regex("""^(.+?)\s+(?:bloku|blokunu|section)\s+sil$""").find(text)?.let { m ->
            return listOf(ShefAction.NoteDeleteSection(m.groupValues[1].trim()))
        }

        // Not sil: "notu sil <ad>" / "<ad> notunu sil"
        Regex("""(?:notu|notunu|qeydi)\s+sil\s+(.+)$""").find(text)?.let { m ->
            return listOf(ShefAction.NoteDelete(m.groupValues[1].trim()))
        }
        Regex("""^(.+?)\s+(?:notu|notunu|qeydi)\s+sil$""").find(text)?.let { m ->
            return listOf(ShefAction.NoteDelete(m.groupValues[1].trim()))
        }

        // Tətbiq sil: "bu tetbiqi sil" / "<app> sil" / "uninstall <app>"
        if (text == "bu tetbiqi sil" || text == "bunu sil" || text == "delete this app") {
            return listOf(ShefAction.UninstallApp("__FOREGROUND__"))
        }
        Regex("""^(?:uninstall|sil)\s+(.+)$""").find(text)?.let { m ->
            return listOf(ShefAction.UninstallApp(m.groupValues[1].trim()))
        }
        Regex("""^(.+?)\s+(?:sil|sill|silin)$""").find(text)?.let { m ->
            return listOf(ShefAction.UninstallApp(m.groupValues[1].trim()))
        }

        // Tətbiq aç: "<app> ac" / "open <app>"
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
}
