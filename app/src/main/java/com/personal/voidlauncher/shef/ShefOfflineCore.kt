package com.personal.voidlauncher.shef

import java.math.BigDecimal
import java.math.RoundingMode
import kotlin.math.min

/**
 * Lightweight language detector for bilingual (Azerbaijani / English) offline replies.
 * No API calls required.
 */
object ShefLang {
    private val enKeywords = setOf(
        "help", "status", "battery", "storage", "time", "date", "volume", "mute",
        "flashlight", "torch", "display", "brightness", "sound", "settings", "apps",
        "stopwatch", "timer", "alarm", "play", "pause", "stop", "next", "previous",
        "prev", "skip", "shuffle", "favorite", "favorites", "favourite", "favourites",
        "song", "music", "forward", "rewind", "tasks", "today", "left", "remaining",
        "open", "turn", "on", "off", "up", "down", "what", "now", "playing", "wifi",
        "bluetooth", "headset", "earbuds", "info", "check", "delete", "add", "note",
    )

    private val azMarkers = Regex("""[əıöüğşçƏİÖÜĞŞÇ]""")
    private val azKeywords = setOf(
        "komek", "batareya", "yaddas", "saat", "necedir", "sesi", "artir", "azalt",
        "bagla", "sondur", "yandir", "fener", "favorit", "favori", "sevimli", "mahni",
        "mahnini", "mahnilar", "oxut", "deyis", "evvelki", "novbeti", "pauza", "dayandir",
        "qarisiq", "ireli", "geri", "taymer", "saniyeolcen", "bugunku", "tapsiriq",
        "tapsiriqlar", "qalib", "ekran", "parlaqliq", "qulaqciq", "veziyyet", "yaz",
        "qeyd", "sil", "ac", "bitdi", "eledim", "etdim", "sabah", "hesabla", "ayar",
    )

    fun isEnglish(rawInput: String): Boolean {
        if (azMarkers.containsMatchIn(rawInput)) return false
        val tokens = ShefNormalizer.normalize(rawInput).split(" ").filter { it.isNotBlank() }
        if (tokens.isEmpty()) return false
        val enCount = tokens.count { it in enKeywords }
        val azCount = tokens.count { it in azKeywords }
        return enCount > 0 && enCount >= azCount
    }
}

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
 * Pure-JVM offline calculator (no ScriptEngine, zero dependencies).
 * Supports +, -, *, /, parentheses, decimals, and simple percentage queries
 * such as "20% of 500" or "500-un 20%".
 */
object ShefOfflineCalculator {
    private val percentOfRegex = Regex("""(?i)^\s*(\d+(?:[.,]\d+)?)\s*%\s*(?:of|x|\*)?\s*(\d+(?:[.,]\d+)?)\s*\??\s*$""")
    private val azPercentOfRegex = Regex("""(?i)^\s*(\d+(?:[.,]\d+)?)\s*(?:-?(?:un|in|ün|ın|nin|nın|nün|nun))?\s*(\d+(?:[.,]\d+)?)\s*%\s*(?:i|ı|u|ü|si|sı|necedir|nedir)?\s*\??\s*$""")
    private val allowedExprRegex = Regex("""^[0-9+\-*/().\s]+$""")
    private val hasOperatorRegex = Regex("""[+\-*/]""")

