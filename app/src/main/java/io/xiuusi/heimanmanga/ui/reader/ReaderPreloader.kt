package io.xiuusi.heimanmanga.ui.reader

import android.content.ComponentCallbacks2
import android.content.Context
import android.content.res.Configuration
import android.util.Log
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import coil3.ImageLoader
import coil3.imageLoader
import coil3.request.ImageRequest
import coil3.request.SuccessResult
import coil3.size.Precision
import io.xiuusi.heimanmanga.BuildConfig
import io.xiuusi.heimanmanga.data.remote.ApiUrls
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import java.util.concurrent.atomic.AtomicInteger

class ReaderImageRequestFactory(context: Context) {
    private val applicationContext = context.applicationContext

    fun create(url: String, size: ReaderImageSize): ImageRequest =
        ImageRequest.Builder(applicationContext)
            .data(url)
            .size(
                size.widthPx.coerceAtLeast(1),
                size.heightPx.coerceAtLeast(1),
            )
            .precision(Precision.INEXACT)
            .build()

    fun create(task: ReaderPreloadTask): ImageRequest = create(task.url, task.key.size)
}

enum class ReaderImageSource { MEMORY, DISK, NETWORK, UNKNOWN }

data class ReaderPreloadResult(
    val success: Boolean,
    val source: ReaderImageSource = ReaderImageSource.UNKNOWN,
)

interface ReaderImageExecutor {
    suspend fun execute(task: ReaderPreloadTask): ReaderPreloadResult
}

class CoilReaderImageExecutor(
    private val imageLoader: ImageLoader,
    private val requestFactory: ReaderImageRequestFactory,
) : ReaderImageExecutor {
    override suspend fun execute(task: ReaderPreloadTask): ReaderPreloadResult {
        val result = imageLoader.execute(requestFactory.create(task))
        if (result !is SuccessResult) return ReaderPreloadResult(success = false)
        val source = when (result.dataSource.name) {
            "MEMORY", "MEMORY_CACHE" -> ReaderImageSource.MEMORY
            "DISK" -> ReaderImageSource.DISK
            "NETWORK" -> ReaderImageSource.NETWORK
            else -> ReaderImageSource.UNKNOWN
        }
        return ReaderPreloadResult(success = true, source = source)
    }
}

class ReaderPreloader(
    private val executor: ReaderImageExecutor,
    private val scope: CoroutineScope,
    private val debugLog: (String) -> Unit = {},
) {
    private val semaphore = Semaphore(MAX_CONCURRENT_REQUESTS)
    private val active = mutableMapOf<ReaderPreloadTaskKey, Job>()
    private val running = AtomicInteger(0)
    private var updateJob: Job? = null
    private var generation = 0

    fun update(plan: List<ReaderPreloadTask>, immediate: Boolean = false) {
        val tasks = plan.distinctBy(ReaderPreloadTask::key)
        updateJob?.cancel()
        val targetKeys = tasks.mapTo(mutableSetOf()) { it.key }
        val updateGeneration: Int
        val staleJobs: List<Job>
        val activeCount: Int
        synchronized(active) {
            updateGeneration = ++generation
            active.entries.removeAll { !it.value.isActive }
            staleJobs = active.keys.filterNot(targetKeys::contains).mapNotNull(active::remove)
            activeCount = active.size
        }
        staleJobs.forEach { job ->
            job.cancel()
            debugLog("cancel stale preload")
        }
        debugLog("window=${tasks.size} active=$activeCount immediate=$immediate")

        updateJob = scope.launch {
            if (!immediate) delay(ReaderPreloadPlanner.WINDOW_DEBOUNCE_MS)
            tasks.forEach { task ->
                ensureActive()
                schedule(task, updateGeneration)
            }
        }
    }

    private fun schedule(task: ReaderPreloadTask, expectedGeneration: Int) {
        val job: Job
        synchronized(active) {
            if (expectedGeneration != generation || active[task.key]?.isActive == true) return
            job = scope.launch {
                semaphore.withPermit {
                    ensureActive()
                    running.incrementAndGet()
                    try {
                        val result = executor.execute(task)
                        debugLog(
                            "complete chapter=${task.key.chapterId} page=${task.key.pageIndex} " +
                                "success=${result.success} source=${result.source} running=${running.get()}",
                        )
                    } catch (error: CancellationException) {
                        throw error
                    } catch (_: Exception) {
                        debugLog("failed chapter=${task.key.chapterId} page=${task.key.pageIndex}")
                    } finally {
                        running.decrementAndGet()
                    }
                }
            }
            active[task.key] = job
        }
        job.invokeOnCompletion {
            synchronized(active) {
                if (active[task.key] === job) active.remove(task.key)
            }
        }
    }

    fun pause() {
        updateJob?.cancel()
        val jobs = synchronized(active) {
            generation++
            val currentJobs = active.values.toList()
            active.clear()
            currentJobs
        }
        jobs.forEach(Job::cancel)
    }

    fun close() = pause()

    companion object {
        const val MAX_CONCURRENT_REQUESTS = 2
    }
}

