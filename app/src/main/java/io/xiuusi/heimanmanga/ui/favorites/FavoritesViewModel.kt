package io.xiuusi.heimanmanga.ui.favorites

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.xiuusi.heimanmanga.data.model.FavoriteManga
import io.xiuusi.heimanmanga.data.repository.FavoritesRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

const val FAVORITE_UNDO_WINDOW_MS = 4_000L
private const val PAGE_SIZE = 20

data class PendingFavoriteRemoval(
    val item: FavoriteManga,
    val index: Int,
)

data class FavoritesUiState(
    val items: List<FavoriteManga> = emptyList(),
    val totalCount: Int = 0,
    val offset: Int = 0,
    val hasMore: Boolean = false,
    val initialLoading: Boolean = true,
    val initialError: Boolean = false,
    val refreshing: Boolean = false,
    val loadingMore: Boolean = false,
    val loadMoreFailed: Boolean = false,
    val pendingRemoval: PendingFavoriteRemoval? = null,
    val notice: String? = null,
)

class FavoritesViewModel(
    private val repository: FavoritesRepository,
    ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) : ViewModel() {
    private val _uiState = MutableStateFlow(FavoritesUiState())
    val uiState = _uiState.asStateFlow()
    private val databaseScope = CoroutineScope(SupervisorJob() + ioDispatcher)
    private var requestGeneration = 0
    private var removalTimer: Job? = null

    fun refresh(showLoading: Boolean = false) {
        val generation = ++requestGeneration
        _uiState.update { state ->
            state.copy(
                initialLoading = state.items.isEmpty() &&
                    (showLoading || state.initialLoading || state.initialError),
                initialError = false,
                refreshing = true,
                loadMoreFailed = false,
            )
        }
        viewModelScope.launch {
            try {
                val fetched = repository.getPage(offset = 0, limit = PAGE_SIZE)
                val count = repository.count()
                if (generation != requestGeneration) return@launch
                _uiState.update { state ->
                    val pendingId = state.pendingRemoval?.item?.mangaId
                    state.copy(
                        items = fetched.filterNot { it.mangaId == pendingId },
                        totalCount = (count - if (pendingId == null) 0 else 1).coerceAtLeast(0),
                        offset = fetched.size,
                        hasMore = fetched.size == PAGE_SIZE,
                        initialLoading = false,
                        initialError = false,
                        refreshing = false,
                        loadingMore = false,
                        loadMoreFailed = false,
                    )
                }
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                if (generation != requestGeneration) return@launch
                _uiState.update { state ->
                    state.copy(
                        initialLoading = false,
                        initialError = state.items.isEmpty(),
                        refreshing = false,
                        loadingMore = false,
                        notice = if (state.items.isEmpty()) null else "刷新失败，请稍后重试",
                    )
                }
            }
        }
    }

    fun loadMore() {
        val state = _uiState.value
        if (state.initialLoading || state.refreshing || state.loadingMore ||
            state.loadMoreFailed || !state.hasMore
        ) return
        val generation = requestGeneration
        val offset = state.offset
        _uiState.update { it.copy(loadingMore = true, loadMoreFailed = false) }
        viewModelScope.launch {
            try {
                val fetched = repository.getPage(offset = offset, limit = PAGE_SIZE)
                if (generation != requestGeneration) return@launch
                _uiState.update { current ->
                    val ids = current.items.mapTo(mutableSetOf()) { it.mangaId }
                    val pendingId = current.pendingRemoval?.item?.mangaId
                    val additions = fetched.filter { it.mangaId != pendingId && ids.add(it.mangaId) }
                    current.copy(
                        items = current.items + additions,
                        offset = offset + fetched.size,
                        hasMore = fetched.size == PAGE_SIZE,
                        loadingMore = false,
                        loadMoreFailed = false,
                    )
                }
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                if (generation != requestGeneration) return@launch
                _uiState.update {
                    it.copy(
                        loadingMore = false,
                        loadMoreFailed = true,
                        notice = "加载更多失败，请稍后重试",
                    )
                }
            }
        }
    }

    fun retryLoadMore() {
        if (_uiState.value.loadingMore) return
        _uiState.update { it.copy(loadMoreFailed = false) }
        loadMore()
    }

    fun requestRemoval(item: FavoriteManga) {
        commitPendingRemoval()
        val state = _uiState.value
        val index = state.items.indexOfFirst { it.mangaId == item.mangaId }
        if (index < 0) return
        val pending = PendingFavoriteRemoval(item = item, index = index)
        _uiState.update {
            it.copy(
                items = it.items.filterNot { favorite -> favorite.mangaId == item.mangaId },
                totalCount = (it.totalCount - 1).coerceAtLeast(0),
                pendingRemoval = pending,
            )
        }
        removalTimer = viewModelScope.launch {
            delay(FAVORITE_UNDO_WINDOW_MS)
            commitPendingRemoval(pending)
        }
    }

    fun undoRemoval() {
        removalTimer?.cancel()
        removalTimer = null
        val pending = _uiState.value.pendingRemoval ?: return
        _uiState.update { state ->
            if (state.items.any { it.mangaId == pending.item.mangaId }) {
                state.copy(pendingRemoval = null)
            } else {
                val items = state.items.toMutableList().apply {
                    add(pending.index.coerceIn(0, size), pending.item)
                }
                state.copy(
                    items = items,
                    totalCount = state.totalCount + 1,
                    pendingRemoval = null,
                )
            }
        }
    }

    fun commitPendingRemoval() {
        val pending = _uiState.value.pendingRemoval ?: return
        commitPendingRemoval(pending)
    }

    fun consumeNotice() {
        _uiState.update { it.copy(notice = null) }
    }

    override fun onCleared() {
        commitPendingRemoval()
        super.onCleared()
    }

    private fun commitPendingRemoval(expected: PendingFavoriteRemoval) {
        val state = _uiState.value
        if (state.pendingRemoval != expected) return
        removalTimer?.cancel()
        removalTimer = null
        _uiState.update { it.copy(pendingRemoval = null) }
        val generation = requestGeneration
        databaseScope.launch {
            try {
                repository.remove(expected.item.mangaId)
                _uiState.update { current ->
                    if (generation == requestGeneration && current.offset > 0) {
                        current.copy(offset = current.offset - 1)
                    } else {
                        current
                    }
                }
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                _uiState.update { current ->
                    if (current.items.any { it.mangaId == expected.item.mangaId }) {
                        current.copy(notice = "取消收藏失败，请稍后重试")
                    } else {
                        val items = current.items.toMutableList().apply {
                            add(expected.index.coerceIn(0, size), expected.item)
                        }
                        current.copy(
                            items = items,
                            totalCount = current.totalCount + 1,
                            notice = "取消收藏失败，请稍后重试",
                        )
                    }
                }
            }
        }
    }
}
