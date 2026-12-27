package com.comssincy.app.data

import android.content.Context
import com.comssincy.app.model.AppSettings
import com.comssincy.app.model.ProxyProfile
import com.comssincy.app.model.SavedSubscription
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

    fun loadSubscriptions(): List<SavedSubscription> {
        val raw = prefs.getString(KEY_SUBSCRIPTIONS, null) ?: return emptyList()
        return runCatching { json.decodeFromString<List<SavedSubscription>>(raw) }.getOrDefault(emptyList())
    }

    fun saveSubscriptions(subscriptions: List<SavedSubscription>) {
        prefs.edit().putString(KEY_SUBSCRIPTIONS, json.encodeToString(subscriptions)).apply()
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

        const val KEY_SETTINGS = "settings"
        const val KEY_PROFILES = "profiles"
        const val KEY_SUBSCRIPTIONS = "subscriptions"
    }
}
