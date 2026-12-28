package io.xiuusi.heimanmanga.ui.reader

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.IntSize
import io.xiuusi.heimanmanga.data.local.ReadingDirection
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ReaderGesturesTest {
    private val viewport = IntSize(width = 1000, height = 2000)

    @Test
    fun tapZoneRespectsLtrAndRtlDirections() {
        assertEquals(
            ReaderTapAction.PREVIOUS_PAGE,
            ReaderZoomMath.tapAction(100f, 1000, ReadingDirection.LEFT_TO_RIGHT),
        )
        assertEquals(
            ReaderTapAction.TOGGLE_CONTROLS,
            ReaderZoomMath.tapAction(500f, 1000, ReadingDirection.LEFT_TO_RIGHT),
        )
        assertEquals(
            ReaderTapAction.NEXT_PAGE,
            ReaderZoomMath.tapAction(900f, 1000, ReadingDirection.LEFT_TO_RIGHT),
        )
        assertEquals(
            ReaderTapAction.NEXT_PAGE,
            ReaderZoomMath.tapAction(100f, 1000, ReadingDirection.RIGHT_TO_LEFT),
        )
        assertEquals(
            ReaderTapAction.PREVIOUS_PAGE,
            ReaderZoomMath.tapAction(900f, 1000, ReadingDirection.RIGHT_TO_LEFT),
        )
        assertEquals(
            ReaderTapAction.TOGGLE_CONTROLS,
            ReaderZoomMath.tapAction(500f, 1000, ReadingDirection.VERTICAL),
        )
    }

    @Test
    fun pinchZoomClampsScaleAndOffsetWithinViewportBounds() {
        val zoomed = ReaderZoomMath.applyTransform(
            currentScale = 1f,
            currentOffset = Offset.Zero,
            zoomChange = 10f,
            panChange = Offset(5000f, -9000f),
            focalPoint = Offset(500f, 1000f),
            viewportSize = viewport,
        )

        assertEquals(ReaderZoomMath.MAX_SCALE, zoomed.scale, 0.001f)
        val maxBounds = ReaderZoomMath.maxOffset(ReaderZoomMath.MAX_SCALE, viewport)
        assertEquals(maxBounds.x, zoomed.offset.x, 0.001f)
        assertEquals(-maxBounds.y, zoomed.offset.y, 0.001f)
    }

    @Test
    fun zoomingBackToMinScaleResetsOffsetToZero() {
        val reset = ReaderZoomMath.applyTransform(
            currentScale = 2.5f,
            currentOffset = Offset(300f, -200f),
            zoomChange = 0.2f,
            panChange = Offset(50f, 50f),
            focalPoint = Offset(500f, 1000f),
            viewportSize = viewport,
        )

        assertEquals(ReaderZoomMath.MIN_SCALE, reset.scale, 0.001f)
        assertEquals(Offset.Zero, reset.offset)
    }

    @Test
    fun doubleTapTogglesBetweenZoomedAndReset() {
        val zoomed = ReaderZoomMath.doubleTapTarget(
            currentScale = 1f,
            tapPosition = Offset(200f, 400f),
            viewportSize = viewport,
        )
        assertEquals(ReaderZoomMath.DOUBLE_TAP_SCALE, zoomed.scale, 0.001f)
        assertTrue(zoomed.offset.x > 0f)
        assertTrue(zoomed.offset.y > 0f)

        val reset = ReaderZoomMath.doubleTapTarget(
            currentScale = zoomed.scale,
            tapPosition = Offset(200f, 400f),
            viewportSize = viewport,
        )
        assertEquals(ReaderZoomMath.MIN_SCALE, reset.scale, 0.001f)
        assertEquals(Offset.Zero, reset.offset)
    }

    @Test
    fun edgePanReleasesHorizontalGestureBackToPager() {
        val scale = 2f
        val maxX = ReaderZoomMath.maxOffset(scale, viewport).x

        // At left edge (offset.x == +maxX), dragging further right should yield to pager.
        assertFalse(
            ReaderZoomMath.canConsumePan(
                scale = scale,
                offset = Offset(maxX, 0f),
                panChange = Offset(20f, 2f),
                viewportSize = viewport,
                verticalReader = false,
            ),
        )
        // Dragging back inward (left) should still pan the zoomed image.
        assertTrue(
            ReaderZoomMath.canConsumePan(
                scale = scale,
                offset = Offset(maxX, 0f),
                panChange = Offset(-20f, 2f),
                viewportSize = viewport,
                verticalReader = false,
            ),
        )
        // Unzoomed state never intercepts pan.
        assertFalse(
            ReaderZoomMath.canConsumePan(
                scale = 1f,
                offset = Offset.Zero,
                panChange = Offset(-20f, 0f),
                viewportSize = viewport,
                verticalReader = false,
            ),
        )
    }
}
