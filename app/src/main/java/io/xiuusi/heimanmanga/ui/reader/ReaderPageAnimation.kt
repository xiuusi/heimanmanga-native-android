package io.xiuusi.heimanmanga.ui.reader

import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.pager.PagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import io.xiuusi.heimanmanga.data.local.ReaderPageAnimation
import io.xiuusi.heimanmanga.ui.theme.EmphasizedDecelerateEasing
import io.xiuusi.heimanmanga.ui.theme.MotionSettings
import io.xiuusi.heimanmanga.ui.theme.currentMotionSettings
import kotlin.math.abs

val ReaderPageAnimation.baseDurationMillis: Int
    get() = when (this) {
        ReaderPageAnimation.SLIDE -> 280
        ReaderPageAnimation.COVER -> 300
    }

val ReaderPageAnimation.scrollAnimationSpec: AnimationSpec<Float>
    get() = tween(
        durationMillis = baseDurationMillis,
        easing = EmphasizedDecelerateEasing,
    )

fun ReaderPageAnimation.scrollAnimationSpec(motion: MotionSettings): AnimationSpec<Float> {
    if (motion.reduceMotion) return snap()
    return tween(
        durationMillis = motion.durationMillis(baseDurationMillis),
        easing = EmphasizedDecelerateEasing,
    )
}

@Composable
fun rememberReaderPageAnimationSpec(animation: ReaderPageAnimation): AnimationSpec<Float> {
    val motion = currentMotionSettings()
    return remember(animation, motion) { animation.scrollAnimationSpec(motion) }
}

data class ReaderPageTransform(
    val translationFraction: Float = 0f,
    val shadeAlpha: Float = 0f,
    val shadowElevationDp: Float = 0f,
)

object ReaderPageAnimationMath {
    fun transform(
        animation: ReaderPageAnimation,
        pageIndex: Int,
        currentPage: Int,
        currentPageOffsetFraction: Float,
        reverseLayout: Boolean,
    ): ReaderPageTransform {
        val offset = (currentPage - pageIndex) + currentPageOffsetFraction
        val direction = if (reverseLayout) -1f else 1f
        val pageProgress = abs(offset).coerceIn(0f, 1f)
        return when (animation) {
            ReaderPageAnimation.SLIDE -> ReaderPageTransform()
            ReaderPageAnimation.COVER -> ReaderPageTransform(
                translationFraction = if (offset > 0f) offset * direction else 0f,
                shadeAlpha = if (offset > 0f) pageProgress * 0.28f else 0f,
                shadowElevationDp = if (pageProgress > 0f) 12f else 0f,
            )
        }
    }
}

@Composable
fun ReaderAnimatedPage(
    animation: ReaderPageAnimation,
    pagerState: PagerState,
    pageIndex: Int,
    reverseLayout: Boolean,
    content: @Composable () -> Unit,
) {
    val density = LocalDensity.current
    val reduceMotion = currentMotionSettings().reduceMotion
    val displayedAnimation = if (reduceMotion) ReaderPageAnimation.SLIDE else animation
    val transform = ReaderPageAnimationMath.transform(
        animation = displayedAnimation,
        pageIndex = pageIndex,
        currentPage = pagerState.currentPage,
        currentPageOffsetFraction = pagerState.currentPageOffsetFraction,
        reverseLayout = reverseLayout,
    )
    Box(
        Modifier.fillMaxSize()
            .graphicsLayer {
                val latest = ReaderPageAnimationMath.transform(
                    animation = displayedAnimation,
                    pageIndex = pageIndex,
                    currentPage = pagerState.currentPage,
                    currentPageOffsetFraction = pagerState.currentPageOffsetFraction,
                    reverseLayout = reverseLayout,
                )
                translationX = latest.translationFraction * size.width
                shadowElevation = latest.shadowElevationDp * density.density
            },
    ) {
        content()
        if (transform.shadeAlpha > 0f) {
            Box(
                Modifier.fillMaxSize()
                    .background(Color.Black.copy(alpha = transform.shadeAlpha))
                    .testTag("reader_page_animation_shade"),
            )
        }
    }
}
