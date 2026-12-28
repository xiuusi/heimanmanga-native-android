package io.xiuusi.heimanmanga.ui.favorites

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import io.xiuusi.heimanmanga.data.model.FavoriteManga
import io.xiuusi.heimanmanga.data.model.PageCursor
import io.xiuusi.heimanmanga.data.repository.FavoritesRepository
import io.xiuusi.heimanmanga.data.repository.MangaPreviewCache
import io.xiuusi.heimanmanga.ui.components.MainTopBar
import io.xiuusi.heimanmanga.ui.components.MangaGrid
import io.xiuusi.heimanmanga.ui.components.mangaCoverHeroKey
import io.xiuusi.heimanmanga.ui.theme.ThemeMode

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FavoritesScreen(
    repository: FavoritesRepository,
    themeMode: ThemeMode,
    onThemeClick: () -> Unit,
    onSettingsClick: () -> Unit,
    onGoHome: () -> Unit,
    onOpenManga: (String) -> Unit,
) {
    val viewModel: FavoritesViewModel = viewModel { FavoritesViewModel(repository) }
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHost = remember { SnackbarHostState() }
    var actionItem by remember { mutableStateOf<FavoriteManga?>(null) }

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.refresh() }
    LifecycleEventEffect(Lifecycle.Event.ON_PAUSE) { viewModel.commitPendingRemoval() }
    LaunchedEffect(state.notice) {
        state.notice?.let {
            snackbarHost.showSnackbar(it)
            viewModel.consumeNotice()
        }
    }
    LaunchedEffect(state.pendingRemoval) {
        if (state.pendingRemoval != null) {
            val result = snackbarHost.showSnackbar(
                message = "已取消收藏",
                actionLabel = "撤销",
                duration = SnackbarDuration.Short,
            )
            if (result == SnackbarResult.ActionPerformed) viewModel.undoRemoval()
        }
    }

    Scaffold(
        topBar = { MainTopBar("收藏", themeMode, onThemeClick, onSettingsClick) },
        snackbarHost = { SnackbarHost(snackbarHost) },
        modifier = Modifier.testTag("favorites_screen"),
    ) { padding ->
        PullToRefreshBox(
            isRefreshing = state.refreshing,
            onRefresh = { viewModel.refresh() },
            modifier = Modifier.padding(padding).fillMaxSize(),
        ) {
            MangaGrid(
                items = state.items.map(FavoriteManga::toManga),
                cursor = PageCursor(
                    nextPage = if (state.hasMore) 1 else 2,
                    totalPages = 1,
                    total = state.totalCount,
                ),
                initialLoading = state.initialLoading,
                initialError = state.initialError,
                loadingMore = state.loadingMore,
                loadMoreFailed = state.loadMoreFailed,
                onRetry = { viewModel.refresh(showLoading = true) },
                onLoadMore = if (state.loadMoreFailed) viewModel::retryLoadMore else viewModel::loadMore,
                onOpen = {
                    MangaPreviewCache.put(it)
                    onOpenManga(it.id)
                },
                heroKey = { mangaCoverHeroKey(it.id) },
                onLongPress = { manga ->
                    actionItem = state.items.firstOrNull { it.mangaId == manga.id }
                },
                emptyTitle = "还没有收藏",
                emptyMessage = "在详情页点击收藏，作品会出现在这里",
                emptyIcon = Icons.Outlined.FavoriteBorder,
                emptyActionLabel = "去首页看看",
                onEmptyAction = onGoHome,
                errorMessage = "本地收藏读取失败，请重试",
                header = {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(bottom = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                when {
                                    state.initialLoading && state.items.isEmpty() -> "正在加载收藏…"
                                    state.initialError && state.items.isEmpty() -> "加载失败"
                                    state.items.isEmpty() -> "暂无收藏"
                                    else -> "共 ${state.totalCount} 部收藏"
                                },
                                style = MaterialTheme.typography.titleLarge,
                            )
                            if (state.items.isNotEmpty()) {
                                Text(
                                    "长按卡片可取消收藏",
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    style = MaterialTheme.typography.bodySmall,
                                )
                            }
                        }
                        IconButton(
                            onClick = { viewModel.refresh() },
                            enabled = !state.initialLoading,
                        ) {
                            Icon(Icons.Outlined.Refresh, contentDescription = "刷新收藏")
                        }
                    }
                },
            )
        }
    }

    actionItem?.let { item ->
        ModalBottomSheet(
            onDismissRequest = { actionItem = null },
            modifier = Modifier.testTag("favorite_actions_sheet"),
        ) {
            Text(
                item.title.trim().ifEmpty { "未命名漫画" },
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 12.dp),
            )
            ListItem(
                headlineContent = { Text("取消收藏", color = MaterialTheme.colorScheme.error) },
                leadingContent = {
                    Icon(
                        Icons.Outlined.DeleteOutline,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.error,
                    )
                },
                modifier = Modifier.clickable {
                    actionItem = null
                    viewModel.requestRemoval(item)
                }.testTag("remove_favorite_action"),
            )
            ListItem(
                headlineContent = { Text("查看详情") },
                leadingContent = { Icon(Icons.Outlined.Info, contentDescription = null) },
                modifier = Modifier.clickable {
                    actionItem = null
                    onOpenManga(item.mangaId)
                },
            )
            Spacer(Modifier.navigationBarsPadding())
        }
    }
}
