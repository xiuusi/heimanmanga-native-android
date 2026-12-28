package io.xiuusi.heimanmanga.ui.tags

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.automirrored.outlined.Label
import androidx.compose.material.icons.outlined.Clear
import androidx.compose.material.icons.outlined.ExpandLess
import androidx.compose.material.icons.outlined.ExpandMore
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import io.xiuusi.heimanmanga.data.model.Tag
import io.xiuusi.heimanmanga.data.repository.MangaPreviewCache
import io.xiuusi.heimanmanga.data.repository.TagRepository
import io.xiuusi.heimanmanga.ui.components.EmptyState
import io.xiuusi.heimanmanga.ui.components.ErrorState
import io.xiuusi.heimanmanga.ui.components.MainTopBar
import io.xiuusi.heimanmanga.ui.components.MangaGrid
import io.xiuusi.heimanmanga.ui.components.mangaCoverHeroKey
import io.xiuusi.heimanmanga.ui.components.SkeletonBox
import io.xiuusi.heimanmanga.ui.components.TagChip
import io.xiuusi.heimanmanga.ui.theme.ThemeMode

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TagsScreen(
    repository: TagRepository,
    themeMode: ThemeMode,
    onThemeClick: () -> Unit,
    onSettingsClick: () -> Unit,
    onOpenManga: (String) -> Unit,
) {
    val viewModel: TagsViewModel = viewModel { TagsViewModel(repository) }
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHost = remember { SnackbarHostState() }
    val browseState = rememberLazyListState()
    val resultGridState = rememberLazyGridState()
    val keyboard = LocalSoftwareKeyboardController.current

    BackHandler(enabled = state.phase == TagsPhase.RESULT, onBack = viewModel::backToBrowse)
    LaunchedEffect(state.notice) {
        state.notice?.let {
            snackbarHost.showSnackbar(it)
            viewModel.consumeNotice()
        }
    }
    LaunchedEffect(state.selectedTag?.id) {
        if (state.phase == TagsPhase.RESULT) resultGridState.scrollToItem(0)
    }

    Scaffold(
        topBar = { MainTopBar("标签", themeMode, onThemeClick, onSettingsClick) },
        snackbarHost = { SnackbarHost(snackbarHost) },
        modifier = Modifier.testTag("tags_screen"),
    ) { padding ->
        if (state.phase == TagsPhase.BROWSE) {
            BrowseContent(
                state = state,
                viewModel = viewModel,
                browseState = browseState,
                onSubmit = {
                    keyboard?.hide()
                    viewModel.submitSearch()
                },
                modifier = Modifier.padding(padding),
            )
        } else {
            ResultContent(
                state = state,
                viewModel = viewModel,
                gridState = resultGridState,
                onOpenManga = onOpenManga,
                modifier = Modifier.padding(padding),
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun BrowseContent(
    state: TagsUiState,
    viewModel: TagsViewModel,
    browseState: androidx.compose.foundation.lazy.LazyListState,
    onSubmit: () -> Unit,
    modifier: Modifier,
) {
    PullToRefreshBox(
        isRefreshing = state.refreshing,
        onRefresh = viewModel::loadBrowse,
        modifier = modifier.fillMaxSize(),
    ) {
        LazyColumn(
            state = browseState,
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.align(Alignment.TopCenter).widthIn(max = 840.dp).fillMaxWidth()
                .testTag("tags_browse_list"),
        ) {
            item {
                OutlinedTextField(
                    value = state.searchInput,
                    onValueChange = viewModel::updateSearchInput,
                    modifier = Modifier.fillMaxWidth().testTag("tag_search_input"),
                    placeholder = { Text("搜索标签…") },
                    leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
                    trailingIcon = {
                        if (state.searchInput.isNotEmpty()) {
                            IconButton(onClick = viewModel::clearSearch) {
                                Icon(Icons.Outlined.Clear, contentDescription = "清空标签搜索")
                            }
                        }
                    },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { onSubmit() }),
                )
            }
            item {
                if (state.searching) {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth().height(2.dp))
                } else {
                    Spacer(Modifier.height(2.dp))
                }
            }
            when {
                state.initialLoading -> item { TagBrowseSkeleton() }
                state.initialError -> item {
                    ErrorState("标签数据加载失败，请检查网络后重试", viewModel::loadBrowse)
                }
                else -> {
                    if (!state.searchMode) {
                        state.selectedNamespace?.description?.takeIf { it.isNotBlank() }?.let { description ->
                            item {
                                NamespaceInfo(
                                    description = description,
                                    expanded = state.infoExpanded,
                                    onToggle = viewModel::toggleInfo,
                                )
                            }
                        }
                        if (state.namespaces.isNotEmpty()) {
                            item {
                                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    items(state.namespaces, key = { it.id }) { namespace ->
                                        FilterChip(
                                            selected = namespace.id == state.selectedNamespaceId,
                                            onClick = { viewModel.selectNamespace(namespace.id) },
                                            label = { Text(namespace.displayName) },
                                            modifier = Modifier.testTag("namespace_${namespace.id}"),
                                        )
                                    }
                                }
                            }
                        }
                    }
                    if (state.searchMode) {
                        when {
                            state.searchError -> item {
                                ErrorState(
                                    message = "网络连接失败，请检查网络后重试",
                                    onRetry = viewModel::retrySearch,
                                    title = "标签搜索失败",
                                )
                            }
                            state.searching && state.activeTags.isEmpty() -> item { TagBrowseSkeleton() }
                            !state.searching && state.activeTags.isEmpty() -> item {
                                EmptyState(
                                    title = "没有找到相关标签",
                                    message = "换个关键词试试",
                                    icon = Icons.AutoMirrored.Outlined.Label,
                                    actionLabel = "清除搜索",
                                    onAction = viewModel::clearSearch,
                                )
                            }
                            else -> {
                                item {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(
                                            "全站搜索「${state.searchQuery}」",
                                            style = MaterialTheme.typography.titleMedium,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f),
                                        )
                                        Text(
                                            "${state.activeTags.size} 个标签",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                                tagItems(state, viewModel)
                            }
                        }
                    } else if (state.browseTags.isEmpty()) {
                        item {
                            EmptyState(
                                title = "该分类暂无标签",
                                message = "换个分类看看",
                                icon = Icons.AutoMirrored.Outlined.Label,
                            )
                        }
                    } else {
                        tagItems(state, viewModel)
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
private fun androidx.compose.foundation.lazy.LazyListScope.tagItems(
    state: TagsUiState,
    viewModel: TagsViewModel,
) {
    item {
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth().testTag("tag_list"),
        ) {
            state.visibleTags.forEach { tag ->
                TagChip(tag = tag, onClick = { viewModel.openTag(tag) })
            }
        }
    }
    if (state.activeTags.size > TagsUiState.MAX_COLLAPSED_TAGS) {
        item {
            TextButton(onClick = viewModel::toggleShowAllTags, modifier = Modifier.testTag("toggle_all_tags")) {
                Text(if (state.showAllTags) "收起" else "展开全部（${state.activeTags.size}）")
            }
        }
    }
}

@Composable
private fun NamespaceInfo(description: String, expanded: Boolean, onToggle: () -> Unit) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.fillMaxWidth().clickable(onClick = onToggle).testTag("namespace_info"),
    ) {
        Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                description,
                maxLines = if (expanded) Int.MAX_VALUE else 2,
                overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.weight(1f),
            )
            Icon(
                if (expanded) Icons.Outlined.ExpandLess else Icons.Outlined.ExpandMore,
                contentDescription = if (expanded) "收起分类说明" else "展开分类说明",
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TagBrowseSkeleton() {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxWidth().testTag("tag_skeleton"),
    ) {
        repeat(12) { index ->
            SkeletonBox(Modifier.width(if (index % 3 == 0) 112.dp else 88.dp).height(48.dp))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ResultContent(
    state: TagsUiState,
    viewModel: TagsViewModel,
    gridState: androidx.compose.foundation.lazy.grid.LazyGridState,
    onOpenManga: (String) -> Unit,
    modifier: Modifier,
) {
    Column(modifier.fillMaxSize()) {
        Surface(color = MaterialTheme.colorScheme.surface) {
            Row(
                modifier = Modifier.fillMaxWidth().height(64.dp).padding(horizontal = 8.dp).testTag("tag_result_bar"),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = viewModel::backToBrowse) {
                    Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "返回标签")
                }
                Column {
                    Text(state.selectedTag?.name.orEmpty(), style = MaterialTheme.typography.titleMedium)
                    if (!state.resultLoading && !state.resultError && state.resultItems.isNotEmpty()) {
                        Text(
                            "共 ${state.resultCursor.total} 本",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
        PullToRefreshBox(
            isRefreshing = state.resultRefreshing,
            onRefresh = viewModel::refreshResult,
            modifier = Modifier.fillMaxSize(),
        ) {
            MangaGrid(
                items = state.resultItems,
                cursor = state.resultCursor,
                initialLoading = state.resultLoading,
                initialError = state.resultError,
                loadingMore = state.resultLoadingMore,
                loadMoreFailed = state.resultLoadMoreFailed,
                onRetry = viewModel::retryResult,
                onLoadMore = if (state.resultLoadMoreFailed) viewModel::retryLoadMore else viewModel::loadMore,
                onOpen = {
                    MangaPreviewCache.put(it)
                    onOpenManga(it.id)
                },
                heroKey = { mangaCoverHeroKey(it.id) },
                gridState = gridState,
                compact = true,
                emptyTitle = "该标签下暂无漫画",
                emptyMessage = "换个标签，或稍后再来看看",
                emptyIcon = Icons.AutoMirrored.Outlined.Label,
                emptyActionLabel = "返回标签",
                onEmptyAction = viewModel::backToBrowse,
            )
        }
    }
}
