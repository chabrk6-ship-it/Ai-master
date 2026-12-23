package com.example.core

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore by preferencesDataStore(name = "ai_master_prefs")

class PreferencesManager(private val context: Context) {
    private val keyLanguage = stringPreferencesKey("language_code")
    private val keyTheme = stringPreferencesKey("theme_mode")

    val languageFlow: Flow<String> = context.dataStore.data.map { prefs ->
        val raw = prefs[keyLanguage] ?: "ar"
        if (raw in listOf("ar", "fr", "en")) raw else "ar"
    }

    val themeFlow: Flow<String> = context.dataStore.data.map { prefs ->
        val raw = prefs[keyTheme] ?: "dark"
        if (raw in listOf("dark", "light", "system")) raw else "dark"
    }

    suspend fun setLanguage(code: String) {
        if (code !in listOf("ar", "fr", "en")) return
        context.dataStore.edit { it[keyLanguage] = code }
    }

    suspend fun setThemeMode(mode: String) {
        if (mode !in listOf("dark", "light", "system")) return
        context.dataStore.edit { it[keyTheme] = mode }
    }
}
