package com.personal.voidlauncher.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.personal.voidlauncher.config.CustomIconConfig
import com.personal.voidlauncher.shef.ShefContact
import com.personal.voidlauncher.shef.ShefContactCodec
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "void_launcher_prefs")

class LauncherPreferences(private val context: Context) {

    private object Keys {
        val STEALTH_MUSIC_ENABLED = booleanPreferencesKey("stealth_music_enabled")
        val STEALTH_SHOW_MASKED_NOTIF = booleanPreferencesKey("stealth_show_masked_notif")
        val MONOCHROME_FALLBACK = booleanPreferencesKey("monochrome_fallback")
        val AUTO_FOCUS_SEARCH = booleanPreferencesKey("auto_focus_search")
        val SHOW_LABELS_HOME = booleanPreferencesKey("show_labels_home")
        val THEME_PALETTE_ID = stringPreferencesKey("theme_palette_id")
        val UI_STYLE = stringPreferencesKey("ui_style")
        val VOLUME_BAR_STYLE = stringPreferencesKey("volume_bar_style")
        val ICON_STYLE = stringPreferencesKey("icon_style")
        val PINNED_PACKAGES = stringSetPreferencesKey("pinned_packages")
        val CUSTOM_PINNED_ORDER = stringPreferencesKey("custom_pinned_order")
        val HOME_FOLDERS_JSON = stringPreferencesKey("home_folders_json")
        val NOTES_ORDER_IDS = stringPreferencesKey("notes_order_ids")
        val SHEF_GEMINI_API_KEY = stringPreferencesKey("shef_gemini_api_key")
        val SHEF_EARBUDS_NAME = stringPreferencesKey("shef_earbuds_name")
        val SHEF_EARBUDS_MAX_PCT = intPreferencesKey("shef_earbuds_max_pct")
        val SHEF_EARBUDS_LIMIT_ENABLED = booleanPreferencesKey("shef_earbuds_limit_enabled")
        val SHEF_CONTACTS_JSON = stringPreferencesKey("shef_contacts_json")
    }

    val stealthMusicEnabled: Flow<Boolean> = context.dataStore.data
        .map { it[Keys.STEALTH_MUSIC_ENABLED] ?: false }

    val stealthShowMaskedNotif: Flow<Boolean> = context.dataStore.data
        .map { it[Keys.STEALTH_SHOW_MASKED_NOTIF] ?: true }

    val monochromeFallback: Flow<Boolean> = context.dataStore.data
        .map { it[Keys.MONOCHROME_FALLBACK] ?: true }

    val autoFocusSearch: Flow<Boolean> = context.dataStore.data
        .map { it[Keys.AUTO_FOCUS_SEARCH] ?: false }

    val volumeBarStyle: Flow<String> = context.dataStore.data
        .map { it[Keys.VOLUME_BAR_STYLE] ?: "vertical_pill" }

    val iconStyle: Flow<String> = context.dataStore.data
        .map { it[Keys.ICON_STYLE] ?: "floating" }

    val themePaletteId: Flow<String> = context.dataStore.data
        .map { it[Keys.THEME_PALETTE_ID] ?: "soft_clay" }

    val uiStyle: Flow<String> = context.dataStore.data
        .map { it[Keys.UI_STYLE] ?: "relaxed" }

    val showLabelsOnHome: Flow<Boolean> = context.dataStore.data
        .map { it[Keys.SHOW_LABELS_HOME] ?: true }

    val homeFolders: Flow<List<HomeFolder>> = context.dataStore.data
        .map { HomeFolderCodec.decode(it[Keys.HOME_FOLDERS_JSON]) }

    val notesOrderIds: Flow<List<String>> = context.dataStore.data
        .map { prefs -> prefs[Keys.NOTES_ORDER_IDS]?.split(",")?.filter { it.isNotBlank() }.orEmpty() }

    val shefGeminiApiKey: Flow<String> = context.dataStore.data
        .map { it[Keys.SHEF_GEMINI_API_KEY] ?: "" }

    val shefEarbudsName: Flow<String> = context.dataStore.data
        .map { it[Keys.SHEF_EARBUDS_NAME] ?: "" }

