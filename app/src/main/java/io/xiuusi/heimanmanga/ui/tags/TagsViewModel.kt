package io.xiuusi.heimanmanga.ui.tags

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.xiuusi.heimanmanga.data.model.Manga
import io.xiuusi.heimanmanga.data.model.PageCursor
import io.xiuusi.heimanmanga.data.model.Tag
import io.xiuusi.heimanmanga.data.model.TagNamespace
import io.xiuusi.heimanmanga.data.model.appendDistinct
import io.xiuusi.heimanmanga.data.repository.TagRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class TagsPhase { BROWSE, RESULT }

data class TagsUiState(
    val phase: TagsPhase = TagsPhase.BROWSE,
    val namespaces: List<TagNamespace> = emptyList(),
    val allTags: List<Tag> = emptyList(),
    val selectedNamespaceId: Int? = null,
    val initialLoading: Boolean = true,
    val initialError: Boolean = false,
    val refreshing: Boolean = false,
    val notice: String? = null,
    val searchInput: String = "",
    val searchQuery: String = "",
    val searchResults: List<Tag> = emptyList(),
    val searching: Boolean = false,
    val searchError: Boolean = false,
    val showAllTags: Boolean = false,
    val infoExpanded: Boolean = false,
    val selectedTag: Tag? = null,
    val resultItems: List<Manga> = emptyList(),
    val resultCursor: PageCursor = PageCursor(),
    val resultLoading: Boolean = false,
    val resultError: Boolean = false,
    val resultRefreshing: Boolean = false,
    val resultLoadingMore: Boolean = false,
    val resultLoadMoreFailed: Boolean = false,
) {
    val searchMode: Boolean get() = searchQuery.isNotEmpty()
    val selectedNamespace: TagNamespace?
        get() = namespaces.firstOrNull { it.id == selectedNamespaceId }
    val browseTags: List<Tag>
        get() = allTags.filter {
            it.count > 0 && it.namespaceName == selectedNamespace?.name
        }.sortedByDescending { it.count }
    val activeTags: List<Tag> get() = if (searchMode) searchResults else browseTags
    val visibleTags: List<Tag>
        get() = if (showAllTags || activeTags.size <= MAX_COLLAPSED_TAGS) {
            activeTags
        } else {
            activeTags.take(MAX_COLLAPSED_TAGS)
        }

    companion object {
        const val MAX_COLLAPSED_TAGS = 60
    }
}

class TagsViewModel(private val repository: TagRepository) : ViewModel() {
    private val _uiState = MutableStateFlow(TagsUiState())
    val uiState = _uiState.asStateFlow()
    private var browseJob: Job? = null
    private var searchJob: Job? = null
    private var resultJob: Job? = null
    private var moreJob: Job? = null
    private var searchGeneration = 0
    private var resultGeneration = 0

    init {
        loadBrowse()
    }

    fun loadBrowse() {
        browseJob?.cancel()
        browseJob = viewModelScope.launch {
            val hadContent = _uiState.value.allTags.isNotEmpty() || _uiState.value.namespaces.isNotEmpty()
            _uiState.update {
                it.copy(
                    initialLoading = !hadContent,
                    initialError = false,
                    refreshing = hadContent,
                    notice = null,
                )
            }
            try {
                val namespaces = async { repository.getNamespaces() }
                val tags = async { repository.getTags() }
                val loadedNamespaces = namespaces.await()
                val loadedTags = tags.await()
                _uiState.update { state ->
                    val selected = loadedNamespaces.firstOrNull { it.id == state.selectedNamespaceId }
                        ?: loadedNamespaces.firstOrNull()
                    state.copy(
                        namespaces = loadedNamespaces,
                        allTags = loadedTags,
                        selectedNamespaceId = selected?.id,
                        initialLoading = false,
                        initialError = false,
                        refreshing = false,
                    )
                }
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                _uiState.update {
                    it.copy(
                        initialLoading = false,
                        initialError = it.allTags.isEmpty() && it.namespaces.isEmpty(),
                        refreshing = false,
                        notice = if (it.allTags.isNotEmpty() || it.namespaces.isNotEmpty()) {
                            "刷新失败，请稍后重试"
                        } else {
                            null
                        },
                    )
                }
            }
        }
    }

    fun selectNamespace(namespaceId: Int) {
        if (_uiState.value.selectedNamespaceId == namespaceId) return
        searchGeneration++
        searchJob?.cancel()
        _uiState.update {
            it.copy(
                selectedNamespaceId = namespaceId,
                searchInput = "",
                searchQuery = "",
                searchResults = emptyList(),
                searching = false,
                searchError = false,
                showAllTags = false,
                infoExpanded = false,
            )
        }
    }

    fun toggleInfo() {
        _uiState.update { it.copy(infoExpanded = !it.infoExpanded) }
    }

    fun toggleShowAllTags() {
        _uiState.update { it.copy(showAllTags = !it.showAllTags) }
    }

    fun updateSearchInput(value: String) {
        val generation = ++searchGeneration
        searchJob?.cancel()
        val query = value.trim()
        _uiState.update { state ->
            state.copy(
                searchInput = value,
                searchQuery = query,
                searchResults = if (query == state.searchQuery) state.searchResults else emptyList(),
                searching = query.isNotEmpty(),
                searchError = false,
                showAllTags = false,
            )
        }
        if (query.isEmpty()) return
        searchJob = viewModelScope.launch {
            delay(SEARCH_DEBOUNCE_MS)
            search(query, generation)
        }
    }

