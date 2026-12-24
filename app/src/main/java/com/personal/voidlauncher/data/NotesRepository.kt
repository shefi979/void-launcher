package com.personal.voidlauncher.data

import android.content.Context
import android.util.Log
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.Query
import com.personal.voidlauncher.VoidLauncherApp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * Offline-first Notes + Trash (30d) + Rewards repository.
 * - Automatically migrates any existing v1 notes from `void_notes_local.json` into the new
 *   3-section format (Today / Tomorrow / To Do) with zero data loss.
 * - Auto-purges trashed notes older than 30 days.
 * - Syncs to Firestore (persistentLocalCache) when `app/google-services.json` is configured.
 */
class NotesRepository(private val context: Context) {

    private val legacyV1File = File(context.filesDir, "void_notes_local.json")
    private val legacyBackupFile = File(context.filesDir, "void_notes_v1_backup.json")
    private val v2NotesFile = File(context.filesDir, "void_notes_v2.json")
    private val rewardsFile = File(context.filesDir, "void_rewards.json")

    private val isFirebaseEnabled: Boolean
        get() = (context.applicationContext as? VoidLauncherApp)?.isFirebaseReady == true

    private val _allNotes = MutableStateFlow<List<Note>>(emptyList())
    val allNotes: StateFlow<List<Note>> = _allNotes.asStateFlow()

    private val _rewards = MutableStateFlow<List<RewardItem>>(emptyList())
    val rewards: StateFlow<List<RewardItem>> = _rewards.asStateFlow()

    private val _syncStatus = MutableStateFlow(SyncStatus.LOCAL_ONLY)
    val syncStatus: StateFlow<SyncStatus> = _syncStatus.asStateFlow()

    private var firestoreListener: ListenerRegistration? = null

    enum class SyncStatus(val label: String) {
        LOCAL_ONLY("Offline local"),
        CONNECTING("Syncing…"),
        SYNCED("Firestore synced"),
        ERROR("Offline cache"),
    }

    suspend fun start() {
        // 1. Load v2 notes or auto-migrate v1 notes safely
        val loadedV2 = readV2Notes()
        val now = System.currentTimeMillis()
        val initialNotes = when {
            loadedV2.isNotEmpty() -> loadedV2
            legacyV1File.exists() -> {
                val migrated = migrateLegacyV1Notes()
                if (migrated.isNotEmpty()) {
                    writeV2Notes(migrated)
                    runCatching { legacyV1File.copyTo(legacyBackupFile, overwrite = true) }
                }
                migrated
            }
            else -> listOf(starterNote())
        }

        // Auto-purge Trash older than 30 days
        val cleaned = initialNotes.filter { note ->
            val d = note.deletedAt ?: return@filter true
            (now - d) < Note.TRASH_RETENTION_MS
        }
        _allNotes.value = sortNotes(cleaned)
        if (cleaned.size != initialNotes.size || !v2NotesFile.exists()) {
            writeV2Notes(cleaned)
        }

        // 2. Load rewards (seed practical defaults once)
        val loadedRewards = readRewards()
        if (loadedRewards.isEmpty() && !rewardsFile.exists()) {
            val defaults = defaultRewards()
            _rewards.value = defaults
            writeRewards(defaults)
        } else {
            _rewards.value = loadedRewards
        }

        // 3. Connect Firestore if configured
        if (!isFirebaseEnabled) {
            _syncStatus.value = SyncStatus.LOCAL_ONLY
            return
        }

        _syncStatus.value = SyncStatus.CONNECTING
        try {
            val auth = FirebaseAuth.getInstance()
            val user = auth.currentUser ?: auth.signInAnonymously().await().user
            if (user == null) {
                _syncStatus.value = SyncStatus.ERROR
                return
            }

            val collection = FirebaseFirestore.getInstance()
                .collection("users")
                .document(user.uid)
                .collection("notes")

            firestoreListener?.remove()
            firestoreListener = collection
                .orderBy("updatedAt", Query.Direction.DESCENDING)
                .addSnapshotListener { snapshot, error ->
                    if (error != null) {
                        Log.w(TAG, "Firestore listener error", error)
                        _syncStatus.value = SyncStatus.ERROR
                        return@addSnapshotListener
                    }
                    if (snapshot != null) {
                        val remote = snapshot.documents.mapNotNull { doc ->
                            runCatching {
                                val content = doc.getString("content").orEmpty()
                                val sectionsRaw = doc.getString("sectionsJson")
                                val sections = if (!sectionsRaw.isNullOrBlank()) {
                                    NoteJsonCodec.sectionsFromJson(sectionsRaw)
                                } else {
                                    migrateContentToSections(content)
                                }
                                Note(
                                    id = doc.id,
                                    title = doc.getString("title").orEmpty(),
                                    content = content,
                                    tags = (doc.get("tags") as? List<*>)
                                        ?.mapNotNull { it as? String }
                                        .orEmpty(),
                                    isPinned = doc.getBoolean("isPinned") ?: false,
                                    sections = sections,
                                    drawingStrokes = NoteJsonCodec.strokesFromJson(doc.getString("drawingJson")),
                                    deletedAt = doc.getLong("deletedAt"),
                                    createdAt = doc.getLong("createdAt") ?: System.currentTimeMillis(),
                                    updatedAt = doc.getLong("updatedAt") ?: System.currentTimeMillis(),
                                )
                            }.getOrNull()
                        }
                        if (remote.isNotEmpty()) {
                            val purgeNow = System.currentTimeMillis()
                            val kept = sortNotes(remote.filter {
                                val d = it.deletedAt ?: return@filter true
                                (purgeNow - d) < Note.TRASH_RETENTION_MS
                            })
                            _allNotes.value = kept
                        }
                        _syncStatus.value = SyncStatus.SYNCED
                    }
                }
        } catch (e: Exception) {
            Log.w(TAG, "Firebase init/auth failed; staying on local cache", e)
            _syncStatus.value = SyncStatus.ERROR
        }
    }

