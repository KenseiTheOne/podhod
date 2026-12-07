package dev.podhod.app.data

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.deviceSettings by preferencesDataStore(name = "device_settings")

/** Settings that stay on this device (not synced): the theme mode. */
class SettingsStore(context: Context) {

    private val dataStore = context.applicationContext.deviceSettings

    /** "system", "dark" or "light"; the UI maps it to its theme enum. */
    val themeMode: Flow<String> = dataStore.data.map { it[THEME_MODE] ?: DEFAULT_THEME_MODE }

    suspend fun setThemeMode(mode: String) {
        dataStore.edit { it[THEME_MODE] = mode }
    }

    companion object {
        const val DEFAULT_THEME_MODE = "dark" // the design defaults to the dark theme
        private val THEME_MODE = stringPreferencesKey("theme_mode")
    }
}
