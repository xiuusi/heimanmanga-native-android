package io.xiuusi.heimanmanga.ui.reader

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import android.util.Log
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerDefaults
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.BrokenImage
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.ChevronLeft
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import coil3.compose.AsyncImage
import io.xiuusi.heimanmanga.BuildConfig
import io.xiuusi.heimanmanga.data.local.InMemoryReaderSettingsStore
import io.xiuusi.heimanmanga.data.local.ReaderPageAnimation
import io.xiuusi.heimanmanga.data.local.ReaderPageLayout
import io.xiuusi.heimanmanga.data.local.ReaderSettingsStore
import io.xiuusi.heimanmanga.data.local.ReadingDirection
import io.xiuusi.heimanmanga.data.local.ReadingProgressStore
import io.xiuusi.heimanmanga.data.remote.ApiUrls
import io.xiuusi.heimanmanga.data.repository.MangaRepository
import io.xiuusi.heimanmanga.data.repository.ReadingProgressWriteCoordinator
import io.xiuusi.heimanmanga.ui.components.EmptyState
import io.xiuusi.heimanmanga.ui.components.ErrorState
import io.xiuusi.heimanmanga.ui.components.LoadingState
import io.xiuusi.heimanmanga.ui.theme.ControlsTransitionDurationMillis
import io.xiuusi.heimanmanga.ui.theme.EmphasizedAccelerateEasing
import io.xiuusi.heimanmanga.ui.theme.EmphasizedDecelerateEasing
import io.xiuusi.heimanmanga.ui.reader.blink.BlinkCameraState
import io.xiuusi.heimanmanga.ui.reader.blink.BlinkCameraStatus
import io.xiuusi.heimanmanga.ui.reader.blink.BlinkIndicatorState
import io.xiuusi.heimanmanga.ui.reader.blink.BlinkIslandIndicator
import io.xiuusi.heimanmanga.ui.reader.blink.BlinkTopBarIndicator
import io.xiuusi.heimanmanga.ui.reader.blink.ReaderBlinkAction
import io.xiuusi.heimanmanga.ui.reader.blink.blinkIndicatorState
import io.xiuusi.heimanmanga.ui.reader.blink.decideReaderBlinkAction
import io.xiuusi.heimanmanga.ui.reader.blink.rememberBlinkCameraState
import io.xiuusi.heimanmanga.ui.reader.blink.rememberDisplayCutoutRect
import kotlin.math.roundToInt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow

private val ReaderColors = darkColorScheme(
    primary = Color(0xFFD0BCFF),
    surface = Color(0xFF101014),
    surfaceContainer = Color(0xFF1D1B20),
)

/** 仅供测试注入眨眼触发源；生产环境为 null，走真实前置相机。 */
internal val LocalReaderBlinkTriggers = staticCompositionLocalOf<Flow<Unit>?> { null }

