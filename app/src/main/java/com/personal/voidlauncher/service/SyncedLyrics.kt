package com.personal.voidlauncher.service

import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import java.net.HttpURLConnection
import java.net.URL
import kotlin.math.abs

data class LyricLine(
    val timeMs: Long,
    val text: String,
)

object LrcParser {
    private val TIMESTAMP_REGEX = Regex("""\[(\d{1,2}):(\d{2})(?:[.:](\d{1,3}))?]""")

    fun parse(raw: String): List<LyricLine> {
        if (raw.isBlank()) return emptyList()
        val parsed = mutableListOf<LyricLine>()

        raw.lineSequence().forEach { line ->
            val matches = TIMESTAMP_REGEX.findAll(line).toList()
            if (matches.isEmpty()) return@forEach

            val text = line.replace(TIMESTAMP_REGEX, "").trim()
            if (text.isEmpty()) return@forEach

            matches.forEach { m ->
                val min = m.groupValues[1].toLongOrNull() ?: 0L
                val sec = m.groupValues[2].toLongOrNull() ?: 0L
                val fracRaw = m.groupValues[3]
                val ms = when (fracRaw.length) {
                    0 -> 0L
                    1 -> (fracRaw.toLongOrNull() ?: 0L) * 100L
                    2 -> (fracRaw.toLongOrNull() ?: 0L) * 10L
                    else -> fracRaw.take(3).toLongOrNull() ?: 0L
                }
                parsed.add(LyricLine(timeMs = min * 60_000L + sec * 1_000L + ms, text = text))
            }
        }
        return parsed.sortedBy { it.timeMs }
    }

    fun isSynced(raw: String): Boolean = parse(raw).isNotEmpty()

    fun findActiveIndex(lines: List<LyricLine>, positionMs: Long): Int {
        if (lines.isEmpty()) return -1
        var active = -1
        for (i in lines.indices) {
            if (lines[i].timeMs <= positionMs + 150L) {
                active = i
            } else {
                break
            }
        }
        return active
    }
}

data class LyricsFetchResult(
    val lyrics: String,
    val isSynced: Boolean,
    val matchedLabel: String,
)

/**
 * Pulsuz, API açarı tələb etməyən LRCLIB bazasından sinxron (.lrc) mahnı sözləri tapır.
 * - Multi-step fallback: tam ad -> track hissəsi -> boşluqsuz artist/ad variantı
 *   ("Group love - Tongue Tied" kimi fayl adlarını da tapmaq üçün).
 * - Ciddi duration (±8 san) + token uyğunluğu yoxlaması: yanlış versiyanın
 *   zamanlamasının sürüşməsinin qarşısını alır.
 */
object LrcLibFetcher {

    private const val MAX_SYNCED_DURATION_DIFF_SEC = 8.0

    suspend fun fetchBest(rawTitle: String, durationMs: Long): Result<LyricsFetchResult> =
        withContext(Dispatchers.IO) {
            val queries = buildSearchQueries(rawTitle)
            if (queries.isEmpty()) {
                return@withContext Result.failure(IllegalArgumentException("Boş mahnı adı."))
            }

            val targetSec = if (durationMs > 0L) durationMs / 1000.0 else -1.0
            val titleTokens = significantTokens(cleanQuery(rawTitle))

            var bestSynced: Pair<Double, LyricsFetchResult>? = null
            var bestPlain: Pair<Double, LyricsFetchResult>? = null
            var lastError: Exception? = null

            for (query in queries) {
                try {
                    val arr = searchApi(query) ?: continue
                    for (i in 0 until arr.length()) {
                        val obj = arr.optJSONObject(i) ?: continue
                        val synced = obj.optString("syncedLyrics").trim()
                        val plain = obj.optString("plainLyrics").trim()
                        val dur = obj.optDouble("duration", -1.0)
                        val trackName = obj.optString("trackName").trim()
                        val artistName = obj.optString("artistName").trim()
                        val label = listOf(artistName, trackName).filter { it.isNotBlank() }.joinToString(" - ")

                        val candidateTokens = significantTokens("$artistName $trackName")
                        val tokenOverlap = if (titleTokens.isEmpty()) 1.0 else {
                            titleTokens.count { it in candidateTokens }.toDouble() / titleTokens.size.toDouble()
                        }
                        // At least 1 matching word (or >=40% when multi-word) required for safety
                        if (titleTokens.isNotEmpty() && tokenOverlap < 0.40) continue

                        val durDiff = if (targetSec > 0 && dur > 0) abs(targetSec - dur) else -1.0
                        val score = (if (durDiff >= 0) durDiff else i.toDouble()) - (tokenOverlap * 3.0)

                        if (synced.isNotEmpty() && LrcParser.isSynced(synced)) {
                            // Never accept synced lyrics whose duration is >8s off (prevents wrong-version drift)
                            if (durDiff < 0 || durDiff <= MAX_SYNCED_DURATION_DIFF_SEC) {
                                if (bestSynced == null || score < bestSynced.first) {
                                    bestSynced = score to LyricsFetchResult(synced, true, label)
                                }
                            }
                        }
                        if (plain.isNotEmpty()) {
                            // Plain lyrics don't drift timestamps, so wider match is safe as fallback
                            if (bestPlain == null || score < bestPlain.first) {
                                bestPlain = score to LyricsFetchResult(plain, false, label)
                            }
                        }
                    }

                    // If we found a duration-verified synced match, stop early
                    if (bestSynced != null) break
                } catch (e: Exception) {
                    lastError = e
                }
            }

            val winner = bestSynced?.second ?: bestPlain?.second
            if (winner != null) {
                Result.success(winner)
            } else {
                Result.failure(lastError ?: NoSuchElementException("Uyğun mahnı sözü tapılmadı"))
            }
        }