    fun evaluate(raw: String): Pair<String, String>? {
        val trimmed = raw.trim()
            .removePrefix("hesabla")
            .removePrefix("calc")
            .trim()
            .trimStart(':', '=')
            .trimEnd('?', '=')
            .trim()
        if (trimmed.isEmpty()) return null

        percentOfRegex.matchEntire(trimmed)?.let { m ->
            val pct = m.groupValues[1].replace(',', '.').toDoubleOrNull() ?: return null
            val base = m.groupValues[2].replace(',', '.').toDoubleOrNull() ?: return null
            val res = formatNumber(base * (pct / 100.0))
            return "${formatNumber(pct)}% × ${formatNumber(base)}" to res
        }
        azPercentOfRegex.matchEntire(trimmed)?.let { m ->
            val base = m.groupValues[1].replace(',', '.').toDoubleOrNull() ?: return null
            val pct = m.groupValues[2].replace(',', '.').toDoubleOrNull() ?: return null
            val res = formatNumber(base * (pct / 100.0))
            return "${formatNumber(base)} × ${formatNumber(pct)}%" to res
        }

        val expr = trimmed
            .replace('×', '*')
            .replace('÷', '/')
            .replace(',', '.')
            .replace(Regex("""(\d)\s*[xX]\s*(\d)"""), "$1*$2")

        if (!allowedExprRegex.matches(expr) || !hasOperatorRegex.containsMatchIn(expr)) return null
        val stripped = expr.replace(" ", "")
        if (stripped.startsWith("-") && stripped.drop(1).none { it in "+-*/" }) return null

        val value = runCatching { Parser(stripped).parse() }.getOrNull() ?: return null
        if (value.isNaN() || value.isInfinite()) return null
        return expr.replace(Regex("""\s+"""), " ") to formatNumber(value)
    }

    private fun formatNumber(value: Double): String {
        val bd = BigDecimal.valueOf(value)
            .setScale(4, RoundingMode.HALF_UP)
            .stripTrailingZeros()
        return if (bd.scale() <= 0) bd.toPlainString() else bd.toPlainString()
    }

    private class Parser(private val s: String) {
        private var pos = 0

        fun parse(): Double {
            val v = parseExpr()
            require(pos == s.length) { "Unexpected token" }
            return v
        }

        private fun parseExpr(): Double {
            var v = parseTerm()
            while (pos < s.length) {
                when (s[pos]) {
                    '+' -> { pos++; v += parseTerm() }
                    '-' -> { pos++; v -= parseTerm() }
                    else -> return v
                }
            }
            return v
        }

        private fun parseTerm(): Double {
            var v = parseFactor()
            while (pos < s.length) {
                when (s[pos]) {
                    '*' -> { pos++; v *= parseFactor() }
                    '/' -> {
                        pos++
                        val d = parseFactor()
                        require(d != 0.0) { "Division by zero" }
                        v /= d
                    }
                    else -> return v
                }
            }
            return v
        }

        private fun parseFactor(): Double {
            if (pos >= s.length) error("Unexpected end")
            return when (s[pos]) {
                '+' -> { pos++; parseFactor() }
                '-' -> { pos++; -parseFactor() }
                '(' -> {
                    pos++
                    val v = parseExpr()
                    require(pos < s.length && s[pos] == ')') { "Missing )" }
                    pos++
                    v
                }
                else -> {
                    val start = pos
                    while (pos < s.length && (s[pos].isDigit() || s[pos] == '.')) pos++
                    require(pos > start) { "Expected number" }
                    s.substring(start, pos).toDouble()
                }
            }
        }
    }
}

/**
 * İnternetsiz (0 ms) işləyən əsas qaydalar mühərriki (AZ + EN).
 * Kiçik yazı səhvlərini ("stopwathj" -> "stopwatch") avtomatik düzəldir,
 * orta əminlikdə isə "Bunu demək istəyirdin?" / "Did you mean?" təklifi verir.
 */
object ShefOfflineParser {

    private data class FuzzyCommand(
        val phrase: String,
        val action: ShefAction,
    )