@Composable
fun ReaderScreen(
    mangaId: String,
    chapterId: String,
    repository: MangaRepository,
    progressStore: ReadingProgressStore,
    onExit: () -> Unit,
    settingsStore: ReaderSettingsStore = InMemoryReaderSettingsStore(),
    volumeKeyController: ReaderVolumeKeyController? = null,
    progressSaveScope: CoroutineScope? = null,
    progressWriteCoordinator: ReadingProgressWriteCoordinator = ReadingProgressWriteCoordinator(),
    reduceMotion: Boolean = false,
) {
    val viewModel: ReaderViewModel = viewModel {
        ReaderViewModel(
            mangaId = mangaId,
            initialChapterId = chapterId,
            repository = repository,
            progressStore = progressStore,
            settingsStore = settingsStore,
            progressSaveScope = progressSaveScope,
            progressWriteCoordinator = progressWriteCoordinator,
        )
    }
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val window = (context as? Activity)?.window
    val blinkTriggerOverride = LocalReaderBlinkTriggers.current

    var cameraPermissionGranted by remember { mutableStateOf(hasCameraPermission(context)) }
    var showBlinkPermissionDialog by remember { mutableStateOf(false) }
    var blinkPermissionDenied by remember { mutableStateOf(false) }
    var blinkRetryKey by remember { mutableIntStateOf(0) }
    var blinkPulse by remember { mutableIntStateOf(0) }
    val blinkTriggerEvents = remember { MutableSharedFlow<Unit>(extraBufferCapacity = 1) }

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        val granted = hasCameraPermission(context)
        cameraPermissionGranted = granted
        if (granted) blinkPermissionDenied = false
    }

    val blinkPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        cameraPermissionGranted = granted
        if (granted) {
            blinkPermissionDenied = false
            viewModel.setBlinkPageTurnEnabled(true)
        } else {
            blinkPermissionDenied = true
            viewModel.setBlinkPageTurnEnabled(false)
        }
    }

    val onBlinkPageTurnChanged: (Boolean) -> Unit = { enabled ->
        when {
            !enabled -> {
                blinkPermissionDenied = false
                viewModel.setBlinkPageTurnEnabled(false)
            }

            cameraPermissionGranted -> {
                blinkPermissionDenied = false
                viewModel.setBlinkPageTurnEnabled(true)
            }

            else -> showBlinkPermissionDialog = true
        }
    }

    val blinkCameraState = rememberBlinkCameraState(
        enabled = blinkTriggerOverride == null &&
            state.blinkPageTurnEnabled &&
            cameraPermissionGranted &&
            !state.vertical,
        retryKey = blinkRetryKey,
        onTrigger = {
            if (viewModel.uiState.value.blinkGuideVisible) {
                if (BuildConfig.DEBUG) Log.d("BlinkReader", "blink detected during guide")
                viewModel.dismissBlinkGuide()
            } else {
                if (BuildConfig.DEBUG) Log.d("BlinkReader", "blink trigger dispatched")
                blinkTriggerEvents.tryEmit(Unit)
            }
        },
    )
    val blinkIndicator = blinkIndicatorState(
        enabled = state.blinkPageTurnEnabled,
        permissionGranted = cameraPermissionGranted,
        cameraState = blinkCameraState,
        readingDirectionSupported = !state.vertical,
    )

    LaunchedEffect(state.vertical, state.blinkPageTurnEnabled, cameraPermissionGranted) {
        if (!state.vertical && state.blinkPageTurnEnabled && cameraPermissionGranted) {
            viewModel.showBlinkGuideIfNeeded()
        }
    }

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.onResume() }
    LifecycleEventEffect(Lifecycle.Event.ON_PAUSE) { viewModel.onPause() }
    BackHandler(enabled = state.resumePrompt == null) {
        when {
            state.chapterListOpen -> viewModel.closeChapterList()
            state.settingsOpen -> viewModel.closeSettings()
            else -> {
                viewModel.saveProgress()
                onExit()
            }
        }
    }
    DisposableEffect(window) {
        onDispose {
            if (window != null) {
                WindowCompat.getInsetsController(window, window.decorView)
                    .show(WindowInsetsCompat.Type.systemBars())
            }
        }
    }
    DisposableEffect(window, state.keepScreenOn) {
        if (window != null) {
            if (state.keepScreenOn) window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            else window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
        onDispose { window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) }
    }
    DisposableEffect(viewModel, volumeKeyController) {
        volumeKeyController?.register(viewModel::onVolumeKey)
        onDispose { volumeKeyController?.unregister() }
    }
    LaunchedEffect(window, state.controlsVisible) {
        if (window != null) {
            val controller = WindowCompat.getInsetsController(window, window.decorView)
            if (state.controlsVisible) controller.show(WindowInsetsCompat.Type.systemBars())
            else controller.hide(WindowInsetsCompat.Type.systemBars())
            controller.systemBarsBehavior =
                WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }
    }

    MaterialTheme(colorScheme = ReaderColors) {
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val hasReaderContent =
                !state.loading && state.error == null && state.imageFiles.isNotEmpty()
        Surface(
            modifier = Modifier.fillMaxSize().testTag("reader_screen"),
            color = Color.Black,
            contentColor = MaterialTheme.colorScheme.onSurface,
        ) {
            when {
                state.loading -> LoadingState("章节加载中…")
                state.error != null -> ErrorState(state.error!!, viewModel::retry)
                state.imageFiles.isEmpty() -> EmptyState(
                    title = "本章暂无内容",
                    message = "可以返回详情选择其他章节",
                    actionLabel = "返回",
                    onAction = onExit,
                )
                else -> ReaderContent(
                    state = state,
                    viewModel = viewModel,
                    onExit = onExit,
                    reduceMotion = reduceMotion,
                    blinkIndicator = blinkIndicator,
                    blinkTriggers = blinkTriggerOverride ?: blinkTriggerEvents,
                    onBlinkPulse = { blinkPulse++ },
                )
            }
        }
            if (blinkIndicator is BlinkIndicatorState.Active) {
                val showTopBarEye = state.controlsVisible && hasReaderContent
                if (!showTopBarEye) {
                    BlinkIslandIndicator(
                        cutoutBounds = rememberDisplayCutoutRect(),
                        windowWidthPx = constraints.maxWidth,
                        pulse = blinkPulse,
                        modifier = Modifier.align(Alignment.TopStart),
                    )
                }
            }
        }
        if (showBlinkPermissionDialog) {
            AlertDialog(
                onDismissRequest = { showBlinkPermissionDialog = false },
                title = { Text("开启眨眼翻页") },
                text = {
                    Text("眨眼翻页需要使用前置摄像头。画面仅在本机用于判断睁眼/闭眼，不保存、不上传。")
                },
                confirmButton = {
                    TextButton(
                        onClick = {
                            showBlinkPermissionDialog = false
                            blinkPermissionLauncher.launch(Manifest.permission.CAMERA)
                        },
                        modifier = Modifier.testTag("blink_permission_continue"),
                    ) { Text("继续") }
                },
                dismissButton = {
                    TextButton(
                        onClick = { showBlinkPermissionDialog = false },
                        modifier = Modifier.testTag("blink_permission_cancel"),
                    ) { Text("取消") }
                },
            )
        }
        state.resumePrompt?.let { prompt ->
            ReaderResumeDialog(
                prompt = prompt,
                onRestart = viewModel::restartFromBeginning,
                onResume = viewModel::acceptResumeProgress,
            )
        }
        if (state.chapterListOpen) {
            ReaderChapterListSheet(
                chapters = state.chapters,
                currentIndex = state.chapterIndex,
                onDismiss = viewModel::closeChapterList,
                onSelect = viewModel::selectChapter,
            )
        }
        if (state.settingsOpen) {
            ReaderSettingsSheet(
                state = state,
                onDismiss = viewModel::closeSettings,
                onReadingDirectionChanged = viewModel::setReadingDirection,
                onPageLayoutChanged = viewModel::setPageLayout,
                onPageAnimationChanged = viewModel::setPageAnimation,
                onShiftDoublePageChanged = viewModel::setShiftDoublePage,
                onBrightnessChanged = viewModel::setBrightness,
                onBrightnessChangeFinished = viewModel::saveBrightness,
                onAutoHideSecondsChanged = viewModel::setAutoHideSeconds,
                onVolumeButtonNavigationChanged = viewModel::setVolumeButtonNavigation,
                onPreloadChanged = viewModel::setPreloadEnabled,
                onKeepScreenOnChanged = viewModel::setKeepScreenOn,
                blinkPermissionDenied = blinkPermissionDenied,
                cameraPermissionGranted = cameraPermissionGranted,
                blinkUnavailableMessage =
                    (blinkIndicator as? BlinkIndicatorState.Unavailable)?.message,
                onBlinkPageTurnChanged = onBlinkPageTurnChanged,
                onRetryBlinkCamera = { blinkRetryKey++ },
                onOpenAppSettings = {
                    runCatching {
                        context.startActivity(
                            Intent(
                                Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                                Uri.fromParts("package", context.packageName, null),
                            ),
                        )
                    }
                },
            )
        }
        if (state.blinkGuideVisible) {
            BlinkGuideDialog(
                cameraState = blinkCameraState,
                onDismiss = viewModel::dismissBlinkGuide,
            )
        }
    }
}

