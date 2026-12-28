package io.xiuusi.heimanmanga.ui

import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionLayout
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import io.xiuusi.heimanmanga.data.local.FlutterLegacyImportResult
import io.xiuusi.heimanmanga.data.local.FlutterLegacyImportStatus
import io.xiuusi.heimanmanga.data.local.ReadingProgressStore
import io.xiuusi.heimanmanga.data.local.SharedPreferencesReaderSettingsStore
import io.xiuusi.heimanmanga.data.local.SharedPreferencesThemeSettingsStore
import io.xiuusi.heimanmanga.data.remote.NetworkModule
import io.xiuusi.heimanmanga.data.repository.CoilImageCacheRepository
import io.xiuusi.heimanmanga.data.repository.FavoritesRepository
import io.xiuusi.heimanmanga.data.repository.GitHubUpdateRepository
import io.xiuusi.heimanmanga.data.repository.ImageCacheRepository
import io.xiuusi.heimanmanga.data.repository.ReadingHistoryRepository
import io.xiuusi.heimanmanga.data.repository.ReadingProgressWriteCoordinator
import io.xiuusi.heimanmanga.data.repository.TagRepository
import io.xiuusi.heimanmanga.data.repository.UpdateRepository
import io.xiuusi.heimanmanga.ui.components.CoverHeroModifier
import io.xiuusi.heimanmanga.ui.components.DefaultMainTabRoutes
import io.xiuusi.heimanmanga.ui.components.DefaultMainTabs
import io.xiuusi.heimanmanga.ui.components.LocalCoverHeroModifier
import io.xiuusi.heimanmanga.ui.components.MainNavigation
import io.xiuusi.heimanmanga.ui.detail.DetailScreen
import io.xiuusi.heimanmanga.ui.favorites.FavoritesScreen
import io.xiuusi.heimanmanga.ui.history.HistoryScreen
import io.xiuusi.heimanmanga.ui.home.HomeScreen
import io.xiuusi.heimanmanga.ui.navigation.rememberAppTransitions
import io.xiuusi.heimanmanga.ui.reader.ReaderScreen
import io.xiuusi.heimanmanga.ui.reader.ReaderVolumeKeyController
import io.xiuusi.heimanmanga.ui.search.SearchScreen
import io.xiuusi.heimanmanga.ui.settings.AboutScreen
import io.xiuusi.heimanmanga.ui.settings.SettingsScreen
import io.xiuusi.heimanmanga.ui.settings.SettingsViewModel
import io.xiuusi.heimanmanga.ui.tags.TagsScreen
import io.xiuusi.heimanmanga.ui.theme.EmphasizedDecelerateEasing
import io.xiuusi.heimanmanga.ui.theme.HeimanTheme
import io.xiuusi.heimanmanga.ui.theme.PageEnterDurationMillis
import io.xiuusi.heimanmanga.ui.theme.ThemeMode
import io.xiuusi.heimanmanga.ui.theme.ThemeSettings
import io.xiuusi.heimanmanga.ui.theme.currentMotionSettings
import kotlinx.coroutines.CoroutineScope

