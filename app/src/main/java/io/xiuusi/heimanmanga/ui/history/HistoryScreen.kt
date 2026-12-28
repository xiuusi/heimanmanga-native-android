package io.xiuusi.heimanmanga.ui.history

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import io.xiuusi.heimanmanga.data.model.ReadingHistoryEntry
import io.xiuusi.heimanmanga.data.remote.ApiUrls
import io.xiuusi.heimanmanga.data.repository.ReadingHistoryRepository
import io.xiuusi.heimanmanga.data.repository.ReadingProgressWriteCoordinator
import io.xiuusi.heimanmanga.ui.components.CoverImage
import io.xiuusi.heimanmanga.ui.components.EmptyState
import io.xiuusi.heimanmanga.ui.components.ErrorState
import io.xiuusi.heimanmanga.ui.components.MainTopBar
import io.xiuusi.heimanmanga.ui.components.PaginationFooter
import io.xiuusi.heimanmanga.ui.components.SkeletonBox
import io.xiuusi.heimanmanga.ui.theme.ThemeMode
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HistoryScreen(
    repository: ReadingHistoryRepository,
    themeMode: ThemeMode,
    onThemeClick: () -> Unit,
    onSettingsClick: () -> Unit,
    onGoHome: () -> Unit,
    onContinueReading: (mangaId: String, chapterId: String) -> Unit,
    onOpenManga: (String) -> Unit,
    onBack: (() -> Unit)? = null,
    writeCoordinator: ReadingProgressWriteCoordinator = ReadingProgressWriteCoordinator(),
    now: () -> Long = System::currentTimeMillis,
) {
    val viewModel: HistoryViewModel = viewModel { HistoryViewModel(repository, writeCoordinator) }
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHost = remember { SnackbarHostState() }
    val listState = rememberLazyListState()
    var showClearDialog by remember { mutableStateOf(false) }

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
                message = "已删除阅读记录",
                actionLabel = "撤销",
                duration = SnackbarDuration.Short,
            )
            if (result == SnackbarResult.ActionPerformed) viewModel.undoRemoval()
        }
    }
    LaunchedEffect(listState, state.hasMore, state.loadingMore, state.loadMoreFailed) {
        snapshotFlow {
            val layout = listState.layoutInfo
            (layout.visibleItemsInfo.lastOrNull()?.index ?: 0) to layout.totalItemsCount
        }.collect { (lastVisible, totalItems) ->
            if (totalItems > 0 && lastVisible >= totalItems - 2) viewModel.loadMore()
        }
    }

    Scaffold(
        topBar = {
            if (onBack != null) {
                TopAppBar(
                    title = { Text("阅读历史") },
                    navigationIcon = {
                        IconButton(onClick = onBack) {
                            Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "返回")
                        }
                    },
                )
            } else {
                MainTopBar("阅读历史", themeMode, onThemeClick, onSettingsClick)
            }
        },
        snackbarHost = { SnackbarHost(snackbarHost) },
        modifier = Modifier.testTag("history_screen"),
    ) { padding ->
        PullToRefreshBox(
            isRefreshing = state.refreshing && !state.initialLoading,
            onRefresh = { viewModel.refresh() },
            modifier = Modifier.padding(padding).fillMaxSize(),
        ) {
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                item(key = "history_header") {
                    HistoryHeader(
                        state = state,
                        onRefresh = { viewModel.refresh() },
                        onClear = { showClearDialog = true },
                    )
                }
                when {
                    state.initialLoading && state.items.isEmpty() -> {
                        items(6) { HistoryRowSkeleton() }
                    }
                    state.initialError && state.items.isEmpty() -> {
                        item(key = "history_error") {
                            ErrorState(
                                title = "加载历史记录失败",
                                message = "本地阅读记录读取失败，请重试",
                                onRetry = { viewModel.refresh(showLoading = true) },
                                modifier = Modifier.fillParentMaxSize(),
                            )
                        }
                    }
                    state.items.isEmpty() -> {
                        item(key = "history_empty") {
                            EmptyState(
                                title = "暂无阅读历史",
                                message = "去读一本，阅读进度会自动记录",
                                icon = Icons.Outlined.History,
                                actionLabel = "去首页看看",
                                onAction = onGoHome,
                                modifier = Modifier.fillParentMaxSize(),
                            )
                        }
                    }
                    else -> {
                        val buckets = groupHistoryByDay(
                            items = state.items,
                            timeOf = ReadingHistoryEntry::lastReadTime,
                            nowMillis = now(),
                        )
                        buckets.forEach { bucket ->
                            item(key = "group:${bucket.group}") {
                                Text(
                                    text = bucket.group.label,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(top = 8.dp).semantics { heading() },
                                )
                            }
                            items(
                                items = bucket.items,
                                key = { "manga:${it.mangaId}" },
                            ) { entry ->
                                HistoryRow(
                                    entry = entry,
                                    nowMillis = now(),
                                    onContinue = {
                                        onContinueReading(entry.mangaId, entry.chapter.chapterId)
                                    },
                                    onOpenDetail = { onOpenManga(entry.mangaId) },
                                    onDelete = { viewModel.requestRemoval(entry) },
                                )
                            }
                        }
                        item(key = "history_footer") {
                            PaginationFooter(
                                loading = state.loadingMore,
                                failed = state.loadMoreFailed,
                                hasMore = state.hasMore,
                                onRetry = viewModel::retryLoadMore,
                            )
                        }
                    }
                }
            }
        }
    }

    if (showClearDialog) {
        AlertDialog(
            onDismissRequest = { if (!state.clearing) showClearDialog = false },
            title = { Text("清除所有阅读历史？") },
            text = { Text("清除后不可恢复，收藏不会受到影响。") },
            confirmButton = {
                TextButton(
                    onClick = {
                        showClearDialog = false
                        viewModel.clearAll()
                    },
                    modifier = Modifier.testTag("confirm_clear_history"),
                ) {
                    Text("清除", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearDialog = false }) { Text("取消") }
            },
            modifier = Modifier.testTag("clear_history_dialog"),
        )
    }
}

