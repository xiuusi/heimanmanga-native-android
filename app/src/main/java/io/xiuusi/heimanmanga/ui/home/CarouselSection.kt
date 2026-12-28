package io.xiuusi.heimanmanga.ui.home

import android.os.SystemClock
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.DragInteraction
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.core.net.toUri
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import io.xiuusi.heimanmanga.data.model.CarouselItem
import io.xiuusi.heimanmanga.data.remote.ApiUrls
import io.xiuusi.heimanmanga.ui.components.CoverImage
import io.xiuusi.heimanmanga.ui.components.SkeletonBox
import io.xiuusi.heimanmanga.ui.theme.currentMotionSettings
import io.xiuusi.heimanmanga.ui.theme.rememberTouchExplorationEnabled
import kotlinx.coroutines.delay
import kotlin.math.abs

@Composable
fun CarouselSection(
    items: List<CarouselItem>,
    loading: Boolean,
    failed: Boolean,
    onRetry: () -> Unit,
    onOpenManga: (String) -> Unit,
) {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val containerWidth = maxWidth
        val (cardWidth, cardHeight) = carouselCardSize(
            maxWidth = containerWidth,
            screenHeight = LocalConfiguration.current.screenHeightDp.dp,
        )
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            when {
                loading -> CarouselLoading(cardWidth, cardHeight)
                failed && items.isEmpty() -> CarouselError(cardWidth, cardHeight, onRetry)
                items.isNotEmpty() -> CarouselPager(
                    items = items.take(5),
                    cardHeight = cardHeight,
                    sidePadding = (containerWidth - cardWidth) / 2,
                    onOpenManga = onOpenManga,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

internal fun carouselCardSize(maxWidth: Dp, screenHeight: Dp): Pair<Dp, Dp> {
    val width = minOf(maxWidth, 720.dp, screenHeight * 0.4f * 2f)
    return width to width / 2f
}

@Composable
private fun CarouselLoading(width: Dp, height: Dp) {
    Column(Modifier.width(width).testTag("carousel_skeleton")) {
        SkeletonBox(Modifier.fillMaxWidth().height(height), RoundedCornerShape(16.dp))
        Spacer(Modifier.height(8.dp))
        Box(Modifier.fillMaxWidth().height(32.dp), contentAlignment = Alignment.Center) {
            SkeletonBox(Modifier.width(48.dp).height(8.dp), CircleShape)
        }
    }
}

@Composable
private fun CarouselError(width: Dp, height: Dp, onRetry: () -> Unit) {
    Column(Modifier.width(width).testTag("carousel_error")) {
        Card(Modifier.fillMaxWidth().height(height), shape = RoundedCornerShape(16.dp)) {
            Column(
                Modifier.fillMaxSize(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Text("推荐内容加载失败")
                Button(onClick = onRetry, modifier = Modifier.padding(top = 8.dp)) { Text("重试") }
            }
        }
        Spacer(Modifier.height(32.dp))
    }
}

@Composable
private fun CarouselPager(
    items: List<CarouselItem>,
    cardHeight: Dp,
    sidePadding: Dp,
    onOpenManga: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val pagerState = rememberPagerState(
        initialPage = items.size * CAROUSEL_INITIAL_CYCLES,
        pageCount = { Int.MAX_VALUE },
    )
    val context = LocalContext.current
    val uriHandler = LocalUriHandler.current
    val lifecycleState by LocalLifecycleOwner.current.lifecycle.currentStateFlow.collectAsState()
    var pauseUntil by remember { mutableLongStateOf(0L) }
    val motion = currentMotionSettings()
    val touchExplorationEnabled = rememberTouchExplorationEnabled()
    val autoPlayEnabled = shouldAutoPlayCarousel(
        itemCount = items.size,
        isResumed = lifecycleState == Lifecycle.State.RESUMED,
        reduceMotion = motion.reduceMotion,
        touchExplorationEnabled = touchExplorationEnabled,
    )

    LaunchedEffect(items) { pagerState.scrollToPage(items.size * CAROUSEL_INITIAL_CYCLES) }
    LaunchedEffect(pagerState.interactionSource) {
        pagerState.interactionSource.interactions.collect { interaction ->
            when (interaction) {
                is DragInteraction.Start -> pauseUntil = Long.MAX_VALUE
                is DragInteraction.Stop, is DragInteraction.Cancel ->
                    pauseUntil = SystemClock.uptimeMillis() + INTERACTION_PAUSE_MS
            }
        }
    }
    LaunchedEffect(items, lifecycleState, autoPlayEnabled) {
        if (!autoPlayEnabled) return@LaunchedEffect
        while (true) {
            delay(AUTO_PLAY_INTERVAL_MS)
            if (SystemClock.uptimeMillis() < pauseUntil || pagerState.isScrollInProgress) continue
            pagerState.animateScrollToPage(pagerState.currentPage + 1)
        }
    }

    val selectedIndex = carouselLogicalIndex(pagerState.currentPage, items.size)
    Column(
        modifier = modifier.testTag("carousel").semantics {
            stateDescription = "推荐 ${selectedIndex + 1}/${items.size}"
        },
    ) {
        HorizontalPager(
            state = pagerState,
            contentPadding = PaddingValues(horizontal = sidePadding),
            pageSpacing = if (sidePadding > 0.dp) (-48).dp else 12.dp,
            modifier = Modifier.fillMaxWidth().height(cardHeight),
        ) { index ->
            val logicalIndex = carouselLogicalIndex(index, items.size)
            val item = items[logicalIndex]
            val pageOffset = ((pagerState.currentPage - index) +
                pagerState.currentPageOffsetFraction).coerceIn(-1f, 1f)
            Card(
                onClick = {
                    pauseUntil = SystemClock.uptimeMillis() + INTERACTION_PAUSE_MS
                    openCarouselLink(item, onOpenManga, uriHandler::openUri) { message ->
                        Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
                    }
                },
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxSize()
                    .zIndex(1f - abs(pageOffset))
                    .graphicsLayer {
                        val scale = if (motion.reduceMotion) 1f else 1f - 0.12f * abs(pageOffset)
                        scaleX = scale
                        scaleY = scale
                        alpha = if (motion.reduceMotion) 1f else 1f - 0.16f * abs(pageOffset)
                    }
                    .semantics(mergeDescendants = true) {}
                    .testTag("carousel_card_$logicalIndex"),
            ) {
                Box(Modifier.fillMaxSize()) {
                    CoverImage(
                        url = ApiUrls.carouselImage(item.id),
                        contentDescription = null,
                        modifier = Modifier.fillMaxSize(),
                        showLoading = false,
                    )
                    Box(
                        Modifier.fillMaxWidth().height(90.dp).align(Alignment.BottomCenter)
                            .background(
                                Brush.verticalGradient(
                                    listOf(Color.Transparent, Color.Black.copy(alpha = 0.78f)),
                                ),
                            )
                            .clearAndSetSemantics {},
                    )
                    if (item.title.isNotBlank()) {
                        Text(
                            item.title,
                            color = Color.White,
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.align(Alignment.BottomStart).padding(16.dp),
                        )
                    }
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        Row(
            modifier = Modifier.fillMaxWidth().height(32.dp).clearAndSetSemantics {},
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (items.size > 1) {
                repeat(items.size) { index ->
                    Box(
                        Modifier.padding(4.dp)
                            .size(if (index == selectedIndex) 18.dp else 6.dp, 6.dp)
                            .background(
                                if (index == selectedIndex) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.outline,
                                CircleShape,
                            ),
                    )
                }
            }
        }
    }
}

internal fun shouldAutoPlayCarousel(
    itemCount: Int,
    isResumed: Boolean,
    reduceMotion: Boolean,
    touchExplorationEnabled: Boolean,
): Boolean = itemCount > 1 && isResumed && !reduceMotion && !touchExplorationEnabled

private fun openCarouselLink(
    item: CarouselItem,
    onOpenManga: (String) -> Unit,
    onOpenExternal: (String) -> Unit,
    onError: (String) -> Unit,
) {
    val mangaId = internalMangaId(item.linkUrl)
    when {
        mangaId != null -> onOpenManga(mangaId)
        runCatching { item.linkUrl.toUri().scheme?.lowercase() }.getOrNull() in setOf("http", "https") ->
            runCatching { onOpenExternal(item.linkUrl) }.onFailure { onError("打开链接失败") }
        else -> onError("推荐链接无效")
    }
}

private fun internalMangaId(link: String): String? {
    val uri = runCatching { link.toUri() }.getOrNull() ?: return null
    val host = uri.host?.lowercase()
    val path = uri.path?.lowercase().orEmpty()
    val supportedHost = host in setOf("www.heiman.cc", "localhost", "127.0.0.1")
    val supportedPath = supportedPaths.any(path::contains)
    return if (supportedHost && supportedPath) uri.getQueryParameter("id")?.takeIf(String::isNotBlank) else null
}

internal fun carouselLogicalIndex(page: Int, itemCount: Int): Int = page % itemCount

private val supportedPaths = listOf("/manga-detail.html", "/manga/detail")
private const val CAROUSEL_INITIAL_CYCLES = 1_000
private const val AUTO_PLAY_INTERVAL_MS = 6_000L
private const val INTERACTION_PAUSE_MS = 8_000L