@Composable
fun rememberReaderImageRequestFactory(): ReaderImageRequestFactory {
    val context = LocalContext.current
    return remember(context) { ReaderImageRequestFactory(context) }
}

@Composable
fun ReaderPreloadEffect(
    state: ReaderUiState,
    viewportSize: ReaderImageSize,
    requestFactory: ReaderImageRequestFactory,
) {
    if (!state.preloadEnabled) return
    val manga = state.manga ?: return
    val chapter = state.currentChapter ?: return
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    val executor = remember(context, requestFactory) {
        CoilReaderImageExecutor(context.imageLoader, requestFactory)
    }
    val preloader = remember(executor, scope) {
        ReaderPreloader(executor, scope) { message ->
            if (BuildConfig.DEBUG) Log.d("ReaderPreload", message)
        }
    }
    val currentUrls = remember(manga.id, chapter.id, state.imageFiles) {
        state.imageFiles.map { ApiUrls.chapterImage(manga.id, chapter.id, it) }
    }
    val nextChapter = state.nextChapterPreload?.takeIf {
        ReaderPreloadPlanner.shouldPreloadNextChapter(state.currentPage, state.imageFiles.size)
    }
    val nextUrls = remember(manga.id, nextChapter) {
        nextChapter?.imageFiles?.map {
            ApiUrls.chapterImage(manga.id, nextChapter.chapterId, it)
        }.orEmpty()
    }
    val plan = remember(
        manga.id,
        chapter.id,
        currentUrls,
        state.currentPage,
        viewportSize,
        nextChapter?.chapterId,
        nextUrls,
    ) {
        ReaderPreloadPlanner.plan(
            mangaId = manga.id,
            currentChapterId = chapter.id,
            currentUrls = currentUrls,
            currentPage = state.currentPage,
            size = viewportSize,
            nextChapterId = nextChapter?.chapterId,
            nextChapterUrls = nextUrls,
        )
    }
    val currentPlan by rememberUpdatedState(plan)

    LaunchedEffect(preloader, plan) { preloader.update(plan) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        preloader.update(currentPlan, immediate = true)
    }
    LifecycleEventEffect(Lifecycle.Event.ON_PAUSE) { preloader.pause() }
    DisposableEffect(context, preloader, lifecycleOwner) {
        val callbacks = object : ComponentCallbacks2 {
            override fun onConfigurationChanged(newConfig: Configuration) = Unit

            override fun onLowMemory() {
                if (lifecycleOwner.lifecycle.currentState == Lifecycle.State.RESUMED) {
                    preloader.update(currentPlan, immediate = true)
                }
            }

            override fun onTrimMemory(level: Int) {
                if (lifecycleOwner.lifecycle.currentState == Lifecycle.State.RESUMED) {
                    preloader.update(currentPlan, immediate = true)
                }
            }
        }
        context.applicationContext.registerComponentCallbacks(callbacks)
        onDispose {
            context.applicationContext.unregisterComponentCallbacks(callbacks)
            preloader.close()
        }
    }
}