    private val fuzzyCommands = listOf(
        FuzzyCommand("stopwatch", ShefAction.OpenStopwatch),
        FuzzyCommand("saniyeolcen", ShefAction.OpenStopwatch),
        FuzzyCommand("status", ShefAction.DeviceStatus(DeviceStatusTarget.ALL)),
        FuzzyCommand("battery", ShefAction.DeviceStatus(DeviceStatusTarget.BATTERY)),
        FuzzyCommand("batareya", ShefAction.DeviceStatus(DeviceStatusTarget.BATTERY)),
        FuzzyCommand("storage", ShefAction.DeviceStatus(DeviceStatusTarget.STORAGE)),
        FuzzyCommand("yaddas", ShefAction.DeviceStatus(DeviceStatusTarget.STORAGE)),
        FuzzyCommand("help", ShefAction.ShowOfflineHelp),
        FuzzyCommand("komek", ShefAction.ShowOfflineHelp),
        FuzzyCommand("settings apps", ShefAction.OpenSettings(SettingsTarget.APP_INFO)),
        FuzzyCommand("favorites", ShefAction.MusicControl(MusicAction.PLAY_FAVORITES)),
        FuzzyCommand("play favorites", ShefAction.MusicControl(MusicAction.PLAY_FAVORITES)),
        FuzzyCommand("favorit mahnilar", ShefAction.MusicControl(MusicAction.PLAY_FAVORITES)),
        FuzzyCommand("next song", ShefAction.MusicControl(MusicAction.NEXT)),
        FuzzyCommand("previous song", ShefAction.MusicControl(MusicAction.PREVIOUS)),
        FuzzyCommand("now playing", ShefAction.MusicControl(MusicAction.NOW_PLAYING)),
        FuzzyCommand("pause", ShefAction.MusicControl(MusicAction.PAUSE)),
        FuzzyCommand("pauza", ShefAction.MusicControl(MusicAction.PAUSE)),
        FuzzyCommand("shuffle on", ShefAction.MusicControl(MusicAction.SHUFFLE_ON)),
        FuzzyCommand("shuffle off", ShefAction.MusicControl(MusicAction.SHUFFLE_OFF)),
        FuzzyCommand("volume up", ShefAction.AdjustVolume(deltaPercent = 10)),
        FuzzyCommand("volume down", ShefAction.AdjustVolume(deltaPercent = -10)),
        FuzzyCommand("flashlight", ShefAction.SetFlashlight(true)),
        FuzzyCommand("wifi", ShefAction.OpenSettings(SettingsTarget.WIFI)),
        FuzzyCommand("bluetooth", ShefAction.OpenSettings(SettingsTarget.BLUETOOTH)),
        FuzzyCommand("display", ShefAction.OpenSettings(SettingsTarget.DISPLAY)),
        FuzzyCommand("today tasks", ShefAction.NoteListToday),
        FuzzyCommand("bugunku isler", ShefAction.NoteListToday),
    )

    private const val AUTO_CORRECT_THRESHOLD = 0.72
    private const val SUGGEST_THRESHOLD = 0.58