    suspend fun upsertNote(note: Note) {
        val updated = note.copy(
            content = note.previewText(),
            updatedAt = System.currentTimeMillis(),
        )
        val next = sortNotes(_allNotes.value.filterNot { it.id == updated.id } + updated)
        _allNotes.value = next
        writeV2Notes(next)

        if (isFirebaseEnabled) {
            val uid = FirebaseAuth.getInstance().currentUser?.uid ?: return
            runCatching {
                FirebaseFirestore.getInstance()
                    .collection("users").document(uid)
                    .collection("notes").document(updated.id)
                    .set(updated.toFirestoreMap())
            }.onFailure { Log.w(TAG, "Firestore upsert failed (cached offline)", it) }
        }
    }

    suspend fun moveToTrash(note: Note) {
        upsertNote(note.copy(isPinned = false, deletedAt = System.currentTimeMillis()))
    }

    suspend fun restoreFromTrash(note: Note) {
        upsertNote(note.copy(deletedAt = null))
    }

    suspend fun deleteForever(noteId: String) {
        val next = _allNotes.value.filterNot { it.id == noteId }
        _allNotes.value = next
        writeV2Notes(next)

        if (isFirebaseEnabled) {
            val uid = FirebaseAuth.getInstance().currentUser?.uid ?: return
            runCatching {
                FirebaseFirestore.getInstance()
                    .collection("users").document(uid)
                    .collection("notes").document(noteId)
                    .delete()
            }.onFailure { Log.w(TAG, "Firestore delete failed", it) }
        }
    }

    suspend fun emptyTrash() {
        val trashedIds = _allNotes.value.filter { it.isTrashed }.map { it.id }
        trashedIds.forEach { deleteForever(it) }
    }

    suspend fun togglePin(note: Note) {
        upsertNote(note.copy(isPinned = !note.isPinned))
    }

    // --- Reward System ---
    suspend fun upsertReward(item: RewardItem) {
        val next = _rewards.value.filterNot { it.id == item.id } + item
        _rewards.value = next
        writeRewards(next)
    }

    suspend fun toggleClaimReward(item: RewardItem) {
        upsertReward(item.copy(isClaimed = !item.isClaimed))
    }

    suspend fun deleteReward(rewardId: String) {
        val next = _rewards.value.filterNot { it.id == rewardId }
        _rewards.value = next
        writeRewards(next)
    }

    fun stop() {
        firestoreListener?.remove()
        firestoreListener = null
    }

    private fun sortNotes(list: List<Note>): List<Note> =
        list.sortedWith(compareByDescending<Note> { it.isPinned }.thenByDescending { it.updatedAt })

    private fun starterNote(): Note = Note(
        title = "Daily Sheet",
        tags = listOf("uni", "code"),
        isPinned = true,
        sections = listOf(
            NoteSection(
                title = "Today",
                items = listOf(
                    NoteItem(type = NoteItemType.TASK, text = "Finish daily study session"),
                    NoteItem(type = NoteItemType.TASK, text = "Try tapping the Clock icon below to add an alarm"),
                )
            ),
            NoteSection(
                title = "Tomorrow",
                items = listOf(
                    NoteItem(type = NoteItemType.TASK, text = "Plan SQL practice"),
                )
            ),
            NoteSection(
                title = "To Do",
                items = listOf(
                    NoteItem(type = NoteItemType.TASK, text = "Tap Draw to sketch right over text"),
                )
            ),
        ),
    )

    private fun defaultRewards(): List<RewardItem> = listOf(
        RewardItem(
            condition = "Finish daily study session",
            rewardTitle = "Watch next episode of The Promised Neverland",
            requiredTodayTasks = 2,
            assistantNote = "Keep it earned—no cliffhanger episode until Today's core tasks are checked.",
        ),
        RewardItem(
            condition = "Lighter day: self-study SQL",
            rewardTitle = "Scroll guilt-free or play with niece & nephew",
            requiredTodayTasks = 1,
            assistantNote = "Even 25m of focused SQL counts on a light day. Set a Clock timer row!",
        ),
    )