@Composable
private fun ReaderContent(
    state: ReaderUiState,
    viewModel: ReaderViewModel,
    onExit: () -> Unit,
    reduceMotion: Boolean,
    blinkIndicator: BlinkIndicatorState,
    blinkTriggers: Flow<Unit>,
    onBlinkPulse: () -> Unit,
) {
    val manga = state.manga ?: return
    val chapter = state.currentChapter ?: return
    val requestFactory = rememberReaderImageRequestFactory()
    val haptic = LocalHapticFeedback.current
    val zoomState = rememberReaderZoomState()
    val gestureScope = rememberCoroutineScope()
    fun action(block: () -> Unit) {
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        block()
    }
    BoxWithConstraints(
        Modifier.fillMaxSize().background(Color.Black)
            .readerReadingAreaSemantics(
                page = state.currentPage,
                pageCount = state.imageFiles.size,
                onPreviousPage = { action(viewModel::previousPage) },
                onNextPage = { action(viewModel::nextPage) },
                onToggleControls = { action(viewModel::toggleControls) },
            )
            .readerGestures(
                zoomState = zoomState,
                readingDirection = state.readingDirection,
                verticalReader = state.vertical,
                enabled = state.currentPage < state.imageFiles.size && !state.hasBlockingDialog,
                reduceMotion = reduceMotion,
                scope = gestureScope,
                onTapAction = { tapAction ->
                    action {
                        when (tapAction) {
                            ReaderTapAction.PREVIOUS_PAGE -> viewModel.previousPage()
                            ReaderTapAction.NEXT_PAGE -> viewModel.nextPage()
                            ReaderTapAction.TOGGLE_CONTROLS -> viewModel.toggleControls()
                        }
                    }
                },
                onDoubleTapZoom = {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                },
            ),
    ) {
        val density = LocalDensity.current
        val isLandscape = maxWidth > maxHeight
        val actualLayout = remember(state.pageLayout, isLandscape) {
            ReaderPageGrouping.resolveLayout(state.pageLayout, isLandscape)
        }
        LaunchedEffect(actualLayout) { viewModel.onActualLayoutChanged(actualLayout) }
        LaunchedEffect(chapter.id, state.currentPage, state.readingDirection, actualLayout, state.shiftDoublePage) {
            zoomState.reset()
        }
        val viewportSize = remember(maxWidth, maxHeight, density, actualLayout, state.vertical) {
            val pixelRatio = density.density.coerceAtMost(2f)
            val pageWidth = if (!state.vertical && actualLayout == ReaderPageLayout.DOUBLE) {
                maxWidth.value / 2
            } else {
                maxWidth.value
            }
            ReaderImageSize(
                widthPx = (pageWidth * pixelRatio).roundToInt().coerceAtLeast(1),
                heightPx = (maxHeight.value * pixelRatio).roundToInt().coerceAtLeast(1),
            )
        }
        ReaderPreloadEffect(state, viewportSize, requestFactory)
        Box(Modifier.fillMaxSize().readerZoomGraphics(zoomState)) {
            key(chapter.id, state.readingDirection, actualLayout, state.shiftDoublePage) {
                if (state.vertical) {
                    VerticalReader(
                        state = state,
                        viewModel = viewModel,
                        requestFactory = requestFactory,
                        viewportSize = viewportSize,
                        onExit = onExit,
                    )
                } else {
                    HorizontalReader(
                        state = state,
                        viewModel = viewModel,
                        actualLayout = actualLayout,
                        requestFactory = requestFactory,
                        viewportSize = viewportSize,
                        onExit = onExit,
                        reduceMotion = reduceMotion,
                        blinkTriggers = blinkTriggers,
                        onBlinkPulse = onBlinkPulse,
                        isZoomed = { zoomState.isZoomed },
                    )
                }
            }
        }
        if (state.currentPage < state.imageFiles.size && state.brightness < 1f) {
            Box(
                Modifier.fillMaxSize()
                    .background(Color.Black.copy(alpha = 1f - state.brightness))
                    .testTag("reader_brightness_dim"),
            )
        }
        AnimatedVisibility(
            visible = state.controlsVisible,
            enter = if (reduceMotion) {
                EnterTransition.None
            } else {
                slideInVertically(
                    animationSpec = tween(ControlsTransitionDurationMillis, easing = EmphasizedDecelerateEasing),
                    initialOffsetY = { -it / 2 },
                ) + fadeIn(tween(ControlsTransitionDurationMillis, easing = EmphasizedDecelerateEasing))
            },
            exit = if (reduceMotion) {
                ExitTransition.None
            } else {
                slideOutVertically(
                    animationSpec = tween(ControlsTransitionDurationMillis, easing = EmphasizedAccelerateEasing),
                    targetOffsetY = { -it / 2 },
                ) + fadeOut(tween(ControlsTransitionDurationMillis, easing = EmphasizedAccelerateEasing))
            },
            modifier = Modifier.align(Alignment.TopCenter)
                .then(if (state.controlsVisible) Modifier else Modifier.clearAndSetSemantics {}),
        ) {
            ReaderTopBar(
                title = manga.title,
                subtitle = chapter.displayTitle,
                blinkIndicator = blinkIndicator,
                onBack = {
                    action {
                        viewModel.saveProgress()
                        onExit()
                    }
                },
                onSettingsClick = { action(viewModel::openSettings) },
            )
        }
        AnimatedVisibility(
            visible = state.controlsVisible,
            enter = if (reduceMotion) {
                EnterTransition.None
            } else {
                slideInVertically(
                    animationSpec = tween(ControlsTransitionDurationMillis, easing = EmphasizedDecelerateEasing),
                    initialOffsetY = { it / 2 },
                ) + fadeIn(tween(ControlsTransitionDurationMillis, easing = EmphasizedDecelerateEasing))
            },
            exit = if (reduceMotion) {
                ExitTransition.None
            } else {
                slideOutVertically(
                    animationSpec = tween(ControlsTransitionDurationMillis, easing = EmphasizedAccelerateEasing),
                    targetOffsetY = { it / 2 },
                ) + fadeOut(tween(ControlsTransitionDurationMillis, easing = EmphasizedAccelerateEasing))
            },
            modifier = Modifier.align(Alignment.BottomCenter)
                .then(if (state.controlsVisible) Modifier else Modifier.clearAndSetSemantics {}),
        ) {
            ReaderBottomControls(state, viewModel)
        }
        if (!state.controlsVisible) {
            ReaderProgressHairline(
                progress = state.readingProgress,
                modifier = Modifier.align(Alignment.BottomCenter),
            )
        }
    }
}

