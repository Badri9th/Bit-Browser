package com.auratv.browser.storage

import android.content.Context
import com.auratv.browser.BuildConfig
import com.auratv.browser.model.AppSettings
import com.auratv.browser.model.HOME_URL
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class SettingsStore(context: Context) {
    private val prefs = context.getSharedPreferences("auratv_settings", Context.MODE_PRIVATE)

    private val _settings = MutableStateFlow(load())
    val settings: StateFlow<AppSettings> = _settings.asStateFlow()

    private fun load(): AppSettings {
        return AppSettings(
            homeUrl = prefs.getString("home_url", HOME_URL) ?: HOME_URL,
            searchEngineUrl = prefs.getString("search_engine_url", "https://www.google.com/search?q=")
                ?: "https://www.google.com/search?q=",
            adBlockEnabled = prefs.getBoolean("adblock_enabled", true),
            desktopModeDefault = prefs.getBoolean("desktop_mode_default", true),
            githubVersionJsonUrl = prefs.getString("github_version_json_url", BuildConfig.DEFAULT_UPDATE_URL)
                ?: BuildConfig.DEFAULT_UPDATE_URL,
            mouseSpeed = prefs.getFloat("mouse_speed", 18f),
            autoCheckUpdates = prefs.getBoolean("auto_check_updates", false),
            hasCompletedSetup = prefs.getBoolean("has_completed_setup", false),
            betaUpdatesEnabled = prefs.getBoolean("beta_updates_enabled", false)
        )
    }

    fun update(transform: (AppSettings) -> AppSettings) {
        val next = transform(_settings.value)
        _settings.value = next
        prefs.edit()
            .putString("home_url", next.homeUrl)
            .putString("search_engine_url", next.searchEngineUrl)
            .putBoolean("adblock_enabled", next.adBlockEnabled)
            .putBoolean("desktop_mode_default", next.desktopModeDefault)
            .putString("github_version_json_url", next.githubVersionJsonUrl)
            .putFloat("mouse_speed", next.mouseSpeed)
            .putBoolean("auto_check_updates", next.autoCheckUpdates)
            .putBoolean("has_completed_setup", next.hasCompletedSetup)
            .putBoolean("beta_updates_enabled", next.betaUpdatesEnabled)
            .apply()
    }
}
