package io.xiuusi.heimanmanga.data.local

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

private const val DOUBLE_PREFIX = "VGhpcyBpcyB0aGUgcHJlZml4IGZvciBEb3VibGUu"

class FlutterLegacyPreferenceMapperTest {
    @Test
    fun mapsEnumsArgbDoubleAndReaderBoundsWithoutUsingFlutterOrdinalsDirectly() {
        val (writes, found) = FlutterLegacyPreferenceMapper.map(
            source = mapOf(
                "flutter.theme_mode" to 1L,
                "flutter.accent_color" to 0xFFFF6B6BL,
                "flutter.use_dynamic_color" to false,
                "flutter.use_pure_black" to true,
                "flutter.reader_reading_direction" to 2L,
                "flutter.reader_page_layout" to 1L,
                "flutter.reader_shift_double_page" to true,
                "flutter.reader_volume_button_nav" to false,
                "flutter.reader_brightness" to DOUBLE_PREFIX + "0.0",
                "flutter.reader_auto_hide_seconds" to -9L,
                "flutter.unrelated" to "must not be copied",
            ),
            existingThemeKeys = setOf("accent_color"),
            existingReaderKeys = setOf("reading_direction"),
        )

        assertTrue(found)
        assertEquals(2, writes.value(LegacyPreferenceTarget.THEME, "theme_mode"))
        assertFalse(writes.has(LegacyPreferenceTarget.THEME, "accent_color"))
        assertEquals(false, writes.value(LegacyPreferenceTarget.THEME, "use_dynamic_color"))
        assertEquals(true, writes.value(LegacyPreferenceTarget.THEME, "use_pure_black"))
        assertFalse(writes.has(LegacyPreferenceTarget.READER, "reading_direction"))
        assertEquals(ReaderPageLayout.DOUBLE.ordinal, writes.value(LegacyPreferenceTarget.READER, "page_layout"))
        assertEquals(true, writes.value(LegacyPreferenceTarget.READER, "shift_double_page"))
        assertEquals(false, writes.value(LegacyPreferenceTarget.READER, "volume_button_navigation"))
        assertEquals(0.1f, writes.value(LegacyPreferenceTarget.READER, "brightness"))
        assertEquals(0, writes.value(LegacyPreferenceTarget.READER, "auto_hide_seconds"))
        assertFalse(writes.any { it.key == "unrelated" })
    }

    @Test
    fun themeAndDirectionMappingsCoverEverySupportedValue() {
        val source = mutableMapOf<String, Any?>()
        repeat(3) { flutterMode ->
            source["flutter.theme_mode"] = flutterMode.toLong()
            val writes = FlutterLegacyPreferenceMapper.map(source, emptySet(), emptySet()).first
            val expectedNativeMode = when (flutterMode) {
                0 -> 1
                1 -> 2
                else -> 0
            }
            assertEquals(expectedNativeMode, writes.single().value)
        }
        repeat(4) { direction ->
            val writes = FlutterLegacyPreferenceMapper.map(
                mapOf("flutter.reader_reading_direction" to direction.toLong()),
                emptySet(),
                emptySet(),
            ).first
            assertEquals(direction, writes.single().value)
        }
    }

    @Test
    fun argbLongKeepsColorBitsAndBrightnessIsClamped() {
        val colorWrites = FlutterLegacyPreferenceMapper.map(
            mapOf("flutter.accent_color" to 0xFFFF6B6BL),
            emptySet(),
            emptySet(),
        ).first
        assertEquals(0xFFFF6B6B.toInt(), colorWrites.single().value)

        val bright = FlutterLegacyPreferenceMapper.map(
            mapOf("flutter.reader_brightness" to DOUBLE_PREFIX + "4.5"),
            emptySet(),
            emptySet(),
        ).first
        assertEquals(1f, bright.single().value)
    }

    @Test
    fun invalidValuesAreSkippedAndAutoHideOverflowIsBounded() {
        val (writes, found) = FlutterLegacyPreferenceMapper.map(
            source = mapOf(
                "flutter.theme_mode" to 99L,
                "flutter.reader_page_layout" to -1L,
                "flutter.reader_brightness" to "0.5",
                "flutter.reader_auto_hide_seconds" to Long.MAX_VALUE,
            ),
            existingThemeKeys = emptySet(),
            existingReaderKeys = emptySet(),
        )

        assertTrue(found)
        assertFalse(writes.has(LegacyPreferenceTarget.THEME, "theme_mode"))
        assertFalse(writes.has(LegacyPreferenceTarget.READER, "page_layout"))
        assertFalse(writes.has(LegacyPreferenceTarget.READER, "brightness"))
        assertEquals(Int.MAX_VALUE, writes.value(LegacyPreferenceTarget.READER, "auto_hide_seconds"))
        assertFalse(FlutterLegacyPreferenceMapper.map(mapOf("other" to 1), emptySet(), emptySet()).second)
    }

    private fun List<LegacyPreferenceWrite>.has(target: LegacyPreferenceTarget, key: String) =
        any { it.target == target && it.key == key }

    private fun List<LegacyPreferenceWrite>.value(target: LegacyPreferenceTarget, key: String): Any? =
        singleOrNull { it.target == target && it.key == key }?.value
}