@Composable
private fun HorizontalReader(
    state: ReaderUiState,
    viewModel: ReaderViewModel,
    actualLayout: ReaderPageLayout,
    requestFactory: ReaderImageRequestFactory,
    viewportSize: ReaderImageSize,
    onExit: () -> Unit,
    reduceMotion: Boolean,
    blinkTriggers: Flow<Unit>,
    onBlinkPulse: () -> Unit,
    isZoomed: () -> Boolean,
) {
    val manga = state.manga ?: return
    val chapter = state.currentChapter ?: return
    val groups = remember(state.imageFiles.size, actualLayout, state.shiftDoublePage) {
        ReaderPageGrouping.groups(state.imageFiles.size, actualLayout, state.shiftDoublePage)
    }
    val initialPage = if (state.currentPage >= state.imageFiles.size) {
        groups.size
    } else {
        ReaderPageGrouping.groupIndex(
            state.currentPage,
            state.imageFiles.size,
            actualLayout,
            state.shiftDoublePage,
        )
    }
    val pagerState = rememberPagerState(initialPage = initialPage, pageCount = { groups.size + 1 })
    val animationSpec = remember(state.pageAnimation, reduceMotion) {
        if (reduceMotion) snap<Float>(0) else state.pageAnimation.scrollAnimationSpec
    }
    val reportedPagerPage = remember(pagerState) { mutableIntStateOf(pagerState.currentPage) }
    LaunchedEffect(blinkTriggers) {
        blinkTriggers.collect {
            val action = decideReaderBlinkAction(
                state = viewModel.uiState.value,
                zoomed = isZoomed(),
                scrollInProgress = pagerState.isScrollInProgress,
            )
            if (action != ReaderBlinkAction.TURN_PAGE) return@collect
            viewModel.nextPage()
            onBlinkPulse()
        }
    }
    LaunchedEffect(pagerState.currentPage) {
        if (reportedPagerPage.intValue == pagerState.currentPage) return@LaunchedEffect
        reportedPagerPage.intValue = pagerState.currentPage
        val page = if (pagerState.currentPage == groups.size) {
            state.imageFiles.size
        } else {
            groups.getOrNull(pagerState.currentPage)?.firstRealPage ?: state.currentPage
        }
        viewModel.onPageChanged(page)
    }
    LaunchedEffect(state.currentPage) {
        val target = if (state.currentPage >= state.imageFiles.size) {
            groups.size
        } else {
            ReaderPageGrouping.groupIndex(
                state.currentPage,
                state.imageFiles.size,
                actualLayout,
                state.shiftDoublePage,
            )
        }
        when {
            target == pagerState.currentPage -> Unit
            reduceMotion -> pagerState.scrollToPage(target)
            target - pagerState.currentPage in -1..1 ->
                pagerState.animateScrollToPage(target, animationSpec = animationSpec)
            else -> pagerState.scrollToPage(target)
        }
    }
    HorizontalPager(
        state = pagerState,
        reverseLayout = state.readingDirection == ReadingDirection.RIGHT_TO_LEFT,
        userScrollEnabled = !state.hasBlockingDialog,
        flingBehavior = PagerDefaults.flingBehavior(
            state = pagerState,
            snapAnimationSpec = animationSpec,
        ),
        modifier = Modifier.fillMaxSize().testTag("reader_pager"),
    ) { groupIndex ->
        ReaderAnimatedPage(
            animation = if (reduceMotion) ReaderPageAnimation.SLIDE else state.pageAnimation,
            pagerState = pagerState,
            pageIndex = groupIndex,
            reverseLayout = state.readingDirection == ReadingDirection.RIGHT_TO_LEFT,
        ) {
            if (groupIndex == groups.size) {
                ChapterEndPage(
                    state = state,
                    onPreviousPage = viewModel::previousPage,
                    onNextChapter = viewModel::nextChapter,
                    onExit = onExit,
                )
            } else if (actualLayout == ReaderPageLayout.DOUBLE) {
                ReaderDoublePage(
                    state = state,
                    group = groups[groupIndex],
                    groupIndex = groupIndex,
                    requestFactory = requestFactory,
                    viewportSize = viewportSize,
                    onImageReady = { viewModel.onImagesReady(chapter.id) },
                )
            } else {
                val page = requireNotNull(groups[groupIndex].firstRealPage)
                ReaderImagePage(
                    url = ApiUrls.chapterImage(manga.id, chapter.id, state.imageFiles[page]),
                    page = page + 1,
                    requestFactory = requestFactory,
                    viewportSize = viewportSize,
                    onReady = { viewModel.onImagesReady(chapter.id) },
                )
            }
        }
    }
}

