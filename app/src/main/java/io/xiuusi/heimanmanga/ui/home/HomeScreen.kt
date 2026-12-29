package io.xiuusi.heimanmanga.ui.home

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import io.xiuusi.heimanmanga.data.repository.MangaPreviewCache
import io.xiuusi.heimanmanga.data.repository.MangaRepository
import io.xiuusi.heimanmanga.ui.components.MainTopBar
import io.xiuusi.heimanmanga.ui.components.MangaGrid
import io.xiuusi.heimanmanga.ui.components.mainTopBarContentPadding
import io.xiuusi.heimanmanga.ui.components.mangaCoverHeroKey
import io.xiuusi.heimanmanga.ui.theme.ThemeMode

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    repository: MangaRepository,
    themeMode: ThemeMode,
    onThemeClick: () -> Unit,
    onSettingsClick: () -> Unit,
    onOpenManga: (String) -> Unit,
) {
    val viewModel: HomeViewModel = viewModel { HomeViewModel(repository) }
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHost = remember { SnackbarHostState() }

    LaunchedEffect(state.notice) {
        state.notice?.let {
            snackbarHost.showSnackbar(it)
            viewModel.consumeNotice()
        }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHost) },
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
    ) { padding ->
        Box(modifier = Modifier.padding(padding).fillMaxSize()) {
            PullToRefreshBox(
                isRefreshing = state.refreshing,
                onRefresh = viewModel::loadFirstPage,
                modifier = Modifier.fillMaxSize().testTag("home_screen"),
            ) {
                MangaGrid(
                    items = state.items,
                    cursor = state.cursor,
                    initialLoading = state.initialLoading,
                    initialError = state.initialError,
                    loadingMore = state.loadingMore,
                    loadMoreFailed = state.loadMoreFailed,
                    onRetry = viewModel::loadFirstPage,
                    onLoadMore = if (state.loadMoreFailed) viewModel::retryLoadMore else viewModel::loadMore,
                    onOpen = {
                        MangaPreviewCache.put(it)
                        onOpenManga(it.id)
                    },
                    heroKey = { mangaCoverHeroKey(it.id) },
                    compact = true,
                    topContentPadding = mainTopBarContentPadding() + 8.dp,
                    header = {
                        Column {
                            CarouselSection(
                                items = state.carousel,
                                loading = state.carouselLoading,
                                failed = state.carouselError,
                                onRetry = viewModel::loadCarousel,
                                onOpenManga = onOpenManga,
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                            ) {
                                Text(
                                    "全部漫画",
                                    style = MaterialTheme.typography.titleLarge,
                                    modifier = Modifier.weight(1f),
                                )
                                if (state.cursor.total > 0) {
                                    Text(
                                        "共 ${state.cursor.total} 本",
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        style = MaterialTheme.typography.bodyMedium,
                                    )
                                }
                            }
                        }
                    },
                )
            }
            MainTopBar(
                title = "嘿漫 Native",
                themeMode = themeMode,
                onThemeClick = onThemeClick,
                onSettingsClick = onSettingsClick,
                modifier = Modifier.align(Alignment.TopCenter),
            )
        }
    }
}
