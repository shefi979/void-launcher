package com.personal.voidlauncher.shef

import com.personal.voidlauncher.data.Note
import com.personal.voidlauncher.data.NoteItem
import com.personal.voidlauncher.data.NoteItemType
import com.personal.voidlauncher.data.NoteSection
import com.personal.voidlauncher.data.NotesRepository

/**
 * Birbaşa VoidLauncher-in mövcud NotesRepository-si ilə işləyir (100% oflayn + sürətli).
 */
class ShefNotesController(private val notesRepo: NotesRepository) {

    suspend fun addTask(text: String, sectionTitle: String = "Today"): ShefResult {
        val clean = text.trim()
        if (clean.isEmpty()) return ShefResult(false, "Boş qeyd əlavə edilmədi.")

        val active = notesRepo.allNotes.value.filterNot { it.isTrashed }
        val targetNote = active.firstOrNull { it.isPinned } ?: active.firstOrNull()

        if (targetNote == null) {
            val newNote = Note(
                title = "Shef Notes",
                isPinned = true,
                sections = Note.defaultSections().map { sec ->
                    if (sec.title.equals(sectionTitle, ignoreCase = true)) {
                        sec.copy(items = listOf(NoteItem(type = NoteItemType.TASK, text = clean)))
                    } else {
                        sec
                    }
                },
            )
            notesRepo.upsertNote(newNote)
            return ShefResult(true, "Yeni not yaradıldı və əlavə edildi: \"$clean\"")
        }

        val hasSection = targetNote.sections.any { it.title.equals(sectionTitle, ignoreCase = true) }
        val updatedSections = if (hasSection) {
            targetNote.sections.map { sec ->
                if (sec.title.equals(sectionTitle, ignoreCase = true)) {
                    val cleanedItems = sec.items.filterNot { it.type == NoteItemType.TASK && it.text.isBlank() }
                    sec.copy(items = cleanedItems + NoteItem(type = NoteItemType.TASK, text = clean))
                } else {
                    sec
                }
            }
        } else {
            targetNote.sections + NoteSection(
                title = sectionTitle,
                items = listOf(NoteItem(type = NoteItemType.TASK, text = clean)),
            )
        }

        notesRepo.upsertNote(targetNote.copy(sections = updatedSections))
        return ShefResult(true, "$sectionTitle bölməsinə əlavə olundu: \"$clean\"")
    }

    suspend fun setCheckedByQuery(query: String, checked: Boolean): ShefResult {
        val active = notesRepo.allNotes.value.filterNot { it.isTrashed }
        data class ItemRef(val note: Note, val sectionId: String, val item: NoteItem)

        val allItems = active.flatMap { note ->
            note.sections.flatMap { sec ->
                sec.items
                    .filter { it.type == NoteItemType.TASK && it.text.isNotBlank() }
                    .map { item -> ItemRef(note, sec.id, item) }
            }
        }

        val match = ShefFuzzyMatcher.bestMatch(query, allItems, threshold = 0.45) { it.item.text }
            ?: return ShefResult(false, "Bu məzmuna uyğun task tapılmadı: \"$query\"")

        val updatedSections = match.note.sections.map { sec ->
            if (sec.id != match.sectionId) sec
            else sec.copy(
                items = sec.items.map { item ->
                    if (item.id == match.item.id) item.copy(checked = checked) else item
                }
            )
        }
        notesRepo.upsertNote(match.note.copy(sections = updatedSections))
        val state = if (checked) "işarələndi" else "işarəsi götürüldü"
        return ShefResult(true, "\"${match.item.text}\" $state.")
    }

    suspend fun deleteByQuery(query: String, confirmed: Boolean): ShefResult {
        val active = notesRepo.allNotes.value.filterNot { it.isTrashed }
        val noteMatch = ShefFuzzyMatcher.bestMatch(query, active, threshold = 0.55) {
            it.title.ifBlank { it.previewText() }
        } ?: return ShefResult(false, "Silmək üçün uyğun not tapılmadı: \"$query\"")

        val displayTitle = noteMatch.title.ifBlank { noteMatch.previewText().take(40) }
        if (!confirmed) {
            return ShefResult(
                ok = true,
                message = "\"$displayTitle\" notunu zibil qutusuna atmağa əminsən?",
                needsConfirmation = true,
                pendingAction = ShefAction.NoteDelete(displayTitle, confirmRequired = false),
            )
        }
        notesRepo.moveToTrash(noteMatch)
        return ShefResult(true, "\"$displayTitle\" zibil qutusuna atıldı (30 gün saxlanılır).")
    }

