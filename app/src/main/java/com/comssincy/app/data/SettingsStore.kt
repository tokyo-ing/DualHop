package com.comssincy.app.data

import android.content.Context
import com.comssincy.app.model.AppSettings
import com.comssincy.app.model.ComssNodesResponse
import com.comssincy.app.model.ProxyProfile
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

class SettingsStore(context: Context) {
    private val prefs = context.getSharedPreferences("comss_incy_prefs", Context.MODE_PRIVATE)
    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    fun loadSettings(): AppSettings {
        val raw = prefs.getString(KEY_SETTINGS, null) ?: return AppSettings()
        return runCatching { json.decodeFromString<AppSettings>(raw) }.getOrDefault(AppSettings())
    }

    fun saveSettings(settings: AppSettings) {
        prefs.edit().putString(KEY_SETTINGS, json.encodeToString(settings)).apply()
    }

    fun loadProfiles(): List<ProxyProfile> {
        val raw = prefs.getString(KEY_PROFILES, null) ?: return emptyList()
        return runCatching { json.decodeFromString<List<ProxyProfile>>(raw) }.getOrDefault(emptyList())
    }

    fun saveProfiles(profiles: List<ProxyProfile>) {
        prefs.edit().putString(KEY_PROFILES, json.encodeToString(profiles)).apply()
    }

    fun loadCachedNodes(): ComssNodesResponse? {
        val raw = prefs.getString(KEY_NODES, null) ?: return null
        return runCatching { json.decodeFromString<ComssNodesResponse>(raw) }.getOrNull()
    }

    fun saveCachedNodes(nodes: ComssNodesResponse) {
        prefs.edit().putString(KEY_NODES, json.encodeToString(nodes)).apply()
    }

    private companion object {
        const val KEY_SETTINGS = "settings"
        const val KEY_PROFILES = "profiles"
        const val KEY_NODES = "cached_nodes"
    }
}
