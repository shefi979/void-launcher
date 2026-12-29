package com.personal.voidlauncher.ui.viewmodel

import android.app.Application
import android.content.BroadcastReceiver
import android.content.Context
import android.hardware.camera2.CameraManager
import android.os.Handler
import android.os.Looper
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.personal.voidlauncher.data.AppInfo
import com.personal.voidlauncher.data.AppRepository
import com.personal.voidlauncher.data.HomeFolder
import com.personal.voidlauncher.data.LauncherPreferences
import com.personal.voidlauncher.data.Note
import com.personal.voidlauncher.data.NotesRepository
import com.personal.voidlauncher.data.RewardItem
import com.personal.voidlauncher.shef.MessageTone
import com.personal.voidlauncher.shef.ShefAction
import com.personal.voidlauncher.shef.ShefActionRouter
import com.personal.voidlauncher.shef.ShefAiBrain
import com.personal.voidlauncher.shef.ShefChatMessage
import com.personal.voidlauncher.shef.ShefContact
import com.personal.voidlauncher.shef.ShefNotesController
import com.personal.voidlauncher.shef.ShefSmartMessageSender
import com.personal.voidlauncher.shef.ShefStepRunner
import com.personal.voidlauncher.shef.SmartMessageDraft
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class LauncherViewModel(application: Application) : AndroidViewModel(application) {

    private val appRepo = AppRepository(application)
    private val notesRepo = NotesRepository(application)
    private val prefs = LauncherPreferences(application)

    private val _allApps = MutableStateFlow<List<AppInfo>>(emptyList())
    val allApps: StateFlow<List<AppInfo>> = _allApps.asStateFlow()

    val pinnedPackages: StateFlow<List<String>> = prefs.pinnedPackages
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val homeFolders: StateFlow<List<HomeFolder>> = prefs.homeFolders
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val pinnedApps: StateFlow<List<AppInfo>> = combine(_allApps, pinnedPackages) { apps, pinned ->
        val byPkg = apps.associateBy { it.packageName }
        pinned.mapNotNull { byPkg[it] }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val stealthMusicEnabled: StateFlow<Boolean> = prefs.stealthMusicEnabled
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)

    val stealthShowMaskedNotif: StateFlow<Boolean> = prefs.stealthShowMaskedNotif
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), true)

    val monochromeFallback: StateFlow<Boolean> = prefs.monochromeFallback
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), true)

    val autoFocusSearch: StateFlow<Boolean> = prefs.autoFocusSearch
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)

    val volumeBarStyle: StateFlow<String> = prefs.volumeBarStyle
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), "vertical_pill")

    val iconStyle: StateFlow<String> = prefs.iconStyle
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), "floating")

    val themePaletteId: StateFlow<String> = prefs.themePaletteId
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), "soft_clay")

    val uiStyle: StateFlow<String> = prefs.uiStyle
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), "relaxed")

    val showLabelsOnHome: StateFlow<Boolean> = prefs.showLabelsOnHome
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), true)

    val notesOrderIds: StateFlow<List<String>> = prefs.notesOrderIds
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val activeNotes: StateFlow<List<Note>> = combine(notesRepo.allNotes, notesOrderIds) { list, orderIds ->
        val active = list.filterNot { it.isTrashed }
        if (orderIds.isEmpty()) {
            active
        } else {
            val rank = orderIds.withIndex().associate { it.value to it.index }
            active.sortedWith(
                compareByDescending<Note> { it.isPinned }
                    .thenBy { rank[it.id] ?: Int.MAX_VALUE }
            )
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val trashedNotes: StateFlow<List<Note>> = notesRepo.allNotes
        .map { list ->
            list.filter { it.isTrashed }.sortedByDescending { it.deletedAt ?: 0L }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val todayProgress: StateFlow<Pair<Int, Int>> = activeNotes
        .map { list ->
            val done = list.sumOf { it.todayCompletedCount().first }
            val total = list.sumOf { it.todayCompletedCount().second }
            done to total
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0 to 0)

    val rewards: StateFlow<List<RewardItem>> = notesRepo.rewards
    val syncStatus: StateFlow<NotesRepository.SyncStatus> = notesRepo.syncStatus

    // --- Shef Hybrid Agent State ---
    val shefGeminiApiKey: StateFlow<String> = prefs.shefGeminiApiKey
        .stateIn(viewModelScope, SharingStarted.Eagerly, "")
    val shefEarbudsName: StateFlow<String> = prefs.shefEarbudsName
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), "")
    val shefEarbudsMaxPercent: StateFlow<Int> = prefs.shefEarbudsMaxPercent
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 45)
    val shefEarbudsLimitEnabled: StateFlow<Boolean> = prefs.shefEarbudsLimitEnabled
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), false)
    val shefContacts: StateFlow<List<ShefContact>> = prefs.shefContacts
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    private val shefNotesController = ShefNotesController(notesRepo)
    private val shefAiBrain = ShefAiBrain(geminiApiKeyProvider = { shefGeminiApiKey.value })
    private val shefRouter = ShefActionRouter(
        context = application,
        notesController = shefNotesController,
        aiBrain = shefAiBrain,
        contactsProvider = { shefContacts.value },
    )

    private val _shefMessages = MutableStateFlow<List<ShefChatMessage>>(emptyList())
    val shefMessages: StateFlow<List<ShefChatMessage>> = _shefMessages.asStateFlow()

    private val _shefPendingAction = MutableStateFlow<ShefAction?>(null)
    val shefPendingAction: StateFlow<ShefAction?> = _shefPendingAction.asStateFlow()

    private val _shefBusy = MutableStateFlow(false)
    val shefBusy: StateFlow<Boolean> = _shefBusy.asStateFlow()

    private val _isFlashlightOn = MutableStateFlow(false)
    val isFlashlightOn: StateFlow<Boolean> = _isFlashlightOn.asStateFlow()

    private val cameraManager: CameraManager? =
        runCatching { application.getSystemService(Context.CAMERA_SERVICE) as CameraManager }.getOrNull()

    private val torchCallback = object : CameraManager.TorchCallback() {
        override fun onTorchModeChanged(cameraId: String, enabled: Boolean) {
            _isFlashlightOn.value = enabled
        }
    }

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    val filteredApps: StateFlow<List<AppInfo>> = combine(_allApps, _searchQuery) { apps, q ->
        val trimmed = q.trim().lowercase()
        if (trimmed.isEmpty()) apps
        else apps.filter { app ->
            val lower = app.label.lowercase()
            val initials = lower.split(" ", "-", "_").filter { it.isNotEmpty() }.joinToString("") { it.first().toString() }
            lower.contains(trimmed) ||
                initials.startsWith(trimmed) ||
                app.packageName.lowercase().contains(trimmed)
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private var packageReceiver: BroadcastReceiver? = null

    init {
        refreshApps()
        viewModelScope.launch { notesRepo.start() }
        packageReceiver = appRepo.registerPackageChangeReceiver { refreshApps() }
        runCatching { cameraManager?.registerTorchCallback(torchCallback, Handler(Looper.getMainLooper())) }
    }

    fun refreshApps() {
        viewModelScope.launch { _allApps.value = appRepo.loadInstalledApps() }
    }

    fun launchApp(packageName: String) {
        appRepo.launchApp(packageName)
    }

    fun updateSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun togglePinned(packageName: String) {
        viewModelScope.launch { prefs.togglePinnedPackage(packageName) }
    }

    // --- Home Screen Folders (App Groups) ---
    fun createFolder(name: String, initialPackages: List<String>) {
        val cleanName = name.trim().ifBlank { "Group" }
        val updated = homeFolders.value + HomeFolder(name = cleanName, packages = initialPackages.distinct())
        viewModelScope.launch { prefs.saveHomeFolders(updated) }
    }

    fun renameFolder(folderId: String, newName: String) {
        val cleanName = newName.trim().ifBlank { "Group" }
        val updated = homeFolders.value.map { if (it.id == folderId) it.copy(name = cleanName) else it }
        viewModelScope.launch { prefs.saveHomeFolders(updated) }
    }

    fun deleteFolder(folderId: String) {
        val updated = homeFolders.value.filterNot { it.id == folderId }
        viewModelScope.launch { prefs.saveHomeFolders(updated) }
    }

    fun toggleAppInFolder(folderId: String, packageName: String) {
        val updated = homeFolders.value.map { folder ->
            if (folder.id != folderId) folder
            else {
                val next = folder.packages.toMutableList()
                if (next.contains(packageName)) next.remove(packageName) else next.add(packageName)
                folder.copy(packages = next)
            }
        }
        viewModelScope.launch { prefs.saveHomeFolders(updated) }
    }

    fun setStealthMusicEnabled(enabled: Boolean) {
        viewModelScope.launch { prefs.setStealthMusicEnabled(enabled) }
    }

    fun setStealthShowMaskedNotif(enabled: Boolean) {
        viewModelScope.launch { prefs.setStealthShowMaskedNotif(enabled) }
    }

    fun setMonochromeFallback(enabled: Boolean) {
        viewModelScope.launch { prefs.setMonochromeFallback(enabled) }
    }

    fun setAutoFocusSearch(enabled: Boolean) {
        viewModelScope.launch { prefs.setAutoFocusSearch(enabled) }
    }

    fun setVolumeBarStyle(style: String) {
        viewModelScope.launch { prefs.setVolumeBarStyle(style) }
    }

    fun setIconStyle(style: String) {
        viewModelScope.launch { prefs.setIconStyle(style) }
    }

    fun setThemePaletteId(id: String) {
        viewModelScope.launch { prefs.setThemePaletteId(id) }
    }

    fun setUiStyle(style: String) {
        viewModelScope.launch { prefs.setUiStyle(style) }
    }

    fun setShowLabelsOnHome(enabled: Boolean) {
        viewModelScope.launch { prefs.setShowLabelsOnHome(enabled) }
    }

    // --- Notes & Trash ---
    fun saveNote(note: Note) {
        viewModelScope.launch { notesRepo.upsertNote(note) }
    }

    fun moveToTrash(note: Note) {
        viewModelScope.launch { notesRepo.moveToTrash(note) }
    }

    fun restoreFromTrash(note: Note) {
        viewModelScope.launch { notesRepo.restoreFromTrash(note) }
    }

    fun deleteForever(noteId: String) {
        viewModelScope.launch { notesRepo.deleteForever(noteId) }
    }

    fun emptyTrash() {
        viewModelScope.launch { notesRepo.emptyTrash() }
    }

    fun togglePinNote(note: Note) {
        viewModelScope.launch { notesRepo.togglePin(note) }
    }

    fun saveNotesOrder(orderedIds: List<String>) {
        viewModelScope.launch { prefs.saveNotesOrder(orderedIds) }
    }

    // --- Rewards ---
    fun saveReward(reward: RewardItem) {
        viewModelScope.launch { notesRepo.upsertReward(reward) }
    }

    fun toggleClaimReward(reward: RewardItem) {
        viewModelScope.launch { notesRepo.toggleClaimReward(reward) }
    }

    fun deleteReward(rewardId: String) {
        viewModelScope.launch { notesRepo.deleteReward(rewardId) }
    }

    // --- Shef Actions ---
    fun addShefContact(contact: ShefContact) {
        val updated = shefContacts.value + contact
        viewModelScope.launch { prefs.saveShefContacts(updated) }
    }

    fun deleteShefContact(contactId: String) {
        val updated = shefContacts.value.filterNot { it.id == contactId }
        viewModelScope.launch { prefs.saveShefContacts(updated) }
    }

    fun toggleFlashlight() {
        val next = !_isFlashlightOn.value
        viewModelScope.launch {
            val res = shefRouter.execute(ShefAction.SetFlashlight(next), confirmed = true)
            if (res.ok) _isFlashlightOn.value = next
            _shefMessages.value = _shefMessages.value + ShefChatMessage(isUser = false, text = res.message, isError = !res.ok)
        }
    }

    fun selectShefMessageTone(messageId: Long, tone: MessageTone) {
        _shefMessages.value = _shefMessages.value.map { msg ->
            if (msg.id == messageId && msg.messageDraft != null) {
                msg.copy(messageDraft = msg.messageDraft.copy(selectedTone = tone))
            } else msg
        }
    }

    fun openShefDraftPrefilled(draft: SmartMessageDraft) {
        val res = ShefSmartMessageSender.openPrefilled(getApplication(), draft)
        _shefMessages.value = _shefMessages.value + ShefChatMessage(isUser = false, text = res.message, isError = !res.ok)
    }

    fun sendShefDraftDirect(draft: SmartMessageDraft) {
        val res = ShefSmartMessageSender.sendDirectViaReply(getApplication(), draft)
        _shefMessages.value = _shefMessages.value + ShefChatMessage(isUser = false, text = res.message, isError = !res.ok)
    }

    fun sendShefCommand(rawInput: String) {
        val text = rawInput.trim()
        if (text.isEmpty() || _shefBusy.value) return
        _shefMessages.value = _shefMessages.value + ShefChatMessage(isUser = true, text = text)
        _shefPendingAction.value = null
        _shefBusy.value = true
        viewModelScope.launch {
            runCatching { shefRouter.handleCommand(text) }
                .onSuccess { results ->
                    val newMsgs = results.map {
                        ShefChatMessage(
                            isUser = false,
                            text = it.message,
                            isError = !it.ok,
                            messageDraft = it.messageDraft,
                        )
                    }
                    _shefMessages.value = _shefMessages.value + newMsgs
                    _shefPendingAction.value = results.firstOrNull { it.needsConfirmation && it.pendingAction != null }?.pendingAction
                }
                .onFailure { err ->
                    _shefMessages.value = _shefMessages.value + ShefChatMessage(
                        isUser = false,
                        text = "Xəta: ${err.message ?: "bilinməyən xəta"}",
                        isError = true,
                    )
                }
            _shefBusy.value = false
        }
    }

    fun confirmPendingShefAction() {
        val pending = _shefPendingAction.value ?: return
        _shefPendingAction.value = null
        _shefBusy.value = true
        viewModelScope.launch {
            val res = shefRouter.execute(pending, confirmed = true)
            _shefMessages.value = _shefMessages.value + ShefChatMessage(isUser = false, text = res.message, isError = !res.ok)
            _shefBusy.value = false
        }
    }

    fun cancelPendingShefAction() {
        _shefPendingAction.value = null
        _shefMessages.value = _shefMessages.value + ShefChatMessage(isUser = false, text = "Ləğv edildi.")
    }

    fun emergencyStopShef() {
        ShefStepRunner.stop()
        _shefPendingAction.value = null
        _shefBusy.value = false
        _shefMessages.value = _shefMessages.value + ShefChatMessage(isUser = false, text = "STOP: bütün addımlar dayandırıldı.")
    }

    fun saveShefApiKey(key: String) {
        viewModelScope.launch { prefs.setShefGeminiApiKey(key) }
    }

    fun saveShefEarbudsConfig(enabled: Boolean, nameSubstring: String, maxPercent: Int) {
        viewModelScope.launch { prefs.setShefEarbudsConfig(enabled, nameSubstring, maxPercent) }
    }

    override fun onCleared() {
        notesRepo.stop()
        runCatching { cameraManager?.unregisterTorchCallback(torchCallback) }
        packageReceiver?.let {
            runCatching { getApplication<Application>().unregisterReceiver(it) }
        }
        super.onCleared()
    }
}
