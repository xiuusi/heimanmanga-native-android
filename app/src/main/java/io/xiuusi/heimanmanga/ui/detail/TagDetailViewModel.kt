package io.xiuusi.heimanmanga.ui.detail

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.xiuusi.heimanmanga.data.model.Manga
import io.xiuusi.heimanmanga.data.model.Tag
import io.xiuusi.heimanmanga.data.model.appendDistinct
import io.xiuusi.heimanmanga.data.repository.TagRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlin.math.ceil

data class DetailTagUiState(
    val selectedTag: Tag? = null,
    val items: List<Manga> = emptyList(),
    val loading: Boolean = false,
    val error: Boolean = false,
    val page: Int = 1,
    val totalPages: Int = 0,
    val total: Int = 0,
)

class TagDetailViewModel(private val repository: TagRepository) : ViewModel() {
    private val _uiState = MutableStateFlow(DetailTagUiState())
    val uiState = _uiState.asStateFlow()
    private var loadJob: Job? = null
    private var requestId = 0

    fun openTag(tag: Tag) {
        loadPage(tag, 1)
    }

    fun nextPage() {
        val state = _uiState.value
        val tag = state.selectedTag ?: return
        if (state.loading || state.page >= state.totalPages) return
        loadPage(tag, state.page + 1)
    }

    fun previousPage() {
        val state = _uiState.value
        val tag = state.selectedTag ?: return
        if (state.loading || state.page <= 1) return
        loadPage(tag, state.page - 1)
    }

    fun retry() {
        val state = _uiState.value
        val tag = state.selectedTag ?: return
        loadPage(tag, state.page)
    }

    fun close() {
        requestId++
        loadJob?.cancel()
        _uiState.value = DetailTagUiState()
    }

    private fun loadPage(tag: Tag, page: Int) {
        if (page < 1) return
        val current = _uiState.value
        if (current.selectedTag?.id == tag.id && current.totalPages > 0 && page > current.totalPages) {
            return
        }
        val request = ++requestId
        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            _uiState.update {
                it.copy(
                    selectedTag = tag,
                    items = emptyList(),
                    loading = true,
                    error = false,
                    page = page,
                    totalPages = if (it.selectedTag?.id == tag.id) it.totalPages else 0,
                    total = if (it.selectedTag?.id == tag.id) it.total else 0,
                )
            }
            try {
                val response = repository.getMangaByTag(tag.id, page, DETAIL_TAG_PAGE_SIZE)
                if (request != requestId) return@launch
                val totalPages = if (response.totalPages > 0) {
                    response.totalPages
                } else {
                    ceil(response.total.toDouble() / DETAIL_TAG_PAGE_SIZE).toInt()
                }
                _uiState.update {
                    it.copy(
                        items = emptyList<Manga>().appendDistinct(response.data),
                        loading = false,
                        error = false,
                        page = page,
                        totalPages = totalPages,
                        total = response.total,
                    )
                }
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                if (request != requestId) return@launch
                _uiState.update { it.copy(items = emptyList(), loading = false, error = true) }
            }
        }
    }

    companion object {
        const val DETAIL_TAG_PAGE_SIZE = 6
    }
}
