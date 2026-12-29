package io.xiuusi.heimanmanga

import android.os.Build
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import io.xiuusi.heimanmanga.ui.settings.SettingsScreen
import io.xiuusi.heimanmanga.ui.theme.DEFAULT_ACCENT_COLOR
import io.xiuusi.heimanmanga.ui.theme.HeimanTheme
import io.xiuusi.heimanmanga.ui.theme.ThemeMode
import io.xiuusi.heimanmanga.ui.theme.ThemeSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class SettingsThemeUiTest {
    @get:Rule val composeRule = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun displayModesAndPureBlackUpdateImmediately() {
        val state = mutableStateOf(ThemeSettings(mode = ThemeMode.LIGHT, dynamicColor = false))
        showSettings(state)

        composeRule.onNodeWithTag("pure_black_switch").assertIsNotEnabled()
        composeRule.onNodeWithTag("theme_mode_DARK").performClick()
        assertEquals(ThemeMode.DARK, state.value.mode)
        composeRule.onNodeWithTag("pure_black_switch").assertIsEnabled()
        composeRule.onNodeWithTag("pure_black_switch").performClick()
        assertTrue(state.value.pureBlack)

        composeRule.onNodeWithTag("theme_mode_LIGHT").performClick()
        assertEquals(ThemeMode.LIGHT, state.value.mode)
        composeRule.onNodeWithTag("pure_black_switch").assertIsNotEnabled()
        assertTrue(state.value.pureBlack)
    }

    @Test
    fun dynamicColorControlsPaletteAndPresetApplies() {
        org.junit.Assume.assumeTrue(Build.VERSION.SDK_INT >= Build.VERSION_CODES.S)
        val state = mutableStateOf(ThemeSettings(dynamicColor = true))
        showSettings(state)

        composeRule.onNodeWithTag("custom_color_button").assertIsNotEnabled()
        composeRule.onNodeWithTag("dynamic_color_switch").performClick()
        composeRule.onNodeWithTag("custom_color_button").assertIsEnabled()
        composeRule.onNodeWithTag("theme_color_蓝色").performClick()

        assertEquals(0xFF2196F3.toInt(), state.value.accentColor)
    }

    @Test
    fun customColorCanBeAdjustedAppliedAndReset() {
        val state = mutableStateOf(ThemeSettings(dynamicColor = false))
        showSettings(state)

        composeRule.onNodeWithTag("custom_color_button").performClick()
        composeRule.onNodeWithTag("custom_color_sheet").assertIsDisplayed()
        composeRule.onNodeWithTag("custom_hue_slider")
            .performSemanticsAction(SemanticsActions.SetProgress) { it(180f) }
        composeRule.onNodeWithTag("apply_custom_color").performClick()
        assertNotEquals(DEFAULT_ACCENT_COLOR, state.value.accentColor)

        composeRule.onNodeWithTag("custom_color_button").performClick()
        composeRule.onNodeWithText("恢复默认").performClick()
        assertEquals(DEFAULT_ACCENT_COLOR, state.value.accentColor)
    }

    @Test
    fun pureBlackChangesDarkSurfaceOnly() {
        val state = mutableStateOf(
            ThemeSettings(mode = ThemeMode.LIGHT, pureBlack = true, dynamicColor = false),
        )
        var observedSurface: Color? = null
        var observedBackground: Color? = null
        composeRule.setContent {
            HeimanTheme(state.value) {
                val surface = MaterialTheme.colorScheme.surface
                val background = MaterialTheme.colorScheme.background
                SideEffect {
                    observedSurface = surface
                    observedBackground = background
                }
                Box {}
            }
        }

        composeRule.waitForIdle()
        assertNotEquals(Color.Black, observedSurface)
        assertNotEquals(Color.Black, observedBackground)
        composeRule.runOnUiThread {
            state.value = state.value.copy(mode = ThemeMode.DARK)
        }
        composeRule.waitForIdle()
        assertEquals(Color.Black, observedSurface)
        assertEquals(Color.Black, observedBackground)

        composeRule.runOnUiThread { state.value = state.value.copy(pureBlack = false) }
        composeRule.waitForIdle()
        assertNotEquals(Color.Black, observedSurface)
        assertNotEquals(Color.Black, observedBackground)
    }

    private fun showSettings(state: MutableState<ThemeSettings>) {
        composeRule.setContent {
            HeimanTheme(state.value) {
                SettingsScreen(
                    settings = state.value,
                    onSettingsChange = { state.value = it },
                    onBack = {},
                )
            }
        }
    }
}
