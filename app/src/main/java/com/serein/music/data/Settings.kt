package com.serein.music.data
import android.content.Context
import androidx.datastore.preferences.core.*
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.map

private val Context.dataStore by preferencesDataStore("settings")
class Settings(private val context: Context) {
    private val themeKey = stringPreferencesKey("theme")
    private val wifiKey = booleanPreferencesKey("wifi_only")
    val theme = context.dataStore.data.map { it[themeKey] ?: "System" }
    val wifiOnly = context.dataStore.data.map { it[wifiKey] ?: true }
    suspend fun setTheme(value: String) { context.dataStore.edit { it[themeKey] = value } }
    suspend fun setWifiOnly(value: Boolean) { context.dataStore.edit { it[wifiKey] = value } }
}
