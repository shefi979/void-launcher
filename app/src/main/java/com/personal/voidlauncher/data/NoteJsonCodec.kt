package com.personal.voidlauncher.data

import org.json.JSONArray
import org.json.JSONObject

object NoteJsonCodec {

    fun sectionsToJson(sections: List<NoteSection>): JSONArray = JSONArray().apply {
        sections.forEach { sec ->
            put(
                JSONObject().apply {
                    put("id", sec.id)
                    put("title", sec.title)
                    put("items", JSONArray().apply {
                        sec.items.forEach { item ->
                            put(
                                JSONObject().apply {
                                    put("id", item.id)
                                    put("type", item.type.name)
                                    put("text", item.text)
                                    put("checked", item.checked)
                                    put("bold", item.style.bold)
                                    put("italic", item.style.italic)
                                    put("underline", item.style.underline)
                                    if (item.style.highlightColorHex != null) {
                                        put("highlight", item.style.highlightColorHex)
                                    }
                                    put("timeMode", item.timeMode.name)
                                    put("alarmHour", item.alarmHour)
                                    put("alarmMinute", item.alarmMinute)
                                    put("timerSeconds", item.timerSeconds)
                                    put("stopwatchElapsedMs", item.stopwatchElapsedMs)
                                }
                            )
                        }
                    })
                }
            )
        }
    }

    fun sectionsFromJson(jsonStr: String?): List<NoteSection> {
        if (jsonStr.isNullOrBlank()) return Note.defaultSections()
        return runCatching {
            val arr = JSONArray(jsonStr)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    val itemsArr = obj.optJSONArray("items") ?: JSONArray()
                    val items = buildList {
                        for (j in 0 until itemsArr.length()) {
                            val itObj = itemsArr.getJSONObject(j)
                            add(
                                NoteItem(
                                    id = itObj.optString("id"),
                                    type = runCatching {
                                        NoteItemType.valueOf(itObj.optString("type", "TASK"))
                                    }.getOrDefault(NoteItemType.TASK),
                                    text = itObj.optString("text", ""),
                                    checked = itObj.optBoolean("checked", false),
                                    style = ItemStyle(
                                        bold = itObj.optBoolean("bold", false),
                                        italic = itObj.optBoolean("italic", false),
                                        underline = itObj.optBoolean("underline", false),
                                        highlightColorHex = itObj.optString("highlight", "").ifBlank { null },
                                    ),
                                    timeMode = runCatching {
                                        TimeBlockMode.valueOf(itObj.optString("timeMode", "ALARM"))
                                    }.getOrDefault(TimeBlockMode.ALARM),
                                    alarmHour = itObj.optInt("alarmHour", 9),
                                    alarmMinute = itObj.optInt("alarmMinute", 0),
                                    timerSeconds = itObj.optInt("timerSeconds", 25 * 60),
                                    stopwatchElapsedMs = itObj.optLong("stopwatchElapsedMs", 0L),
                                )
                            )
                        }
                    }
                    add(
                        NoteSection(
                            id = obj.optString("id"),
                            title = obj.optString("title", "To Do"),
                            items = items,
                        )
                    )
                }
            }.ifEmpty { Note.defaultSections() }
        }.getOrDefault(Note.defaultSections())
    }

    fun strokesToJson(strokes: List<DrawingStroke>): JSONArray = JSONArray().apply {
        strokes.forEach { st ->
            put(
                JSONObject().apply {
                    put("id", st.id)
                    put("colorHex", st.colorHex)
                    put("widthDp", st.widthDp.toDouble())
                    put("isHighlighter", st.isHighlighter)
                    put("points", JSONArray().apply {
                        st.points.forEach { pt ->
                            put(
                                JSONObject().apply {
                                    put("x", pt.x.toDouble())
                                    put("y", pt.y.toDouble())
                                }
                            )
                        }
                    })
                }
            )
        }
    }

    fun strokesFromJson(jsonStr: String?): List<DrawingStroke> {
        if (jsonStr.isNullOrBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(jsonStr)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    val ptsArr = obj.optJSONArray("points") ?: JSONArray()
                    val pts = buildList {
                        for (j in 0 until ptsArr.length()) {
                            val p = ptsArr.getJSONObject(j)
                            add(StrokePoint(p.getDouble("x").toFloat(), p.getDouble("y").toFloat()))
                        }
                    }
                    if (pts.isNotEmpty()) {
                        add(
                            DrawingStroke(
                                id = obj.optString("id"),
                                colorHex = obj.optString("colorHex", "#F4F4F5"),
                                widthDp = obj.optDouble("widthDp", 2.6).toFloat(),
                                isHighlighter = obj.optBoolean("isHighlighter", false),
                                points = pts,
                            )
                        )
                    }
                }
            }
        }.getOrDefault(emptyList())
    }
}
