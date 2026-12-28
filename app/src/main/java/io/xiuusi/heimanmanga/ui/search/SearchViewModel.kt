package io.xiuusi.heimanmanga.ui.search

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.xiuusi.heimanmanga.data.model.Manga
import io.xiuusi.heimanmanga.data.model.PageCursor
import io.xiuusi.heimanmanga.data.model.SearchType
import io.xiuusi.heimanmanga.data.model.appendDistinct
import io.xiuusi.heimanmanga.data.repository.MangaRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class SearchPhase { HOME, LOADING, RESULTS, EMPTY, ERROR }

data class SearchUiState(
    val input: String = "",
    val submittedQuery: String = "",
    val type: SearchType = SearchType.TITLE,
    val phase: SearchPhase = SearchPhase.HOME,
    val items: List<Manga> = emptyList(),
    val cursor: PageCursor = PageCursor(),
    val refreshing: Boolean = false,
    val loadingMore: Boolean = false,
    val loadMoreFailed: Boolean = false,
    val notice: String? = null,
)

class SearchViewModel(private val repository: MangaRepository) : ViewModel() {
    private val _uiState = MutableStateFlow(SearchUiState())
    val uiState = _uiState.asStateFlow()
    private var searchJob: Job? = null
    private var moreJob: Job? = null

    fun updateInput(value: String) {
        _uiState.update { it.copy(input = value) }
    }

    fun submit() {
        val query = _uiState.value.input.trim()
        if (query.isNotEmpty()) search(query, keepContent = false)
    }

    fun selectType(type: SearchType) {
        if (_uiState.value.type == type) return
        _uiState.update { it.copy(type = type) }
        val query = _uiState.value.submittedQuery
        if (_uiState.value.phase != SearchPhase.HOME && query.isNotEmpty()) {
            search(query, keepContent = false)
        }
    }

    fun refresh() {
        val query = _uiState.value.submittedQuery
        if (query.isNotEmpty() && _uiState.value.phase != SearchPhase.HOME) {
            search(query, keepContent = _uiState.value.items.isNotEmpty())
        }
    }

    private fun search(query: String, keepContent: Boolean) {
        searchJob?.cancel()
        moreJob?.cancel()
        searchJob = viewModelScope.launch {
            _uiState.update {
                it.copy(
                    submittedQuery = query,
                    phase = if (keepContent) SearchPhase.RESULTS else SearchPhase.LOADING,
                    items = if (keepContent) it.items else emptyList(),
                    cursor = if (keepContent) it.cursor else PageCursor(),
                    refreshing = keepContent,
                    loadingMore = false,
                    loadMoreFailed = false,
                    notice = null,
                )
            }
            try {
                val response = repository.search(
                    query = query,
                    page = 1,
                    type = _uiState.value.type,
                )
                _uiState.update {
                    it.copy(
                        items = response.data,
                        cursor = PageCursor().afterFirst(response),
                        phase = if (response.data.isEmpty()) SearchPhase.EMPTY else SearchPhase.RESULTS,
                        refreshing = false,
                    )
                }
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                _uiState.update {
                    it.copy(
                        phase = if (keepContent && it.items.isNotEmpty()) SearchPhase.RESULTS
                        else SearchPhase.ERROR,
                        refreshing = false,
                        notice = if (keepContent && it.items.isNotEmpty()) "刷新失败，请稍后重试" else null,
                    )
                }
            }
        }
    }

    fun loadMore() {
        val state = _uiState.value
        if (state.phase != SearchPhase.RESULTS || state.refreshing || state.loadingMore ||
            state.loadMoreFailed || !state.cursor.hasMore || moreJob?.isActive == true
        ) return
        val page = state.cursor.nextPage
        val query = state.submittedQuery
        val type = state.type
        moreJob = viewModelScope.launch {
            _uiState.update { it.copy(loadingMore = true, loadMoreFailed = false) }
            try {
                val response = repository.search(query, page, type = type)
                _uiState.update {
                    it.copy(
                        items = it.items.appendDistinct(response.data),
                        cursor = it.cursor.afterNext(response, page),
                        loadingMore = false,
                    )
                }
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                _uiState.update { it.copy(loadingMore = false, loadMoreFailed = true) }
            }
        }
    }

    fun retryLoadMore() {
        _uiState.update { it.copy(loadMoreFailed = false) }
        loadMore()
    }

    fun goHome() {
        searchJob?.cancel()
        moreJob?.cancel()
        _uiState.update {
            it.copy(
                submittedQuery = "",
                phase = SearchPhase.HOME,
                items = emptyList(),
                cursor = PageCursor(),
                refreshing = false,
                loadingMore = false,
                loadMoreFailed = false,
            )
        }
    }

    fun clear() {
        _uiState.update { it.copy(input = "") }
        goHome()
    }

    fun consumeNotice() {
        _uiState.update { it.copy(notice = null) }
    }
}
