package io.xiuusi.heimanmanga.ui.reader.blink

import android.graphics.Rect
import android.os.Build
import android.view.View
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp

sealed interface BlinkIndicatorState {
    data object Hidden : BlinkIndicatorState
    data object Active : BlinkIndicatorState
    data class Unavailable(val message: String) : BlinkIndicatorState
}

/** 顶栏返回按钮右侧的眼睛图标：只做状态展示，不可点击。 */
@Composable
fun BlinkTopBarIndicator(
    state: BlinkIndicatorState,
    modifier: Modifier = Modifier,
) {
    when (state) {
        BlinkIndicatorState.Hidden -> Unit
        BlinkIndicatorState.Active -> Icon(
            imageVector = Icons.Outlined.Visibility,
            contentDescription = "眨眼翻页检测中",
            modifier = modifier.testTag("reader_blink_indicator"),
        )

        is BlinkIndicatorState.Unavailable -> Icon(
            imageVector = Icons.Outlined.VisibilityOff,
            contentDescription = "眨眼翻页不可用",
            modifier = modifier.testTag("reader_blink_indicator"),
        )
    }
}

/**
 * 隐藏系统栏时的灵动岛式胶囊：贴合前摄开孔，中间/侧面一个白色小眼睛图标，
 * 每次成功触发翻页时轻微脉冲一次。没有开孔信息时回退到顶部居中。
 */
@Composable
fun BlinkIslandIndicator(
    cutoutBounds: Rect?,
    windowWidthPx: Int,
    pulse: Int,
    modifier: Modifier = Modifier,
) {
    val density = LocalDensity.current
    val pulseScale = remember { Animatable(1f) }
    var lastPulse by remember { mutableIntStateOf(pulse) }
    LaunchedEffect(pulse) {
        if (pulse != lastPulse) {
            lastPulse = pulse
            pulseScale.animateTo(1.1f, tween(durationMillis = 110))
            pulseScale.animateTo(1f, tween(durationMillis = 180))
        }
    }
    val layout = remember(cutoutBounds, windowWidthPx, density) {
        val extraWidthPx = with(density) { 50.dp.roundToPx() }
        val minWidthPx = with(density) { 48.dp.roundToPx() }
        val minHeightPx = with(density) { 26.dp.roundToPx() }
        val verticalExtraPx = with(density) { 6.dp.roundToPx() }
        val topMarginPx = with(density) { 8.dp.roundToPx() }
        val widthPx = cutoutBounds
            ?.let { maxOf(it.width() + extraWidthPx, minWidthPx) }
            ?: minWidthPx
        val heightPx = cutoutBounds
            ?.let { maxOf(it.height() + verticalExtraPx, minHeightPx) }
            ?: minHeightPx
        val rawX = cutoutBounds?.let { it.centerX() - widthPx / 2 } ?: (windowWidthPx - widthPx) / 2
        val rawY = cutoutBounds?.let { (it.centerY() - heightPx / 2).coerceAtLeast(0) } ?: topMarginPx
        val x = rawX.coerceIn(0, (windowWidthPx - widthPx).coerceAtLeast(0))
        PillLayout(
            x = x,
            y = rawY,
            widthPx = widthPx,
            heightPx = heightPx,
            iconAlignment = when {
                cutoutBounds == null -> Alignment.Center
                cutoutBounds.centerX() > windowWidthPx / 2 -> Alignment.CenterStart
                else -> Alignment.CenterEnd
            },
            hasCutout = cutoutBounds != null,
        )
    }
    Box(
        modifier = modifier
            .offset { IntOffset(layout.x, layout.y) }
            .size(
                width = with(density) { layout.widthPx.toDp() },
                height = with(density) { layout.heightPx.toDp() },
            )
            .graphicsLayer {
                scaleX = pulseScale.value
                scaleY = pulseScale.value
            }
            .clip(RoundedCornerShape(50))
            .background(Color(0xE6000000))
            .border(1.dp, Color.White.copy(alpha = 0.18f), RoundedCornerShape(50))
            .semantics { contentDescription = "眨眼翻页检测中" }
            .testTag("reader_blink_island"),
    ) {
        Icon(
            imageVector = Icons.Outlined.Visibility,
            contentDescription = null,
            tint = Color.White,
            modifier = Modifier
                .align(layout.iconAlignment)
                .padding(horizontal = if (layout.hasCutout) 6.dp else 0.dp)
                .size(14.dp),
        )
    }
}

private data class PillLayout(
    val x: Int,
    val y: Int,
    val widthPx: Int,
    val heightPx: Int,
    val iconAlignment: Alignment,
    val hasCutout: Boolean,
)

/**
 * 读取当前窗口的显示开孔矩形，并换算到 [LocalView] 的坐标空间。
 * 旋转/分屏导致布局变化时更新。
 */
@Composable
fun rememberDisplayCutoutRect(): Rect? {
    val view = LocalView.current
    var cutoutRect by remember { mutableStateOf<Rect?>(null) }
    DisposableEffect(view) {
        fun update() {
            val bound = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                view.rootWindowInsets?.displayCutout?.boundingRects?.firstOrNull()
            } else {
                null
            }
            if (bound == null) {
                cutoutRect = null
            } else {
                val location = IntArray(2)
                view.getLocationOnScreen(location)
                cutoutRect = Rect(
                    bound.left - location[0],
                    bound.top - location[1],
                    bound.right - location[0],
                    bound.bottom - location[1],
                )
            }
        }
        val listener = View.OnLayoutChangeListener { _, _, _, _, _, _, _, _, _ -> update() }
        view.addOnLayoutChangeListener(listener)
        update()
        onDispose { view.removeOnLayoutChangeListener(listener) }
    }
    return cutoutRect
}