    fun parse(rawInput: String): List<ShefAction> {
        val text = ShefNormalizer.normalize(rawInput)
        if (text.isBlank()) return emptyList()

        // 1. Kömək / Help
        if (text in setOf(
                "komek", "help", "offline", "oflayn", "emrler", "komandalar", "commands",
                "ne ede bilersen", "neler ede bilersen", "what can you do",
            )
        ) {
            return listOf(ShefAction.ShowOfflineHelp)
        }

        // 2. Birbaşa "settings apps" qısayolu
        if (text in setOf("settings apps", "app settings", "apps settings", "tetbiqler", "settings app", "apps")) {
            return listOf(ShefAction.OpenSettings(SettingsTarget.APP_INFO))
        }

        // 3. Oflayn kalkulyator
        ShefOfflineCalculator.evaluate(rawInput)?.let { (expr, result) ->
            return listOf(ShefAction.QuickCalc(expr, result))
        }

        // 4. Fənər / Flashlight
        if (text.contains("fener") || text.contains("flashlight") || text.contains("torch")) {
            val off = text.contains("sondur") || text.contains("bagla") || text.contains("off")
            return listOf(ShefAction.SetFlashlight(!off))
        }

        // 5. Stopwatch / saniyəölçən
        if (
            text.contains("stopwatch") ||
            text.contains("saniyeolcen") ||
            text.contains("saniye olcen") ||
            text.contains("xronometr")
        ) {
            return listOf(ShefAction.OpenStopwatch)
        }

        // 6. Alarm
        if (text.contains("alarm") || text.contains("zengli") || text.contains("budilnik")) {
            Regex("""(\d{1,2})\s*[:.]\s*(\d{2})""").find(text)?.let { m ->
                val h = m.groupValues[1].toInt().coerceIn(0, 23)
                val min = m.groupValues[2].toInt().coerceIn(0, 59)
                return listOf(ShefAction.SetAlarm(h, min))
            }
            Regex("""(?:saat|alarm|budilnik|at)\D{0,6}(\d{1,2})(?:\D+(\d{1,2}))?""").find(text)?.let { m ->
                val h = m.groupValues[1].toInt().coerceIn(0, 23)
                val min = m.groupValues[2].toIntOrNull()?.coerceIn(0, 59) ?: 0
                return listOf(ShefAction.SetAlarm(h, min))
            }
            Regex("""(\d{1,2})\s*(?:a|e|da|de)?\s*(?:alarm|budilnik)""").find(text)?.let { m ->
                val h = m.groupValues[1].toInt().coerceIn(0, 23)
                return listOf(ShefAction.SetAlarm(h, 0))
            }
        }

        // 7. Taymer / Timer
        if (text.contains("taymer") || text.contains("timer")) {
            val secondsMatch = Regex("""(\d{1,4})\s*(?:san|saniye|saniyelik|sec|second|seconds)""").find(text)
            if (secondsMatch != null) {
                val secs = secondsMatch.groupValues[1].toInt().coerceIn(1, 36000)
                return listOf(ShefAction.SetTimer(secs))
            }
            val hoursMatch = Regex("""(\d{1,2})\s*(?:saat|saatliq|hour|hours|hr)""").find(text)
            if (hoursMatch != null) {
                val secs = hoursMatch.groupValues[1].toInt().coerceIn(1, 24) * 3600
                return listOf(ShefAction.SetTimer(secs))
            }
            Regex("""(\d{1,3})""").find(text)?.let { m ->
                val mins = m.groupValues[1].toInt().coerceIn(1, 240)
                return listOf(ShefAction.SetTimer(mins * 60))
            }
        }

        // 8. Səs / Volume
        if (
            text in setOf("mute", "sessiz", "sesi bagla", "ses bagla", "sesi sondur", "ses sondur", "silence") ||
            text.contains("sesi bagla") || text.contains("sesi sondur")
        ) {
            return listOf(ShefAction.AdjustVolume(deltaPercent = 0, mute = true))
        }
        if (text.contains("sesi artir") || text.contains("ses artir") || text.contains("volume up") || text.contains("louder")) {
            return listOf(ShefAction.AdjustVolume(deltaPercent = 10))
        }
        if (text.contains("sesi azalt") || text.contains("ses azalt") || text.contains("volume down") || text.contains("quieter")) {
            return listOf(ShefAction.AdjustVolume(deltaPercent = -10))
        }
        if (text.contains("ses necedir") || text.contains("ses faizi") || text in setOf("volume", "current volume")) {
            return listOf(ShefAction.DeviceStatus(DeviceStatusTarget.VOLUME))
        }
        if (text.contains("ses ayarlari") || text.contains("sound settings")) {
            return listOf(ShefAction.OpenSettings(SettingsTarget.SOUND))
        }
        Regex("""(?:ses|volume|vol)\D{0,6}(\d{1,3})""").find(text)?.let { m ->
            val pct = m.groupValues[1].toInt().coerceIn(0, 100)
            return listOf(ShefAction.SetVolumePercent(pct))
        }

        // 9. Oflayn musiqi nəzarəti
        parseMusicCommand(text)?.let { return listOf(it) }

        // 10. Oflayn cihaz statusu
        parseDeviceStatus(text)?.let { return listOf(it) }

        // 11. Bugünkü işlər / Today's tasks
        if (
            text in setOf(
                "bugunku isler", "bugunki isler", "tapsiriqlar", "tapsiriqlarim",
                "ne qalib", "ne qalib?", "islerim", "is siyahisi", "today tasks", "tasks",
                "bugun ne var", "bugun ne var?", "whats left", "what is left", "whats left?",
                "my tasks", "todo", "to do",
            ) ||
            text.contains("bugunku isler") ||
            text.contains("tapsiriqlarim")
        ) {
            return listOf(ShefAction.NoteListToday)
        }

        // 12. Ağıllı Mesaj (yalnız WhatsApp / Telegram — SMS yoxdur)
        parseSmartMessage(rawInput, text)?.let { return listOf(it) }

        // 13. Qeyd əlavə et
        Regex("""^(?:not|qeyd|task|note)\s*(?:et|elave et|add)?\s+(.+)$""").find(text)?.let { m ->
            return listOf(ShefAction.NoteAdd(m.groupValues[1].trim(), sectionTitle = "Today"))
        }
        Regex("""^(?:sabah|tomorrow)\s*(?:ucun|for)?\s+(.+)$""").find(text)?.let { m ->
            return listOf(ShefAction.NoteAdd(m.groupValues[1].trim(), sectionTitle = "Tomorrow"))
        }

        // 14. Checkbox işarələ
        Regex("""^(.+?)\s+(?:eledim|etdim|bitdi|bitirdim|qus qoy|check|done)$""").find(text)?.let { m ->
            return listOf(ShefAction.NoteCheck(m.groupValues[1].trim(), true))
        }

        // 15. Blok (section)
        Regex("""^(?:blok|section)\s+(?:elave et|add|yarat)\s+(.+)$""").find(text)?.let { m ->
            return listOf(ShefAction.NoteAddSection(m.groupValues[1].trim()))
        }
        Regex("""^(?:blok|bloku|section)\s+(?:sil|delete)\s+(.+)$""").find(text)?.let { m ->
            return listOf(ShefAction.NoteDeleteSection(m.groupValues[1].trim()))
        }
        Regex("""^(.+?)\s+(?:bloku|blokunu|section)\s+sil$""").find(text)?.let { m ->
            return listOf(ShefAction.NoteDeleteSection(m.groupValues[1].trim()))
        }

        // 16. Not sil
        Regex("""(?:notu|notunu|qeydi|note)\s+(?:sil|delete)\s+(.+)$""").find(text)?.let { m ->
            return listOf(ShefAction.NoteDelete(m.groupValues[1].trim()))
        }
        Regex("""^(.+?)\s+(?:notu|notunu|qeydi)\s+sil$""").find(text)?.let { m ->
            return listOf(ShefAction.NoteDelete(m.groupValues[1].trim()))
        }

        // 17. Tətbiq sil
        if (text == "bu tetbiqi sil" || text == "bunu sil" || text == "delete this app") {
            return listOf(ShefAction.UninstallApp("__FOREGROUND__"))
        }
        Regex("""^(?:uninstall|sil)\s+(.+)$""").find(text)?.let { m ->
            return listOf(ShefAction.UninstallApp(m.groupValues[1].trim()))
        }
        Regex("""^(.+?)\s+(?:sil|sill|silin)$""").find(text)?.let { m ->
            return listOf(ShefAction.UninstallApp(m.groupValues[1].trim()))
        }

        // 18. Parametrlər (LaunchApp-dan əvvəl)
        when {
            text.contains("wifi") || text.contains("wi fi") ->
                return listOf(ShefAction.OpenSettings(SettingsTarget.WIFI))
            text.contains("bluetooth") || text.contains("blutuz") ->
                return listOf(ShefAction.OpenSettings(SettingsTarget.BLUETOOTH))
            text.contains("batareya") || text.contains("battery") ->
                return listOf(ShefAction.OpenSettings(SettingsTarget.BATTERY))
            text.contains("ekran") || text.contains("parlaqliq") || text.contains("display") || text.contains("brightness") ->
                return listOf(ShefAction.OpenSettings(SettingsTarget.DISPLAY))
            text.contains("accessibility") || text.contains("elcatanliq") ->
                return listOf(ShefAction.OpenSettings(SettingsTarget.ACCESSIBILITY))
        }

        // 19. Tətbiq aç
        Regex("""^(?:open|ac)\s+(.+)$""").find(text)?.let { m ->
            return listOf(ShefAction.LaunchApp(m.groupValues[1].trim()))
        }
        Regex("""^(.+?)\s+ac$""").find(text)?.let { m ->
            return listOf(ShefAction.LaunchApp(m.groupValues[1].trim()))
        }

        // 20. Typo auto-correction ("stopwathj" -> "stopwatch") & "Did you mean?"
        // Only apply to short inputs (<= 3 words) so real AI questions aren't hijacked.
        val wordCount = text.split(" ").count { it.isNotBlank() }
        if (wordCount in 1..3 && text.length >= 4 && !text.contains("?")) {
            val best = fuzzyCommands
                .map { cmd -> cmd to typoScore(text, cmd.phrase) }
                .filter { it.second >= SUGGEST_THRESHOLD }
                .maxByOrNull { it.second }

            if (best != null) {
                val (cmd, score) = best
                return if (score >= AUTO_CORRECT_THRESHOLD) {
                    listOf(cmd.action)
                } else {
                    listOf(
                        ShefAction.SuggestCommand(
                            label = cmd.phrase,
                            target = cmd.action,
                            isEnglish = ShefLang.isEnglish(rawInput),
                        )
                    )
                }
            }
        }

        return emptyList()
    }