    private fun migrateContentToSections(content: String): List<NoteSection> {
        val lines = content.lines().map { it.trim() }.filter { it.isNotEmpty() }
        val todoItems = if (lines.isEmpty()) {
            listOf(NoteItem(type = NoteItemType.TASK, text = ""))
        } else {
            lines.map { line -> NoteItem(type = NoteItemType.TASK, text = line) }
        }
        return listOf(
            NoteSection(title = "Today", items = listOf(NoteItem(type = NoteItemType.TASK, text = ""))),
            NoteSection(title = "Tomorrow", items = listOf(NoteItem(type = NoteItemType.TASK, text = ""))),
            NoteSection(title = "To Do", items = todoItems),
        )
    }

    private suspend fun migrateLegacyV1Notes(): List<Note> = withContext(Dispatchers.IO) {
        runCatching {
            val arr = JSONArray(legacyV1File.readText())
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    val tagsArr = obj.optJSONArray("tags") ?: JSONArray()
                    val tags = buildList {
                        for (j in 0 until tagsArr.length()) add(tagsArr.getString(j))
                    }
                    val content = obj.optString("content", "")
                    add(
                        Note(
                            id = obj.getString("id"),
                            title = obj.optString("title", ""),
                            content = content,
                            tags = tags,
                            isPinned = obj.optBoolean("isPinned", false),
                            sections = migrateContentToSections(content),
                            createdAt = obj.optLong("createdAt", System.currentTimeMillis()),
                            updatedAt = obj.optLong("updatedAt", System.currentTimeMillis()),
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    private suspend fun readV2Notes(): List<Note> = withContext(Dispatchers.IO) {
        if (!v2NotesFile.exists()) return@withContext emptyList()
        runCatching {
            val arr = JSONArray(v2NotesFile.readText())
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.getJSONObject(i)
                    val tagsArr = obj.optJSONArray("tags") ?: JSONArray()
                    val tags = buildList {
                        for (j in 0 until tagsArr.length()) add(tagsArr.getString(j))
                    }
                    val deletedVal = if (obj.isNull("deletedAt")) null else obj.optLong("deletedAt")
                    add(
                        Note(
                            id = obj.getString("id"),
                            title = obj.optString("title", ""),
                            content = obj.optString("content", ""),
                            tags = tags,
                            isPinned = obj.optBoolean("isPinned", false),
                            sections = NoteJsonCodec.sectionsFromJson(obj.optString("sectionsJson")),
                            drawingStrokes = NoteJsonCodec.strokesFromJson(obj.optString("drawingJson")),
                            deletedAt = deletedVal,
                            createdAt = obj.optLong("createdAt", System.currentTimeMillis()),
                            updatedAt = obj.optLong("updatedAt", System.currentTimeMillis()),
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    private suspend fun writeV2Notes(list: List<Note>) = withContext(Dispatchers.IO) {
        runCatching {
            val arr = JSONArray()
            list.forEach { n ->
                arr.put(
                    JSONObject().apply {
                        put("id", n.id)
                        put("title", n.title)
                        put("content", n.content)
                        put("tags", JSONArray(n.tags))
                        put("isPinned", n.isPinned)
                        put("sectionsJson", NoteJsonCodec.sectionsToJson(n.sections).toString())
                        put("drawingJson", NoteJsonCodec.strokesToJson(n.drawingStrokes).toString())
                        if (n.deletedAt != null) put("deletedAt", n.deletedAt) else put("deletedAt", JSONObject.NULL)
                        put("createdAt", n.createdAt)
                        put("updatedAt", n.updatedAt)
                    }
                )
            }
            v2NotesFile.writeText(arr.toString())
        }
    }

    private suspend fun readRewards(): List<RewardItem> = withContext(Dispatchers.IO) {
        if (!rewardsFile.exists()) return@withContext emptyList()
        runCatching {
            val arr = JSONArray(rewardsFile.readText())
            buildList {
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    add(
                        RewardItem(
                            id = o.getString("id"),
                            condition = o.optString("condition", ""),
                            rewardTitle = o.optString("rewardTitle", ""),
                            requiredTodayTasks = o.optInt("requiredTodayTasks", 1),
                            isClaimed = o.optBoolean("isClaimed", false),
                            assistantNote = o.optString("assistantNote", ""),
                            createdAt = o.optLong("createdAt", System.currentTimeMillis()),
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    private suspend fun writeRewards(list: List<RewardItem>) = withContext(Dispatchers.IO) {
        runCatching {
            val arr = JSONArray()
            list.forEach { r ->
                arr.put(
                    JSONObject().apply {
                        put("id", r.id)
                        put("condition", r.condition)
                        put("rewardTitle", r.rewardTitle)
                        put("requiredTodayTasks", r.requiredTodayTasks)
                        put("isClaimed", r.isClaimed)
                        put("assistantNote", r.assistantNote)
                        put("createdAt", r.createdAt)
                    }
                )
            }
            rewardsFile.writeText(arr.toString())
        }
    }

    companion object {
        private const val TAG = "NotesRepository"
    }
}
