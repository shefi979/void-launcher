package com.personal.voidlauncher.shef

import java.math.BigDecimal
import java.math.RoundingMode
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

        // Percentage patterns: "20% of 500" / "500-un 20%"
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

        // Standard math expression
        val expr = trimmed
            .replace('×', '*')
            .replace('÷', '/')
            .replace(',', '.')
            .replace(Regex("""(\d)\s*[xX]\s*(\d)"""), "$1*$2")

        if (!allowedExprRegex.matches(expr) || !hasOperatorRegex.containsMatchIn(expr)) return null
        // Avoid treating negative phone/date fragments or single signed numbers as expressions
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
 * İnternetsiz (0 ms) işləyən əsas qaydalar mühərriki.
 * Mürəkkəb cümlələr üçün boş siyahı qaytarır ki, AI Brain işə düşsün.
 */
object ShefOfflineParser {
    fun parse(rawInput: String): List<ShefAction> {
        val text = ShefNormalizer.normalize(rawInput)
        if (text.isBlank()) return emptyList()

        // Kömək / offline əmrlər siyahısı
        if (text in setOf(
                "komek", "help", "offline", "oflayn", "emrler", "komandalar",
                "ne ede bilersen", "neler ede bilersen", "what can you do",
            )
        ) {
            return listOf(ShefAction.ShowOfflineHelp)
        }

        // Birbaşa "settings apps" qısayolu (Settings-i əvvəl açmadan)
        if (text in setOf("settings apps", "app settings", "apps settings", "tetbiqler", "settings app", "apps")) {
            return listOf(ShefAction.OpenSettings(SettingsTarget.APP_INFO))
        }

        // Oflayn kalkulyator: "25 * 4", "20% of 500", "500-un 20%", "hesabla 120/3"
        ShefOfflineCalculator.evaluate(rawInput)?.let { (expr, result) ->
            return listOf(ShefAction.QuickCalc(expr, result))
        }

        // Fənər
        if (text.contains("fener") || text.contains("flashlight")) {
            val off = text.contains("sondur") || text.contains("bagla") || text.contains("off")
            return listOf(ShefAction.SetFlashlight(!off))
        }

        // Stopwatch / saniyəölçən (UI-da daxili Stopwatch kartını açır)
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

        // Səs: nisbi artır/azalt/mute və ya dəqiq faiz
        if (
            text in setOf("mute", "sessiz", "sesi bagla", "ses bagla", "sesi sondur", "ses sondur") ||
            text.contains("sesi bagla") || text.contains("sesi sondur")
        ) {
            return listOf(ShefAction.AdjustVolume(deltaPercent = 0, mute = true))
        }
        if (text.contains("sesi artir") || text.contains("ses artir") || text.contains("volume up")) {
            return listOf(ShefAction.AdjustVolume(deltaPercent = 10))
        }
        if (text.contains("sesi azalt") || text.contains("ses azalt") || text.contains("volume down")) {
            return listOf(ShefAction.AdjustVolume(deltaPercent = -10))
        }
        if (text.contains("ses necedir") || text.contains("ses faizi") || text == "volume") {
            return listOf(ShefAction.DeviceStatus(DeviceStatusTarget.VOLUME))
        }
        if (text.contains("ses ayarlari") || text.contains("sound settings")) {
            return listOf(ShefAction.OpenSettings(SettingsTarget.SOUND))
        }
        Regex("""(?:ses|volume|vol)\D{0,6}(\d{1,3})""").find(text)?.let { m ->
            val pct = m.groupValues[1].toInt().coerceIn(0, 100)
            return listOf(ShefAction.SetVolumePercent(pct))
        }

        // Oflayn musiqi nəzarəti (StealthAudioService)
        parseMusicCommand(text)?.let { return listOf(it) }

        // Oflayn cihaz statusu (Settings açmaq istəmirsə)
        parseDeviceStatus(text)?.let { return listOf(it) }

        // Bugünkü işlər / tapşırıq siyahısı
        if (
            text in setOf(
                "bugunku isler", "bugunki isler", "tapsiriqlar", "tapsiriqlarim",
                "ne qalib", "ne qalib?", "islerim", "is siyahisi", "today tasks", "tasks",
                "bugun ne var", "bugun ne var?",
            ) ||
            text.contains("bugunku isler") ||
            text.contains("tapsiriqlarim")
        ) {
            return listOf(ShefAction.NoteListToday)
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

        // Parametrlər (LaunchApp-dan əvvəl ki, "batareya ayarlarını aç" / "wifi aç" tətbiq axtarışına düşməsin)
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

        // Tətbiq aç
        Regex("""^(?:open|ac)\s+(.+)$""").find(text)?.let { m ->
            return listOf(ShefAction.LaunchApp(m.groupValues[1].trim()))
        }
        Regex("""^(.+?)\s+ac$""").find(text)?.let { m ->
            return listOf(ShefAction.LaunchApp(m.groupValues[1].trim()))
        }

        return emptyList()
    }

    private fun parseMusicCommand(text: String): ShefAction.MusicControl? {
        // Favori mahnılar
        if (
            (text.contains("favori") || text.contains("favorit") || text.contains("sevimli") || text.contains("favorite")) &&
            (text.contains("mahni") || text.contains("musiqi") || text.contains("oxut") || text.contains("play") ||
                text.contains("favori") || text.contains("favorit"))
        ) {
            if (text.contains("oxut") || text.contains("play") || text.contains("ac") ||
                text.contains("mahnilar") || text.contains("favoritleri") || text.contains("favorileri")
            ) {
                return ShefAction.MusicControl(MusicAction.PLAY_FAVORITES)
            }
        }

        // İrəli / geri sarma (seek)
        Regex("""(\d{1,3})\s*(?:san|saniye|sec)?\s*(?:ireli|qabaga|forward)""").find(text)?.let { m ->
            return ShefAction.MusicControl(MusicAction.SEEK_FORWARD, seconds = m.groupValues[1].toInt().coerceIn(1, 300))
        }
        Regex("""(\d{1,3})\s*(?:san|saniye|sec)?\s*(?:geri|arxaya|rewind|back)""").find(text)?.let { m ->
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
            text in setOf("ne oxuyur", "ne oxuyur?", "hansi mahnidir", "hansi mahnidir?", "now playing", "cari mahni")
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
                "diger mahni", "next song", "next", "skip", "kec", "deyis",
            )
        ) {
            return ShefAction.MusicControl(MusicAction.NEXT)
        }
        if (
            text in setOf(
                "evvelki mahni", "evvelki", "previous song", "previous", "prev", "geri qayit",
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
                "pauza", "pause", "mahnini saxla", "musiqini saxla",
                "mahnini dayandir", "musiqini dayandir", "saxla",
            )
        ) {
            return ShefAction.MusicControl(MusicAction.PAUSE)
        }
        if (
            text in setOf(
                "play", "resume", "davam et", "mahnini oxut", "musiqini oxut", "mahni oxut", "oxut",
            )
        ) {
            return ShefAction.MusicControl(MusicAction.PLAY)
        }

        // Konkret mahnı adına görə oxut: "heat waves oxut" / "oxut heat waves" / "play heat waves"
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

        if (text in setOf("status", "veziyyet", "telefon status", "telefon veziyyet", "info", "sistem")) {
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
            )
        ) {
            return ShefAction.DeviceStatus(DeviceStatusTarget.TIME)
        }
        if (
            !asksSettings && (
                text.contains("yaddas") || text.contains("storage") ||
                    text.contains("bos yer") || text.contains("yer ne qeder")
                )
        ) {
            return ShefAction.DeviceStatus(DeviceStatusTarget.STORAGE)
        }
        if (
            !asksSettings && (
                text.contains("bluetooth status") || text.contains("qulaqciq") ||
                    text.contains("qosulu bluetooth") || text.contains("airpods")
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
