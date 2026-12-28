package io.xiuusi.heimanmanga.ui.detail

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.xiuusi.heimanmanga.data.local.ChapterReadingProgress
import io.xiuusi.heimanmanga.data.local.ReadingPosition
import io.xiuusi.heimanmanga.data.local.ReadingProgressStore
import io.xiuusi.heimanmanga.data.model.Chapter
import io.xiuusi.heimanmanga.data.model.Manga
import io.xiuusi.heimanmanga.data.repository.FavoritesRepository
import io.xiuusi.heimanmanga.data.repository.MangaPreviewCache
import io.xiuusi.heimanmanga.data.repository.MangaRepository
import io.xiuusi.heimanmanga.data.repository.ReadingProgressWriteCoordinator
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

private const val CHAPTER_PROGRESS_BATCH_SIZE = 500

data class DetailUiState(
    val manga: Manga? = null,
    val loading: Boolean = true,
    val error: Boolean = false,
    val ascending: Boolean = true,
    val resume: ReadingPosition? = null,
    val chapterProgress: Map<String, ChapterReadingProgress> = emptyMap(),
    val forceUnread: Set<String> = emptySet(),
    val isFavorite: Boolean = false,
    val favoriteLoaded: Boolean = false,
    val favoriteToggling: Boolean = false,
    val chapterActionInProgress: String? = null,
    val chapterToOpen: String? = null,
    val notice: String? = null,
)

fun DetailUiState.isChapterRead(chapterId: String): Boolean {
    if (chapterId in forceUnread) return false
    val progress = chapterProgress[chapterId] ?: return false
    return progress.isMarkedAsRead || progress.readingPercentage >= 0.99
}

fun DetailUiState.chapterInProgress(chapterId: String): Double? {
    if (chapterId in forceUnread || isChapterRead(chapterId)) return null
    return chapterProgress[chapterId]?.readingPercentage?.takeIf { it > 0.0 && it < 0.99 }
}

