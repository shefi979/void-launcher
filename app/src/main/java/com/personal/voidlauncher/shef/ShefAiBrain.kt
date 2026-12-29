package com.personal.voidlauncher.shef

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

class ShefAiBrain(
    private val geminiApiKeyProvider: () -> String,
    private val model: String = "gemini-3.5-flash-lite",
) {
    private val systemPrompt = """
        You are Shef, a phone automation planner inside VoidLauncher.
        Convert the user's messy Azerbaijani/English message into ONLY a JSON array of actions.
        Allowed actions:
        - {"type":"launch_app","query":"..."}
        - {"type":"uninstall_app","query":"..."} (use "__FOREGROUND__" for "this app")
        - {"type":"set_volume","percent":0..100}
        - {"type":"set_flashlight","enabled":true|false}
        - {"type":"set_timer","seconds":int,"label":"..."}
        - {"type":"set_alarm","hour":0..23,"minute":0..59,"label":"..."}
        - {"type":"open_stopwatch"}
        - {"type":"draft_message","recipient":"...","app":"whatsapp"|"telegram","text":"...","tone":"polite"|"casual"|"raw"}
        - {"type":"note_add","text":"...","section":"Today"|"Tomorrow"|"To Do"}
        - {"type":"note_check","query":"...","checked":true|false}
        - {"type":"note_delete","query":"..."}
        - {"type":"note_add_section","section":"..."}
        - {"type":"note_delete_section","section":"..."}
        - {"type":"ask_ai_bg","prompt":"...","include_screen":true|false}
        - {"type":"send_prompt_ai_app","package":"com.google.android.apps.bard"|"com.anthropic.claude","prompt":"..."}
        - {"type":"reply","message":"short Azerbaijani reply"}
        NEVER generate SMS or phone call actions.
        NEVER target any app outside Gemini/Claude for send_prompt_ai_app.
        Respond with raw JSON array only.
    """.trimIndent()

    suspend fun plan(userInput: String, screenContext: String? = null): List<ShefAction> {
        val apiKey = geminiApiKeyProvider().trim()
        if (apiKey.isEmpty()) {
            return listOf(
                ShefAction.Reply("API açarı boşdur — oflayn əmrlər işləyir. Sərbəst cümlələr üçün Shef ayarlarında Gemini API açarı əlavə et.")
            )
        }

        val combined = buildString {
            append(systemPrompt)
            append("\n\nUser: ").append(userInput)
            if (!screenContext.isNullOrBlank()) {
                append("\n\nCurrent screen text (truncated):\n").append(screenContext.take(3000))
            }
        }

        val result = callGemini(apiKey, combined)
        return result.fold(
            onSuccess = { parseActionsJson(it) },
            onFailure = { err ->
                listOf(ShefAction.Reply("Gemini API xətası: ${err.message ?: "naməlum xəta"}"))
            }
        )
    }

    suspend fun askBackground(prompt: String, screenContext: String? = null): String {
        val apiKey = geminiApiKeyProvider().trim()
        if (apiKey.isEmpty()) return "Gemini API açarı təyin edilməyib."

        val body = buildString {
            append(prompt)
            if (!screenContext.isNullOrBlank()) {
                append("\n\nScreen context:\n").append(screenContext.take(4000))
            }
        }
        return callGemini(apiKey, body).fold(
            onSuccess = { it },
            onFailure = { err -> "Gemini API xətası: ${err.message ?: "naməlum xəta"}" }
        )
    }

    suspend fun generateMessageVariants(
        recipientName: String,
        rawText: String,
    ): Map<MessageTone, String> {
        val fallbackPolite = "Salam $recipientName, necəsiniz? ${rawText.replaceFirstChar { it.uppercase() }}"
        val fallbackCasual = "Salam $recipientName, nə var nə yox? $rawText"
        val defaultMap = mapOf(
            MessageTone.POLITE to fallbackPolite,
            MessageTone.CASUAL to fallbackCasual,
            MessageTone.RAW to rawText,
        )

        val apiKey = geminiApiKeyProvider().trim()
        if (apiKey.isEmpty()) return defaultMap

        val prompt = """
            Sən təbii Azərbaycan dilində mesaj yazan köməkçisən.
            Qarşı tərəf: "$recipientName"
            İstifadəçinin qısa mesajı: "$rawText"

            Yalnız aşağıdakı JSON formatında cavab ver (heç bir əlavə izah və ya markdown yazma):
            {
              "polite": "Hörmətli, təbii və səliqəli genişləndirilmiş mesaj (AI kimi süni səslənməsin)",
              "casual": "Səmimi, dostyana gündəlik mesaj (məs: Salam Adəm, nə var nə yox, evdəsən?)"
            }
        """.trimIndent()

        val result = callGemini(apiKey, prompt)
        val raw = result.getOrNull() ?: return defaultMap
        val cleaned = raw.trim()
            .removePrefix("```json")
            .removePrefix("```")
            .removeSuffix("```")
            .trim()

        return runCatching {
            val obj = JSONObject(cleaned)
            val polite = obj.optString("polite").trim().ifBlank { fallbackPolite }
            val casual = obj.optString("casual").trim().ifBlank { fallbackCasual }
            mapOf(
                MessageTone.POLITE to polite,
                MessageTone.CASUAL to casual,
                MessageTone.RAW to rawText,
            )
        }.getOrDefault(defaultMap)
    }

    private suspend fun callGemini(apiKey: String, prompt: String): Result<String> = withContext(Dispatchers.IO) {
        try {
            val endpoint = "https://generativelanguage.googleapis.com/v1beta/models/$model:generateContent"
            val conn = (URL(endpoint).openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = 8000
                readTimeout = 15000
                doOutput = true
                setRequestProperty("Content-Type", "application/json")
                setRequestProperty("x-goog-api-key", apiKey)
            }

            val payload = JSONObject().put(
                "contents",
                JSONArray().put(
                    JSONObject().put(
                        "parts",
                        JSONArray().put(JSONObject().put("text", prompt))
                    )
                )
            )
            conn.outputStream.use { it.write(payload.toString().toByteArray(Charsets.UTF_8)) }

            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val responseText = stream?.bufferedReader()?.use { it.readText() }.orEmpty()

            if (code !in 200..299) {
                val shortErr = runCatching {
                    JSONObject(responseText)
                        .optJSONObject("error")
                        ?.optString("message")
                        ?.take(160)
                }.getOrNull().orEmpty().ifBlank { responseText.take(140) }

                val hint = if (apiKey.startsWith("AQ.") && (code == 400 || code == 401 || code == 403)) {
                    " (AQ. açarı bu endpoint/model üçün icazəli olmaya bilər)"
                } else ""
                return@withContext Result.failure(
                    IllegalStateException("HTTP $code: $shortErr$hint")
                )
            }

            val text = JSONObject(responseText)
                .optJSONArray("candidates")
                ?.optJSONObject(0)
                ?.optJSONObject("content")
                ?.optJSONArray("parts")
                ?.optJSONObject(0)
                ?.optString("text")

            if (text.isNullOrBlank()) {
                Result.failure(IllegalStateException("Boş cavab alındı (HTTP $code)."))
            } else {
                Result.success(text)
            }
        } catch (e: Exception) {
            Result.failure(
                IllegalStateException("${e::class.simpleName}: ${e.message ?: "şəbəkə xətası"}")
            )
        }
    }

    private fun parseActionsJson(raw: String): List<ShefAction> {
        val cleaned = raw.trim()
            .removePrefix("```json")
            .removePrefix("```")
            .removeSuffix("```")
            .trim()

        return runCatching {
            val arr = JSONArray(cleaned)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    when (obj.optString("type")) {
                        "launch_app" -> add(ShefAction.LaunchApp(obj.optString("query")))
                        "uninstall_app" -> add(ShefAction.UninstallApp(obj.optString("query")))
                        "set_volume" -> add(ShefAction.SetVolumePercent(obj.optInt("percent").coerceIn(0, 100)))
                        "set_flashlight" -> add(ShefAction.SetFlashlight(obj.optBoolean("enabled")))
                        "set_timer" -> add(ShefAction.SetTimer(obj.optInt("seconds"), obj.optString("label", "Shef")))
                        "set_alarm" -> add(
                            ShefAction.SetAlarm(
                                hour = obj.optInt("hour").coerceIn(0, 23),
                                minute = obj.optInt("minute").coerceIn(0, 59),
                                label = obj.optString("label", "Shef Alarm"),
                            )
                        )
                        "open_stopwatch" -> add(ShefAction.OpenStopwatch)
                        "draft_message" -> {
                            val app = if (obj.optString("app").lowercase().contains("telegram")) {
                                MessageApp.TELEGRAM
                            } else {
                                MessageApp.WHATSAPP
                            }
                            val tone = when (obj.optString("tone").lowercase()) {
                                "casual" -> MessageTone.CASUAL
                                "raw" -> MessageTone.RAW
                                else -> MessageTone.POLITE
                            }
                            add(
                                ShefAction.DraftMessage(
                                    recipientName = obj.optString("recipient", "Kontakt"),
                                    app = app,
                                    rawText = obj.optString("text"),
                                    defaultTone = tone,
                                )
                            )
                        }
                        "note_add" -> add(ShefAction.NoteAdd(obj.optString("text"), obj.optString("section", "Today")))
                        "note_check" -> add(ShefAction.NoteCheck(obj.optString("query"), obj.optBoolean("checked", true)))
                        "note_delete" -> add(ShefAction.NoteDelete(obj.optString("query")))
                        "note_add_section" -> add(ShefAction.NoteAddSection(obj.optString("section")))
                        "note_delete_section" -> add(ShefAction.NoteDeleteSection(obj.optString("section")))
                        "ask_ai_bg" -> add(ShefAction.AskAiBackground(obj.optString("prompt"), obj.optBoolean("include_screen")))
                        "send_prompt_ai_app" -> {
                            val pkg = obj.optString("package")
                            if (ShefAllowlist.isAiAppAllowed(pkg)) {
                                add(ShefAction.SendPromptToAiApp(pkg, obj.optString("prompt")))
                            } else {
                                add(ShefAction.Reply("Təhlükəsizlik kilidi: \"$pkg\" AI allowlist-də deyil."))
                            }
                        }
                        "reply" -> add(ShefAction.Reply(obj.optString("message")))
                    }
                }
            }
        }.getOrElse {
            listOf(ShefAction.Reply(raw.take(400)))
        }
    }
}