@Composable
private fun HistoryHeader(
    state: HistoryUiState,
    onRefresh: () -> Unit,
    onClear: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                when {
                    state.initialLoading && state.items.isEmpty() -> "正在加载阅读记录…"
                    state.initialError && state.items.isEmpty() -> "加载失败"
                    state.items.isEmpty() -> "暂无阅读记录"
                    else -> "共 ${state.totalCount} 部阅读记录"
                },
                style = MaterialTheme.typography.titleLarge,
            )
            if (state.items.isNotEmpty()) {
                Text(
                    "左滑或通过菜单删除单条记录",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }
        if (state.clearing) {
            CircularProgressIndicator(modifier = Modifier.size(32.dp), strokeWidth = 2.dp)
        } else {
            IconButton(onClick = onRefresh, enabled = !state.initialLoading) {
                Icon(Icons.Outlined.Refresh, contentDescription = "刷新历史")
            }
            IconButton(onClick = onClear, enabled = state.items.isNotEmpty()) {
                Icon(
                    Icons.Outlined.DeleteSweep,
                    contentDescription = "清除所有历史",
                    tint = MaterialTheme.colorScheme.error,
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun HistoryRow(
    entry: ReadingHistoryEntry,
    nowMillis: Long,
    onContinue: () -> Unit,
    onOpenDetail: () -> Unit,
    onDelete: () -> Unit,
) {
    var menuExpanded by remember { mutableStateOf(false) }
    val dismissState = rememberSwipeToDismissBoxState(
        confirmValueChange = { value ->
            if (value == SwipeToDismissBoxValue.EndToStart) onDelete()
            false
        },
    )
    SwipeToDismissBox(
        state = dismissState,
        enableDismissFromStartToEnd = false,
        backgroundContent = {
            Box(
                modifier = Modifier.fillMaxSize()
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.errorContainer)
                    .padding(end = 24.dp),
                contentAlignment = Alignment.CenterEnd,
            ) {
                Icon(
                    Icons.Outlined.DeleteOutline,
                    contentDescription = "删除",
                    tint = MaterialTheme.colorScheme.onErrorContainer,
                )
            }
        },
        modifier = Modifier.testTag("history_swipe_${entry.mangaId}"),
    ) {
        Card(
            onClick = onContinue,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.fillMaxWidth().testTag("history_entry_${entry.mangaId}"),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                CoverImage(
                    url = ApiUrls.cover(entry.mangaId),
                    contentDescription = entry.title.ifBlank { "漫画封面" },
                    modifier = Modifier.size(width = 64.dp, height = 96.dp)
                        .clip(RoundedCornerShape(8.dp)),
                    showLoading = false,
                )
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = entry.title.trim().ifEmpty { "未命名漫画" },
                            style = MaterialTheme.typography.titleSmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        Text(
                            text = formatHistoryTime(nowMillis, entry.lastReadTime),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(start = 8.dp),
                        )
                    }
                    Text(
                        text = formatChapterLabel(
                            chapterNumber = entry.chapter.chapterNumber,
                            chapterTitle = entry.chapter.chapterTitle,
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(top = 4.dp),
                    )
                    val progress = entry.chapter.readingPercentage.coerceIn(0.0, 1.0).toFloat()
                    LinearProgressIndicator(
                        progress = { progress },
                        modifier = Modifier.fillMaxWidth().padding(top = 10.dp).height(4.dp),
                    )
                    Row(modifier = Modifier.padding(top = 4.dp)) {
                        Text(
                            text = "${(progress * 100).roundToInt()}%",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        if (entry.chapter.totalPages > 0) {
                            Text(
                                text = " · ${entry.chapter.currentPage + 1}/${entry.chapter.totalPages} 页",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
                Box {
                    IconButton(
                        onClick = { menuExpanded = true },
                        modifier = Modifier.testTag("history_more_${entry.mangaId}"),
                    ) {
                        Icon(Icons.Outlined.MoreVert, contentDescription = "更多操作")
                    }
                    DropdownMenu(
                        expanded = menuExpanded,
                        onDismissRequest = { menuExpanded = false },
                    ) {
                        DropdownMenuItem(
                            text = { Text("查看详情") },
                            leadingIcon = { Icon(Icons.Outlined.Info, contentDescription = null) },
                            onClick = {
                                menuExpanded = false
                                onOpenDetail()
                            },
                            modifier = Modifier.testTag("history_detail_action"),
                        )
                        DropdownMenuItem(
                            text = { Text("删除", color = MaterialTheme.colorScheme.error) },
                            leadingIcon = {
                                Icon(
                                    Icons.Outlined.DeleteOutline,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.error,
                                )
                            },
                            onClick = {
                                menuExpanded = false
                                onDelete()
                            },
                            modifier = Modifier.testTag("history_delete_action"),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun HistoryRowSkeleton() {
    Card(modifier = Modifier.fillMaxWidth().testTag("history_skeleton")) {
        Row(modifier = Modifier.padding(12.dp)) {
            SkeletonBox(Modifier.size(width = 64.dp, height = 96.dp))
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                SkeletonBox(Modifier.fillMaxWidth(0.7f).height(18.dp))
                SkeletonBox(Modifier.padding(top = 10.dp).fillMaxWidth(0.5f).height(12.dp))
                SkeletonBox(Modifier.padding(top = 18.dp).fillMaxWidth().height(4.dp))
            }
        }
    }
}