    val shefEarbudsMaxPercent: Flow<Int> = context.dataStore.data
        .map { (it[Keys.SHEF_EARBUDS_MAX_PCT] ?: 45).coerceIn(5, 100) }

    val shefEarbudsLimitEnabled: Flow<Boolean> = context.dataStore.data
        .map { it[Keys.SHEF_EARBUDS_LIMIT_ENABLED] ?: false }

    val shefContacts: Flow<List<ShefContact>> = context.dataStore.data
        .map { ShefContactCodec.decode(it[Keys.SHEF_CONTACTS_JSON]) }

    val pinnedPackages: Flow<List<String>> = context.dataStore.data
        .map { prefs ->
            val ordered = prefs[Keys.CUSTOM_PINNED_ORDER]
            when {
                ordered != null -> ordered.split(",").filter { it.isNotBlank() }
                prefs[Keys.PINNED_PACKAGES] != null -> prefs[Keys.PINNED_PACKAGES]!!.toList()
                else -> CustomIconConfig.defaultPinnedPackages
            }
        }

    suspend fun setStealthMusicEnabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.STEALTH_MUSIC_ENABLED] = enabled }
    }

    suspend fun setStealthShowMaskedNotif(enabled: Boolean) {
        context.dataStore.edit { it[Keys.STEALTH_SHOW_MASKED_NOTIF] = enabled }
    }

    suspend fun setMonochromeFallback(enabled: Boolean) {
        context.dataStore.edit { it[Keys.MONOCHROME_FALLBACK] = enabled }
    }

    suspend fun setAutoFocusSearch(enabled: Boolean) {
        context.dataStore.edit { it[Keys.AUTO_FOCUS_SEARCH] = enabled }
    }

    suspend fun setVolumeBarStyle(style: String) {
        context.dataStore.edit { it[Keys.VOLUME_BAR_STYLE] = style }
    }

    suspend fun setIconStyle(style: String) {
        context.dataStore.edit { it[Keys.ICON_STYLE] = style }
    }

    suspend fun setThemePaletteId(id: String) {
        context.dataStore.edit { it[Keys.THEME_PALETTE_ID] = id }
    }

    suspend fun setUiStyle(style: String) {
        context.dataStore.edit { it[Keys.UI_STYLE] = style }
    }

    suspend fun setShowLabelsOnHome(enabled: Boolean) {
        context.dataStore.edit { it[Keys.SHOW_LABELS_HOME] = enabled }
    }

    suspend fun saveHomeFolders(folders: List<HomeFolder>) {
        context.dataStore.edit { it[Keys.HOME_FOLDERS_JSON] = HomeFolderCodec.encode(folders) }
    }

    suspend fun saveNotesOrder(ids: List<String>) {
        context.dataStore.edit { it[Keys.NOTES_ORDER_IDS] = ids.distinct().joinToString(",") }
    }

    suspend fun setShefGeminiApiKey(key: String) {
        context.dataStore.edit { it[Keys.SHEF_GEMINI_API_KEY] = key.trim() }
    }

    suspend fun setShefEarbudsConfig(enabled: Boolean, nameSubstring: String, maxPercent: Int) {
        context.dataStore.edit {
            it[Keys.SHEF_EARBUDS_LIMIT_ENABLED] = enabled
            it[Keys.SHEF_EARBUDS_NAME] = nameSubstring.trim()
            it[Keys.SHEF_EARBUDS_MAX_PCT] = maxPercent.coerceIn(5, 100)
        }
    }

    suspend fun saveShefContacts(contacts: List<ShefContact>) {
        context.dataStore.edit { it[Keys.SHEF_CONTACTS_JSON] = ShefContactCodec.encode(contacts) }
    }

    suspend fun togglePinnedPackage(packageName: String) {
        context.dataStore.edit { prefs ->
            val current = (prefs[Keys.CUSTOM_PINNED_ORDER]
                ?.split(",")
                ?.filter { it.isNotBlank() }
                ?: CustomIconConfig.defaultPinnedPackages).toMutableList()
            if (current.contains(packageName)) {
                current.remove(packageName)
            } else {
                current.add(packageName)
            }
            prefs[Keys.CUSTOM_PINNED_ORDER] = current.joinToString(",")
        }
    }
}
