package io.xiuusi.heimanmanga.ui.detail

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material.icons.outlined.Sort
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import io.xiuusi.heimanmanga.data.local.ReadingProgressStore
import io.xiuusi.heimanmanga.data.model.Chapter
import io.xiuusi.heimanmanga.data.model.Manga
import io.xiuusi.heimanmanga.data.remote.ApiUrls
import io.xiuusi.heimanmanga.data.repository.FavoritesRepository
import androidx.compose.ui.unit.min
import io.xiuusi.heimanmanga.data.repository.MangaRepository
import io.xiuusi.heimanmanga.data.repository.ReadingProgressWriteCoordinator
import io.xiuusi.heimanmanga.data.repository.TagRepository
import io.xiuusi.heimanmanga.ui.components.CoverImage
import io.xiuusi.heimanmanga.ui.components.mangaCoverHeroKey
import io.xiuusi.heimanmanga.ui.components.EmptyState
import io.xiuusi.heimanmanga.ui.components.ErrorState
import io.xiuusi.heimanmanga.ui.components.LoadingState
import io.xiuusi.heimanmanga.ui.components.TagChip
import kotlin.math.roundToInt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

internal fun shouldUseTwoPaneDetail(width: Dp, height: Dp): Boolean =
    min(width, height) >= 600.dp && width >= 1100.dp

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DetailScreen(
    mangaId: String,
    repository: MangaRepository,
    progressStore: ReadingProgressStore,
    favoritesRepository: FavoritesRepository,
    onBack: () -> Unit,
    onRead: (String, String) -> Unit,
    tagRepository: TagRepository,
    onOpenManga: (String) -> Unit,
    progressWriteScope: CoroutineScope? = null,
    progressWriteCoordinator: ReadingProgressWriteCoordinator = ReadingProgressWriteCoordinator(),
    reduceMotion: Boolean = false,
) {
    val viewModel: DetailViewModel = viewModel {
        DetailViewModel(
            mangaId = mangaId,
            repository = repository,
            progressStore = progressStore,
            favoritesRepository = favoritesRepository,
            progressWriteScope = progressWriteScope,
            progressWriteCoordinator = progressWriteCoordinator,
        )
    }
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHost = remember { SnackbarHostState() }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.refreshProgress() }
    LaunchedEffect(state.notice) {
        state.notice?.let {
            snackbarHost.showSnackbar(it)
            viewModel.consumeNotice()
        }
    }
    LaunchedEffect(state.chapterToOpen) {
        state.chapterToOpen?.let { chapterId ->
            viewModel.consumeChapterToOpen()
            viewModel.onChapterOpened(chapterId)
            onRead(mangaId, chapterId)
        }
    }
    val manga = state.manga
    val readTarget = manga?.let { current ->
        state.resume?.chapterId ?: current.chapters.firstOrNull()?.id
    }

    BoxWithConstraints(Modifier.fillMaxSize().testTag("detail_screen")) {
        val twoPane = shouldUseTwoPaneDetail(maxWidth, maxHeight)
        val leftPaneWidth = min(480.dp, maxWidth * 0.55f)
        Scaffold(
            topBar = {
                TopAppBar(
                    title = { Text(manga?.title?.ifBlank { "漫画详情" } ?: "漫画详情", maxLines = 1) },
                    navigationIcon = {
                        IconButton(onClick = onBack) {
                            Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "返回")
                        }
                    },
                )
            },
            snackbarHost = { SnackbarHost(snackbarHost) },
            bottomBar = {
                if (!twoPane && manga != null && !state.error) {
                    DetailActions(
                        state = state,
                        manga = manga,
                        readTarget = readTarget,
                        onToggleFavorite = viewModel::toggleFavorite,
                        onRead = {
                            readTarget?.let {
                                viewModel.onChapterOpened(it)
                                onRead(manga.id, it)
                            }
                        },
                    )
                }
            },
            modifier = Modifier.fillMaxSize(),
        ) { padding ->
            when {
                state.loading && manga == null -> LoadingState("漫画详情加载中…", Modifier.padding(padding))
                state.error && manga == null -> ErrorState(
                    "网络连接失败，请检查网络后重试",
                    viewModel::load,
                    Modifier.padding(padding),
                )
                manga != null -> DetailContent(
                    manga = manga,
                    state = state,
                    twoPane = twoPane,
                    leftPaneWidth = leftPaneWidth,
                    reduceMotion = reduceMotion,
                    onToggleSort = viewModel::toggleSort,
                    onReadChapter = {
                        viewModel.onChapterOpened(it.id)
                        onRead(manga.id, it.id)
                    },
                    onRestartChapter = viewModel::restartFromBeginning,
                    onCancelChapterRead = viewModel::cancelChapterRead,
                    onToggleFavorite = viewModel::toggleFavorite,
                    onReadTarget = {
                        readTarget?.let {
                            viewModel.onChapterOpened(it)
                            onRead(manga.id, it)
                        }
                    },
                    readTarget = readTarget,
                    tagRepository = tagRepository,
                    onOpenManga = onOpenManga,
                    modifier = Modifier.padding(padding),
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
private fun DetailContent(
    manga: Manga,
    state: DetailUiState,
    twoPane: Boolean,
    leftPaneWidth: Dp,
    reduceMotion: Boolean,
    onToggleSort: () -> Unit,
    onReadChapter: (Chapter) -> Unit,
    onRestartChapter: (Chapter) -> Unit,
    onCancelChapterRead: (Chapter) -> Unit,
    onToggleFavorite: () -> Unit,
    onReadTarget: () -> Unit,
    readTarget: String?,
    tagRepository: TagRepository,
    onOpenManga: (String) -> Unit,
    modifier: Modifier,
) {
    var descriptionExpanded by remember(manga.id) { mutableStateOf(false) }
    var allTagsVisible by remember(manga.id) { mutableStateOf(false) }
    var actionChapter by remember(manga.id) { mutableStateOf<Chapter?>(null) }
    val tagViewModel: TagDetailViewModel = viewModel { TagDetailViewModel(tagRepository) }
    val tagState by tagViewModel.uiState.collectAsStateWithLifecycle()
    val phoneListState = rememberLazyListState()
    val leftListState = rememberLazyListState()
    val chapterListState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val chapters = if (state.ascending) manga.chapters else manga.chapters.reversed()
    val visibleTags = if (allTagsVisible) manga.tags else manga.tags.take(8)
    val currentDisplayIndex = chapters.indexOfFirst { it.id == state.resume?.chapterId }
    val overview: @Composable () -> Unit = {
        DetailOverview(
            manga = manga,
            visibleTags = visibleTags,
            allTagsVisible = allTagsVisible,
            descriptionExpanded = descriptionExpanded,
            onDescriptionToggle = { descriptionExpanded = !descriptionExpanded },
            onShowAllTags = { allTagsVisible = true },
            onTagClick = tagViewModel::openTag,
            tagContent = {
                if (tagState.selectedTag != null) {
                    DetailTagSection(
                        state = tagState,
                        viewModel = tagViewModel,
                        onOpenManga = onOpenManga,
                    )
                }
            },
        )
    }
    val locateCurrent: () -> Unit = locate@{
        if (currentDisplayIndex < 0) return@locate
        val listState = if (twoPane) chapterListState else phoneListState
        val itemIndex = currentDisplayIndex + if (twoPane) 1 else 2
        scope.launch {
            if (reduceMotion) listState.scrollToItem(itemIndex)
            else listState.animateScrollToItem(itemIndex)
        }
    }

    if (twoPane) {
        Row(modifier.fillMaxSize()) {
            Column(Modifier.width(leftPaneWidth).fillMaxSize()) {
                LazyColumn(
                    state = leftListState,
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    contentPadding = PaddingValues(16.dp),
                ) {
                    item { overview() }
                }
                DetailActions(
                    state = state,
                    manga = manga,
                    readTarget = readTarget,
                    onToggleFavorite = onToggleFavorite,
                    onRead = onReadTarget,
                )
            }
            VerticalDivider()
            LazyColumn(
                state = chapterListState,
                modifier = Modifier.weight(1f).fillMaxSize().testTag("detail_tablet_chapters"),
                contentPadding = PaddingValues(16.dp),
            ) {
                chapterItems(
                    manga = manga,
                    chapters = chapters,
                    state = state,
                    onToggleSort = onToggleSort,
                    onLocateCurrent = locateCurrent,
                    onReadChapter = onReadChapter,
                    onChapterActions = { actionChapter = it },
                )
            }
        }
    } else {
        LazyColumn(
            state = phoneListState,
            modifier = modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
        ) {
            item { overview() }
            chapterItems(
                manga = manga,
                chapters = chapters,
                state = state,
                onToggleSort = onToggleSort,
                onLocateCurrent = locateCurrent,
                onReadChapter = onReadChapter,
                onChapterActions = { actionChapter = it },
            )
        }
    }

    actionChapter?.let { chapter ->
        ModalBottomSheet(
            onDismissRequest = { actionChapter = null },
            modifier = Modifier.testTag("detail_chapter_actions"),
        ) {
            Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(bottom = 12.dp)) {
                Text(
                    chapter.displayTitle,
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp),
                )
                ListItem(
                    headlineContent = { Text("从头阅读") },
                    supportingContent = { Text("从本章第 1 页开始") },
                    modifier = Modifier.clickable {
                        actionChapter = null
                        onRestartChapter(chapter)
                    }.testTag("detail_restart_chapter"),
                )
                if (state.isChapterRead(chapter.id)) {
                    ListItem(
                        headlineContent = { Text("取消阅读记录") },
                        supportingContent = { Text("该章将不再标记为已读") },
                        modifier = Modifier.clickable {
                            actionChapter = null
                            onCancelChapterRead(chapter)
                        }.testTag("detail_cancel_chapter_read"),
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DetailOverview(
    manga: Manga,
    visibleTags: List<io.xiuusi.heimanmanga.data.model.Tag>,
    allTagsVisible: Boolean,
    descriptionExpanded: Boolean,
    onDescriptionToggle: () -> Unit,
    onShowAllTags: () -> Unit,
    onTagClick: (io.xiuusi.heimanmanga.data.model.Tag) -> Unit,
    tagContent: @Composable () -> Unit,
) {
    Column(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth()) {
            CoverImage(
                url = ApiUrls.cover(manga.id),
                contentDescription = manga.title,
                modifier = Modifier.size(120.dp, 180.dp),
                shape = RoundedCornerShape(12.dp),
                showLoading = false,
                heroKey = mangaCoverHeroKey(manga.id),
            )
            Column(Modifier.padding(start = 16.dp).weight(1f)) {
                Text(
                    manga.title.trim().ifEmpty { "未命名漫画" },
                    style = MaterialTheme.typography.headlineSmall,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                )
                if (manga.author.isNotBlank()) {
                    Text(
                        "作者：${manga.author}",
                        modifier = Modifier.padding(top = 12.dp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }
        }
        if (manga.tags.isNotEmpty()) {
            FlowRow(
                modifier = Modifier.fillMaxWidth().padding(top = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                visibleTags.forEach { tag ->
                    TagChip(
                        tag = tag,
                        onClick = { onTagClick(tag) },
                        showCount = false,
                        testTag = "detail_tag_${tag.id}",
                    )
                }
                if (manga.tags.size > 8 && !allTagsVisible) {
                    TextButton(onClick = onShowAllTags) { Text("+${manga.tags.size - 8}") }
                }
            }
        }
        if (manga.description.isNotBlank()) {
            Column(Modifier.fillMaxWidth().padding(top = 20.dp)) {
                Text("简介", style = MaterialTheme.typography.titleMedium)
                Text(
                    manga.description.trim(),
                    modifier = Modifier.padding(top = 8.dp).clickable(onClick = onDescriptionToggle),
                    maxLines = if (descriptionExpanded) Int.MAX_VALUE else 4,
                    overflow = TextOverflow.Ellipsis,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                TextButton(onClick = onDescriptionToggle) {
                    Text(if (descriptionExpanded) "收起" else "展开")
                }
            }
        }
        tagContent()
    }
}

private fun LazyListScope.chapterItems(
    manga: Manga,
    chapters: List<Chapter>,
    state: DetailUiState,
    onToggleSort: () -> Unit,
    onLocateCurrent: () -> Unit,
    onReadChapter: (Chapter) -> Unit,
    onChapterActions: (Chapter) -> Unit,
) {
    item {
        Row(
            modifier = Modifier.fillMaxWidth().padding(top = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                "章节 · 共 ${manga.chapters.size} 章",
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.titleMedium,
            )
            if (state.resume != null) {
                TextButton(onClick = onLocateCurrent, modifier = Modifier.testTag("locate_current_chapter")) {
                    Text("回到当前章节")
                }
            }
            IconButton(onClick = onToggleSort) {
                Icon(
                    Icons.Outlined.Sort,
                    contentDescription = if (state.ascending) "切换为倒序" else "切换为正序",
                )
            }
        }
    }
    if (chapters.isEmpty()) {
        item { EmptyState("暂无章节", "章节可能还在上传中，稍后再来看看") }
    } else {
        itemsIndexed(chapters, key = { index, chapter -> "${chapter.id}_$index" }) { index, chapter ->
            ChapterRow(
                chapter = chapter,
                fallbackNumber = if (state.ascending) index + 1 else chapters.size - index,
                current = state.resume?.chapterId == chapter.id,
                read = state.isChapterRead(chapter.id),
                progress = state.chapterInProgress(chapter.id),
                savedProgress = state.chapterProgress[chapter.id],
                onClick = { onReadChapter(chapter) },
                onLongClick = { onChapterActions(chapter) },
            )
            HorizontalDivider()
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ChapterRow(
    chapter: Chapter,
    fallbackNumber: Int,
    current: Boolean,
    read: Boolean,
    progress: Double?,
    savedProgress: io.xiuusi.heimanmanga.data.local.ChapterReadingProgress?,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
) {
    val status = when {
        read -> "已读"
        progress != null -> "${(progress * 100).roundToInt()}%" +
            savedProgress?.takeIf { it.totalPages > 0 }
                ?.let { " · 第 ${it.currentPage + 1}/${it.totalPages} 页" }.orEmpty()
        chapter.totalPages > 0 -> "${chapter.totalPages} 页"
        else -> "未读"
    }
    ListItem(
        headlineContent = {
            Text(chapter.displayTitle, maxLines = 1, overflow = TextOverflow.Ellipsis)
        },
        supportingContent = {
            Column(Modifier.fillMaxWidth()) {
                Text(if (current) "当前 · $status" else status)
                if (progress != null) {
                    LinearProgressIndicator(
                        progress = { progress.toFloat() },
                        modifier = Modifier.fillMaxWidth().padding(top = 6.dp).height(3.dp)
                            .testTag("chapter_progress_${chapter.id}"),
                    )
                }
            }
        },
        leadingContent = {
            Text(
                (chapter.number.takeIf { it > 0 } ?: fallbackNumber).toString(),
                style = MaterialTheme.typography.labelLarge,
            )
        },
        trailingContent = {
            Icon(
                if (read) Icons.Outlined.Check else Icons.Outlined.ChevronRight,
                contentDescription = if (read) "已读" else null,
            )
        },
        colors = ListItemDefaults.colors(
            containerColor = if (current) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent,
        ),
        modifier = Modifier.fillMaxWidth()
            .semantics {
                selected = current
                stateDescription = status
            }
            .combinedClickable(
                onClickLabel = "阅读章节",
                onLongClickLabel = "章节操作",
                onClick = onClick,
                onLongClick = onLongClick,
            )
            .testTag("chapter_${chapter.id}"),
    )
}

@Composable
private fun DetailActions(
    state: DetailUiState,
    manga: Manga,
    readTarget: String?,
    onToggleFavorite: () -> Unit,
    onRead: () -> Unit,
) {
    Surface(tonalElevation = 2.dp) {
        Row(
            modifier = Modifier.fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            FilledTonalButton(
                onClick = onToggleFavorite,
                enabled = state.favoriteLoaded && !state.favoriteToggling,
                modifier = Modifier.height(48.dp).testTag("favorite_button"),
            ) {
                Icon(
                    if (state.isFavorite) Icons.Filled.Favorite else Icons.Outlined.FavoriteBorder,
                    contentDescription = null,
                )
                Spacer(Modifier.size(4.dp))
                Text(if (state.isFavorite) "已收藏" else "收藏")
            }
            Button(
                onClick = onRead,
                enabled = readTarget != null,
                modifier = Modifier.weight(1f).height(48.dp).testTag("read_button"),
            ) {
                Text(if (state.resume == null) "开始阅读" else "继续阅读")
            }
        }
    }
}
