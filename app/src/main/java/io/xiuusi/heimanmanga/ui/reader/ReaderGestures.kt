package io.xiuusi.heimanmanga.ui.reader

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.spring
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculateCentroidSize
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.unit.IntSize
import io.xiuusi.heimanmanga.data.local.ReadingDirection
import kotlin.math.abs
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

enum class ReaderTapAction {
    PREVIOUS_PAGE,
    TOGGLE_CONTROLS,
    NEXT_PAGE,
}

data class ReaderZoomTransform(
    val scale: Float = ReaderZoomMath.MIN_SCALE,
    val offset: Offset = Offset.Zero,
)

object ReaderZoomMath {
    const val MIN_SCALE = 1f
    const val MAX_SCALE = 4f
    const val DOUBLE_TAP_SCALE = 2.5f
    const val ZOOM_EPSILON = 1.01f
    private const val EDGE_SLOP_PX = 1f
    private const val LEFT_ZONE_RATIO = 0.28f
    private const val RIGHT_ZONE_RATIO = 0.72f

    fun isZoomed(scale: Float): Boolean = scale > ZOOM_EPSILON

    fun clampScale(scale: Float): Float = scale.coerceIn(MIN_SCALE, MAX_SCALE)

    fun maxOffset(scale: Float, viewportSize: IntSize): Offset {
        if (!isZoomed(scale) || viewportSize.width <= 0 || viewportSize.height <= 0) {
            return Offset.Zero
        }
        return Offset(
            x = (viewportSize.width * (scale - 1f)) / 2f,
            y = (viewportSize.height * (scale - 1f)) / 2f,
        )
    }

    fun clampOffset(offset: Offset, scale: Float, viewportSize: IntSize): Offset {
        val bounds = maxOffset(scale, viewportSize)
        if (bounds == Offset.Zero) return Offset.Zero
        return Offset(
            x = offset.x.coerceIn(-bounds.x, bounds.x),
            y = offset.y.coerceIn(-bounds.y, bounds.y),
        )
    }

    fun applyTransform(
        currentScale: Float,
        currentOffset: Offset,
        zoomChange: Float,
        panChange: Offset,
        focalPoint: Offset,
        viewportSize: IntSize,
    ): ReaderZoomTransform {
        val targetScale = clampScale(currentScale * zoomChange)
        if (!isZoomed(targetScale)) {
            return ReaderZoomTransform(MIN_SCALE, Offset.Zero)
        }
        val effectiveZoom = targetScale / currentScale.coerceAtLeast(MIN_SCALE)
        val center = Offset(viewportSize.width / 2f, viewportSize.height / 2f)
        val focalFromCenter = focalPoint - center
        val scaledOffset = (currentOffset - focalFromCenter) * effectiveZoom + focalFromCenter + panChange
        return ReaderZoomTransform(
            scale = targetScale,
            offset = clampOffset(scaledOffset, targetScale, viewportSize),
        )
    }

    fun doubleTapTarget(
        currentScale: Float,
        tapPosition: Offset,
        viewportSize: IntSize,
    ): ReaderZoomTransform {
        if (isZoomed(currentScale)) {
            return ReaderZoomTransform(MIN_SCALE, Offset.Zero)
        }
        val center = Offset(viewportSize.width / 2f, viewportSize.height / 2f)
        val targetScale = DOUBLE_TAP_SCALE
        val targetOffset = (center - tapPosition) * (targetScale - 1f)
        return ReaderZoomTransform(
            scale = targetScale,
            offset = clampOffset(targetOffset, targetScale, viewportSize),
        )
    }

    fun canConsumePan(
        scale: Float,
        offset: Offset,
        panChange: Offset,
        viewportSize: IntSize,
        verticalReader: Boolean,
    ): Boolean {
        if (!isZoomed(scale)) return false
        val bounds = maxOffset(scale, viewportSize)
        val horizontalDominant = abs(panChange.x) >= abs(panChange.y)
        val canMoveX = when {
            panChange.x > 0f -> offset.x < bounds.x - EDGE_SLOP_PX
            panChange.x < 0f -> offset.x > -bounds.x + EDGE_SLOP_PX
            else -> false
        }
        val canMoveY = when {
            panChange.y > 0f -> offset.y < bounds.y - EDGE_SLOP_PX
            panChange.y < 0f -> offset.y > -bounds.y + EDGE_SLOP_PX
            else -> false
        }
        return if (verticalReader) {
            if (!horizontalDominant) canMoveY else canMoveX || canMoveY
        } else {
            if (horizontalDominant) canMoveX else canMoveY || canMoveX
        }
    }