    /** Pure Levenshtein similarity without the 0.9 substring shortcut (prevents false positives on typos). */
    private fun typoScore(input: String, candidate: String): Double {
        if (input == candidate) return 1.0
        val maxLen = maxOf(input.length, candidate.length)
        if (maxLen == 0) return 0.0
        return 1.0 - ShefFuzzyMatcher.levenshtein(input, candidate).toDouble() / maxLen.toDouble()
    }

    private fun parseMusicCommand(text: String): ShefAction.MusicControl? {
        // Favorit mahnılar (həm "favorit", həm "favori" yazımını qəbul edir)
        if (
            text.contains("favori") || text.contains("favorit") ||
            text.contains("sevimli") || text.contains("favorite") || text.contains("favourite")
        ) {
            if (
                text.contains("oxut") || text.contains("play") || text.contains("ac") ||
                text.contains("mahnilar") || text.contains("favoritleri") || text.contains("favorileri") ||
                text in setOf("favorites", "favourites", "favorit", "favori")
            ) {
                return ShefAction.MusicControl(MusicAction.PLAY_FAVORITES)
            }
        }

        // İrəli / geri sarma (seek)
        Regex("""(\d{1,3})\s*(?:san|saniye|sec|seconds?)?\s*(?:ireli|qabaga|forward)""").find(text)?.let { m ->
            return ShefAction.MusicControl(MusicAction.SEEK_FORWARD, seconds = m.groupValues[1].toInt().coerceIn(1, 300))
        }
        Regex("""(?:forward|skip forward)\s*(\d{1,3})""").find(text)?.let { m ->
            return ShefAction.MusicControl(MusicAction.SEEK_FORWARD, seconds = m.groupValues[1].toInt().coerceIn(1, 300))
        }
        Regex("""(\d{1,3})\s*(?:san|saniye|sec|seconds?)?\s*(?:geri|arxaya|rewind|back)""").find(text)?.let { m ->
            return ShefAction.MusicControl(MusicAction.SEEK_BACK, seconds = m.groupValues[1].toInt().coerceIn(1, 300))
        }
        Regex("""(?:rewind|back)\s*(\d{1,3})""").find(text)?.let { m ->
            return ShefAction.MusicControl(MusicAction.SEEK_BACK, seconds = m.groupValues[1].toInt().coerceIn(1, 300))
        }
        if (text == "ireli cek" || text == "forward") {
            return ShefAction.MusicControl(MusicAction.SEEK_FORWARD, seconds = 10)
        }
        if (text == "geri cek" || text == "rewind") {
            return ShefAction.MusicControl(MusicAction.SEEK_BACK, seconds = 10)
        }

        // İndi nə oxuyur
        if (
            text in setOf(
                "ne oxuyur", "ne oxuyur?", "hansi mahnidir", "hansi mahnidir?",
                "now playing", "cari mahni", "what is playing", "whats playing",
            )
        ) {
            return ShefAction.MusicControl(MusicAction.NOW_PLAYING)
        }

        // Shuffle
        if (text.contains("shuffle") || text.contains("qarisiq")) {
            val off = text.contains("bagla") || text.contains("sondur") || text.contains("off") || text.contains("dayandir")
            return ShefAction.MusicControl(if (off) MusicAction.SHUFFLE_OFF else MusicAction.SHUFFLE_ON)
        }

        // Növbəti / əvvəlki
        if (
            text in setOf(
                "mahnini deyis", "musiqini deyis", "novbeti mahni", "novbeti",
                "diger mahni", "next song", "next", "skip", "kec", "deyis", "change song",
            )
        ) {
            return ShefAction.MusicControl(MusicAction.NEXT)
        }
        if (
            text in setOf(
                "evvelki mahni", "evvelki", "previous song", "previous", "prev", "geri qayit", "last song",
            )
        ) {
            return ShefAction.MusicControl(MusicAction.PREVIOUS)
        }

        // Dayandır / pauza / oxut / davam et
        if (text in setOf("stop music", "mahnini tam saxla", "musiqini bagla", "audio bagla")) {
            return ShefAction.MusicControl(MusicAction.STOP)
        }
        if (
            text in setOf(
                "pauza", "pause", "pause music", "mahnini saxla", "musiqini saxla",
                "mahnini dayandir", "musiqini dayandir", "saxla",
            )
        ) {
            return ShefAction.MusicControl(MusicAction.PAUSE)
        }
        if (
            text in setOf(
                "play", "play music", "resume", "davam et",
                "mahnini oxut", "musiqini oxut", "mahni oxut", "oxut",
            )
        ) {
            return ShefAction.MusicControl(MusicAction.PLAY)
        }

        // Konkret mahnı adına görə oxut
        Regex("""^(?:oxut|play)\s+(.+)$""").find(text)?.let { m ->
            val q = m.groupValues[1].trim()
            if (q.isNotBlank()) return ShefAction.MusicControl(MusicAction.PLAY_QUERY, query = q)
        }
        Regex("""^(.+?)\s+(?:oxut|cal|play)$""").find(text)?.let { m ->
            val q = m.groupValues[1]
                .replace(Regex("""\b(?:mahnini|mahnisi|mahnisini|musiqini)\b"""), "")
                .trim()
            if (q.isNotBlank()) return ShefAction.MusicControl(MusicAction.PLAY_QUERY, query = q)
        }

        return null
    }

