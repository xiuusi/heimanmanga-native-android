package io.xiuusi.heimanmanga.ui.theme

val DEFAULT_ACCENT_COLOR: Int = 0xFFFF6B6B.toInt()

enum class ThemeMode { AUTO, LIGHT, DARK }

data class ThemeSettings(
    val mode: ThemeMode = ThemeMode.AUTO,
    val pureBlack: Boolean = false,
    val dynamicColor: Boolean = true,
    val accentColor: Int = DEFAULT_ACCENT_COLOR,
)
