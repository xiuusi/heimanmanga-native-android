package io.xiuusi.heimanmanga.ui.search

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Clear
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import io.xiuusi.heimanmanga.data.model.SearchType
import io.xiuusi.heimanmanga.data.repository.MangaPreviewCache
import io.xiuusi.heimanmanga.data.repository.MangaRepository
import io.xiuusi.heimanmanga.ui.components.MainTopBar
import io.xiuusi.heimanmanga.ui.components.MangaGrid
import io.xiuusi.heimanmanga.ui.components.mangaCoverHeroKey
import io.xiuusi.heimanmanga.ui.theme.ThemeMode

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SearchScreen(
    repository: MangaRepository,
    themeMode: ThemeMode,
    onThemeClick: () -> Unit,
    onSettingsClick: () -> Unit,
    onOpenManga: (String) -> Unit,
) {
    val viewModel: SearchViewModel = viewModel { SearchViewModel(repository) }
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHost = remember { SnackbarHostState() }
    val gridState = rememberLazyGridState()
    val keyboard = LocalSoftwareKeyboardController.current

    BackHandler(enabled = state.phase != SearchPhase.HOME, onBack = viewModel::goHome)
    LaunchedEffect(state.notice) {
        state.notice?.let {
            snackbarHost.showSnackbar(it)
            viewModel.consumeNotice()
        }
    }
    LaunchedEffect(state.submittedQuery, state.type) { gridState.scrollToItem(0) }

    Scaffold(
        topBar = { MainTopBar("搜索", themeMode, onThemeClick, onSettingsClick) },
        snackbarHost = { SnackbarHost(snackbarHost) },
    ) { padding ->
        Column(Modifier.padding(padding).fillMaxSize().testTag("search_screen")) {
            if (state.phase == SearchPhase.HOME) {
                SearchHome(state, viewModel, onSubmit = {
                    keyboard?.hide()
                    viewModel.submit()
                })
            } else {
                SearchResultBar(state, viewModel, onSubmit = {
                    keyboard?.hide()
                    viewModel.submit()
                })
                PullToRefreshBox(
                    isRefreshing = state.refreshing,
                    onRefresh = viewModel::refresh,
                    modifier = Modifier.fillMaxSize(),
                ) {
                    MangaGrid(
                        items = state.items,
                        cursor = state.cursor,
                        initialLoading = state.phase == SearchPhase.LOADING,
                        initialError = state.phase == SearchPhase.ERROR,
                        loadingMore = state.loadingMore,
                        loadMoreFailed = state.loadMoreFailed,
                        onRetry = viewModel::refresh,
                        onLoadMore = if (state.loadMoreFailed) viewModel::retryLoadMore else viewModel::loadMore,
                        onOpen = {
                            MangaPreviewCache.put(it)
                            onOpenManga(it.id)
                        },
                        heroKey = { mangaCoverHeroKey(it.id) },
                        gridState = gridState,
                        emptyTitle = "没有找到相关漫画",
                        emptyMessage = "换个关键词，或按作者 / 标签再试一次",
                        header = {
                            if (state.phase != SearchPhase.LOADING && state.phase != SearchPhase.ERROR) {
                                Column(Modifier.padding(bottom = 12.dp)) {
                                    Text(
                                        "“${state.submittedQuery}” 的搜索结果",
                                        style = MaterialTheme.typography.titleMedium,
                                    )
                                    if (state.phase == SearchPhase.RESULTS) {
                                        Text(
                                            "共 ${state.cursor.total} 本",
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            style = MaterialTheme.typography.bodySmall,
                                        )
                                    }
                                }
                            }
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun SearchHome(
    state: SearchUiState,
    viewModel: SearchViewModel,
    onSubmit: () -> Unit,
) {
    Column(
        Modifier.fillMaxWidth().background(
            Brush.verticalGradient(
                listOf(
                    MaterialTheme.colorScheme.primaryContainer,
                    MaterialTheme.colorScheme.surface,
                ),
            ),
        ).padding(20.dp),
    ) {
        Text("搜索漫画", style = MaterialTheme.typography.headlineSmall)
        Text(
            "按标题、作者或标签查找",
            modifier = Modifier.padding(top = 4.dp, bottom = 16.dp),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        SearchField(state.input, viewModel::updateInput, onSubmit, viewModel::clear)
        Row(
            modifier = Modifier.padding(top = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            SearchType.entries.forEach { type ->
                FilterChip(
                    selected = state.type == type,
                    onClick = { viewModel.selectType(type) },
                    label = { Text(type.label) },
                )
            }
        }
    }
}

@Composable
private fun SearchResultBar(
    state: SearchUiState,
    viewModel: SearchViewModel,
    onSubmit: () -> Unit,
) {
    var typeMenuOpen by remember { mutableStateOf(false) }
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = viewModel::goHome) {
            Icon(Icons.Outlined.ArrowBack, contentDescription = "返回搜索首页")
        }
        SearchField(
            value = state.input,
            onValueChange = viewModel::updateInput,
            onSubmit = onSubmit,
            onClear = viewModel::clear,
            modifier = Modifier.weight(1f),
            compact = true,
        )
        BoxWithMenu(
            expanded = typeMenuOpen,
            onExpandedChange = { typeMenuOpen = it },
            selectedType = state.type,
            onTypeSelected = {
                typeMenuOpen = false
                viewModel.selectType(it)
            },
        )
    }
}

@Composable
private fun BoxWithMenu(
    expanded: Boolean,
    onExpandedChange: (Boolean) -> Unit,
    selectedType: SearchType,
    onTypeSelected: (SearchType) -> Unit,
) {
    Column {
        IconButton(onClick = { onExpandedChange(true) }) {
            Icon(Icons.Outlined.Tune, contentDescription = "搜索类型：${selectedType.label}")
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { onExpandedChange(false) }) {
            SearchType.entries.forEach { type ->
                DropdownMenuItem(
                    text = { Text(type.label) },
                    onClick = { onTypeSelected(type) },
                )
            }
        }
    }
}

@Composable
private fun SearchField(
    value: String,
    onValueChange: (String) -> Unit,
    onSubmit: () -> Unit,
    onClear: () -> Unit,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier.fillMaxWidth().testTag("search_input"),
        placeholder = { Text(if (compact) "搜索漫画" else "输入关键词…") },
        leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
        trailingIcon = {
            if (value.isNotEmpty()) {
                IconButton(onClick = onClear) {
                    Icon(Icons.Outlined.Clear, contentDescription = "清空搜索")
                }
            }
        },
        singleLine = true,
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(onSearch = { onSubmit() }),
    )
}
