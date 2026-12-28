package io.xiuusi.heimanmanga.ui.reader

import androidx.compose.animation.core.TweenSpec
import io.xiuusi.heimanmanga.data.local.ReaderPageAnimation
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ReaderPageAnimationTest {
    @Test
    fun slideLeavesPagerTransformsUntouched() {
        val transform = ReaderPageAnimationMath.transform(
            ReaderPageAnimation.SLIDE,
            pageIndex = 0,
            currentPage = 0,
            currentPageOffsetFraction = 0.4f,
            reverseLayout = false,
        )

        assertEquals(ReaderPageTransform(), transform)
    }

    @Test
    fun coverKeepsUnderlyingPageStillInBothDirections() {
        val forwardCurrent = transform(ReaderPageAnimation.COVER, 0, 0, 0.4f)
        val forwardIncoming = transform(ReaderPageAnimation.COVER, 1, 0, 0.4f)
        val backwardCurrent = transform(ReaderPageAnimation.COVER, 1, 1, -0.4f)
        val backwardIncoming = transform(ReaderPageAnimation.COVER, 0, 1, -0.4f)

        assertEquals(0.4f, forwardCurrent.translationFraction, 0.0001f)
        assertEquals(0f, forwardIncoming.translationFraction, 0.0001f)
        assertEquals(0f, backwardCurrent.translationFraction, 0.0001f)
        assertEquals(0.6f, backwardIncoming.translationFraction, 0.0001f)
        assertTrue(forwardCurrent.shadeAlpha > 0f)
        assertEquals(0f, forwardIncoming.shadeAlpha, 0.0001f)
    }

    @Test
    fun coverMirrorsDisplacementForRtl() {
        val transform = transform(
            ReaderPageAnimation.COVER,
            pageIndex = 0,
            currentPage = 0,
            fraction = 0.4f,
            reverseLayout = true,
        )

        assertEquals(-0.4f, transform.translationFraction, 0.0001f)
    }

    @Test
    fun bothCurvesAreMonotonicAndNeverOvershoot() {
        ReaderPageAnimation.entries.forEach { animation ->
            val spec = animation.scrollAnimationSpec as TweenSpec<Float>
            var previous = 0f
            for (step in 0..20) {
                val value = spec.easing.transform(step / 20f)
                assertTrue(value >= previous)
                assertTrue(value in 0f..1f)
                previous = value
            }
        }
        ReaderPageAnimation.entries.forEach { animation ->
            assertTrue(animation.baseDurationMillis <= 300)
        }
        assertEquals(280, (ReaderPageAnimation.SLIDE.scrollAnimationSpec as TweenSpec<*>).durationMillis)
        assertEquals(300, (ReaderPageAnimation.COVER.scrollAnimationSpec as TweenSpec<*>).durationMillis)
    }

    private fun transform(
        animation: ReaderPageAnimation,
        pageIndex: Int,
        currentPage: Int,
        fraction: Float,
        reverseLayout: Boolean = false,
    ) = ReaderPageAnimationMath.transform(
        animation,
        pageIndex,
        currentPage,
        fraction,
        reverseLayout,
    )
}
