package io.xiuusi.heimanmanga.data.local

import android.content.Context
import android.content.SharedPreferences

private const val FLUTTER_PREFERENCES = "FlutterSharedPreferences"
private const val THEME_PREFERENCES = "native_theme_settings"
private const val READER_PREFERENCES = "native_reader_settings"
private const val FLUTTER_DOUBLE_PREFIX = "VGhpcyBpcyB0aGUgcHJlZml4IGZvciBEb3VibGUu"

internal enum class LegacyPreferenceTarget { THEME, READER }

internal data class LegacyPreferenceWrite(
    val target: LegacyPreferenceTarget,
    val key: String,
    val value: Any,
)

internal data class LegacyPreferenceMergeResult(
    val legacyValuesFound: Boolean,
    val valuesWritten: Int,
)

internal interface FlutterLegacyPreferenceStore {
    fun mergeFlutterValues(): LegacyPreferenceMergeResult
}

internal object FlutterLegacyPreferenceMapper {
    private val knownFlutterKeys = setOf(
        "flutter.theme_mode",
        "flutter.accent_color",
        "flutter.use_dynamic_color",
        "flutter.use_pure_black",
        "flutter.reader_reading_direction",
        "flutter.reader_page_layout",
        "flutter.reader_shift_double_page",
        "flutter.reader_volume_button_nav",
        "flutter.reader_brightness",
        "flutter.reader_auto_hide_seconds",
    )

    fun map(
        source: Map<String, Any?>,
        existingThemeKeys: Set<String>,
        existingReaderKeys: Set<String>,
    ): Pair<List<LegacyPreferenceWrite>, Boolean> {
        val writes = mutableListOf<LegacyPreferenceWrite>()

        fun existing(target: LegacyPreferenceTarget, key: String) = when (target) {
            LegacyPreferenceTarget.THEME -> key in existingThemeKeys
            LegacyPreferenceTarget.READER -> key in existingReaderKeys
        }

        fun write(target: LegacyPreferenceTarget, key: String, value: Any?) {
            if (value != null && !existing(target, key)) {
                writes += LegacyPreferenceWrite(target, key, value)
            }
        }

        write(
            LegacyPreferenceTarget.THEME,
            "theme_mode",
            source.longValue("flutter.theme_mode")?.let { value ->
                when (value) {
                    0L -> 1
                    1L -> 2
                    2L -> 0
                    else -> null
                }
            },
        )
        write(
            LegacyPreferenceTarget.THEME,
            "accent_color",
            source.longValue("flutter.accent_color")?.toInt(),
        )
        write(
            LegacyPreferenceTarget.THEME,
            "use_dynamic_color",
            source["flutter.use_dynamic_color"] as? Boolean,
        )
        write(
            LegacyPreferenceTarget.THEME,
            "use_pure_black",
            source["flutter.use_pure_black"] as? Boolean,
        )
        write(
            LegacyPreferenceTarget.READER,
            "reading_direction",
            source.longValue("flutter.reader_reading_direction")?.let { value ->
                when (value) {
                    0L -> ReadingDirection.RIGHT_TO_LEFT.ordinal
                    1L -> ReadingDirection.LEFT_TO_RIGHT.ordinal
                    2L -> ReadingDirection.VERTICAL.ordinal
                    3L -> ReadingDirection.WEBTOON.ordinal
                    else -> null
                }
            },
        )
        write(
            LegacyPreferenceTarget.READER,
            "page_layout",
            source.longValue("flutter.reader_page_layout")?.let { value ->
                when (value) {
                    0L -> ReaderPageLayout.SINGLE.ordinal
                    1L -> ReaderPageLayout.DOUBLE.ordinal
                    2L -> ReaderPageLayout.AUTO.ordinal
                    else -> null
                }
            },
        )
        write(
            LegacyPreferenceTarget.READER,
            "shift_double_page",
            source["flutter.reader_shift_double_page"] as? Boolean,
        )
        write(
            LegacyPreferenceTarget.READER,
            "volume_button_navigation",
            source["flutter.reader_volume_button_nav"] as? Boolean,
        )
        write(
            LegacyPreferenceTarget.READER,
            "brightness",
            source.doubleValue("flutter.reader_brightness")
                ?.takeIf { it.isFinite() }
                ?.coerceIn(0.1, 1.0)
                ?.toFloat(),
        )
        write(
            LegacyPreferenceTarget.READER,
            "auto_hide_seconds",
            source.longValue("flutter.reader_auto_hide_seconds")
                ?.coerceIn(0L, Int.MAX_VALUE.toLong())
                ?.toInt(),
        )

        return writes to source.keys.any { it in knownFlutterKeys }
    }

    private fun Map<String, Any?>.longValue(key: String): Long? =
        (this[key] as? Number)?.toLong()

    private fun Map<String, Any?>.doubleValue(key: String): Double? = when (val value = this[key]) {
        is Number -> value.toDouble()
        is String -> value.removePrefix(FLUTTER_DOUBLE_PREFIX)
            .takeIf { it !== value && it.isNotEmpty() }
            ?.toDoubleOrNull()
        else -> null
    }
}

internal class SharedPreferencesFlutterLegacyPreferenceStore(
    context: Context,
    sourceName: String = FLUTTER_PREFERENCES,
    themeName: String = THEME_PREFERENCES,
    readerName: String = READER_PREFERENCES,
) : FlutterLegacyPreferenceStore {
    private val appContext = context.applicationContext
    private val source = appContext.getSharedPreferences(sourceName, Context.MODE_PRIVATE)
    private val theme = appContext.getSharedPreferences(themeName, Context.MODE_PRIVATE)
    private val reader = appContext.getSharedPreferences(readerName, Context.MODE_PRIVATE)

    override fun mergeFlutterValues(): LegacyPreferenceMergeResult {
        val (writes, found) = FlutterLegacyPreferenceMapper.map(
            source = source.all,
            existingThemeKeys = theme.all.keys,
            existingReaderKeys = reader.all.keys,
        )
        writes.groupBy { it.target }.forEach { (target, values) ->
            val preferences = when (target) {
                LegacyPreferenceTarget.THEME -> theme
                LegacyPreferenceTarget.READER -> reader
            }
            check(preferences.edit().write(values).commit()) {
                "Unable to persist imported ${target.name.lowercase()} preferences"
            }
        }
        return LegacyPreferenceMergeResult(found, writes.size)
    }

    private fun SharedPreferences.Editor.write(
        values: List<LegacyPreferenceWrite>,
    ): SharedPreferences.Editor = apply {
        values.forEach { write ->
            when (val value = write.value) {
                is Int -> putInt(write.key, value)
                is Float -> putFloat(write.key, value)
                is Boolean -> putBoolean(write.key, value)
                else -> throw IllegalArgumentException("Unsupported imported preference type")
            }
        }
    }
}
