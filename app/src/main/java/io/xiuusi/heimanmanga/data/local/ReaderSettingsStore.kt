package io.xiuusi.heimanmanga.data.local

import android.content.Context

enum class ReadingDirection {
    RIGHT_TO_LEFT,
    LEFT_TO_RIGHT,
    VERTICAL,
    WEBTOON,
}

enum class ReaderPageLayout {
    SINGLE,
    DOUBLE,
    AUTO,
}

enum class ReaderPageAnimation {
    SLIDE,
    COVER,
}

interface ReaderSettingsStore {
    var preloadEnabled: Boolean
    var keepScreenOn: Boolean
    var readingDirection: ReadingDirection
    var pageLayout: ReaderPageLayout
    var pageAnimation: ReaderPageAnimation
    var shiftDoublePage: Boolean
    var brightness: Float
    var autoHideSeconds: Int
    var volumeButtonNavigation: Boolean
    var blinkPageTurnEnabled: Boolean
    var blinkPageTurnGuideSeen: Boolean
}

class SharedPreferencesReaderSettingsStore(context: Context) : ReaderSettingsStore {
    private val preferences = context.applicationContext.getSharedPreferences(
        "native_reader_settings",
        Context.MODE_PRIVATE,
    )

    override var preloadEnabled: Boolean
        get() = preferences.getBoolean(KEY_PRELOAD, true)
        set(value) = preferences.edit().putBoolean(KEY_PRELOAD, value).apply()

    override var keepScreenOn: Boolean
        get() = preferences.getBoolean(KEY_KEEP_SCREEN_ON, false)
        set(value) = preferences.edit().putBoolean(KEY_KEEP_SCREEN_ON, value).apply()

    override var readingDirection: ReadingDirection
        get() = ReadingDirection.entries.getOrElse(
            preferences.getInt(KEY_READING_DIRECTION, ReadingDirection.RIGHT_TO_LEFT.ordinal),
        ) { ReadingDirection.RIGHT_TO_LEFT }
        set(value) = preferences.edit().putInt(KEY_READING_DIRECTION, value.ordinal).apply()

    override var pageLayout: ReaderPageLayout
        get() = ReaderPageLayout.entries.getOrElse(
            preferences.getInt(KEY_PAGE_LAYOUT, ReaderPageLayout.AUTO.ordinal),
        ) { ReaderPageLayout.AUTO }
        set(value) = preferences.edit().putInt(KEY_PAGE_LAYOUT, value.ordinal).apply()

    override var pageAnimation: ReaderPageAnimation
        get() = ReaderPageAnimation.entries.getOrElse(
            preferences.getInt(KEY_PAGE_ANIMATION, ReaderPageAnimation.SLIDE.ordinal),
        ) { ReaderPageAnimation.SLIDE }
        set(value) = preferences.edit().putInt(KEY_PAGE_ANIMATION, value.ordinal).apply()

    override var shiftDoublePage: Boolean
        get() = preferences.getBoolean(KEY_SHIFT_DOUBLE_PAGE, false)
        set(value) = preferences.edit().putBoolean(KEY_SHIFT_DOUBLE_PAGE, value).apply()

    override var brightness: Float
        get() = preferences.getFloat(KEY_BRIGHTNESS, 1f).coerceIn(0.1f, 1f)
        set(value) = preferences.edit().putFloat(KEY_BRIGHTNESS, value.coerceIn(0.1f, 1f)).apply()

    override var autoHideSeconds: Int
        get() = preferences.getInt(KEY_AUTO_HIDE_SECONDS, 3).coerceAtLeast(0)
        set(value) = preferences.edit().putInt(KEY_AUTO_HIDE_SECONDS, value.coerceAtLeast(0)).apply()

    override var volumeButtonNavigation: Boolean
        get() = preferences.getBoolean(KEY_VOLUME_BUTTON_NAVIGATION, true)
        set(value) = preferences.edit().putBoolean(KEY_VOLUME_BUTTON_NAVIGATION, value).apply()

    override var blinkPageTurnEnabled: Boolean
        get() = preferences.getBoolean(KEY_BLINK_PAGE_TURN_ENABLED, false)
        set(value) = preferences.edit().putBoolean(KEY_BLINK_PAGE_TURN_ENABLED, value).apply()

    override var blinkPageTurnGuideSeen: Boolean
        get() = preferences.getBoolean(KEY_BLINK_PAGE_TURN_GUIDE_SEEN, false)
        set(value) = preferences.edit().putBoolean(KEY_BLINK_PAGE_TURN_GUIDE_SEEN, value).apply()

    private companion object {
        const val KEY_PRELOAD = "preload_enabled"
        const val KEY_KEEP_SCREEN_ON = "keep_screen_on"
        const val KEY_READING_DIRECTION = "reading_direction"
        const val KEY_PAGE_LAYOUT = "page_layout"
        const val KEY_PAGE_ANIMATION = "page_animation"
        const val KEY_SHIFT_DOUBLE_PAGE = "shift_double_page"
        const val KEY_BRIGHTNESS = "brightness"
        const val KEY_AUTO_HIDE_SECONDS = "auto_hide_seconds"
        const val KEY_VOLUME_BUTTON_NAVIGATION = "volume_button_navigation"
        const val KEY_BLINK_PAGE_TURN_ENABLED = "blink_page_turn_enabled"
        const val KEY_BLINK_PAGE_TURN_GUIDE_SEEN = "blink_page_turn_guide_seen"
    }
}

class InMemoryReaderSettingsStore : ReaderSettingsStore {
    override var preloadEnabled: Boolean = true
    override var keepScreenOn: Boolean = false
    override var readingDirection: ReadingDirection = ReadingDirection.RIGHT_TO_LEFT
    override var pageLayout: ReaderPageLayout = ReaderPageLayout.AUTO
    override var pageAnimation: ReaderPageAnimation = ReaderPageAnimation.SLIDE
    override var shiftDoublePage: Boolean = false
    override var brightness: Float = 1f
    override var autoHideSeconds: Int = 3
    override var volumeButtonNavigation: Boolean = true
    override var blinkPageTurnEnabled: Boolean = false
    override var blinkPageTurnGuideSeen: Boolean = false
}
