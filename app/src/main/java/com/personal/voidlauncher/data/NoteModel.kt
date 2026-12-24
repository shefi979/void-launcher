package com.personal.voidlauncher.data

import java.util.UUID

/**
 * Rich text formatting flags for a note row/item.
 * Stored per-item for instant, frictionless one-tap Bold / Italic / Underline / Highlight.
 */
data class ItemStyle(
    val bold: Boolean = false,
    val italic: Boolean = false,
    val underline: Boolean = false,
    val highlightColorHex: String? = null, // e.g. "#4DFFE066" for warm yellow highlight
)

enum class NoteItemType { TASK, TIME }
enum class TimeBlockMode { ALARM, TIMER, STOPWATCH }

data class NoteItem(
    val id: String = UUID.randomUUID().toString(),
    val type: NoteItemType = NoteItemType.TASK,
    val text: String = "",
    val checked: Boolean = false,
    val style: ItemStyle = ItemStyle(),
    // Time block fields (used when type == TIME)
    val timeMode: TimeBlockMode = TimeBlockMode.ALARM,
    val alarmHour: Int = 9,
    val alarmMinute: Int = 0,
    val timerSeconds: Int = 25 * 60, // default 25m focus timer
    val stopwatchElapsedMs: Long = 0L,
)

data class NoteSection(
    val id: String = UUID.randomUUID().toString(),
    val title: String,
    val items: List<NoteItem> = emptyList(),
)

data class StrokePoint(
    val x: Float, // normalized 0f..1f across canvas width
    val y: Float, // normalized 0f..1f across canvas height
)

data class DrawingStroke(
    val id: String = UUID.randomUUID().toString(),
    val colorHex: String = "#F4F4F5",
    val widthDp: Float = 2.6f,
    val isHighlighter: Boolean = false,
    val points: List<StrokePoint> = emptyList(),
)

/**
 * Full-featured Note sheet:
 * - Default 3 sections on every new sheet: Today, Tomorrow, To Do
 * - Rich text flags (Bold / Italic / Underline / Highlight)
 * - Draggable/insertable Time Blocks (Alarm / Timer / Stopwatch)
 * - Freehand Drawing strokes drawn directly over text
 * - Soft-delete Trash bin (auto-expires after 30 days)
 */
data class Note(
    val id: String = UUID.randomUUID().toString(),
    val title: String = "",
    val content: String = "", // kept for backwards compatibility & Firestore summary
    val tags: List<String> = emptyList(),
    val isPinned: Boolean = false,
    val sections: List<NoteSection> = defaultSections(),
    val drawingStrokes: List<DrawingStroke> = emptyList(),
    val deletedAt: Long? = null,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
) {
    val isTrashed: Boolean get() = deletedAt != null

    fun daysLeftInTrash(now: Long = System.currentTimeMillis()): Int {
        val d = deletedAt ?: return 30
        val elapsed = (now - d).coerceAtLeast(0L)
        val remainingMs = (TRASH_RETENTION_MS - elapsed).coerceAtLeast(0L)
        return ((remainingMs + DAY_MS - 1L) / DAY_MS).toInt().coerceIn(0, 30)
    }

    fun todayCompletedCount(): Pair<Int, Int> {
        val todayTasks = sections
            .firstOrNull { it.title.equals("Today", ignoreCase = true) }
            ?.items
            ?.filter { it.type == NoteItemType.TASK && it.text.isNotBlank() }
            .orEmpty()
        return todayTasks.count { it.checked } to todayTasks.size
    }

    fun previewText(): String {
        val fromSections = sections.flatMap { sec ->
            sec.items.filter { it.text.isNotBlank() }.map { item ->
                when {
                    item.type == NoteItemType.TIME -> {
                        val badge = when (item.timeMode) {
                            TimeBlockMode.ALARM -> String.format("%02d:%02d", item.alarmHour, item.alarmMinute)
                            TimeBlockMode.TIMER -> "${item.timerSeconds / 60}m"
                            TimeBlockMode.STOPWATCH -> "SW"
                        }
                        "[$badge] ${item.text}"
                    }
                    item.checked -> "☑ ${item.text}"
                    else -> "☐ ${item.text}"
                }
            }
        }
        return if (fromSections.isNotEmpty()) {
            fromSections.take(3).joinToString("\n")
        } else {
            content
        }
    }

    fun toFirestoreMap(): Map<String, Any?> = mapOf(
        "id" to id,
        "title" to title,
        "content" to previewText(),
        "tags" to tags,
        "isPinned" to isPinned,
        "deletedAt" to deletedAt,
        "createdAt" to createdAt,
        "updatedAt" to updatedAt,
        "sectionsJson" to NoteJsonCodec.sectionsToJson(sections).toString(),
        "drawingJson" to NoteJsonCodec.strokesToJson(drawingStrokes).toString(),
    )

    companion object {
        const val DAY_MS = 24L * 60L * 60L * 1000L
        const val TRASH_RETENTION_MS = 30L * DAY_MS

        fun defaultSections(): List<NoteSection> = listOf(
            NoteSection(title = "Today", items = listOf(NoteItem(type = NoteItemType.TASK, text = ""))),
            NoteSection(title = "Tomorrow", items = listOf(NoteItem(type = NoteItemType.TASK, text = ""))),
            NoteSection(title = "To Do", items = listOf(NoteItem(type = NoteItemType.TASK, text = ""))),
        )
    }
}

/**
 * Assistant-paired Reward System item.
 * Tracks what you earn after finishing Today's tasks or self-study sessions.
 */
data class RewardItem(
    val id: String = UUID.randomUUID().toString(),
    val condition: String,
    val rewardTitle: String,
    val requiredTodayTasks: Int = 1,
    val isClaimed: Boolean = false,
    val assistantNote: String = "",
    val createdAt: Long = System.currentTimeMillis(),
)
