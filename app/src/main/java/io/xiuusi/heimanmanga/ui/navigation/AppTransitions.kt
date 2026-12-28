package io.xiuusi.heimanmanga.ui.navigation

import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import io.xiuusi.heimanmanga.ui.components.DefaultMainTabRoutes
import io.xiuusi.heimanmanga.ui.theme.EmphasizedAccelerateEasing
import io.xiuusi.heimanmanga.ui.theme.EmphasizedDecelerateEasing
import io.xiuusi.heimanmanga.ui.theme.MotionSettings
import io.xiuusi.heimanmanga.ui.theme.PageEnterDurationMillis
import io.xiuusi.heimanmanga.ui.theme.PageExitDurationMillis
import io.xiuusi.heimanmanga.ui.theme.currentMotionSettings
import kotlin.math.roundToInt

enum class AppTransitionKind {
    NONE,
    SHARED_AXIS_X,
    FADE,
}

@Immutable
class AppTransitions internal constructor(
    private val motion: MotionSettings,
    private val mainTabRoutes: Set<String>,
) {
    fun kind(initialRoute: String?, targetRoute: String?): AppTransitionKind = when {
        initialRoute.isMainTabRoute() && targetRoute.isMainTabRoute() -> AppTransitionKind.NONE
        isReaderRoute(initialRoute) || isReaderRoute(targetRoute) -> AppTransitionKind.FADE
        else -> AppTransitionKind.SHARED_AXIS_X
    }

    private fun String?.isMainTabRoute(): Boolean = this != null && mainTabRoutes.contains(this)

    fun enter(
        initialRoute: String?,
        targetRoute: String?,
        pop: Boolean = false,
    ): EnterTransition {
        if (motion.reduceMotion || kind(initialRoute, targetRoute) == AppTransitionKind.NONE) {
            return EnterTransition.None
        }
        val duration = motion.durationMillis(PageEnterDurationMillis)
        val fadeDuration = motion.durationMillis((PageEnterDurationMillis * 0.7f).roundToInt())
        return when (kind(initialRoute, targetRoute)) {
            AppTransitionKind.NONE -> EnterTransition.None
            AppTransitionKind.FADE -> fadeIn(
                animationSpec = tween(durationMillis = duration, easing = EmphasizedDecelerateEasing),
            )
            AppTransitionKind.SHARED_AXIS_X -> slideInHorizontally(
                animationSpec = tween(durationMillis = duration, easing = EmphasizedDecelerateEasing),
                initialOffsetX = { width ->
                    if (pop) -parallaxOffset(width) else enterSlideOffset(width)
                },
            ) + fadeIn(
                animationSpec = tween(durationMillis = fadeDuration, easing = EmphasizedDecelerateEasing),
            )
        }
    }

    fun exit(
        initialRoute: String?,
        targetRoute: String?,
        pop: Boolean = false,
    ): ExitTransition {
        if (motion.reduceMotion || kind(initialRoute, targetRoute) == AppTransitionKind.NONE) {
            return ExitTransition.None
        }
        val duration = motion.durationMillis(PageExitDurationMillis)
        return when (kind(initialRoute, targetRoute)) {
            AppTransitionKind.NONE -> ExitTransition.None
            AppTransitionKind.FADE -> fadeOut(
                animationSpec = tween(durationMillis = duration, easing = EmphasizedAccelerateEasing),
            )
            AppTransitionKind.SHARED_AXIS_X -> slideOutHorizontally(
                animationSpec = tween(durationMillis = duration, easing = EmphasizedAccelerateEasing),
                targetOffsetX = { width ->
                    if (pop) exitPopSlideOffset(width) else -parallaxOffset(width)
                },
            ) + fadeOut(
                animationSpec = tween(durationMillis = duration, easing = EmphasizedAccelerateEasing),
            )
        }
    }
}

@Composable
fun rememberAppTransitions(
    mainTabRoutes: Set<String> = DefaultMainTabRoutes,
): AppTransitions {
    val motion = currentMotionSettings()
    return remember(motion, mainTabRoutes) {
        AppTransitions(motion = motion, mainTabRoutes = mainTabRoutes)
    }
}

fun isReaderRoute(route: String?): Boolean = route == "reader" || route?.startsWith("reader/") == true

private fun enterSlideOffset(width: Int): Int = (width * EnterSlideFraction).roundToInt()

private fun exitPopSlideOffset(width: Int): Int = (width * ExitPopSlideFraction).roundToInt()

private fun parallaxOffset(width: Int): Int = (width * ParallaxFraction).roundToInt()

private const val EnterSlideFraction = 0.08f
private const val ExitPopSlideFraction = 0.10f
private const val ParallaxFraction = 0.04f