    fun tapAction(
        tapX: Float,
        viewportWidth: Int,
        readingDirection: ReadingDirection,
    ): ReaderTapAction {
        if (viewportWidth <= 0) return ReaderTapAction.TOGGLE_CONTROLS
        val ratio = tapX / viewportWidth.toFloat()
        return when {
            ratio < LEFT_ZONE_RATIO -> when (readingDirection) {
                ReadingDirection.RIGHT_TO_LEFT -> ReaderTapAction.NEXT_PAGE
                ReadingDirection.LEFT_TO_RIGHT,
                ReadingDirection.VERTICAL,
                ReadingDirection.WEBTOON,
                -> ReaderTapAction.PREVIOUS_PAGE
            }
            ratio > RIGHT_ZONE_RATIO -> when (readingDirection) {
                ReadingDirection.RIGHT_TO_LEFT -> ReaderTapAction.PREVIOUS_PAGE
                ReadingDirection.LEFT_TO_RIGHT,
                ReadingDirection.VERTICAL,
                ReadingDirection.WEBTOON,
                -> ReaderTapAction.NEXT_PAGE
            }
            else -> ReaderTapAction.TOGGLE_CONTROLS
        }
    }
}

@Stable
class ReaderZoomState {
    var scale by mutableFloatStateOf(ReaderZoomMath.MIN_SCALE)
        private set
    var offset by mutableStateOf(Offset.Zero)
        private set
    var viewportSize by mutableStateOf(IntSize.Zero)
        internal set

    val isZoomed: Boolean
        get() = ReaderZoomMath.isZoomed(scale)

    private var animationJob: Job? = null

    fun reset() {
        animationJob?.cancel()
        scale = ReaderZoomMath.MIN_SCALE
        offset = Offset.Zero
    }

    fun applyGesture(
        zoomChange: Float,
        panChange: Offset,
        focalPoint: Offset,
    ) {
        animationJob?.cancel()
        val updated = ReaderZoomMath.applyTransform(
            currentScale = scale,
            currentOffset = offset,
            zoomChange = zoomChange,
            panChange = panChange,
            focalPoint = focalPoint,
            viewportSize = viewportSize,
        )
        scale = updated.scale
        offset = updated.offset
    }

    fun animateDoubleTap(
        tapPosition: Offset,
        scope: CoroutineScope,
        reduceMotion: Boolean,
    ) {
        val target = ReaderZoomMath.doubleTapTarget(scale, tapPosition, viewportSize)
        animateTo(target, scope, reduceMotion)
    }

    fun animateReset(
        scope: CoroutineScope,
        reduceMotion: Boolean,
    ) {
        if (!isZoomed && offset == Offset.Zero) return
        animateTo(ReaderZoomTransform(), scope, reduceMotion)
    }

    private fun animateTo(
        target: ReaderZoomTransform,
        scope: CoroutineScope,
        reduceMotion: Boolean,
    ) {
        animationJob?.cancel()
        if (reduceMotion) {
            scale = target.scale
            offset = target.offset
            return
        }
        val startScale = scale
        val startOffset = offset
        animationJob = scope.launch {
            val scaleAnim = Animatable(startScale)
            val offsetAnim = Animatable(startOffset, Offset.VectorConverter)
            val spec = spring<Float>(
                dampingRatio = 0.84f,
                stiffness = Spring.StiffnessMedium,
            )
            val offsetSpec = spring<Offset>(
                dampingRatio = 0.84f,
                stiffness = Spring.StiffnessMedium,
            )
            launch {
                scaleAnim.animateTo(target.scale, animationSpec = spec) {
                    scale = value
                }
            }
            launch {
                offsetAnim.animateTo(target.offset, animationSpec = offsetSpec) {
                    offset = value
                }
            }
        }
    }
}