@Composable
private fun ReaderDoublePage(
    state: ReaderUiState,
    group: ReaderPageGroup,
    groupIndex: Int,
    requestFactory: ReaderImageRequestFactory,
    viewportSize: ReaderImageSize,
    onImageReady: () -> Unit,
) {
    val manga = state.manga ?: return
    val chapter = state.currentChapter ?: return
    val pages = if (state.readingDirection == ReadingDirection.RIGHT_TO_LEFT) {
        group.pages.asReversed()
    } else {
        group.pages
    }
    Row(
        Modifier.fillMaxSize().background(Color.Black).testTag("reader_double_page_$groupIndex"),
    ) {
        pages.forEachIndexed { slot, page ->
            if (page == null) {
                Spacer(Modifier.weight(1f).fillMaxHeight().testTag("reader_blank_page"))
            } else {
                ReaderImagePage(
                    url = ApiUrls.chapterImage(manga.id, chapter.id, state.imageFiles[page]),
                    page = page + 1,
                    requestFactory = requestFactory,
                    viewportSize = viewportSize,
                    modifier = Modifier.weight(1f).fillMaxHeight(),
                    alignment = if (slot == 0) Alignment.CenterEnd else Alignment.CenterStart,
                    onReady = onImageReady,
                )
            }
            if (slot == 0) Spacer(Modifier.width(2.dp).fillMaxHeight())
        }
    }
}

@Composable
private fun VerticalReader(
    state: ReaderUiState,
    viewModel: ReaderViewModel,
    requestFactory: ReaderImageRequestFactory,
    viewportSize: ReaderImageSize,
    onExit: () -> Unit,
) {
    val manga = state.manga ?: return
    val chapter = state.currentChapter ?: return
    val listState = rememberLazyListState(
        initialFirstVisibleItemIndex = state.currentPage.coerceIn(0, state.imageFiles.size),
    )
    LaunchedEffect(listState.firstVisibleItemIndex) {
        viewModel.onPageChanged(listState.firstVisibleItemIndex)
    }
    LaunchedEffect(state.currentPage) {
        if (listState.firstVisibleItemIndex != state.currentPage) {
            listState.scrollToItem(state.currentPage)
        }
    }
    LazyColumn(
        state = listState,
        userScrollEnabled = !state.hasBlockingDialog,
        modifier = Modifier.fillMaxSize().testTag("reader_vertical_list"),
    ) {
        items(state.imageFiles.size) { page ->
            ReaderImagePage(
                url = ApiUrls.chapterImage(manga.id, chapter.id, state.imageFiles[page]),
                page = page + 1,
                requestFactory = requestFactory,
                viewportSize = viewportSize,
                modifier = Modifier.fillMaxWidth().wrapContentHeight().heightIn(min = 160.dp),
                vertical = true,
                onReady = { viewModel.onImagesReady(chapter.id) },
            )
        }
        item {
            Box(Modifier.fillParentMaxSize()) {
                ChapterEndPage(
                    state = state,
                    onPreviousPage = viewModel::previousPage,
                    onNextChapter = viewModel::nextChapter,
                    onExit = onExit,
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ReaderTopBar(
    title: String,
    subtitle: String,
    blinkIndicator: BlinkIndicatorState,
    onBack: () -> Unit,
    onSettingsClick: () -> Unit,
) {
    TopAppBar(
        title = {
            Column {
                Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        },
        navigationIcon = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "退出阅读")
                }
                BlinkTopBarIndicator(
                    state = blinkIndicator,
                    modifier = Modifier.padding(end = 4.dp),
                )
            }
        },
        actions = {
            IconButton(onClick = onSettingsClick) {
                Icon(
                    Icons.Outlined.Settings,
                    contentDescription = "阅读设置",
                    modifier = Modifier.testTag("reader_settings_button"),
                )
            }
        },
        colors = TopAppBarDefaults.topAppBarColors(
            containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f),
        ),
    )
}

@Composable
private fun ReaderBottomControls(state: ReaderUiState, viewModel: ReaderViewModel) {
    val pageCount = state.imageFiles.size
    val displayPage = (state.currentPage + 1).coerceAtMost(pageCount)
    val haptic = LocalHapticFeedback.current
    fun action(block: () -> Unit) {
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        block()
    }
    Surface(color = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f)) {
        Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    onClick = { action(viewModel::previousPage) },
                    enabled = state.currentPage > 0,
                ) {
                    Icon(Icons.Outlined.ChevronLeft, contentDescription = "上一页")
                }
                Slider(
                    value = state.currentPage.coerceAtMost(pageCount - 1).toFloat(),
                    onValueChange = {
                        viewModel.onSliderDragStart()
                        viewModel.onPageChanged(it.roundToInt())
                    },
                    onValueChangeFinished = {
                        action(viewModel::onSliderDragEnd)
                    },
                    valueRange = 0f..(pageCount - 1).toFloat(),
                    modifier = Modifier.weight(1f).testTag("reader_slider"),
                )
                IconButton(
                    onClick = { action(viewModel::nextPage) },
                    enabled = state.currentPage < pageCount,
                ) {
                    Icon(Icons.Outlined.ChevronRight, contentDescription = "下一页")
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextButton(
                    onClick = { action(viewModel::previousChapter) },
                    enabled = state.chapterIndex > 0,
                ) { Text("上一章") }
                TextButton(
                    onClick = { action(viewModel::openChapterList) },
                    modifier = Modifier.testTag("reader_chapter_list_button"),
                ) { Text("目录") }
                Text(
                    "$displayPage / $pageCount",
                    style = MaterialTheme.typography.labelLarge,
                    modifier = Modifier.testTag("page_indicator"),
                )
                TextButton(
                    onClick = { action(viewModel::nextChapter) },
                    enabled = state.chapterIndex < state.chapters.lastIndex,
                ) { Text("下一章") }
            }
        }
    }
}

