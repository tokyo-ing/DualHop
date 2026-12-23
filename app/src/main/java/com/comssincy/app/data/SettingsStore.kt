package com.comssincy.app.data

import android.content.Context
import com.comssincy.app.model.AppSettings
import com.comssincy.app.model.ComssNodesResponse
import com.comssincy.app.model.ProxyProfile
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.jsonArray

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

    data class ProfileLoad(val profiles: List<ProxyProfile>, val damaged: Boolean)

    fun loadProfiles(): ProfileLoad = decodeProfiles(prefs.getString(KEY_PROFILES, null))

    // Save the original only on an explicit edit, never migrate or purge on startup.
    // The recovery copy is kept in the same private preferences as the profiles.
    fun saveProfiles(profiles: List<ProxyProfile>) {
        val raw = prefs.getString(KEY_PROFILES, null)
        val editor = prefs.edit()
        if (raw != null && decodeProfiles(raw).damaged) {
            editor.putString("profiles_recovery_" + java.util.UUID.randomUUID(), raw)
        }
        editor.putString(KEY_PROFILES, json.encodeToString(profiles)).apply()
    }

    fun loadCachedNodes(): ComssNodesResponse? {
        val raw = prefs.getString(KEY_NODES, null) ?: return null
        return runCatching { json.decodeFromString<ComssNodesResponse>(raw) }.getOrNull()
    }

    fun nodesFresh() = isFresh(prefs.getLong(KEY_FETCH_TIME, 0), System.currentTimeMillis())

    fun saveCachedNodes(nodes: ComssNodesResponse) {
        prefs.edit().putString(KEY_NODES, json.encodeToString(nodes))
            .putLong(KEY_FETCH_TIME, System.currentTimeMillis()).apply()
    }

    internal companion object {
        private val decoder = Json {
            ignoreUnknownKeys = true
            isLenient = true
        }

        internal fun decodeProfiles(raw: String?): ProfileLoad {
            if (raw == null) return ProfileLoad(emptyList(), false)
            val items = runCatching { decoder.parseToJsonElement(raw).jsonArray }
                .getOrElse { return ProfileLoad(emptyList(), true) }
            val ids = mutableSetOf<String>()
            val profiles = items.mapNotNull { item ->
                runCatching { decoder.decodeFromJsonElement<ProxyProfile>(item) }.getOrNull()
                    ?.takeIf { it.id.isNotBlank() && ids.add(it.id) }
            }
            return ProfileLoad(profiles, profiles.size != items.size)
        }

        internal fun isFresh(saved: Long, now: Long) =
            saved > 0 && now - saved in 0L until 60 * 60 * 1000L

        private const val KEY_FETCH_TIME = "nodes_fetched_at"
        const val KEY_SETTINGS = "settings"
        const val KEY_PROFILES = "profiles"
        const val KEY_NODES = "cached_nodes"
    }
}