    private fun searchApi(query: String): JSONArray? {
        val uri = Uri.Builder()
            .scheme("https")
            .authority("lrclib.net")
            .appendPath("api")
            .appendPath("search")
            .appendQueryParameter("q", query)
            .build()
            .toString()

        val conn = (URL(uri).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 8000
            readTimeout = 10000
            setRequestProperty("User-Agent", "VoidLauncher/5.0 (Android)")
        }

        val code = conn.responseCode
        if (code !in 200..299) return null

        val body = conn.inputStream.bufferedReader().use { it.readText() }
        val arr = JSONArray(body)
        return if (arr.length() == 0) null else arr
    }

    /**
     * Generates fallback queries so split/unusual filenames like
     * "Group love - Tongue Tied.mp3" still find "Grouplove - Tongue Tied".
     */
    fun buildSearchQueries(rawTitle: String): List<String> {
        val out = linkedSetOf<String>()
        val full = cleanQuery(rawTitle)
        if (full.isNotBlank()) out.add(full)

        val strippedExt = rawTitle
            .replace(Regex("""\.(mp3|m4a|wav|flac|ogg|aac)$""", RegexOption.IGNORE_CASE), "")
            .replace(Regex("""^\s*\d{1,3}\s*[-._)]\s*"""), "")
            .trim()

        // Track-only query when filename uses "Artist - Track"
        val dashParts = strippedExt.split(Regex("""\s*[-–—]\s*"""), limit = 2)
        if (dashParts.size == 2) {
            val artistPart = cleanQuery(dashParts[0])
            val trackPart = cleanQuery(dashParts[1])
            if (trackPart.isNotBlank()) {
                // Collapsed artist handles "Group love" -> "Grouplove"
                val collapsedArtist = artistPart.replace(" ", "")
                if (collapsedArtist.isNotBlank() && collapsedArtist != artistPart) {
                    out.add("$collapsedArtist $trackPart")
                }
                out.add(trackPart)
            }
        } else {
            // Try last 2-3 words if the full query was long and noisy
            val words = full.split(" ").filter { it.isNotBlank() }
            if (words.size >= 4) {
                out.add(words.takeLast(2).joinToString(" "))
            }
        }

        return out.toList()
    }

    fun significantTokens(text: String): Set<String> = text
        .lowercase()
        .replace(Regex("""[^\p{L}\p{N}\s]"""), " ")
        .split(Regex("""\s+"""))
        .filter { it.length >= 2 }
        .toSet()

    fun cleanQuery(rawTitle: String): String {
        return rawTitle
            .replace(Regex("""\.(mp3|m4a|wav|flac|ogg|aac)$""", RegexOption.IGNORE_CASE), "")
            .replace(Regex("""^\s*\d{1,3}\s*[-._)]\s*"""), "")
            .replace(Regex("""\[[^\]]*]"""), " ")
            .replace(Regex("""\([^\)]*(official|video|audio|lyrics|lyric|hd|4k|mv|remaster|visualizer|clip|remix|live|bass|slowed)[^\)]*\)""", RegexOption.IGNORE_CASE), " ")
            .replace(Regex("""\b(www\.\S+|\S+\.(com|net|org|az|ru|tr))\b""", RegexOption.IGNORE_CASE), " ")
            .replace(Regex("""\b(feat\.?|ft\.?)\s+.*$""", RegexOption.IGNORE_CASE), " ")
            .replace('_', ' ')
            .replace(Regex("""\s*[-–—]\s*"""), " ")
            .replace(Regex("""\s+"""), " ")
            .trim()
    }
}