class DetailViewModel(
    private val mangaId: String,
    private val repository: MangaRepository,
    private val progressStore: ReadingProgressStore,
    private val favoritesRepository: FavoritesRepository,
    progressWriteScope: CoroutineScope? = null,
    private val progressWriteCoordinator: ReadingProgressWriteCoordinator =
        ReadingProgressWriteCoordinator(),
    previewManga: Manga? = MangaPreviewCache.get(mangaId),
) : ViewModel() {
    private val _uiState = MutableStateFlow(
        DetailUiState(manga = previewManga, loading = true),
    )
    val uiState = _uiState.asStateFlow()
    private val progressWriteScope = progressWriteScope ?: viewModelScope
    private var loadJob: Job? = null
    private var progressJob: Job? = null

    init {
        load()
        loadFavorite()
    }

    fun load() {
        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            _uiState.update { it.copy(loading = true, error = false) }
            try {
                val manga = repository.getManga(mangaId)
                _uiState.update { it.copy(manga = manga, loading = false) }
                refreshProgress()
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                _uiState.update { it.copy(loading = false, error = true) }
            }
        }
    }

    fun refreshProgress() {
        val manga = _uiState.value.manga ?: return
        progressJob?.cancel()
        progressJob = viewModelScope.launch {
            try {
                val (resume, chapters) = progressWriteCoordinator.read {
                    val resume = validProgress(manga)
                    val chapters = manga.chapters.map { it.id }
                        .chunked(CHAPTER_PROGRESS_BATCH_SIZE)
                        .fold(mutableMapOf<String, ChapterReadingProgress>()) { result, ids ->
                            result += progressStore.loadForChapters(manga.id, ids)
                            result
                        }
                    resume to chapters
                }
                _uiState.update {
                    it.copy(resume = resume, chapterProgress = chapters)
                }
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
            }
        }
    }

    fun toggleSort() {
        _uiState.update { it.copy(ascending = !it.ascending) }
    }

    fun toggleFavorite() {
        val state = _uiState.value
        val manga = state.manga ?: return
        if (!state.favoriteLoaded || state.favoriteToggling) return
        val target = !state.isFavorite
        _uiState.update { it.copy(favoriteToggling = true) }
        viewModelScope.launch {
            try {
                if (target) favoritesRepository.add(manga) else favoritesRepository.remove(manga.id)
                _uiState.update { it.copy(isFavorite = target) }
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                _uiState.update {
                    it.copy(notice = if (target) "收藏失败，请重试" else "取消收藏失败，请重试")
                }
            } finally {
                _uiState.update { it.copy(favoriteToggling = false) }
            }
        }
    }

    fun restartFromBeginning(chapter: Chapter) {
        val manga = _uiState.value.manga ?: return
        if (_uiState.value.chapterActionInProgress != null) return
        val token = progressWriteCoordinator.snapshot(manga.id)
        _uiState.update { it.copy(chapterActionInProgress = chapter.id) }
        progressWriteScope.launch(start = CoroutineStart.UNDISPATCHED) {
            try {
                val written = progressWriteCoordinator.write(token) {
                    progressStore.save(manga, chapter, page = 0, totalPages = chapter.totalPages)
                }
                if (written == null) {
                    _uiState.update { it.copy(notice = "操作失败，请重试") }
                    return@launch
                }
                _uiState.update { state ->
                    val previous = state.chapterProgress[chapter.id]
                    val totalPages = chapter.totalPages
                    val percentage = if (totalPages > 0) 1.0 / totalPages else 0.0
                    val updated = previous?.copy(
                        currentPage = 0,
                        totalPages = totalPages,
                        readingPercentage = percentage,
                    ) ?: ChapterReadingProgress(
                        mangaId = manga.id,
                        chapterId = chapter.id,
                        chapterTitle = chapter.title,
                        chapterNumber = chapter.number,
                        currentPage = 0,
                        totalPages = totalPages,
                        readingPercentage = percentage,
                        isMarkedAsRead = false,
                        lastReadTime = 0L,
                        readingDuration = 0,
                    )
                    state.copy(
                        resume = ReadingPosition(manga.id, chapter.id, 0),
                        chapterProgress = state.chapterProgress + (chapter.id to updated),
                        forceUnread = state.forceUnread - chapter.id,
                        chapterToOpen = chapter.id,
                    )
                }
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                _uiState.update { it.copy(notice = "操作失败，请重试") }
            } finally {
                _uiState.update { it.copy(chapterActionInProgress = null) }
            }
        }
    }

    fun cancelChapterRead(chapter: Chapter) {
        if (_uiState.value.chapterActionInProgress != null) return
        val token = progressWriteCoordinator.snapshot(mangaId)
        _uiState.update { it.copy(chapterActionInProgress = chapter.id) }
        progressWriteScope.launch(start = CoroutineStart.UNDISPATCHED) {
            try {
                val written = progressWriteCoordinator.write(token) {
                    progressStore.markChapterAsRead(mangaId, chapter.id, false)
                }
                if (written == null) {
                    _uiState.update { it.copy(notice = "操作失败，请重试") }
                    return@launch
                }
                _uiState.update { state ->
                    state.copy(
                        chapterProgress = state.chapterProgress - chapter.id,
                        forceUnread = state.forceUnread + chapter.id,
                        notice = "已取消阅读记录",
                    )
                }
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                _uiState.update { it.copy(notice = "操作失败，请重试") }
            } finally {
                _uiState.update { it.copy(chapterActionInProgress = null) }
            }
        }
    }

    fun consumeChapterToOpen() {
        _uiState.update { it.copy(chapterToOpen = null) }
    }

    fun onChapterOpened(chapterId: String) {
        _uiState.update { it.copy(forceUnread = it.forceUnread - chapterId) }
    }

    fun consumeNotice() {
        _uiState.update { it.copy(notice = null) }
    }

    private fun loadFavorite() {
        viewModelScope.launch {
            try {
                val isFavorite = favoritesRepository.isFavorite(mangaId)
                _uiState.update { it.copy(isFavorite = isFavorite, favoriteLoaded = true) }
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                _uiState.update {
                    it.copy(favoriteLoaded = true, notice = "读取收藏状态失败，请重试")
                }
            }
        }
    }

    private suspend fun validProgress(manga: Manga): ReadingPosition? = progressStore.load(manga.id)
        ?.takeIf { position -> manga.chapters.any { it.id == position.chapterId } }
}
