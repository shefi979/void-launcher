package com.personal.voidlauncher.shef

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

class ShefAiBrain(
    private val geminiApiKeyProvider: () -> String,
    private val model: String = "gemini-2.5-flash",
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
        - {"type":"note_add","text":"...","section":"Today"|"Tomorrow"|"To Do"}
        - {"type":"note_check","query":"...","checked":true|false}
        - {"type":"note_delete","query":"..."}
        - {"type":"note_add_section","section":"..."}
        - {"type":"note_delete_section","section":"..."}
        - {"type":"ask_ai_bg","prompt":"...","include_screen":true|false}
        - {"type":"send_prompt_ai_app","package":"com.google.android.apps.bard"|"com.anthropic.claude","prompt":"..."}
        - {"type":"reply","message":"short Azerbaijani reply"}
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

        val raw = callGemini(apiKey, combined) ?: return listOf(
            ShefAction.Reply("Gemini API ilə əlaqə alınmadı (internet yoxdur və ya açar səhvdir).")
        )
        return parseActionsJson(raw)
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
        return callGemini(apiKey, body) ?: "Cavab alınmadı (internet bağlantısını yoxla)."
    }

    private suspend fun callGemini(apiKey: String, prompt: String): String? = withContext(Dispatchers.IO) {
        runCatching {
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
            val responseText = stream?.bufferedReader()?.use { it.readText() } ?: return@runCatching null
            if (code !in 200..299) return@runCatching null

            JSONObject(responseText)
                .optJSONArray("candidates")
                ?.optJSONObject(0)
                ?.optJSONObject("content")
                ?.optJSONArray("parts")
                ?.optJSONObject(0)
                ?.optString("text")
        }.getOrNull()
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
