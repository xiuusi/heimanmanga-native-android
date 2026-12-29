package io.xiuusi.heimanmanga.ui.reader

import android.os.SystemClock
import android.view.KeyEvent
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.xiuusi.heimanmanga.data.local.ChapterReadingProgress
import io.xiuusi.heimanmanga.data.local.InMemoryReaderSettingsStore
import io.xiuusi.heimanmanga.data.local.ReaderPageAnimation
import io.xiuusi.heimanmanga.data.local.ReaderPageLayout
import io.xiuusi.heimanmanga.data.local.ReaderSettingsStore
import io.xiuusi.heimanmanga.data.local.ReadingDirection
import io.xiuusi.heimanmanga.data.local.ReadingProgressStore
import io.xiuusi.heimanmanga.data.model.Chapter
import io.xiuusi.heimanmanga.data.model.Manga
import io.xiuusi.heimanmanga.data.repository.MangaRepository
import io.xiuusi.heimanmanga.data.repository.ReadingProgressWriteCoordinator
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

private const val DURATION_CHECKPOINT_MS = 30_000L

data class NextChapterPreload(
    val chapterId: String,
    val imageFiles: List<String>,
)

data class ResumeReadingPrompt(
    val chapterId: String,
    val page: Int,
    val totalPages: Int,
) {
    val displayPage: Int get() = page + 1
    val percentage: Double get() = ReaderPageMath.readingProgress(page, totalPages).toDouble()
}

data class ReaderUiState(
    val manga: Manga? = null,
    val chapters: List<Chapter> = emptyList(),
    val chapterIndex: Int = 0,
    val imageFiles: List<String> = emptyList(),
    val currentPage: Int = 0,
    val loading: Boolean = true,
    val error: String? = null,
    val imagesReady: Boolean = false,
    val controlsVisible: Boolean = true,
    val nextChapterPreload: NextChapterPreload? = null,
    val settingsOpen: Boolean = false,
    val chapterListOpen: Boolean = false,
    val resumePrompt: ResumeReadingPrompt? = null,
    val preloadEnabled: Boolean = true,
    val keepScreenOn: Boolean = false,
    val readingDirection: ReadingDirection = ReadingDirection.RIGHT_TO_LEFT,
    val pageLayout: ReaderPageLayout = ReaderPageLayout.AUTO,
    val pageAnimation: ReaderPageAnimation = ReaderPageAnimation.SLIDE,
    val shiftDoublePage: Boolean = false,
    val brightness: Float = 1f,
    val autoHideSeconds: Int = 3,
    val volumeButtonNavigation: Boolean = true,
    val blinkPageTurnEnabled: Boolean = false,
    val blinkGuideVisible: Boolean = false,
) {
    val currentChapter: Chapter?
        get() = chapters.getOrNull(chapterIndex)

    val vertical: Boolean
        get() = readingDirection == ReadingDirection.VERTICAL ||
            readingDirection == ReadingDirection.WEBTOON

    val hasBlockingDialog: Boolean
        get() = settingsOpen || chapterListOpen || resumePrompt != null || blinkGuideVisible

    val readingProgress: Float
        get() = ReaderPageMath.readingProgress(currentPage, imageFiles.size)
}

object ReaderPageMath {
    fun clampPage(page: Int, imageCount: Int): Int =
        page.coerceIn(0, imageCount.coerceAtLeast(0))

    fun savedPage(page: Int, imageCount: Int): Int =
        page.coerceIn(0, (imageCount - 1).coerceAtLeast(0))

    fun readingProgress(page: Int, imageCount: Int): Float {
        if (imageCount <= 0) return 0f
        return ((page + 1).coerceAtMost(imageCount).toFloat() / imageCount).coerceIn(0f, 1f)
    }
}