private const val HOME = "home"
private const val SEARCH = "search"
private const val TAGS = "tags"
private const val FAVORITES = "favorites"
private const val SETTINGS = "settings"
private const val HISTORY = "history"
private const val ABOUT = "about"

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun HeimanApp(
    favoritesRepository: FavoritesRepository,
    progressStore: ReadingProgressStore,
    progressSaveScope: CoroutineScope,
    tagRepository: TagRepository = NetworkModule.tagRepository,
    readerVolumeKeyController: ReaderVolumeKeyController? = null,
    historyRepository: ReadingHistoryRepository? = null,
    progressWriteCoordinator: ReadingProgressWriteCoordinator = ReadingProgressWriteCoordinator(),
    imageCacheRepository: ImageCacheRepository? = null,
    updateRepository: UpdateRepository = GitHubUpdateRepository(),
    onAwaitLegacyImport: (suspend () -> FlutterLegacyImportResult?)? = null,
) {
    val context = LocalContext.current
    val themeSettingsStore = remember { SharedPreferencesThemeSettingsStore(context) }
    var themeSettings by remember { mutableStateOf(themeSettingsStore.load()) }
    LaunchedEffect(onAwaitLegacyImport) {
        val result = onAwaitLegacyImport?.invoke()
        if (result?.status == FlutterLegacyImportStatus.IMPORTED && result.importedPreferences > 0) {
            themeSettings = themeSettingsStore.load()
        }
    }
    val onThemeSettingsChange: (ThemeSettings) -> Unit = { updated ->
        themeSettingsStore.save(updated)
        themeSettings = updated
    }
    val effectiveImageCacheRepository = imageCacheRepository ?: remember(context) {
        CoilImageCacheRepository(context)
    }
    val transitions = rememberAppTransitions(DefaultMainTabRoutes)
    val reduceMotion = currentMotionSettings().reduceMotion

    HeimanTheme(settings = themeSettings) {
        val navController = rememberNavController()
        val readerSettingsStore = remember { SharedPreferencesReaderSettingsStore(context) }
        val backStackEntry by navController.currentBackStackEntryAsState()
        val route = backStackEntry?.destination?.route
        val mainRoute = route != null && DefaultMainTabRoutes.contains(route)

        MainNavigation(
            currentRoute = route,
            onTabSelected = { tab -> navController.openMainRoute(tab.route) },
            onSettingsClick = { navController.navigate(SETTINGS) },
            tabs = DefaultMainTabs,
            navigationVisible = mainRoute,
        ) { mainTabPadding ->
            SharedTransitionLayout(modifier = Modifier.fillMaxSize()) {
                val sharedTransitionScope = this
                val mainTabModifier = Modifier
                    .fillMaxSize()
                    .padding(mainTabPadding)
                    .consumeWindowInsets(mainTabPadding)
                NavHost(
                    navController = navController,
                    startDestination = HOME,
                    modifier = Modifier.fillMaxSize(),
                    enterTransition = {
                        transitions.enter(initialState.destination.route, targetState.destination.route)
                    },
                    exitTransition = {
                        transitions.exit(initialState.destination.route, targetState.destination.route)
                    },
                    popEnterTransition = {
                        transitions.enter(
                            initialState.destination.route,
                            targetState.destination.route,
                            pop = true,
                        )
                    },
                    popExitTransition = {
                        transitions.exit(
                            initialState.destination.route,
                            targetState.destination.route,
                            pop = true,
                        )
                    },
                ) {
                    composable(HOME) {
                        Box(mainTabModifier) {
                            ProvideCoverHero(sharedTransitionScope, this@composable, reduceMotion) {
                                HomeScreen(
                                    repository = NetworkModule.repository,
                                    themeMode = themeSettings.mode,
                                    onThemeClick = {
                                        onThemeSettingsChange(
                                            themeSettings.copy(mode = nextTheme(themeSettings.mode)),
                                        )
                                    },
                                    onSettingsClick = { navController.navigate(SETTINGS) },
                                    onOpenManga = { id -> navController.navigate("detail/$id") },
                                )
                            }
                        }
                    }
                    composable(SEARCH) {
                        Box(mainTabModifier) {
                            ProvideCoverHero(sharedTransitionScope, this@composable, reduceMotion) {
                                SearchScreen(
                                    repository = NetworkModule.repository,
                                    themeMode = themeSettings.mode,
                                    onThemeClick = {
                                        onThemeSettingsChange(
                                            themeSettings.copy(mode = nextTheme(themeSettings.mode)),
                                        )
                                    },
                                    onSettingsClick = { navController.navigate(SETTINGS) },
                                    onOpenManga = { id -> navController.navigate("detail/$id") },
                                )
                            }
                        }
                    }
                    composable(TAGS) {
                        Box(mainTabModifier) {
                            ProvideCoverHero(sharedTransitionScope, this@composable, reduceMotion) {
                                TagsScreen(
                                    repository = tagRepository,
                                    themeMode = themeSettings.mode,
                                    onThemeClick = {
                                        onThemeSettingsChange(
                                            themeSettings.copy(mode = nextTheme(themeSettings.mode)),
                                        )
                                    },
                                    onSettingsClick = { navController.navigate(SETTINGS) },
                                    onOpenManga = { id -> navController.navigate("detail/$id") },
                                )
                            }
                        }
                    }
                    composable(FAVORITES) {
                        Box(mainTabModifier) {
                            ProvideCoverHero(sharedTransitionScope, this@composable, reduceMotion) {
                                FavoritesScreen(
                                    repository = favoritesRepository,
                                    themeMode = themeSettings.mode,
                                    onThemeClick = {
                                        onThemeSettingsChange(
                                            themeSettings.copy(mode = nextTheme(themeSettings.mode)),
                                        )
                                    },
                                    onSettingsClick = { navController.navigate(SETTINGS) },
                                    onGoHome = { navController.openMainRoute(HOME) },
                                    onOpenManga = { id -> navController.navigate("detail/$id") },
                                )
                            }
                        }
                    }
                    composable(SETTINGS) {
                        val settingsViewModel = historyRepository?.let { repo ->
                            viewModel {
                                SettingsViewModel(
                                    historyRepository = repo,
                                    writeCoordinator = progressWriteCoordinator,
                                    imageCacheRepository = effectiveImageCacheRepository,
                                    updateRepository = updateRepository,
                                )
                            }
                        }
                        SettingsScreen(
                            settings = themeSettings,
                            onSettingsChange = onThemeSettingsChange,
                            onBack = navController::popBackStack,
                            onAboutClick = { navController.navigate(ABOUT) },
                            onHistoryClick = historyRepository?.let {
                                { navController.navigate(HISTORY) }
                            },
                            settingsViewModel = settingsViewModel,
                        )
                    }
                    if (historyRepository != null) {
                        composable(HISTORY) {
                            HistoryScreen(
                                repository = historyRepository,
                                themeMode = themeSettings.mode,
                                onThemeClick = {
                                    onThemeSettingsChange(
                                        themeSettings.copy(mode = nextTheme(themeSettings.mode)),
                                    )
                                },
                                onSettingsClick = { navController.popBackStack() },
                                onGoHome = { navController.openMainRoute(HOME) },
                                onContinueReading = { mangaId, chapterId ->
                                    navController.navigate("reader/$mangaId/$chapterId")
                                },
                                onOpenManga = { id -> navController.navigate("detail/$id") },
                                onBack = navController::popBackStack,
                                writeCoordinator = progressWriteCoordinator,
                            )
                        }
                    }
                    composable(ABOUT) {
                        AboutScreen(onBack = navController::popBackStack)
                    }
                    composable(
                        route = "detail/{mangaId}",
                        arguments = listOf(navArgument("mangaId") { type = NavType.StringType }),
                    ) { entry ->
                        ProvideCoverHero(sharedTransitionScope, this, reduceMotion) {
                            DetailScreen(
                                mangaId = requireNotNull(entry.arguments?.getString("mangaId")),
                                repository = NetworkModule.repository,
                                progressStore = progressStore,
                                favoritesRepository = favoritesRepository,
                                onBack = navController::popBackStack,
                                onRead = { mangaId, chapterId ->
                                    navController.navigate("reader/$mangaId/$chapterId")
                                },
                                tagRepository = tagRepository,
                                onOpenManga = { id -> navController.navigate("detail/$id") },
                                progressWriteCoordinator = progressWriteCoordinator,
                            )
                        }
                    }
                    composable(
                        route = "reader/{mangaId}/{chapterId}",
                        arguments = listOf(
                            navArgument("mangaId") { type = NavType.StringType },
                            navArgument("chapterId") { type = NavType.StringType },
                        ),
                    ) { entry ->
                        ReaderScreen(
                            mangaId = requireNotNull(entry.arguments?.getString("mangaId")),
                            chapterId = requireNotNull(entry.arguments?.getString("chapterId")),
                            repository = NetworkModule.repository,
                            progressStore = progressStore,
                            settingsStore = readerSettingsStore,
                            volumeKeyController = readerVolumeKeyController,
                            progressSaveScope = progressSaveScope,
                            progressWriteCoordinator = progressWriteCoordinator,
                            onExit = navController::popBackStack,
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
private fun ProvideCoverHero(
    sharedTransitionScope: SharedTransitionScope,
    animatedVisibilityScope: AnimatedVisibilityScope,
    reduceMotion: Boolean,
    content: @Composable () -> Unit,
) {
    val provider = if (reduceMotion) {
        null
    } else {
        remember(sharedTransitionScope, animatedVisibilityScope) {
            CoverHeroModifier { heroKey ->
                with(sharedTransitionScope) {
                    Modifier.sharedElement(
                        sharedContentState = rememberSharedContentState(key = heroKey),
                        animatedVisibilityScope = animatedVisibilityScope,
                        boundsTransform = { _, _ ->
                            tween(
                                durationMillis = PageEnterDurationMillis,
                                easing = EmphasizedDecelerateEasing,
                            )
                        },
                        clipInOverlayDuringTransition = OverlayClip(RoundedCornerShape(12.dp)),
                    )
                }
            }
        }
    }
    CompositionLocalProvider(LocalCoverHeroModifier provides provider, content = content)
}

private fun NavHostController.openMainRoute(route: String) {
    navigate(route) {
        popUpTo(graph.findStartDestination().id) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
}

private fun nextTheme(current: ThemeMode): ThemeMode = when (current) {
    ThemeMode.AUTO -> ThemeMode.LIGHT
    ThemeMode.LIGHT -> ThemeMode.DARK
    ThemeMode.DARK -> ThemeMode.AUTO
}