@Composable
private fun ReaderImagePage(
    url: String,
    page: Int,
    requestFactory: ReaderImageRequestFactory,
    viewportSize: ReaderImageSize,
    modifier: Modifier = Modifier.fillMaxSize(),
    vertical: Boolean = false,
    alignment: Alignment = Alignment.Center,
    onReady: () -> Unit = {},
) {
    var loading by remember(url) { mutableStateOf(true) }
    var failed by remember(url) { mutableStateOf(false) }
    var retry by remember(url) { mutableIntStateOf(0) }
    Box(modifier.background(Color.Black)) {
        key(retry) {
            AsyncImage(
                model = requestFactory.create(url, viewportSize),
                contentDescription = "第 $page 页",
                contentScale = if (vertical) ContentScale.FillWidth else ContentScale.Fit,
                modifier = if (vertical) Modifier.fillMaxWidth() else Modifier.fillMaxSize(),
                alignment = alignment,
                onLoading = {
                    loading = true
                    failed = false
                },
                onSuccess = {
                    loading = false
                    failed = false
                    onReady()
                },
                onError = {
                    loading = false
                    failed = true
                },
            )
        }
        if (loading) CircularProgressIndicator(Modifier.align(Alignment.Center))
        if (failed) {
            Column(
                Modifier.align(Alignment.Center).padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Icon(Icons.Outlined.BrokenImage, contentDescription = null, Modifier.size(48.dp))
                Text("图片加载失败", Modifier.padding(top = 8.dp))
                OutlinedButton(onClick = { retry++ }, modifier = Modifier.padding(top = 12.dp)) {
                    Text("重试本页")
                }
            }
        }
    }
}

