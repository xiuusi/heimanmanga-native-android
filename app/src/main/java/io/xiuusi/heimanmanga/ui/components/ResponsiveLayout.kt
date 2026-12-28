package io.xiuusi.heimanmanga.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

val CompactWidthBreakpoint = 600.dp
val MediumWidthBreakpoint = 840.dp
val ExpandedWidthBreakpoint = 1200.dp
val DefaultMaxContentWidth = 1200.dp

enum class WindowWidthSizeClass {
    COMPACT,
    MEDIUM,
    EXPANDED,
    LARGE,
}

@Immutable
data class ResponsiveLayoutInfo(
    val windowWidth: Dp,
    val widthSizeClass: WindowWidthSizeClass,
    val horizontalPadding: Dp,
    val maxContentWidth: Dp,
    val useNavigationRail: Boolean,
    val gridColumns: Int,
    val gridGutter: Dp,
)

fun responsiveLayoutInfo(windowWidth: Dp): ResponsiveLayoutInfo {
    val width = windowWidth.coerceAtLeast(0.dp)
    val sizeClass = when {
        width < CompactWidthBreakpoint -> WindowWidthSizeClass.COMPACT
        width < MediumWidthBreakpoint -> WindowWidthSizeClass.MEDIUM
        width < ExpandedWidthBreakpoint -> WindowWidthSizeClass.EXPANDED
        else -> WindowWidthSizeClass.LARGE
    }
    return ResponsiveLayoutInfo(
        windowWidth = width,
        widthSizeClass = sizeClass,
        horizontalPadding = when (sizeClass) {
            WindowWidthSizeClass.COMPACT -> 16.dp
            WindowWidthSizeClass.MEDIUM -> 24.dp
            WindowWidthSizeClass.EXPANDED, WindowWidthSizeClass.LARGE -> 32.dp
        },
        maxContentWidth = DefaultMaxContentWidth,
        useNavigationRail = width >= CompactWidthBreakpoint,
        gridColumns = when (sizeClass) {
            WindowWidthSizeClass.COMPACT -> 2
            WindowWidthSizeClass.MEDIUM -> 3
            WindowWidthSizeClass.EXPANDED -> 4
            WindowWidthSizeClass.LARGE -> 5
        },
        gridGutter = when (sizeClass) {
            WindowWidthSizeClass.COMPACT, WindowWidthSizeClass.MEDIUM -> 16.dp
            WindowWidthSizeClass.EXPANDED -> 20.dp
            WindowWidthSizeClass.LARGE -> 24.dp
        },
    )
}

@Composable
fun rememberResponsiveLayoutInfo(
    windowWidth: Dp = LocalConfiguration.current.screenWidthDp.dp,
): ResponsiveLayoutInfo = remember(windowWidth) { responsiveLayoutInfo(windowWidth) }

@Composable
fun ResponsiveLayout(
    modifier: Modifier = Modifier,
    pageTitle: String? = null,
    applyHorizontalPadding: Boolean = true,
    maxContentWidth: Dp = DefaultMaxContentWidth,
    content: @Composable (ResponsiveLayoutInfo) -> Unit,
) {
    val info = rememberResponsiveLayoutInfo()
    Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        var contentModifier = Modifier
            .widthIn(max = maxContentWidth.coerceAtLeast(0.dp))
            .fillMaxWidth()
        if (applyHorizontalPadding) {
            contentModifier = contentModifier.padding(horizontal = info.horizontalPadding)
        }
        if (!pageTitle.isNullOrBlank()) {
            contentModifier = contentModifier.semantics { paneTitle = pageTitle }
        }
        Box(modifier = contentModifier) {
            content(info.copy(maxContentWidth = maxContentWidth.coerceAtLeast(0.dp)))
        }
    }
}
