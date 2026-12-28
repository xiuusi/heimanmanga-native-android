package io.xiuusi.heimanmanga.ui.components

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.MenuBook
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.xiuusi.heimanmanga.data.model.Manga
import io.xiuusi.heimanmanga.data.model.PageCursor
import io.xiuusi.heimanmanga.data.remote.ApiUrls
import kotlinx.coroutines.flow.collectLatest

@Composable
fun MangaGrid(
    items: List<Manga>,
    cursor: PageCursor,
    initialLoading: Boolean,
    initialError: Boolean,
    loadingMore: Boolean,
    loadMoreFailed: Boolean,
    onRetry: () -> Unit,
    onLoadMore: () -> Unit,
    onOpen: (Manga) -> Unit,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
    topContentPadding: Dp? = null,
    gridState: LazyGridState = rememberLazyGridState(),
    onLongPress: ((Manga) -> Unit)? = null,
    emptyTitle: String = "暂无漫画",
    emptyMessage: String = "下拉刷新，或稍后再来看看",
    emptyIcon: ImageVector? = null,
    emptyActionLabel: String? = null,
    onEmptyAction: (() -> Unit)? = null,
    errorMessage: String = "网络连接失败，请检查网络后重试",
    header: (@Composable () -> Unit)? = null,
    windowWidth: Dp = LocalConfiguration.current.screenWidthDp.dp,
    heroKey: ((Manga) -> String?)? = null,
) {
    Box(modifier.fillMaxSize()) {
        val metrics = gridMetrics(windowWidth)
        LaunchedEffect(gridState, items.size) {
            snapshotFlow {
                val info = gridState.layoutInfo
                val lastVisible = info.visibleItemsInfo.lastOrNull()?.index ?: 0
                lastVisible to info.totalItemsCount
            }.collectLatest { (lastVisible, totalItems) ->
                if (totalItems > 0 && lastVisible >= totalItems - 4) onLoadMore()
            }
        }
        LazyVerticalGrid(
            columns = GridCells.Fixed(metrics.columns),
            state = gridState,
            contentPadding = PaddingValues(
                start = metrics.padding,
                end = metrics.padding,
                top = topContentPadding ?: if (compact) 8.dp else 12.dp,
                bottom = if (compact) 16.dp else 24.dp,
            ),
            horizontalArrangement = Arrangement.spacedBy(metrics.gutter),
            verticalArrangement = Arrangement.spacedBy(metrics.gutter),
            modifier = Modifier.fillMaxSize().testTag("manga_grid"),
        ) {
            header?.let { content ->
                item(span = { GridItemSpan(maxLineSpan) }) { content() }
            }
            when {
                initialLoading -> items(6) {
                    MangaCardSkeleton()
                }
                initialError -> item(span = { GridItemSpan(maxLineSpan) }) {
                    ErrorState(errorMessage, onRetry)
                }
                items.isEmpty() -> item(span = { GridItemSpan(maxLineSpan) }) {
                    EmptyState(
                        title = emptyTitle,
                        message = emptyMessage,
                        icon = emptyIcon ?: Icons.Outlined.MenuBook,
                        actionLabel = emptyActionLabel,
                        onAction = onEmptyAction,
                    )
                }
                else -> {
                    itemsIndexed(items, key = { index, manga -> "${manga.id}_$index" }) { _, manga ->
                        MangaCard(
                            manga = manga,
                            onClick = { onOpen(manga) },
                            onLongPress = onLongPress?.let { callback -> { callback(manga) } },
                            compact = compact,
                            heroKey = heroKey?.invoke(manga),
                        )
                    }
                    if (loadingMore || loadMoreFailed || !cursor.hasMore) {
                        item(span = { GridItemSpan(maxLineSpan) }) {
                            PaginationFooter(
                                loading = loadingMore,
                                failed = loadMoreFailed,
                                hasMore = cursor.hasMore,
                                onRetry = onLoadMore,
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun MangaCard(
    manga: Manga,
    onClick: () -> Unit,
    onLongPress: (() -> Unit)? = null,
    compact: Boolean = false,
    heroKey: String? = null,
    modifier: Modifier = Modifier,
) {
    val fontScale = LocalDensity.current.fontScale.coerceAtLeast(1f)
    Card(
        modifier = modifier.fillMaxWidth()
            .testTag("manga_${manga.id}")
            .combinedClickable(
                onClick = onClick,
                onClickLabel = "打开漫画",
                onLongClick = onLongPress,
                onLongClickLabel = if (onLongPress == null) null else "管理漫画",
                role = Role.Button,
            )
            .semantics(mergeDescendants = true) {},
        shape = RoundedCornerShape(12.dp),
    ) {
        Column {
            CoverImage(
                url = ApiUrls.cover(manga.id),
                contentDescription = null,
                modifier = Modifier.fillMaxWidth()
                    .aspectRatio(2f / 3f),
                shape = RoundedCornerShape(topStart = 12.dp, topEnd = 12.dp),
                showLoading = false,
                heroKey = heroKey,
            )
            Column(
                modifier = Modifier.fillMaxWidth()
                    .height(((if (compact) 70 else 78) * fontScale).dp)
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.Center,
            ) {
                Text(
                    text = manga.title.trim().ifEmpty { "未命名漫画" },
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = manga.author,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
        }
    }
}

internal data class GridMetrics(val columns: Int, val gutter: Dp, val padding: Dp)

internal fun gridMetrics(windowWidth: Dp): GridMetrics {
    val info = responsiveLayoutInfo(windowWidth)
    return GridMetrics(
        columns = info.gridColumns,
        gutter = info.gridGutter,
        padding = info.horizontalPadding,
    )
}