@Composable
fun rememberReaderZoomState(): ReaderZoomState = remember { ReaderZoomState() }

fun Modifier.readerZoomGraphics(zoomState: ReaderZoomState): Modifier = this
    .onSizeChanged { zoomState.viewportSize = it }
    .graphicsLayer {
        scaleX = zoomState.scale
        scaleY = zoomState.scale
        translationX = zoomState.offset.x
        translationY = zoomState.offset.y
    }

fun Modifier.readerGestures(
    zoomState: ReaderZoomState,
    readingDirection: ReadingDirection,
    verticalReader: Boolean,
    enabled: Boolean,
    reduceMotion: Boolean,
    scope: CoroutineScope,
    onTapAction: (ReaderTapAction) -> Unit,
    onDoubleTapZoom: () -> Unit = {},
): Modifier = this
    .pointerInput(zoomState, readingDirection, enabled, reduceMotion) {
        if (!enabled) return@pointerInput
        detectTapGestures(
            onTap = { tapOffset ->
                val action = ReaderZoomMath.tapAction(
                    tapX = tapOffset.x,
                    viewportWidth = size.width,
                    readingDirection = readingDirection,
                )
                if (zoomState.isZoomed && action != ReaderTapAction.TOGGLE_CONTROLS) {
                    zoomState.animateReset(scope, reduceMotion)
                }
                onTapAction(action)
            },
            onDoubleTap = { tapOffset ->
                zoomState.animateDoubleTap(tapOffset, scope, reduceMotion)
                onDoubleTapZoom()
            },
        )
    }
    .pointerInput(zoomState, verticalReader, enabled) {
        if (!enabled) return@pointerInput
        detectReaderZoomAndPan(zoomState, verticalReader)
    }

private suspend fun PointerInputScope.detectReaderZoomAndPan(
    zoomState: ReaderZoomState,
    verticalReader: Boolean,
) {
    val touchSlop = viewConfiguration.touchSlop
    awaitEachGesture {
        awaitFirstDown(requireUnconsumed = false)
        var lockedInZoom = false
        var panAccumulator = Offset.Zero
        var zoomAccumulator = 1f
        do {
            val event = awaitPointerEvent()
            val pressedCount = event.changes.count { it.pressed }
            if (pressedCount == 0) break

            val zoomChange = event.calculateZoom()
            val panChange = event.calculatePan()

            if (pressedCount >= 2) {
                val centroidSize = event.calculateCentroidSize(useCurrent = false)
                zoomAccumulator *= zoomChange
                val zoomMotion = abs(1f - zoomAccumulator) * centroidSize
                if (!lockedInZoom && (zoomMotion > touchSlop || abs(zoomChange - 1f) > 0.01f)) {
                    lockedInZoom = true
                }
                if (lockedInZoom) {
                    val centroid = event.calculateCentroid(useCurrent = true)
                    if (centroid != Offset.Unspecified) {
                        zoomState.applyGesture(
                            zoomChange = zoomChange,
                            panChange = panChange,
                            focalPoint = centroid,
                        )
                    }
                    event.changes.forEach { if (it.positionChanged()) it.consume() }
                }
            } else if (zoomState.isZoomed) {
                panAccumulator += panChange
                if (lockedInZoom || panAccumulator.getDistance() > touchSlop) {
                    if (ReaderZoomMath.canConsumePan(
                            scale = zoomState.scale,
                            offset = zoomState.offset,
                            panChange = panChange,
                            viewportSize = zoomState.viewportSize,
                            verticalReader = verticalReader,
                        )
                    ) {
                        lockedInZoom = true
                        zoomState.applyGesture(
                            zoomChange = 1f,
                            panChange = panChange,
                            focalPoint = Offset.Zero,
                        )
                        event.changes.forEach { if (it.positionChanged()) it.consume() }
                    }
                }
            }
        } while (event.changes.any { it.pressed })
    }
}