    private fun parseDeviceStatus(text: String): ShefAction.DeviceStatus? {
        val asksSettings = text.contains("ayar") || text.contains("settings") || text.contains("ac") || text.contains("open")

        if (text in setOf("status", "veziyyet", "telefon status", "telefon veziyyet", "info", "sistem", "device status")) {
            return ShefAction.DeviceStatus(DeviceStatusTarget.ALL)
        }
        if (
            !asksSettings && (
                text.contains("batareya") || text.contains("battery") ||
                    text.contains("sarj") || text.contains("zaryadka")
                )
        ) {
            return ShefAction.DeviceStatus(DeviceStatusTarget.BATTERY)
        }
        if (
            text in setOf(
                "saat necedir", "saat necedir?", "saat", "tarix", "tarix nedir",
                "bugun ayin necedir", "bugun ayin necedir?", "time", "date", "vaxt",
                "what time is it", "what time is it?", "whats the time",
            )
        ) {
            return ShefAction.DeviceStatus(DeviceStatusTarget.TIME)
        }
        if (
            !asksSettings && (
                text.contains("yaddas") || text.contains("storage") ||
                    text.contains("bos yer") || text.contains("yer ne qeder") ||
                    text.contains("free space")
                )
        ) {
            return ShefAction.DeviceStatus(DeviceStatusTarget.STORAGE)
        }
        if (
            !asksSettings && (
                text.contains("bluetooth status") || text.contains("qulaqciq") ||
                    text.contains("qosulu bluetooth") || text.contains("airpods") ||
                    text.contains("earbuds") || text.contains("headset")
                )
        ) {
            return ShefAction.DeviceStatus(DeviceStatusTarget.BLUETOOTH)
        }

        return null
    }

    private fun parseSmartMessage(rawInput: String, normalized: String): ShefAction.DraftMessage? {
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
