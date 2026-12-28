package io.xiuusi.heimanmanga.data.local

import android.content.Context
import io.xiuusi.heimanmanga.ui.theme.DEFAULT_ACCENT_COLOR
import io.xiuusi.heimanmanga.ui.theme.ThemeMode
import io.xiuusi.heimanmanga.ui.theme.ThemeSettings

interface ThemeSettingsStore {
    fun load(): ThemeSettings
    fun save(settings: ThemeSettings)
}

class SharedPreferencesThemeSettingsStore(context: Context) : ThemeSettingsStore {
    private val preferences = context.applicationContext.getSharedPreferences(
        "native_theme_settings",
        Context.MODE_PRIVATE,
    )

    override fun load(): ThemeSettings = ThemeSettings(
        mode = ThemeMode.entries.getOrElse(preferences.getInt(KEY_MODE, ThemeMode.AUTO.ordinal)) {
            ThemeMode.AUTO
        },
        pureBlack = preferences.getBoolean(KEY_PURE_BLACK, false),
        dynamicColor = preferences.getBoolean(KEY_DYNAMIC_COLOR, true),
        accentColor = preferences.getInt(KEY_ACCENT_COLOR, DEFAULT_ACCENT_COLOR),
    )

    override fun save(settings: ThemeSettings) {
        preferences.edit()
            .putInt(KEY_MODE, settings.mode.ordinal)
            .putBoolean(KEY_PURE_BLACK, settings.pureBlack)
            .putBoolean(KEY_DYNAMIC_COLOR, settings.dynamicColor)
            .putInt(KEY_ACCENT_COLOR, settings.accentColor)
            .apply()
    }

    private companion object {
        const val KEY_MODE = "theme_mode"
        const val KEY_PURE_BLACK = "use_pure_black"
        const val KEY_DYNAMIC_COLOR = "use_dynamic_color"
        const val KEY_ACCENT_COLOR = "accent_color"
    }
}