    suspend fun addSection(sectionTitle: String): ShefResult {
        val clean = sectionTitle.trim().replaceFirstChar { it.uppercase() }
        if (clean.isEmpty()) return ShefResult(false, "Blok adı boş ola bilməz.")

        val active = notesRepo.allNotes.value.filterNot { it.isTrashed }
        val targetNote = active.firstOrNull { it.isPinned } ?: active.firstOrNull()
            ?: return addTask("", clean)

        if (targetNote.sections.any { it.title.equals(clean, ignoreCase = true) }) {
            return ShefResult(false, "\"$clean\" bloku artıq mövcuddur.")
        }

        val updated = targetNote.copy(
            sections = targetNote.sections + NoteSection(
                title = clean,
                items = listOf(NoteItem(type = NoteItemType.TASK, text = "")),
            ),
        )
        notesRepo.upsertNote(updated)
        return ShefResult(true, "Yeni blok əlavə olundu: \"$clean\"")
    }

    suspend fun deleteSectionByQuery(query: String, confirmed: Boolean): ShefResult {
        val active = notesRepo.allNotes.value.filterNot { it.isTrashed }
        val targetNote = active.firstOrNull { it.isPinned } ?: active.firstOrNull()
            ?: return ShefResult(false, "Aktiv not tapılmadı.")

        val sectionMatch = ShefFuzzyMatcher.bestMatch(query, targetNote.sections, threshold = 0.50) { it.title }
            ?: return ShefResult(false, "\"$query\" adlı blok tapılmadı.")

        if (!confirmed) {
            return ShefResult(
                ok = true,
                message = "\"${sectionMatch.title}\" blokunu silməyə əminsən?",
                needsConfirmation = true,
                pendingAction = ShefAction.NoteDeleteSection(sectionMatch.title, confirmRequired = false),
            )
        }
        val updated = targetNote.copy(sections = targetNote.sections.filterNot { it.id == sectionMatch.id })
        notesRepo.upsertNote(updated)
        return ShefResult(true, "\"${sectionMatch.title}\" bloku silindi.")
    }

    fun listTodaySummary(): ShefResult {
        val active = notesRepo.allNotes.value.filterNot { it.isTrashed }
        val targetNote = active.firstOrNull { it.isPinned } ?: active.firstOrNull()
            ?: return ShefResult(true, "Aktiv not tapılmadı.")

        val todaySection = targetNote.sections.firstOrNull {
            it.title.equals("Today", ignoreCase = true) || it.title.equals("Bu gün", ignoreCase = true)
        }
        val todayTasks = todaySection?.items
            ?.filter { it.type == NoteItemType.TASK && it.text.isNotBlank() }
            .orEmpty()

        val sourceLabel: String
        val tasks: List<NoteItem>
        if (todayTasks.isNotEmpty()) {
            sourceLabel = todaySection?.title ?: "Today"
            tasks = todayTasks
        } else {
            sourceLabel = "Bütün tapşırıqlar"
            tasks = targetNote.sections.flatMap { sec ->
                sec.items.filter { it.type == NoteItemType.TASK && it.text.isNotBlank() }
            }
        }

        if (tasks.isEmpty()) {
            return ShefResult(true, "Hazırda aktiv tapşırıq yoxdur.")
        }

        val done = tasks.count { it.checked }
        val remaining = tasks.size - done
        val preview = tasks.take(8).joinToString("\n") { item ->
            val mark = if (item.checked) "✓" else "•"
            "$mark ${item.text}"
        }
        val extra = if (tasks.size > 8) "\n… (+${tasks.size - 8} tapşırıq)" else ""
        return ShefResult(
            true,
            "$sourceLabel ($remaining qalıb / $done bitib):\n$preview$extra",
        )
    }
}
