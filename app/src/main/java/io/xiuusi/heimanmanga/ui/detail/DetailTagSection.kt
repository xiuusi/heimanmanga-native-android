package io.xiuusi.heimanmanga.ui.detail

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Label
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material3.Card
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import io.xiuusi.heimanmanga.ui.components.EmptyState
import io.xiuusi.heimanmanga.ui.components.ErrorState
import io.xiuusi.heimanmanga.ui.components.LoadingState
import io.xiuusi.heimanmanga.ui.components.MangaCard

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun DetailTagSection(
    state: DetailTagUiState,
    viewModel: TagDetailViewModel,
    onOpenManga: (String) -> Unit,
) {
    val tag = state.selectedTag ?: return
    val bringIntoViewRequester = remember { BringIntoViewRequester() }
    LaunchedEffect(tag.id) { bringIntoViewRequester.bringIntoView() }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 20.dp)
            .bringIntoViewRequester(bringIntoViewRequester)
            .testTag("detail_tag_section"),
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(tag.name, style = MaterialTheme.typography.titleLarge)
                    Text(
                        tag.description.ifBlank { "暂无描述" },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 4.dp),
                    )
                }
                IconButton(onClick = viewModel::close, modifier = Modifier.testTag("close_detail_tag")) {
                    Icon(Icons.Outlined.Close, contentDescription = "关闭标签详情")
                }
            }
            when {
                state.loading -> LoadingState("标签漫画加载中…")
                state.error -> ErrorState("标签漫画加载失败，请重试", viewModel::retry)
                state.items.isEmpty() -> EmptyState(
                    title = "该标签下暂无漫画",
                    message = "换个标签，或稍后再来看看",
                    icon = Icons.AutoMirrored.Outlined.Label,
                )
                else -> {
                    RelatedMangaGrid(state, onOpenManga)
                    if (state.totalPages > 1) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            TextButton(
                                onClick = viewModel::previousPage,
                                enabled = state.page > 1 && !state.loading,
                                modifier = Modifier.testTag("detail_tag_previous"),
                            ) { Text("上一页") }
                            Text(
                                "${state.page} / ${state.totalPages}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            TextButton(
                                onClick = viewModel::nextPage,
                                enabled = state.page < state.totalPages && !state.loading,
                                modifier = Modifier.testTag("detail_tag_next"),
                            ) { Text("下一页") }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RelatedMangaGrid(state: DetailTagUiState, onOpenManga: (String) -> Unit) {
    BoxWithConstraints(modifier = Modifier.fillMaxWidth().padding(top = 12.dp)) {
        val columns = when {
            maxWidth >= 840.dp -> 4
            maxWidth >= 600.dp -> 3
            else -> 2
        }
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            state.items.chunked(columns).forEach { rowItems ->
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    rowItems.forEach { manga ->
                        Box(modifier = Modifier.weight(1f)) {
                            MangaCard(
                                manga = manga,
                                onClick = { onOpenManga(manga.id) },
                                compact = true,
                            )
                        }
                    }
                    repeat(columns - rowItems.size) {
                        Spacer(modifier = Modifier.weight(1f))
                    }
                }
            }
        }
    }
}
