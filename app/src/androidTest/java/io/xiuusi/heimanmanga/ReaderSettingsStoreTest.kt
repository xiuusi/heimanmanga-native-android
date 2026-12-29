package io.xiuusi.heimanmanga

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import io.xiuusi.heimanmanga.data.local.ReaderPageAnimation
import io.xiuusi.heimanmanga.data.local.ReaderPageLayout
import io.xiuusi.heimanmanga.data.local.ReadingDirection
import io.xiuusi.heimanmanga.data.local.SharedPreferencesReaderSettingsStore
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class ReaderSettingsStoreTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val preferences = context.getSharedPreferences("native_reader_settings", Context.MODE_PRIVATE)

    @Before
    fun setUp() {
        preferences.edit().clear().commit()
    }

    @After
    fun tearDown() {
        preferences.edit().clear().commit()
    }

    @Test
    fun everySettingSurvivesStoreRecreation() {
        val store = SharedPreferencesReaderSettingsStore(context)
        store.readingDirection = ReadingDirection.WEBTOON
        store.pageLayout = ReaderPageLayout.DOUBLE
        store.pageAnimation = ReaderPageAnimation.COVER
        store.shiftDoublePage = true
        store.brightness = 0.3f
        store.autoHideSeconds = 5
        store.volumeButtonNavigation = false
        store.preloadEnabled = false
        store.keepScreenOn = true
        store.blinkPageTurnEnabled = true
        store.blinkPageTurnGuideSeen = true

        val restored = SharedPreferencesReaderSettingsStore(context)
        assertEquals(ReadingDirection.WEBTOON, restored.readingDirection)
        assertEquals(ReaderPageLayout.DOUBLE, restored.pageLayout)
        assertEquals(ReaderPageAnimation.COVER, restored.pageAnimation)
        assertTrue(restored.shiftDoublePage)
        assertEquals(0.3f, restored.brightness, 0.001f)
        assertEquals(5, restored.autoHideSeconds)
        assertFalse(restored.volumeButtonNavigation)
        assertFalse(restored.preloadEnabled)
        assertTrue(restored.keepScreenOn)
        assertTrue(restored.blinkPageTurnEnabled)
        assertTrue(restored.blinkPageTurnGuideSeen)
    }

    @Test
    fun invalidStoredValuesFallBackSafely() {
        preferences.edit()
            .putInt("reading_direction", 99)
            .putInt("page_layout", 99)
            .putInt("page_animation", 99)
            .putFloat("brightness", 0f)
            .putInt("auto_hide_seconds", -1)
            .commit()
        val store = SharedPreferencesReaderSettingsStore(context)

        assertEquals(ReadingDirection.RIGHT_TO_LEFT, store.readingDirection)
        assertEquals(ReaderPageLayout.AUTO, store.pageLayout)
        assertEquals(ReaderPageAnimation.SLIDE, store.pageAnimation)
        assertEquals(0.1f, store.brightness, 0.001f)
        assertEquals(0, store.autoHideSeconds)
    }
}