    fun submitSearch() {
        val query = _uiState.value.searchInput.trim()
        if (query.isEmpty()) return
        val generation = ++searchGeneration
        searchJob?.cancel()
        _uiState.update {
            it.copy(searchInput = query, searchQuery = query, searching = true, searchError = false)
        }
        searchJob = viewModelScope.launch { search(query, generation) }
    }

    fun retrySearch() {
        submitSearch()
    }

    fun clearSearch() {
        searchGeneration++
        searchJob?.cancel()
        _uiState.update {
            it.copy(
                searchInput = "",
                searchQuery = "",
                searchResults = emptyList(),
                searching = false,
                searchError = false,
                showAllTags = false,
            )
        }
    }

    private suspend fun search(query: String, generation: Int) {
        _uiState.update { it.copy(searching = true, searchError = false) }
        try {
            val results = repository.searchTags(query).filter { it.count > 0 }
            if (generation != searchGeneration) return
            _uiState.update {
                it.copy(searchResults = results, searching = false, searchError = false)
            }
        } catch (error: CancellationException) {
            throw error
        } catch (_: Exception) {
            if (generation != searchGeneration) return
            _uiState.update {
                it.copy(searchResults = emptyList(), searching = false, searchError = true)
            }
        }
    }

    fun openTag(tag: Tag) {
        loadResultFirstPage(tag, keepContent = false)
    }

    fun refreshResult() {
        val tag = _uiState.value.selectedTag ?: return
        loadResultFirstPage(tag, keepContent = true)
    }

    fun retryResult() {
        val tag = _uiState.value.selectedTag ?: return
        loadResultFirstPage(tag, keepContent = false)
    }

    private fun loadResultFirstPage(tag: Tag, keepContent: Boolean) {
        val generation = ++resultGeneration
        resultJob?.cancel()
        moreJob?.cancel()
        resultJob = viewModelScope.launch {
            val keepExisting = keepContent && _uiState.value.resultItems.isNotEmpty() &&
                _uiState.value.selectedTag?.id == tag.id
            _uiState.update {
                it.copy(
                    phase = TagsPhase.RESULT,
                    selectedTag = tag,
                    resultItems = if (keepExisting) it.resultItems else emptyList(),
                    resultCursor = if (keepExisting) it.resultCursor else PageCursor(),
                    resultLoading = !keepExisting,
                    resultError = false,
                    resultRefreshing = keepExisting,
                    resultLoadingMore = false,
                    resultLoadMoreFailed = false,
                    notice = null,
                )
            }
            try {
                val response = repository.getMangaByTag(tag.id, page = 1, limit = RESULT_PAGE_SIZE)
                if (generation != resultGeneration) return@launch
                _uiState.update {
                    it.copy(
                        resultItems = emptyList<Manga>().appendDistinct(response.data),
                        resultCursor = PageCursor().afterFirst(response),
                        resultLoading = false,
                        resultError = false,
                        resultRefreshing = false,
                    )
                }
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                if (generation != resultGeneration) return@launch
                _uiState.update {
                    it.copy(
                        resultLoading = false,
                        resultError = it.resultItems.isEmpty(),
                        resultRefreshing = false,
                        notice = if (it.resultItems.isNotEmpty()) "刷新失败，请稍后重试" else null,
                    )
                }
            }
        }
    }

    fun loadMore() {
        val state = _uiState.value
        val tag = state.selectedTag ?: return
        if (state.phase != TagsPhase.RESULT || state.resultLoading || state.resultRefreshing ||
            state.resultLoadingMore || state.resultLoadMoreFailed || !state.resultCursor.hasMore ||
            moreJob?.isActive == true
        ) return
        val page = state.resultCursor.nextPage
        val generation = resultGeneration
        moreJob = viewModelScope.launch {
            _uiState.update { it.copy(resultLoadingMore = true, resultLoadMoreFailed = false) }
            try {
                val response = repository.getMangaByTag(tag.id, page, RESULT_PAGE_SIZE)
                if (generation != resultGeneration) return@launch
                _uiState.update {
                    it.copy(
                        resultItems = it.resultItems.appendDistinct(response.data),
                        resultCursor = it.resultCursor.afterNext(response, page),
                        resultLoadingMore = false,
                    )
                }
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                if (generation != resultGeneration) return@launch
                _uiState.update {
                    it.copy(resultLoadingMore = false, resultLoadMoreFailed = true)
                }
            }
        }
    }

    fun retryLoadMore() {
        _uiState.update { it.copy(resultLoadMoreFailed = false) }
        loadMore()
    }

    fun backToBrowse() {
        resultGeneration++
        resultJob?.cancel()
        moreJob?.cancel()
        _uiState.update {
            it.copy(
                phase = TagsPhase.BROWSE,
                selectedTag = null,
                resultItems = emptyList(),
                resultCursor = PageCursor(),
                resultLoading = false,
                resultError = false,
                resultRefreshing = false,
                resultLoadingMore = false,
                resultLoadMoreFailed = false,
            )
        }
    }

    fun consumeNotice() {
        _uiState.update { it.copy(notice = null) }
    }

    companion object {
        const val SEARCH_DEBOUNCE_MS = 300L
        const val RESULT_PAGE_SIZE = 21
    }
}
