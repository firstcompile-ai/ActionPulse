package com.actionpulse.app.core.storage

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "actionpulse_prefs")

enum class ThemeMode(val label: String) {
    DARK("OLED Dark"),
    LIGHT("Sapphire Light"),
    SYSTEM("System")
}

data class AppPreferences(
    val themeMode: ThemeMode = ThemeMode.DARK,
    val autoPollEnabled: Boolean = true,
    val selectedRepoFullName: String? = null,
    val oauthClientId: String = "",
    val cachedUserLogin: String = "",
    val cachedUserName: String = "",
    val cachedUserAvatarUrl: String = ""
)

class PreferencesStore(private val context: Context) {
    private object Keys {
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val AUTO_POLL_ENABLED = booleanPreferencesKey("auto_poll_enabled")
        val SELECTED_REPO = stringPreferencesKey("selected_repo_full_name")
        val OAUTH_CLIENT_ID = stringPreferencesKey("oauth_client_id")
        val USER_LOGIN = stringPreferencesKey("user_login")
        val USER_NAME = stringPreferencesKey("user_name")
        val USER_AVATAR = stringPreferencesKey("user_avatar_url")
    }

    val preferences: Flow<AppPreferences> = context.dataStore.data.map { prefs ->
        val rawTheme = prefs[Keys.THEME_MODE] ?: ThemeMode.DARK.name
        val theme = runCatching { ThemeMode.valueOf(rawTheme) }.getOrDefault(ThemeMode.DARK)
        AppPreferences(
            themeMode = theme,
            autoPollEnabled = prefs[Keys.AUTO_POLL_ENABLED] ?: true,
            selectedRepoFullName = prefs[Keys.SELECTED_REPO],
            oauthClientId = prefs[Keys.OAUTH_CLIENT_ID] ?: "",
            cachedUserLogin = prefs[Keys.USER_LOGIN] ?: "",
            cachedUserName = prefs[Keys.USER_NAME] ?: "",
            cachedUserAvatarUrl = prefs[Keys.USER_AVATAR] ?: ""
        )
    }

    suspend fun setThemeMode(mode: ThemeMode) {
        context.dataStore.edit { it[Keys.THEME_MODE] = mode.name }
    }

    suspend fun setAutoPollEnabled(enabled: Boolean) {
        context.dataStore.edit { it[Keys.AUTO_POLL_ENABLED] = enabled }
    }

    suspend fun setSelectedRepo(fullName: String?) {
        context.dataStore.edit {
            if (fullName.isNullOrBlank()) it.remove(Keys.SELECTED_REPO)
            else it[Keys.SELECTED_REPO] = fullName
        }
    }

    suspend fun setOAuthClientId(clientId: String) {
        context.dataStore.edit { it[Keys.OAUTH_CLIENT_ID] = clientId.trim() }
    }

    suspend fun saveUserProfile(login: String, name: String, avatarUrl: String) {
        context.dataStore.edit {
            it[Keys.USER_LOGIN] = login
            it[Keys.USER_NAME] = name
            it[Keys.USER_AVATAR] = avatarUrl
        }
    }

    suspend fun clearSessionData() {
        context.dataStore.edit {
            it.remove(Keys.SELECTED_REPO)
            it.remove(Keys.USER_LOGIN)
            it.remove(Keys.USER_NAME)
            it.remove(Keys.USER_AVATAR)
        }
    }
}