@Composable
private fun ChapterEndPage(
    state: ReaderUiState,
    onPreviousPage: () -> Unit,
    onNextChapter: () -> Unit,
    onExit: () -> Unit,
) {
    val isLast = state.chapterIndex >= state.chapters.lastIndex
    val next = state.chapters.getOrNull(state.chapterIndex + 1)
    val haptic = LocalHapticFeedback.current
    fun action(block: () -> Unit) {
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        block()
    }
    Column(
        modifier = Modifier.fillMaxSize().background(Color.Black).padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(
            if (isLast) "已是最后一章" else "本章已读完",
            style = MaterialTheme.typography.headlineSmall,
            textAlign = TextAlign.Center,
        )
        Text(
            state.currentChapter?.displayTitle.orEmpty(),
            modifier = Modifier.padding(top = 12.dp),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        if (next != null) {
            Text("下一章：${next.displayTitle}", Modifier.padding(top = 20.dp))
            state.nextChapterPreload
                ?.takeIf { it.chapterId == next.id && it.imageFiles.isNotEmpty() }
                ?.let {
                    Text(
                        "共 ${it.imageFiles.size} 页",
                        modifier = Modifier.padding(top = 4.dp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            Button(onClick = { action(onNextChapter) }, modifier = Modifier.padding(top = 16.dp)) {
                Text("前往下一章")
            }
        } else {
            Button(onClick = { action(onExit) }, modifier = Modifier.padding(top = 24.dp)) {
                Text("退出观看")
            }
        }
        TextButton(onClick = { action(onPreviousPage) }, modifier = Modifier.padding(top = 8.dp)) {
            Text("返回上一页")
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ReaderSettingsSheet(
    state: ReaderUiState,
    onDismiss: () -> Unit,
    onReadingDirectionChanged: (ReadingDirection) -> Unit,
    onPageLayoutChanged: (ReaderPageLayout) -> Unit,
    onPageAnimationChanged: (ReaderPageAnimation) -> Unit,
    onShiftDoublePageChanged: (Boolean) -> Unit,
    onBrightnessChanged: (Float) -> Unit,
    onBrightnessChangeFinished: () -> Unit,
    onAutoHideSecondsChanged: (Int) -> Unit,
    onVolumeButtonNavigationChanged: (Boolean) -> Unit,
    onPreloadChanged: (Boolean) -> Unit,
    onKeepScreenOnChanged: (Boolean) -> Unit,
    blinkPermissionDenied: Boolean,
    cameraPermissionGranted: Boolean,
    blinkUnavailableMessage: String?,
    onBlinkPageTurnChanged: (Boolean) -> Unit,
    onRetryBlinkCamera: () -> Unit,
    onOpenAppSettings: () -> Unit,
) {
    val haptic = LocalHapticFeedback.current
    fun action(block: () -> Unit) {
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        block()
    }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        modifier = Modifier.testTag("reader_settings_sheet"),
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
    ) {
        Column(
            Modifier.fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = 20.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "阅读设置",
                    style = MaterialTheme.typography.headlineSmall,
                    modifier = Modifier.weight(1f),
                )
                IconButton(
                    onClick = { action(onDismiss) },
                    modifier = Modifier.testTag("reader_settings_close"),
                ) {
                    Icon(Icons.Outlined.Close, contentDescription = "关闭")
                }
            }
            ReaderSettingsSection("翻页方向") {
                ReadingDirection.entries.forEach { direction ->
                    ReaderDirectionOption(
                        direction = direction,
                        selected = state.readingDirection == direction,
                        onClick = { action { onReadingDirectionChanged(direction) } },
                    )
                }
            }
            ReaderSettingsSection("分页方式") {
                SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                    ReaderPageLayout.entries.forEachIndexed { index, layout ->
                        SegmentedButton(
                            selected = state.pageLayout == layout,
                            onClick = { action { onPageLayoutChanged(layout) } },
                            shape = SegmentedButtonDefaults.itemShape(
                                index = index,
                                count = ReaderPageLayout.entries.size,
                            ),
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                                .testTag("reader_layout_${layout.name}"),
                        ) {
                            Text(pageLayoutLabel(layout), maxLines = 1)
                        }
                    }
                }
                ReaderSettingSwitch(
                    title = "页面移位",
                    checked = state.shiftDoublePage,
                    onCheckedChange = { action { onShiftDoublePageChanged(it) } },
                    modifier = Modifier.testTag("reader_shift_double_page_switch"),
                )
            }
            ReaderSettingsSection("翻页动画") {
                SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                    ReaderPageAnimation.entries.forEachIndexed { index, animation ->
                        SegmentedButton(
                            selected = state.pageAnimation == animation,
                            onClick = { action { onPageAnimationChanged(animation) } },
                            shape = SegmentedButtonDefaults.itemShape(
                                index = index,
                                count = ReaderPageAnimation.entries.size,
                            ),
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                                .testTag("reader_animation_${animation.name}"),
                        ) {
                            Text(
                                when (animation) {
                                    ReaderPageAnimation.SLIDE -> "滑动"
                                    ReaderPageAnimation.COVER -> "覆盖"
                                },
                                maxLines = 1,
                            )
                        }
                    }
                }
                Text(
                    "仅横向阅读生效",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 4.dp, top = 8.dp),
                )
            }
            ReaderSettingsSection("显示") {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("画面亮度", style = MaterialTheme.typography.bodyMedium)
                    Text(
                        "${(state.brightness * 100).roundToInt()}%",
                        style = MaterialTheme.typography.labelMedium,
                        modifier = Modifier.testTag("reader_brightness_value"),
                    )
                }
                Slider(
                    value = state.brightness,
                    onValueChange = onBrightnessChanged,
                    onValueChangeFinished = { action(onBrightnessChangeFinished) },
                    valueRange = 0.1f..1f,
                    steps = 8,
                    modifier = Modifier.fillMaxWidth().testTag("reader_brightness_slider"),
                )
                Text("自动隐藏控制栏", style = MaterialTheme.typography.labelMedium)
                SingleChoiceSegmentedButtonRow(
                    Modifier.fillMaxWidth().padding(top = 8.dp),
                ) {
                    val options = listOf(3 to "3 秒", 5 to "5 秒", 0 to "常显")
                    options.forEachIndexed { index, (seconds, label) ->
                        SegmentedButton(
                            selected = state.autoHideSeconds == seconds,
                            onClick = { action { onAutoHideSecondsChanged(seconds) } },
                            shape = SegmentedButtonDefaults.itemShape(index, options.size),
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                                .testTag("reader_auto_hide_$seconds"),
                        ) {
                            Text(label, maxLines = 1)
                        }
                    }
                }
            }
            ReaderSettingsSection("操作") {
                ReaderSettingSwitch(
                    title = "音量键翻页",
                    checked = state.volumeButtonNavigation,
                    onCheckedChange = { action { onVolumeButtonNavigationChanged(it) } },
                    modifier = Modifier.testTag("reader_volume_navigation_switch"),
                )
                ReaderSettingSwitch(
                    title = "眨眼翻页",
                    description = "前置摄像头检测眨眼，仅横向阅读生效；画面仅在本机处理",
                    checked = state.blinkPageTurnEnabled,
                    onCheckedChange = { action { onBlinkPageTurnChanged(it) } },
                    modifier = Modifier.testTag("reader_blink_page_turn_switch"),
                )
                if (state.vertical) {
                    Text(
                        "竖向/网漫模式暂不支持眨眼翻页，切到横向阅读后生效。",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.testTag("reader_blink_vertical_note"),
                    )
                }
                if (blinkPermissionDenied && !state.blinkPageTurnEnabled) {
                    Text(
                        "未获得相机权限，无法开启眨眼翻页。",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.testTag("reader_blink_permission_message"),
                    )
                    TextButton(
                        onClick = { action(onOpenAppSettings) },
                        modifier = Modifier.testTag("reader_blink_app_settings"),
                    ) { Text("去系统设置") }
                }
                if (state.blinkPageTurnEnabled && blinkUnavailableMessage != null) {
                    Text(
                        "眨眼翻页不可用：$blinkUnavailableMessage",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.testTag("reader_blink_unavailable_message"),
                    )
                    if (cameraPermissionGranted) {
                        TextButton(
                            onClick = { action(onRetryBlinkCamera) },
                            modifier = Modifier.testTag("reader_blink_retry"),
                        ) { Text("重试") }
                    } else {
                        TextButton(
                            onClick = { action(onOpenAppSettings) },
                            modifier = Modifier.testTag("reader_blink_app_settings"),
                        ) { Text("去系统设置") }
                    }
                }
            }
            ReaderSettingsSection("阅读优化") {
                ReaderSettingSwitch(
                    title = "图片预加载",
                    description = "预加载附近页面和下一章首屏",
                    checked = state.preloadEnabled,
                    onCheckedChange = { action { onPreloadChanged(it) } },
                    modifier = Modifier.testTag("reader_preload_switch"),
                )
                ReaderSettingSwitch(
                    title = "保持屏幕常亮",
                    description = "阅读时避免屏幕自动熄灭",
                    checked = state.keepScreenOn,
                    onCheckedChange = { action { onKeepScreenOnChanged(it) } },
                    modifier = Modifier.testTag("reader_keep_screen_on_switch"),
                )
            }
            Text(
                "画面亮度为 App 内遮罩（最低 10%），不改变系统亮度。",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(20.dp))
        }
    }
}

