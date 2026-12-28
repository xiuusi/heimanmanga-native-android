package io.xiuusi.heimanmanga.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Label
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import io.xiuusi.heimanmanga.ui.theme.EmphasizedAccelerateEasing
import io.xiuusi.heimanmanga.ui.theme.EmphasizedDecelerateEasing
import io.xiuusi.heimanmanga.ui.theme.currentMotionSettings

@Immutable
data class MainTab(
    val route: String,
    val label: String,
    val icon: ImageVector,
    val selectedIcon: ImageVector = icon,
)

val DefaultMainTabs: List<MainTab> = listOf(
    MainTab("home", "首页", Icons.Outlined.Home),
    MainTab("search", "搜索", Icons.Outlined.Search),
    MainTab("tags", "标签", Icons.AutoMirrored.Outlined.Label),
    MainTab("favorites", "收藏", Icons.Outlined.FavoriteBorder),
)

val DefaultMainTabRoutes: Set<String> = DefaultMainTabs.mapTo(linkedSetOf(), MainTab::route)

@Composable
fun MainBottomBar(
    currentRoute: String?,
    onTabSelected: (MainTab) -> Unit,
    tabs: List<MainTab> = DefaultMainTabs,
    modifier: Modifier = Modifier,
) {
    requireValidTabs(tabs)
    NavigationBar(modifier = modifier.testTag("main_bottom_bar")) {
        tabs.forEach { tab ->
            val selected = tab.route == currentRoute
            NavigationBarItem(
                selected = selected,
                onClick = { onTabSelected(tab) },
                icon = {
                    Icon(
                        imageVector = if (selected) tab.selectedIcon else tab.icon,
                        contentDescription = null,
                    )
                },
                label = { Text(tab.label) },
                modifier = Modifier.testTag("main_tab_${tab.route}"),
            )
        }
    }
}

@Composable
fun MainNavigationRail(
    currentRoute: String?,
    onTabSelected: (MainTab) -> Unit,
    onSettingsClick: () -> Unit,
    tabs: List<MainTab> = DefaultMainTabs,
    modifier: Modifier = Modifier,
) {
    requireValidTabs(tabs)
    NavigationRail(
        modifier = modifier.fillMaxHeight().testTag("main_navigation_rail"),
        header = { Spacer(Modifier.height(8.dp)) },
    ) {
        tabs.forEach { tab ->
            val selected = tab.route == currentRoute
            NavigationRailItem(
                selected = selected,
                onClick = { onTabSelected(tab) },
                icon = {
                    Icon(
                        imageVector = if (selected) tab.selectedIcon else tab.icon,
                        contentDescription = null,
                    )
                },
                label = { Text(tab.label) },
                modifier = Modifier.testTag("main_tab_${tab.route}"),
            )
        }
        Spacer(Modifier.weight(1f))
        IconButton(
            onClick = onSettingsClick,
            modifier = Modifier.padding(bottom = 16.dp).testTag("main_settings"),
        ) {
            Icon(Icons.Outlined.Settings, contentDescription = "设置")
        }
    }
}

@Composable
fun MainNavigation(
    currentRoute: String?,
    onTabSelected: (MainTab) -> Unit,
    onSettingsClick: () -> Unit,
    modifier: Modifier = Modifier,
    tabs: List<MainTab> = DefaultMainTabs,
    navigationVisible: Boolean = true,
    useNavigationRail: Boolean = rememberResponsiveLayoutInfo().useNavigationRail,
    content: @Composable (PaddingValues) -> Unit,
) {
    requireValidTabs(tabs)
    val motion = currentMotionSettings()
    val reduceMotion = motion.reduceMotion
    if (useNavigationRail) {
        Row(modifier = modifier.fillMaxSize()) {
            AnimatedVisibility(
                visible = navigationVisible,
                enter = if (reduceMotion) {
                    EnterTransition.None
                } else {
                    slideInHorizontally(
                        animationSpec = tween(motion.durationMillis(240), easing = EmphasizedDecelerateEasing),
                        initialOffsetX = { -it },
                    ) + fadeIn(tween(motion.durationMillis(180), easing = EmphasizedDecelerateEasing))
                },
                exit = if (reduceMotion) {
                    ExitTransition.None
                } else {
                    slideOutHorizontally(
                        animationSpec = tween(motion.durationMillis(160), easing = EmphasizedAccelerateEasing),
                        targetOffsetX = { -it },
                    ) + fadeOut(tween(motion.durationMillis(140), easing = EmphasizedAccelerateEasing))
                },
            ) {
                Row(modifier = Modifier.fillMaxHeight()) {
                    MainNavigationRail(
                        currentRoute = currentRoute,
                        onTabSelected = onTabSelected,
                        onSettingsClick = onSettingsClick,
                        tabs = tabs,
                    )
                    VerticalDivider(modifier = Modifier.fillMaxHeight().width(1.dp))
                }
            }
            Box(Modifier.weight(1f)) {
                content(PaddingValues())
            }
        }
    } else {
        val density = LocalDensity.current
        val navBarBottomPadding = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
        var measuredBottomBarHeightPx by remember { mutableIntStateOf(0) }
        val bottomBarPadding = if (measuredBottomBarHeightPx > 0) {
            with(density) { measuredBottomBarHeightPx.toDp() }
        } else {
            80.dp + navBarBottomPadding
        }
        Box(modifier = modifier.fillMaxSize()) {
            content(PaddingValues(bottom = bottomBarPadding))
            AnimatedVisibility(
                visible = navigationVisible,
                modifier = Modifier.align(Alignment.BottomCenter),
                enter = if (reduceMotion) {
                    EnterTransition.None
                } else {
                    slideInVertically(
                        animationSpec = tween(motion.durationMillis(260), easing = EmphasizedDecelerateEasing),
                        initialOffsetY = { it },
                    ) + fadeIn(tween(motion.durationMillis(180), easing = EmphasizedDecelerateEasing))
                },
                exit = if (reduceMotion) {
                    ExitTransition.None
                } else {
                    slideOutVertically(
                        animationSpec = tween(motion.durationMillis(160), easing = EmphasizedAccelerateEasing),
                        targetOffsetY = { it },
                    ) + fadeOut(tween(motion.durationMillis(130), easing = EmphasizedAccelerateEasing))
                },
            ) {
                MainBottomBar(
                    currentRoute = currentRoute,
                    onTabSelected = onTabSelected,
                    tabs = tabs,
                    modifier = Modifier.onSizeChanged { size ->
                        if (size.height > 0) measuredBottomBarHeightPx = size.height
                    },
                )
            }
        }
    }
}

private fun requireValidTabs(tabs: List<MainTab>) {
    require(tabs.isNotEmpty()) { "At least one main tab is required" }
    require(tabs.all { it.route.isNotBlank() && it.label.isNotBlank() }) {
        "Main tab routes and labels must not be blank"
    }
    require(tabs.map(MainTab::route).distinct().size == tabs.size) {
        "Main tab routes must be unique"
    }
}
