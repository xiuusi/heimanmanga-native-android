package io.xiuusi.heimanmanga.ui.history

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.xiuusi.heimanmanga.data.model.ReadingHistoryEntry
import io.xiuusi.heimanmanga.data.repository.ReadingHistoryRepository
import io.xiuusi.heimanmanga.data.repository.ReadingProgressWriteCoordinator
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
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger

const val HISTORY_PAGE_SIZE = 20
const val HISTORY_UNDO_WINDOW_MS = 4_000L

data class PendingHistoryRemoval(
    val item: ReadingHistoryEntry,
    val index: Int,
    val previousMangaId: String? = null,
    val nextMangaId: String? = null,
)

data class HistoryUiState(
    val items: List<ReadingHistoryEntry> = emptyList(),
    val totalCount: Int = 0,
    val offset: Int = 0,
    val hasMore: Boolean = false,
    val initialLoading: Boolean = true,
    val initialError: Boolean = false,
    val refreshing: Boolean = false,
    val loadingMore: Boolean = false,
    val loadMoreFailed: Boolean = false,
    val pendingRemoval: PendingHistoryRemoval? = null,
    val clearing: Boolean = false,
    val notice: String? = null,
)

class HistoryViewModel(
    private val repository: ReadingHistoryRepository,
    private val writeCoordinator: ReadingProgressWriteCoordinator = ReadingProgressWriteCoordinator(),
    ioDispatcher: CoroutineDispatcher = Dispatchers.IO,
) : ViewModel() {
    private val _uiState = MutableStateFlow(HistoryUiState())
    val uiState = _uiState.asStateFlow()
    private val databaseScope = CoroutineScope(SupervisorJob() + ioDispatcher)
    private val requestGeneration = AtomicInteger(0)
    private val clearGeneration = AtomicInteger(0)
    private val hiddenMangaIds = ConcurrentHashMap.newKeySet<String>()
    private val pendingDatabaseIds = ConcurrentHashMap.newKeySet<String>()
    private val loadedSourceIds = mutableSetOf<String>()
    private val mutationLock = Any()
    private var removalTimer: Job? = null

    fun refresh(showLoading: Boolean = false) {
        if (_uiState.value.clearing) return
        val generation = requestGeneration.incrementAndGet()
        synchronized(mutationLock) {
            val completed = hiddenMangaIds.filterNot(pendingDatabaseIds::contains)
            hiddenMangaIds.removeAll(completed.toSet())
        }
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
                val result = writeCoordinator.read {
                    val fetched = repository.getHistoryPage(offset = 0, limit = HISTORY_PAGE_SIZE)
                    val count = repository.getHistoryCount()
                    HistoryReadResult(fetched, count, pendingDatabaseIds.toSet())
                }
                applyFirstPage(generation, result)
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                if (generation != requestGeneration.get()) return@launch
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
        if (state.initialLoading || state.refreshing || state.loadingMore || state.clearing ||
            state.loadMoreFailed || !state.hasMore
        ) return
        val generation = requestGeneration.get()
        _uiState.update { it.copy(loadingMore = true, loadMoreFailed = false) }
        viewModelScope.launch {
            try {
                val fetched = writeCoordinator.read {
                    repository.getHistoryPage(
                        offset = _uiState.value.offset,
                        limit = HISTORY_PAGE_SIZE,
                    )
                }
                applyNextPage(generation, fetched)
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                if (generation != requestGeneration.get()) return@launch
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

    fun requestRemoval(item: ReadingHistoryEntry) {
        if (_uiState.value.clearing) return
        commitPendingRemoval()
        synchronized(mutationLock) {
            val state = _uiState.value
            val index = state.items.indexOfFirst { it.mangaId == item.mangaId }
            if (index < 0) return
            val pending = PendingHistoryRemoval(
                item = state.items[index],
                index = index,
                previousMangaId = state.items.getOrNull(index - 1)?.mangaId,
                nextMangaId = state.items.getOrNull(index + 1)?.mangaId,
            )
            hiddenMangaIds += item.mangaId
            pendingDatabaseIds += item.mangaId
            _uiState.update {
                it.copy(
                    items = it.items.filterNot { entry -> entry.mangaId == item.mangaId },
                    totalCount = (it.totalCount - 1).coerceAtLeast(0),
                    pendingRemoval = pending,
                )
            }
            removalTimer = viewModelScope.launch {
                delay(HISTORY_UNDO_WINDOW_MS)
                commitPendingRemoval(pending)
            }
        }
    }

    fun undoRemoval() {
        removalTimer?.cancel()
        removalTimer = null
        synchronized(mutationLock) {
            val pending = _uiState.value.pendingRemoval ?: return
            hiddenMangaIds -= pending.item.mangaId
            pendingDatabaseIds -= pending.item.mangaId
            _uiState.update { state ->
                if (state.items.any { it.mangaId == pending.item.mangaId }) {
                    state.copy(pendingRemoval = null)
                } else {
                    val items = state.items.toMutableList().apply {
                        add(restorationIndex(this, pending), pending.item)
                    }
                    state.copy(
                        items = items,
                        totalCount = state.totalCount + 1,
                        pendingRemoval = null,
                    )
                }
            }
        }
    }

    fun commitPendingRemoval() {
        val pending = _uiState.value.pendingRemoval ?: return
        commitPendingRemoval(pending)
    }

    fun clearAll() {
        if (_uiState.value.clearing) return
        val expectedClearGeneration = clearGeneration.incrementAndGet()
        requestGeneration.incrementAndGet()
        removalTimer?.cancel()
        removalTimer = null
        val pending = _uiState.value.pendingRemoval
        if (pending != null) pendingDatabaseIds -= pending.item.mangaId
        _uiState.update {
            it.copy(
                pendingRemoval = null,
                clearing = true,
                refreshing = false,
                loadingMore = false,
                loadMoreFailed = false,
            )
        }
        databaseScope.launch {
            try {
                writeCoordinator.invalidateAndWrite(null) { repository.clearAll() }
                if (expectedClearGeneration != this@HistoryViewModel.clearGeneration.get()) return@launch
                synchronized(mutationLock) {
                    hiddenMangaIds.clear()
                    pendingDatabaseIds.clear()
                    loadedSourceIds.clear()
                    _uiState.update {
                        it.copy(
                            items = emptyList(),
                            totalCount = 0,
                            offset = 0,
                            hasMore = false,
                            initialLoading = false,
                            initialError = false,
                            refreshing = false,
                            loadingMore = false,
                            loadMoreFailed = false,
                            pendingRemoval = null,
                            clearing = false,
                            notice = "已清除全部阅读历史",
                        )
                    }
                }
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                if (expectedClearGeneration != this@HistoryViewModel.clearGeneration.get()) return@launch
                synchronized(mutationLock) {
                    hiddenMangaIds.clear()
                    pendingDatabaseIds.clear()
                    _uiState.update {
                        it.copy(clearing = false, notice = "清除失败，请稍后重试")
                    }
                }
                refresh()
            }
        }
    }

    fun consumeNotice() {
        _uiState.update { it.copy(notice = null) }
    }

    override fun onCleared() {
        commitPendingRemoval()
        super.onCleared()
    }

    private fun applyFirstPage(generation: Int, result: HistoryReadResult) {
        if (generation != requestGeneration.get()) return
        synchronized(mutationLock) {
            if (generation != requestGeneration.get()) return
            val hidden = hiddenMangaIds.toSet()
            val pendingNow = pendingDatabaseIds.toSet()
            val successful = hidden - pendingNow
            val sourcePage = result.items.filterNot { it.mangaId in successful }
            loadedSourceIds.clear()
            loadedSourceIds += sourcePage.map { it.mangaId }
            val visible = sourcePage.filterNot { it.mangaId in hidden }
            val hiddenInDatabase = hidden.count {
                it in result.pendingAtRead || it in pendingNow
            }
            _uiState.update { state ->
                state.copy(
                    items = visible,
                    totalCount = (result.count - hiddenInDatabase).coerceAtLeast(0),
                    offset = loadedSourceIds.size,
                    hasMore = result.items.size == HISTORY_PAGE_SIZE,
                    initialLoading = false,
                    initialError = false,
                    refreshing = false,
                    loadingMore = false,
                    loadMoreFailed = false,
                )
            }
        }
    }

    private fun applyNextPage(generation: Int, fetched: List<ReadingHistoryEntry>) {
        if (generation != requestGeneration.get()) return
        synchronized(mutationLock) {
            if (generation != requestGeneration.get()) return
            val hidden = hiddenMangaIds.toSet()
            val successful = hidden - pendingDatabaseIds.toSet()
            val sourcePage = fetched.filterNot { it.mangaId in successful }
            loadedSourceIds += sourcePage.map { it.mangaId }
            val existingIds = _uiState.value.items.mapTo(mutableSetOf()) { it.mangaId }
            val additions = sourcePage.filter { it.mangaId !in hidden && existingIds.add(it.mangaId) }
            _uiState.update { current ->
                current.copy(
                    items = current.items + additions,
                    offset = loadedSourceIds.size,
                    hasMore = fetched.size == HISTORY_PAGE_SIZE,
                    loadingMore = false,
                    loadMoreFailed = false,
                )
            }
        }
    }

    private fun commitPendingRemoval(expected: PendingHistoryRemoval) {
        val state = _uiState.value
        if (state.pendingRemoval != expected) return
        removalTimer?.cancel()
        removalTimer = null
        _uiState.update { it.copy(pendingRemoval = null) }
        val expectedClearGeneration = clearGeneration.get()
        val mangaId = expected.item.mangaId
        databaseScope.launch {
            try {
                writeCoordinator.invalidateAndWrite(mangaId) {
                    repository.deleteMangaProgress(mangaId)
                    pendingDatabaseIds -= mangaId
                    if (expectedClearGeneration == this@HistoryViewModel.clearGeneration.get()) {
                        synchronized(mutationLock) {
                            if (loadedSourceIds.remove(mangaId)) {
                                _uiState.update { current ->
                                    current.copy(offset = (current.offset - 1).coerceAtLeast(0))
                                }
                            }
                        }
                    }
                }
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                pendingDatabaseIds -= mangaId
                if (expectedClearGeneration != this@HistoryViewModel.clearGeneration.get()) return@launch
                synchronized(mutationLock) {
                    hiddenMangaIds -= mangaId
                    _uiState.update { current ->
                        if (current.items.any { it.mangaId == mangaId }) {
                            current.copy(notice = "删除失败，请稍后重试")
                        } else {
                            val items = current.items.toMutableList().apply {
                                add(restorationIndex(this, expected), expected.item)
                            }
                            current.copy(
                                items = items,
                                totalCount = current.totalCount + 1,
                                notice = "删除失败，请稍后重试",
                            )
                        }
                    }
                }
            }
        }
    }

    private data class HistoryReadResult(
        val items: List<ReadingHistoryEntry>,
        val count: Int,
        val pendingAtRead: Set<String>,
    )
}

private fun restorationIndex(
    items: List<ReadingHistoryEntry>,
    pending: PendingHistoryRemoval,
): Int {
    val nextIndex = pending.nextMangaId?.let { id ->
        items.indexOfFirst { it.mangaId == id }
    } ?: -1
    if (nextIndex >= 0) return nextIndex
    val previousIndex = pending.previousMangaId?.let { id ->
        items.indexOfFirst { it.mangaId == id }
    } ?: -1
    if (previousIndex >= 0) return previousIndex + 1
    return pending.index.coerceIn(0, items.size)
}