@Composable
private fun ReaderSettingsSection(title: String, content: @Composable () -> Unit) {
    Column(Modifier.fillMaxWidth().padding(bottom = 20.dp)) {
        Text(
            title,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = 4.dp, bottom = 8.dp),
        )
        content()
    }
}

@Composable
private fun ReaderDirectionOption(
    direction: ReadingDirection,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Surface(
        color = if (selected) {
            MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)
        } else {
            MaterialTheme.colorScheme.surfaceContainerHigh
        },
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier.fillMaxWidth().padding(bottom = 4.dp),
    ) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 48.dp)
                .clickable(onClick = onClick)
                .padding(horizontal = 12.dp, vertical = 8.dp)
                .testTag("reader_direction_${direction.name}"),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                readingDirectionLabel(direction),
                style = MaterialTheme.typography.bodyMedium,
                color = if (selected) MaterialTheme.colorScheme.primary else Color.Unspecified,
                modifier = Modifier.weight(1f),
            )
            if (selected) {
                Icon(
                    Icons.Outlined.Check,
                    contentDescription = "已选择",
                    tint = MaterialTheme.colorScheme.primary,
                )
            }
        }
    }
}

@Composable
private fun ReaderSettingSwitch(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    description: String? = null,
) {
    Row(
        modifier = modifier.fillMaxWidth().heightIn(min = 48.dp)
            .toggleable(value = checked, role = Role.Switch, onValueChange = onCheckedChange)
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f).padding(end = 16.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            if (description != null) {
                Text(
                    description,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Switch(checked = checked, onCheckedChange = null)
    }
}

private fun readingDirectionLabel(direction: ReadingDirection): String = when (direction) {
    ReadingDirection.LEFT_TO_RIGHT -> "从左到右"
    ReadingDirection.RIGHT_TO_LEFT -> "从右到左"
    ReadingDirection.VERTICAL -> "垂直滚动"
    ReadingDirection.WEBTOON -> "网漫模式"
}

private fun pageLayoutLabel(layout: ReaderPageLayout): String = when (layout) {
    ReaderPageLayout.SINGLE -> "单页"
    ReaderPageLayout.DOUBLE -> "双页"
    ReaderPageLayout.AUTO -> "自动"
}

@Composable
private fun BlinkGuideDialog(
    cameraState: BlinkCameraState,
    onDismiss: () -> Unit,
) {
    LaunchedEffect(cameraState.status) {
        if (cameraState.status == BlinkCameraStatus.RUNNING) {
            delay(3_000)
            if (BuildConfig.DEBUG) Log.d("BlinkReader", "guide auto-dismiss after timeout")
            onDismiss()
        }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        modifier = Modifier.testTag("blink_guide_dialog"),
        title = { Text("眨眼翻页已开启") },
        text = {
            Column {
                Text("对着前置摄像头正常眨一次眼，确认能够被识别。")
                Spacer(Modifier.height(12.dp))
                when (cameraState.status) {
                    BlinkCameraStatus.RUNNING -> Text(
                        "等待眨眼…（约 3 秒后自动关闭）",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary,
                    )

                    BlinkCameraStatus.STARTING, BlinkCameraStatus.STOPPED -> Row(
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp,
                        )
                        Spacer(Modifier.width(8.dp))
                        Text("正在启动摄像头…", style = MaterialTheme.typography.bodySmall)
                    }

                    BlinkCameraStatus.UNAVAILABLE -> Text(
                        cameraState.message ?: "前置摄像头不可用",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
                Spacer(Modifier.height(12.dp))
                Text(
                    "画面仅在本机处理，不保存、不上传。",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("blink_guide_skip"),
            ) { Text("跳过") }
        },
    )
}

private fun hasCameraPermission(context: Context): Boolean =
    ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
        PackageManager.PERMISSION_GRANTED
