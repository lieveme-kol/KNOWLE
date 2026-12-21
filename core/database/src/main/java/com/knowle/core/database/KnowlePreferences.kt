package com.knowle.core.database

import android.content.Context
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.map

private val Context.knowleDataStore by preferencesDataStore(name = "knowle_settings")

class KnowlePreferences(private val context: Context) {
    private val themeKey = intPreferencesKey("theme_palette")
    private val languageKey = stringPreferencesKey("interface_language")

    val themePalette = context.knowleDataStore.data.map { it[themeKey] ?: 0 }
    val interfaceLanguage = context.knowleDataStore.data.map { it[languageKey] ?: "ru" }

    suspend fun setThemePalette(value: Int) {
        context.knowleDataStore.edit { it[themeKey] = value.coerceIn(0, 2) }
    }

    suspend fun setInterfaceLanguage(value: String) {
        context.knowleDataStore.edit { it[languageKey] = value }
    }
}
