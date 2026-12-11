package dev.podhod.app.data

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import dev.podhod.app.update.UpdatePrefs
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.deviceSettings by preferencesDataStore(name = "device_settings")

/** Settings that stay on this device (not synced): the theme mode and the updater's memory. */
class SettingsStore(context: Context) : UpdatePrefs {

    private val dataStore = context.applicationContext.deviceSettings

    /** "system", "dark" or "light"; the UI maps it to its theme enum. */
    val themeMode: Flow<String> = dataStore.data.map { it[THEME_MODE] ?: DEFAULT_THEME_MODE }

    suspend fun setThemeMode(mode: String) {
        dataStore.edit { it[THEME_MODE] = mode }
    }

    override suspend fun lastUpdateCheck(): Long = dataStore.data.first()[UPDATE_LAST_CHECK] ?: 0L

    override suspend fun setLastUpdateCheck(millis: Long) {
        dataStore.edit { it[UPDATE_LAST_CHECK] = millis }
    }

    override val dismissedUpdateCode: Flow<Int> = dataStore.data.map { it[UPDATE_DISMISSED_CODE] ?: 0 }

    override suspend fun setDismissedUpdateCode(code: Int) {
        dataStore.edit { it[UPDATE_DISMISSED_CODE] = code }
    }

    override suspend fun cachedUpdate(): String? = dataStore.data.first()[UPDATE_CACHED]

    override suspend fun setCachedUpdate(json: String?) {
        dataStore.edit { if (json == null) it.remove(UPDATE_CACHED) else it[UPDATE_CACHED] = json }
    }

    companion object {
        const val DEFAULT_THEME_MODE = "dark" // the design defaults to the dark theme
        private val THEME_MODE = stringPreferencesKey("theme_mode")
        private val UPDATE_LAST_CHECK = longPreferencesKey("update_last_check")
        private val UPDATE_DISMISSED_CODE = intPreferencesKey("update_dismissed_code")
        private val UPDATE_CACHED = stringPreferencesKey("update_cached")
    }
}