class ReaderViewModel(
    private val mangaId: String,
    private val initialChapterId: String,
    private val repository: MangaRepository,
    private val progressStore: ReadingProgressStore,
    private val settingsStore: ReaderSettingsStore = InMemoryReaderSettingsStore(),
    progressSaveScope: CoroutineScope? = null,
    private val progressWriteCoordinator: ReadingProgressWriteCoordinator =
        ReadingProgressWriteCoordinator(),
    private val monotonicClockMs: () -> Long = SystemClock::elapsedRealtime,
) : ViewModel() {
    private val _uiState = MutableStateFlow(
        ReaderUiState(
            preloadEnabled = settingsStore.preloadEnabled,
            keepScreenOn = settingsStore.keepScreenOn,
            readingDirection = settingsStore.readingDirection,
            pageLayout = settingsStore.pageLayout,
            pageAnimation = settingsStore.pageAnimation,
            shiftDoublePage = settingsStore.shiftDoublePage,
            brightness = settingsStore.brightness.coerceIn(0.1f, 1f),
            autoHideSeconds = settingsStore.autoHideSeconds.coerceAtLeast(0),
            volumeButtonNavigation = settingsStore.volumeButtonNavigation,
            blinkPageTurnEnabled = settingsStore.blinkPageTurnEnabled,
        ),
    )
    val uiState = _uiState.asStateFlow()
    private val progressSaveScope = progressSaveScope ?: viewModelScope
    private val progressSaveMutex = Mutex()
    private val durationTrackers = mutableMapOf<String, ReadingDurationTracker>()
    private val markedReadChapters = mutableSetOf<String>()
    private var loadJob: Job? = null
    private var nextChapterJob: Job? = null
    private var autoHideJob: Job? = null
    private var durationCheckpointJob: Job? = null
    private var sliderDragging = false
    private var lifecycleResumed = false
    private var pendingResumePage: Int? = null
    private var resumePromptShown = false
    private var actualPageLayout = ReaderPageLayout.SINGLE

    init {
        loadInitial()
    }

    fun loadInitial() {
        pauseDurationTracking()
        loadJob?.cancel()
        nextChapterJob?.cancel()
        pendingResumePage = null
        loadJob = viewModelScope.launch {
            _uiState.update {
                it.copy(
                    loading = true,
                    error = null,
                    imagesReady = false,
                    resumePrompt = null,
                    nextChapterPreload = null,
                )
            }
            scheduleAutoHide()
            try {
                val manga = repository.getManga(mangaId)
                val chapterIndex = manga.chapters.indexOfFirst { it.id == initialChapterId }
                require(chapterIndex >= 0) { "Chapter not found" }
                val chapter = manga.chapters[chapterIndex]
                val files = repository.getChapterFiles(manga.id, chapter.id)
                val saved = loadChapterProgress(chapter.id)
                prepareDurationTracker(chapter.id, saved)
                if (saved?.isMarkedAsRead == true) markedReadChapters += chapter.id
                pendingResumePage = saved?.currentPage
                    ?.takeIf { it > 0 && files.isNotEmpty() }
                    ?.let { ReaderPageMath.savedPage(it, files.size) }
                _uiState.update {
                    it.copy(
                        manga = manga,
                        chapters = manga.chapters,
                        chapterIndex = chapterIndex,
                        imageFiles = files,
                        currentPage = 0,
                        loading = false,
                        error = null,
                        imagesReady = false,
                        nextChapterPreload = null,
                    )
                }
                scheduleAutoHide()
                maybePreloadNextChapter()
                syncDurationTracking()
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                _uiState.update { it.copy(loading = false, error = "章节加载失败，请稍后重试") }
                scheduleAutoHide()
                syncDurationTracking()
            }
        }
    }

    fun switchChapter(index: Int, saveCurrent: Boolean = true, forceReload: Boolean = false) {
        val state = _uiState.value
        val manga = state.manga ?: return
        if (index !in manga.chapters.indices) return
        if (index == state.chapterIndex && !forceReload) {
            closeChapterList()
            return
        }
        if (saveCurrent) saveProgress()
        pauseDurationTracking()
        loadJob?.cancel()
        nextChapterJob?.cancel()
        pendingResumePage = null
        val chapter = manga.chapters[index]
        val cachedFiles = state.nextChapterPreload
            ?.takeIf { it.chapterId == chapter.id }
            ?.imageFiles
        loadJob = viewModelScope.launch {
            _uiState.update {
                it.copy(
                    chapterIndex = index,
                    imageFiles = emptyList(),
                    currentPage = 0,
                    loading = true,
                    error = null,
                    imagesReady = false,
                    controlsVisible = true,
                    chapterListOpen = false,
                    resumePrompt = null,
                    nextChapterPreload = null,
                )
            }
            scheduleAutoHide()
            try {
                val files = cachedFiles ?: repository.getChapterFiles(manga.id, chapter.id)
                val saved = loadChapterProgress(chapter.id)
                prepareDurationTracker(chapter.id, saved)
                if (saved?.isMarkedAsRead == true) markedReadChapters += chapter.id
                _uiState.update {
                    it.copy(
                        imageFiles = files,
                        currentPage = 0,
                        loading = false,
                        error = null,
                        imagesReady = false,
                    )
                }
                saveProgress()
                scheduleAutoHide()
                maybePreloadNextChapter()
                syncDurationTracking()
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                _uiState.update { it.copy(loading = false, error = "章节加载失败，请稍后重试") }
                scheduleAutoHide()
                syncDurationTracking()
            }
        }
    }

    private suspend fun loadChapterProgress(chapterId: String): ChapterReadingProgress? = try {
        progressWriteCoordinator.read { progressStore.loadChapter(mangaId, chapterId) }
    } catch (error: CancellationException) {
        throw error
    } catch (_: Exception) {
        null
    }

    private fun prepareDurationTracker(chapterId: String, saved: ChapterReadingProgress?) {
        if (chapterId !in durationTrackers) {
            durationTrackers[chapterId] = ReadingDurationTracker(
                chapterId = chapterId,
                initialSeconds = saved?.readingDuration ?: 0,
            )
        }
    }

    private fun maybePreloadNextChapter() {
        val state = _uiState.value
        val nextIndex = state.chapterIndex + 1
        val nextChapter = state.chapters.getOrNull(nextIndex)
        if (!state.preloadEnabled || nextChapter == null ||
            !ReaderPreloadPlanner.shouldPreloadNextChapter(state.currentPage, state.imageFiles.size)
        ) {
            nextChapterJob?.cancel()
            return
        }
        if (state.nextChapterPreload?.chapterId == nextChapter.id || nextChapterJob?.isActive == true) {
            return
        }
        nextChapterJob = viewModelScope.launch {
            try {
                delay(ReaderPreloadPlanner.NEXT_CHAPTER_DEBOUNCE_MS)
                val files = repository.getChapterFiles(mangaId, nextChapter.id)
                _uiState.update { current ->
                    val expectedNext = current.chapters.getOrNull(current.chapterIndex + 1)
                    if (current.preloadEnabled && expectedNext?.id == nextChapter.id) {
                        current.copy(nextChapterPreload = NextChapterPreload(nextChapter.id, files))
                    } else current
                }
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
            }
        }
    }

    fun retry() {
        if (_uiState.value.manga == null) loadInitial()
        else switchChapter(_uiState.value.chapterIndex, saveCurrent = false, forceReload = true)
    }

    fun onImagesReady(chapterId: String) {
        val state = _uiState.value
        if (state.loading || state.currentChapter?.id != chapterId || state.imageFiles.isEmpty()) return
        if (!state.imagesReady) _uiState.update { it.copy(imagesReady = true) }
        val pendingPage = pendingResumePage
        if (pendingPage != null && !resumePromptShown) {
            resumePromptShown = true
            _uiState.update {
                it.copy(
                    resumePrompt = ResumeReadingPrompt(
                        chapterId = chapterId,
                        page = pendingPage,
                        totalPages = state.imageFiles.size,
                    ),
                )
            }
            autoHideJob?.cancel()
        } else if (pendingPage == null) {
            if (!state.imagesReady) saveProgress()
            markCurrentChapterIfAtLastRealPage()
        }
        syncDurationTracking()
    }

    fun acceptResumeProgress() {
        val page = pendingResumePage ?: return
        pendingResumePage = null
        _uiState.update { it.copy(currentPage = page, resumePrompt = null) }
        saveProgress()
        markCurrentChapterIfAtLastRealPage()
        scheduleAutoHide()
        maybePreloadNextChapter()
        syncDurationTracking()
    }

    fun restartFromBeginning() {
        if (pendingResumePage == null) return
        pendingResumePage = null
        _uiState.update { it.copy(currentPage = 0, resumePrompt = null) }
        saveProgress()
        markCurrentChapterIfAtLastRealPage()
        scheduleAutoHide()
        maybePreloadNextChapter()
        syncDurationTracking()
    }

    fun onPageChanged(page: Int) {
        val state = _uiState.value
        if (state.imageFiles.isEmpty() || state.loading || state.resumePrompt != null) return
        val target = ReaderPageMath.clampPage(page, state.imageFiles.size)
        if (target == state.currentPage) return
        _uiState.update { it.copy(currentPage = target) }
        saveProgress()
        markCurrentChapterIfAtLastRealPage()
        scheduleAutoHide()
        maybePreloadNextChapter()
    }

    private fun markCurrentChapterIfAtLastRealPage() {
        val state = _uiState.value
        val chapter = state.currentChapter ?: return
        if (!state.imagesReady || state.imageFiles.isEmpty() ||
            state.currentPage != state.imageFiles.lastIndex ||
            !markedReadChapters.add(chapter.id)
        ) {
            return
        }
        val token = progressWriteCoordinator.snapshot(mangaId)
        progressSaveScope.launch(start = CoroutineStart.UNDISPATCHED) {
            progressSaveMutex.withLock {
                try {
                    val written = progressWriteCoordinator.write(token) {
                        progressStore.markChapterAsRead(mangaId, chapter.id, true)
                    }
                    if (written == null) markedReadChapters.remove(chapter.id)
                } catch (error: CancellationException) {
                    markedReadChapters.remove(chapter.id)
                    throw error
                } catch (_: Exception) {
                    markedReadChapters.remove(chapter.id)
                }
            }
        }
    }

    fun onActualLayoutChanged(layout: ReaderPageLayout) {
        actualPageLayout = layout
    }

    fun nextPage() = turnPage(1)
    fun previousPage() = turnPage(-1)

    private fun turnPage(delta: Int) {
        val state = _uiState.value
        if (state.hasBlockingDialog) return
        if (state.vertical || actualPageLayout == ReaderPageLayout.SINGLE) {
            onPageChanged(state.currentPage + delta)
            return
        }
        val groups = ReaderPageGrouping.groups(
            imageCount = state.imageFiles.size,
            layout = actualPageLayout,
            shiftDoublePage = state.shiftDoublePage,
        )
        if (groups.isEmpty()) return
        if (state.currentPage >= state.imageFiles.size && delta < 0) {
            onPageChanged(groups.last().firstRealPage ?: state.currentPage)
            return
        }
        val currentGroup = ReaderPageGrouping.groupIndex(
            page = state.currentPage,
            imageCount = state.imageFiles.size,
            layout = actualPageLayout,
            shiftDoublePage = state.shiftDoublePage,
        )
        val targetGroup = currentGroup + delta
        val target = when {
            targetGroup < 0 -> 0
            targetGroup >= groups.size -> state.imageFiles.size
            else -> groups[targetGroup].firstRealPage ?: state.currentPage
        }
        onPageChanged(target)
    }

    fun nextChapter() = switchChapter(_uiState.value.chapterIndex + 1)
    fun previousChapter() = switchChapter(_uiState.value.chapterIndex - 1)

    fun openChapterList() {
        val state = _uiState.value
        if (state.settingsOpen || state.resumePrompt != null) return
        _uiState.update { it.copy(chapterListOpen = true, controlsVisible = true) }
        autoHideJob?.cancel()
        syncDurationTracking()
    }

    fun closeChapterList() {
        if (!_uiState.value.chapterListOpen) return
        _uiState.update { it.copy(chapterListOpen = false) }
        scheduleAutoHide()
        syncDurationTracking()
    }

    fun selectChapter(index: Int) {
        if (index == _uiState.value.chapterIndex) {
            closeChapterList()
        } else {
            switchChapter(index)
        }
    }

    fun toggleControls() {
        if (_uiState.value.hasBlockingDialog) return
        _uiState.update { it.copy(controlsVisible = !it.controlsVisible) }
        scheduleAutoHide()
    }

    fun openSettings() {
        val state = _uiState.value
        if (state.chapterListOpen || state.resumePrompt != null) return
        _uiState.update { it.copy(settingsOpen = true, controlsVisible = true) }
        autoHideJob?.cancel()
        syncDurationTracking()
    }

    fun closeSettings() {
        _uiState.update { it.copy(settingsOpen = false) }
        scheduleAutoHide()
        syncDurationTracking()
    }

    fun onSliderDragStart() {
        if (sliderDragging) return
        sliderDragging = true
        autoHideJob?.cancel()
    }

    fun onSliderDragEnd() {
        sliderDragging = false
        scheduleAutoHide()
    }

    fun setPreloadEnabled(enabled: Boolean) {
        settingsStore.preloadEnabled = enabled
        _uiState.update { it.copy(preloadEnabled = enabled) }
        if (enabled) maybePreloadNextChapter() else nextChapterJob?.cancel()
    }

    fun setKeepScreenOn(enabled: Boolean) {
        settingsStore.keepScreenOn = enabled
        _uiState.update { it.copy(keepScreenOn = enabled) }
    }

    fun setReadingDirection(direction: ReadingDirection) {
        settingsStore.readingDirection = direction
        _uiState.update { it.copy(readingDirection = direction) }
    }

    fun setPageLayout(layout: ReaderPageLayout) {
        settingsStore.pageLayout = layout
        _uiState.update { it.copy(pageLayout = layout) }
    }

    fun setPageAnimation(animation: ReaderPageAnimation) {
        settingsStore.pageAnimation = animation
        _uiState.update { it.copy(pageAnimation = animation) }
    }

    fun setShiftDoublePage(shift: Boolean) {
        settingsStore.shiftDoublePage = shift
        _uiState.update { it.copy(shiftDoublePage = shift) }
    }

    fun setBrightness(brightness: Float) {
        _uiState.update { it.copy(brightness = brightness.coerceIn(0.1f, 1f)) }
    }

    fun saveBrightness() {
        settingsStore.brightness = _uiState.value.brightness
    }

    fun setAutoHideSeconds(seconds: Int) {
        val target = seconds.coerceAtLeast(0)
        settingsStore.autoHideSeconds = target
        _uiState.update { it.copy(autoHideSeconds = target) }
        scheduleAutoHide()
    }

    fun setVolumeButtonNavigation(enabled: Boolean) {
        settingsStore.volumeButtonNavigation = enabled
        _uiState.update { it.copy(volumeButtonNavigation = enabled) }
    }

    /**
     * 切换眨眼翻页。相机权限等 UI 前置检查由调用方完成；
     * 这里只负责持久化开关本身。
     */
    fun setBlinkPageTurnEnabled(enabled: Boolean) {
        settingsStore.blinkPageTurnEnabled = enabled
        _uiState.update { it.copy(blinkPageTurnEnabled = enabled) }
    }

    /** 首次开启后展示一次眨眼引导；已在引导中或已经看过的设备不会重复展示。 */
    fun showBlinkGuideIfNeeded() {
        if (settingsStore.blinkPageTurnGuideSeen) return
        if (_uiState.value.blinkGuideVisible) return
        _uiState.update { it.copy(blinkGuideVisible = true) }
    }

    fun dismissBlinkGuide() {
        if (!_uiState.value.blinkGuideVisible) return
        settingsStore.blinkPageTurnGuideSeen = true
        _uiState.update { it.copy(blinkGuideVisible = false) }
        scheduleAutoHide()
    }

    fun onVolumeKey(keyCode: Int, action: Int = KeyEvent.ACTION_DOWN): Boolean {
        if (keyCode != KeyEvent.KEYCODE_VOLUME_UP && keyCode != KeyEvent.KEYCODE_VOLUME_DOWN) {
            return false
        }
        val state = _uiState.value
        if (!state.volumeButtonNavigation) return false
        if (action == KeyEvent.ACTION_DOWN && !state.hasBlockingDialog && !state.loading) {
            if (keyCode == KeyEvent.KEYCODE_VOLUME_UP) previousPage() else nextPage()
        }
        return true
    }

    private fun scheduleAutoHide() {
        autoHideJob?.cancel()
        val state = _uiState.value
        if (!state.canAutoHide(sliderDragging)) return
        autoHideJob = viewModelScope.launch {
            delay(state.autoHideSeconds * 1_000L)
            if (_uiState.value.canAutoHide(sliderDragging)) {
                _uiState.update { it.copy(controlsVisible = false) }
            }
        }
    }

    private fun ReaderUiState.canAutoHide(sliderDragging: Boolean): Boolean =
        autoHideSeconds > 0 && controlsVisible && !hasBlockingDialog && !sliderDragging &&
            !loading && error == null && imageFiles.isNotEmpty()

    fun onResume() {
        lifecycleResumed = true
        syncDurationTracking()
    }

    fun onPause() {
        lifecycleResumed = false
        saveProgress()
        pauseDurationTracking()
    }

    private fun syncDurationTracking() {
        val state = _uiState.value
        val tracker = state.currentChapter?.id?.let(durationTrackers::get)
        val readable = lifecycleResumed && state.imagesReady && !state.loading && state.error == null &&
            state.imageFiles.isNotEmpty() && !state.hasBlockingDialog
        if (readable && tracker != null) {
            tracker.resume(monotonicClockMs())
            if (durationCheckpointJob?.isActive != true) {
                durationCheckpointJob = viewModelScope.launch {
                    while (isActive) {
                        delay(DURATION_CHECKPOINT_MS)
                        durationTrackers[_uiState.value.currentChapter?.id]?.let(::flushDuration)
                    }
                }
            }
        } else {
            pauseDurationTracking()
        }
    }

    private fun pauseDurationTracking() {
        durationCheckpointJob?.cancel()
        durationCheckpointJob = null
        val tracker = _uiState.value.currentChapter?.id?.let(durationTrackers::get) ?: return
        tracker.pause(monotonicClockMs)
        flushDuration(tracker)
    }

    private fun flushDuration(tracker: ReadingDurationTracker) {
        val write = tracker.claimWrite(monotonicClockMs) ?: return
        val token = progressWriteCoordinator.snapshot(mangaId)
        progressSaveScope.launch(start = CoroutineStart.UNDISPATCHED) {
            progressSaveMutex.withLock {
                try {
                    val written = progressWriteCoordinator.write(token) {
                        progressStore.updateReadingDuration(write.chapterId, write.totalSeconds)
                    }
                    tracker.completeWrite(write, written != null)
                } catch (error: CancellationException) {
                    tracker.completeWrite(write, false)
                    throw error
                } catch (_: Exception) {
                    tracker.completeWrite(write, false)
                }
            }
        }
    }

    fun saveProgress() {
        val state = _uiState.value
        val manga = state.manga ?: return
        val chapter = state.currentChapter ?: return
        if (state.imageFiles.isEmpty()) return
        val page = ReaderPageMath.savedPage(state.currentPage, state.imageFiles.size)
        val totalPages = state.imageFiles.size
        val token = progressWriteCoordinator.snapshot(manga.id)
        progressSaveScope.launch(start = CoroutineStart.UNDISPATCHED) {
            progressSaveMutex.withLock {
                try {
                    progressWriteCoordinator.write(token) {
                        progressStore.save(manga, chapter, page, totalPages)
                    }
                } catch (error: CancellationException) {
                    throw error
                } catch (_: Exception) {
                }
            }
        }
    }

    override fun onCleared() {
        onPause()
        autoHideJob?.cancel()
        super.onCleared()
    }
}
