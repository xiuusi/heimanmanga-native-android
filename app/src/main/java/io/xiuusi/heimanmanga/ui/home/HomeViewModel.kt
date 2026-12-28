package io.xiuusi.heimanmanga.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.xiuusi.heimanmanga.data.model.CarouselItem
import io.xiuusi.heimanmanga.data.model.Manga
import io.xiuusi.heimanmanga.data.model.PageCursor
import io.xiuusi.heimanmanga.data.model.appendDistinct
import io.xiuusi.heimanmanga.data.repository.MangaRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class HomeUiState(
    val items: List<Manga> = emptyList(),
    val carousel: List<CarouselItem> = emptyList(),
    val cursor: PageCursor = PageCursor(),
    val initialLoading: Boolean = true,
    val initialError: Boolean = false,
    val refreshing: Boolean = false,
    val loadingMore: Boolean = false,
    val loadMoreFailed: Boolean = false,
    val carouselLoading: Boolean = true,
    val carouselError: Boolean = false,
    val notice: String? = null,
)

class HomeViewModel(private val repository: MangaRepository) : ViewModel() {
    private val _uiState = MutableStateFlow(HomeUiState())
    val uiState = _uiState.asStateFlow()
    private var firstPageJob: Job? = null
    private var moreJob: Job? = null

    init {
        loadFirstPage()
    }

    fun loadFirstPage() {
        firstPageJob?.cancel()
        moreJob?.cancel()
        firstPageJob = viewModelScope.launch {
            val hadContent = _uiState.value.items.isNotEmpty()
            _uiState.update {
                it.copy(
                    initialLoading = !hadContent,
                    initialError = false,
                    refreshing = hadContent,
                    loadingMore = false,
                    loadMoreFailed = false,
                    notice = null,
                )
            }
            try {
                val response = repository.getMangaPage(page = 1)
                _uiState.update {
                    it.copy(
                        items = response.data,
                        cursor = it.cursor.afterFirst(response),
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
                        initialError = it.items.isEmpty(),
                        refreshing = false,
                        notice = if (it.items.isNotEmpty()) "刷新失败，请稍后重试" else null,
                    )
                }
            }
        }
        loadCarousel()
    }

    fun loadCarousel() {
        viewModelScope.launch {
            _uiState.update { it.copy(carouselLoading = it.carousel.isEmpty(), carouselError = false) }
            try {
                val response = repository.getCarousel(limit = 5)
                _uiState.update {
                    it.copy(
                        carousel = response.data.filter(CarouselItem::isActive),
                        carouselLoading = false,
                        carouselError = false,
                    )
                }
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                _uiState.update { it.copy(carouselLoading = false, carouselError = true) }
            }
        }
    }

    fun loadMore() {
        val state = _uiState.value
        if (state.initialLoading || state.refreshing || state.loadingMore ||
            state.loadMoreFailed || !state.cursor.hasMore || moreJob?.isActive == true
        ) return
        val page = state.cursor.nextPage
        moreJob = viewModelScope.launch {
            _uiState.update { it.copy(loadingMore = true, loadMoreFailed = false) }
            try {
                val response = repository.getMangaPage(page = page)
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

    fun consumeNotice() {
        _uiState.update { it.copy(notice = null) }
    }
}
