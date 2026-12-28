package io.xiuusi.heimanmanga

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.xiuusi.heimanmanga.data.local.SharedPreferencesFlutterLegacyPreferenceStore
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class FlutterLegacyPreferenceStoreTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val sourceName = "test_flutter_preferences_${System.nanoTime()}"
    private val themeName = "test_native_theme_${System.nanoTime()}"
    private val readerName = "test_native_reader_${System.nanoTime()}"
    private val source = context.getSharedPreferences(sourceName, Context.MODE_PRIVATE)
    private val theme = context.getSharedPreferences(themeName, Context.MODE_PRIVATE)
    private val reader = context.getSharedPreferences(readerName, Context.MODE_PRIVATE)

    @Before fun setUp() {
        source.edit().clear().commit()
        theme.edit().clear().commit()
        reader.edit().clear().commit()
    }

    @After fun tearDown() {
        source.edit().clear().commit()
        theme.edit().clear().commit()
        reader.edit().clear().commit()
    }

    @Test
    fun sharedPreferencesMergeCommitsMappedValuesAndNeverDeletesSource() {
        source.edit()
            .putLong("flutter.theme_mode", 1L)
            .putLong("flutter.accent_color", 0xFFFF6B6BL)
            .putString(
                "flutter.reader_brightness",
                "VGhpcyBpcyB0aGUgcHJlZml4IGZvciBEb3VibGUu0.25",
            )
            .putLong("flutter.reader_auto_hide_seconds", 5L)
            .putBoolean("flutter.reader_volume_button_nav", false)
            .commit()
        theme.edit().putInt("accent_color", 0xFF112233.toInt()).commit()
        reader.edit().putFloat("brightness", 0.8f).commit()
        val store = SharedPreferencesFlutterLegacyPreferenceStore(
            context,
            sourceName = sourceName,
            themeName = themeName,
            readerName = readerName,
        )

        val first = store.mergeFlutterValues()
        assertTrue(first.legacyValuesFound)
        assertEquals(3, first.valuesWritten)
        assertEquals(2, theme.getInt("theme_mode", -1))
        assertEquals(0xFF112233.toInt(), theme.getInt("accent_color", 0))
        assertEquals(0.8f, reader.getFloat("brightness", 0f))
        assertEquals(5, reader.getInt("auto_hide_seconds", 0))
        assertFalse(reader.getBoolean("volume_button_navigation", true))
        assertTrue(source.contains("flutter.theme_mode"))
        assertTrue(source.contains("flutter.reader_brightness"))

        val second = store.mergeFlutterValues()
        assertEquals(0, second.valuesWritten)
        assertEquals(2, theme.getInt("theme_mode", -1))
    }
}
