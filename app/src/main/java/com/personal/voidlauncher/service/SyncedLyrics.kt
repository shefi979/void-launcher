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
 * Tapıldıqdan sonra StealthAudioService-də oflayn yadda saxlanılır.
 */
object LrcLibFetcher {

    suspend fun fetchBest(rawTitle: String, durationMs: Long): Result<LyricsFetchResult> =
        withContext(Dispatchers.IO) {
            val query = cleanQuery(rawTitle)
            if (query.isBlank()) {
                return@withContext Result.failure(IllegalArgumentException("Boş mahnı adı."))
            }

            try {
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
                    setRequestProperty("User-Agent", "VoidLauncher/4.9 (Android)")
                }

                val code = conn.responseCode
                if (code !in 200..299) {
                    return@withContext Result.failure(IllegalStateException("HTTP $code"))
                }

                val body = conn.inputStream.bufferedReader().use { it.readText() }
                val arr = JSONArray(body)
                if (arr.length() == 0) {
                    return@withContext Result.failure(NoSuchElementException("Tapılmadı"))
                }

                val targetSec = if (durationMs > 0L) durationMs / 1000.0 else -1.0

                var bestSynced: Pair<Double, LyricsFetchResult>? = null
                var bestPlain: Pair<Double, LyricsFetchResult>? = null

                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val synced = obj.optString("syncedLyrics").trim()
                    val plain = obj.optString("plainLyrics").trim()
                    val dur = obj.optDouble("duration", -1.0)
                    val trackName = obj.optString("trackName").trim()
                    val artistName = obj.optString("artistName").trim()
                    val label = listOf(artistName, trackName).filter { it.isNotBlank() }.joinToString(" - ")

                    val score = if (targetSec > 0 && dur > 0) abs(targetSec - dur) else i.toDouble()

                    if (synced.isNotEmpty() && LrcParser.isSynced(synced)) {
                        if (bestSynced == null || score < bestSynced.first) {
                            bestSynced = score to LyricsFetchResult(synced, true, label)
                        }
                    } else if (plain.isNotEmpty()) {
                        if (bestPlain == null || score < bestPlain.first) {
                            bestPlain = score to LyricsFetchResult(plain, false, label)
                        }
                    }
                }

                val winner = bestSynced?.second ?: bestPlain?.second
                    ?: return@withContext Result.failure(NoSuchElementException("Mahnı sözü boşdur"))

                Result.success(winner)
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    fun cleanQuery(rawTitle: String): String {
        return rawTitle
            .replace(Regex("""\.(mp3|m4a|wav|flac|ogg|aac)$""", RegexOption.IGNORE_CASE), "")
            .replace(Regex("""^\s*\d{1,3}\s*[-._)]\s*"""), "")
            .replace(Regex("""\[[^\]]*]"""), " ")
            .replace(Regex("""\([^\)]*(official|video|audio|lyrics|lyric|hd|4k|mv|remaster|visualizer|clip|remix|live|bass|slowed)[^\)]*\)""", RegexOption.IGNORE_CASE), " ")
            .replace(Regex("""\b(www\.\S+|\S+\.(com|net|org|az|ru|tr))\b""", RegexOption.IGNORE_CASE), " ")
            .replace(Regex("""\b(feat\.?|ft\.?)\s+.*$""", RegexOption.IGNORE_CASE), " ")
            .replace('_', ' ')
            .replace(Regex("""\s*-\s*"""), " ")
            .replace(Regex("""\s+"""), " ")
            .trim()
    }
}
