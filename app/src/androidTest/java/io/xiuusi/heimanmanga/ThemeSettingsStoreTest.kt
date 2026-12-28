package io.xiuusi.heimanmanga

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import io.xiuusi.heimanmanga.data.local.SharedPreferencesThemeSettingsStore
import io.xiuusi.heimanmanga.ui.theme.DEFAULT_ACCENT_COLOR
import io.xiuusi.heimanmanga.ui.theme.ThemeMode
import io.xiuusi.heimanmanga.ui.theme.ThemeSettings
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test

class ThemeSettingsStoreTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val preferences = context.getSharedPreferences("native_theme_settings", Context.MODE_PRIVATE)

    @Before
    fun setUp() {
        preferences.edit().clear().commit()
    }

    @After
    fun tearDown() {
        preferences.edit().clear().commit()
    }

    @Test
    fun defaultsMatchFlutterSettings() {
        val settings = SharedPreferencesThemeSettingsStore(context).load()

        assertEquals(ThemeMode.AUTO, settings.mode)
        assertEquals(false, settings.pureBlack)
        assertEquals(true, settings.dynamicColor)
        assertEquals(DEFAULT_ACCENT_COLOR, settings.accentColor)
    }

    @Test
    fun everySettingSurvivesStoreRecreation() {
        val expected = ThemeSettings(
            mode = ThemeMode.DARK,
            pureBlack = true,
            dynamicColor = false,
            accentColor = 0xFF2196F3.toInt(),
        )
        SharedPreferencesThemeSettingsStore(context).save(expected)

        val restored = SharedPreferencesThemeSettingsStore(context).load()

        assertEquals(expected, restored)
    }

    @Test
    fun invalidModeFallsBackToAuto() {
        preferences.edit().putInt("theme_mode", 99).commit()

        val settings = SharedPreferencesThemeSettingsStore(context).load()

        assertEquals(ThemeMode.AUTO, settings.mode)
    }
}
