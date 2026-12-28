package io.xiuusi.heimanmanga.ui.theme

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MotionTest {
    @Test
    fun durationScaleIsAppliedAtCalculationTime() {
        assertEquals(300, MotionSettings(durationScale = 1f).durationMillis(300))
        assertEquals(150, MotionSettings(durationScale = 0.5f).durationMillis(300))
        assertEquals(600, MotionSettings(durationScale = 2f).durationMillis(300))
    }

    @Test
    fun zeroInvalidOrAccessibilityScaleDisablesMotion() {
        assertTrue(MotionSettings(durationScale = 0f).reduceMotion)
        assertTrue(MotionSettings(durationScale = Float.NaN).reduceMotion)
        assertTrue(MotionSettings(accessibilityReduceMotion = true).reduceMotion)
        assertFalse(MotionSettings(durationScale = 0.5f).reduceMotion)
        assertEquals(0, scaledMotionDuration(300, durationScale = 0f))
        assertEquals(0, scaledMotionDuration(300, durationScale = 1f, accessibilityReduceMotion = true))
    }

    @Test
    fun negativeBaseDurationIsClamped() {
        assertEquals(0, scaledMotionDuration(-1, durationScale = 1f))
    }
}
