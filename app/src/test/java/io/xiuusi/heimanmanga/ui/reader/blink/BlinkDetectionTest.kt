package io.xiuusi.heimanmanga.ui.reader.blink

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class BlinkDetectionTest {
    private fun openAt(now: Long, detector: BlinkDetector): Boolean =
        detector.onEyes(now, BlinkEyeScores(0.1f, 0.1f))

    private fun closedAt(now: Long, detector: BlinkDetector): Boolean =
        detector.onEyes(now, BlinkEyeScores(0.9f, 0.9f))

    @Test
    fun openThenClosedThenOpenTriggersOnce() {
        val detector = BlinkDetector()
        assertFalse(openAt(0, detector))
        assertFalse(closedAt(100, detector))
        assertTrue(openAt(200, detector))
        // 已经回到 OPEN，没有新的闭合不会重复触发
        assertFalse(openAt(300, detector))
    }

    @Test
    fun closedBeforeAnyOpenDoesNotTrigger() {
        val detector = BlinkDetector()
        assertFalse(closedAt(0, detector))
        assertFalse(openAt(100, detector))
        // 重新观测到睁眼之后，下一次完整眨眼才有效
        assertFalse(closedAt(200, detector))
        assertTrue(openAt(300, detector))
    }

    @Test
    fun stayingClosedNeverTriggersUntilEyesOpen() {
        val detector = BlinkDetector()
        openAt(0, detector)
        assertFalse(closedAt(100, detector))
        assertFalse(closedAt(500, detector))
        assertFalse(closedAt(2_000, detector))
        assertTrue(openAt(2_100, detector))
    }

    @Test
    fun singleEyeClosureDoesNotTrigger() {
        val detector = BlinkDetector()
        openAt(0, detector)
        assertFalse(detector.onEyes(100, BlinkEyeScores(0.9f, 0.05f)))
        assertFalse(detector.onEyes(200, BlinkEyeScores(0.05f, 0.9f)))
        // 单眼闭合不应累积成一次眨眼，但之后一次完整眨眼仍应正常触发
        assertFalse(openAt(300, detector))
        assertFalse(closedAt(400, detector))
        assertTrue(openAt(500, detector))
    }

    @Test
    fun faceLostDuringClosureCancelsThatBlink() {
        val detector = BlinkDetector()
        openAt(0, detector)
        closedAt(100, detector)
        detector.onFaceLost()
        assertFalse(openAt(200, detector))
        // 人脸重新出现并完整眨眼（超过冷却期）仍能触发
        closedAt(2_000, detector)
        assertTrue(openAt(2_100, detector))
    }

    @Test
    fun faceLostKeepsCooldown() {
        val detector = BlinkDetector(cooldownMs = 1_000)
        openAt(0, detector)
        closedAt(100, detector)
        assertTrue(openAt(200, detector))
        detector.onFaceLost()
        openAt(300, detector)
        closedAt(400, detector)
        assertFalse("冷却期内即使丢脸重来也不触发", openAt(500, detector))
        closedAt(1_300, detector)
        assertTrue(openAt(1_400, detector))
    }

    @Test
    fun cooldownBlocksRapidBlinks() {
        val detector = BlinkDetector(cooldownMs = 1_500)
        openAt(0, detector)
        closedAt(100, detector)
        assertTrue(openAt(200, detector))

        openAt(300, detector)
        closedAt(400, detector)
        assertFalse("1.5 秒内第二次眨眼不触发", openAt(500, detector))

        openAt(1_700, detector)
        closedAt(1_750, detector)
        assertTrue("冷却结束后的眨眼恢复触发", openAt(1_800, detector))
    }

    @Test
    fun longEyeClosureTriggersOnceOnReopen() {
        val detector = BlinkDetector(cooldownMs = 1_500)
        openAt(0, detector)
        closedAt(100, detector)
        closedAt(900, detector)
        assertTrue(openAt(1_000, detector))
        assertFalse(openAt(1_100, detector))
    }

    @Test
    fun hysteresisKeepsStateInMiddleBand() {
        val detector = BlinkDetector(closedThreshold = 0.6f, openThreshold = 0.3f)
        openAt(0, detector)
        // 0.45 落在迟滞区间，既不算闭也不算睁，不改变状态
        assertFalse(detector.onEyes(100, BlinkEyeScores(0.45f, 0.45f)))
        assertFalse(detector.onEyes(200, BlinkEyeScores(0.7f, 0.7f)))
        // 从闭合回落到 0.45 仍未睁开，不触发
        assertFalse(detector.onEyes(300, BlinkEyeScores(0.45f, 0.45f)))
        // 真正回落到睁开阈值以下才触发
        assertTrue(detector.onEyes(400, BlinkEyeScores(0.2f, 0.2f)))
    }

    @Test
    fun nonFiniteScoresAreTreatedAsFaceLost() {
        val detector = BlinkDetector()
        openAt(0, detector)
        closedAt(100, detector)
        assertFalse(detector.onEyes(200, BlinkEyeScores(Float.NaN, 0.1f)))
        assertFalse(openAt(300, detector))
    }

    @Test
    fun resetClearsPhaseAndCooldown() {
        val detector = BlinkDetector(cooldownMs = 5_000)
        openAt(0, detector)
        closedAt(100, detector)
        assertTrue(openAt(200, detector))
        detector.reset()
        openAt(300, detector)
        closedAt(400, detector)
        assertTrue(openAt(500, detector))
    }

    @Test
    fun primaryFaceIsLargestByArea() {
        val small = BlinkFaceObservation(leftBlink = 0.9f, rightBlink = 0.9f, area = 0.05f)
        val large = BlinkFaceObservation(leftBlink = 0.1f, rightBlink = 0.1f, area = 0.3f)
        assertSame(large, selectPrimaryBlinkFace(listOf(small, large)))
        assertNull(selectPrimaryBlinkFace(emptyList()))
    }

    @Test
    fun frameProcessorIgnoresOtherPeoplesBlinks() {
        val processor = BlinkFrameProcessor()
        val main = BlinkFaceObservation(0.1f, 0.1f, area = 0.4f)
        val other = BlinkFaceObservation(0.95f, 0.95f, area = 0.05f)
        assertFalse(processor.onFaces(0, listOf(main, other)))
        assertFalse(processor.onFaces(100, listOf(main.copy(leftBlink = 0.9f, rightBlink = 0.9f), other)))
        assertTrue(processor.onFaces(200, listOf(main, other)))
    }

    @Test
    fun frameProcessorResetsWhenNoFace() {
        val processor = BlinkFrameProcessor()
        val main = BlinkFaceObservation(0.1f, 0.1f, area = 0.4f)
        val closed = main.copy(leftBlink = 0.9f, rightBlink = 0.9f)
        assertFalse(processor.onFaces(0, listOf(main)))
        assertFalse(processor.onFaces(100, listOf(closed)))
        assertFalse(processor.onFaces(150, emptyList()))
        assertFalse(processor.onFaces(200, listOf(main)))
    }

    @Test
    fun indicatorStateFollowsFeaturePermissionAndCameraState() {
        assertEquals(
            BlinkIndicatorState.Hidden,
            blinkIndicatorState(
                enabled = false,
                permissionGranted = true,
                cameraState = BlinkCameraState(BlinkCameraStatus.RUNNING),
            ),
        )
        assertEquals(
            BlinkIndicatorState.Unavailable("未授予相机权限"),
            blinkIndicatorState(
                enabled = true,
                permissionGranted = false,
                cameraState = BlinkCameraState(BlinkCameraStatus.STOPPED),
            ),
        )
        assertEquals(
            BlinkIndicatorState.Unavailable("前置摄像头被其它应用占用"),
            blinkIndicatorState(
                enabled = true,
                permissionGranted = true,
                cameraState = BlinkCameraState(
                    BlinkCameraStatus.UNAVAILABLE,
                    "前置摄像头被其它应用占用",
                ),
            ),
        )
        assertEquals(
            BlinkIndicatorState.Active,
            blinkIndicatorState(
                enabled = true,
                permissionGranted = true,
                cameraState = BlinkCameraState(BlinkCameraStatus.RUNNING),
            ),
        )
        assertEquals(
            BlinkIndicatorState.Hidden,
            blinkIndicatorState(
                enabled = true,
                permissionGranted = true,
                cameraState = BlinkCameraState(BlinkCameraStatus.RUNNING),
                readingDirectionSupported = false,
            ),
        )
    }
}
