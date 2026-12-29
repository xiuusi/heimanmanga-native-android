package io.xiuusi.heimanmanga.ui.reader.blink

/** 一次人脸帧里两只眼睛的闭眼分数（MediaPipe blendshape，0 睁开，1 闭眼）。 */
data class BlinkEyeScores(
    val left: Float,
    val right: Float,
)

/**
 * 一帧中单张人脸的眨眼观测。
 *
 * @param area 人脸在归一化画面中的包围盒面积，用于多张脸时选出主脸。
 */
data class BlinkFaceObservation(
    val leftBlink: Float,
    val rightBlink: Float,
    val area: Float,
)

/** 多张脸入镜时只跟踪面积最大的那张，避免被画面里的其他人触发。 */
fun selectPrimaryBlinkFace(faces: List<BlinkFaceObservation>): BlinkFaceObservation? =
    faces.maxByOrNull { it.area }

/**
 * 纯 Kotlin 的眨眼判定状态机，不依赖 Android / CameraX / MediaPipe，便于单测。
 *
 * v1 规则（用户已确认）：
 * - 任意一次「睁 → 闭 → 睁」都算眨眼，闭眼过程必须双眼同时越过闭合阈值；
 * - 双眼都回落到睁开阈值后才在睁眼瞬间触发；
 * - 必须先在画面里观测到睁眼（[Phase.UNKNOWN] 不会凭空触发）；
 * - 单眼闭合、单眼被遮挡、分数非法都不触发；
 * - 人脸丢失时重置阶段，但保留冷却计时；
 * - 每次触发后冷却 [cooldownMs]，防止长闭眼或尾帧被拆成多次。
 */
class BlinkDetector(
    private val closedThreshold: Float = DEFAULT_CLOSED_THRESHOLD,
    private val openThreshold: Float = DEFAULT_OPEN_THRESHOLD,
    private val cooldownMs: Long = DEFAULT_COOLDOWN_MS,
) {
    init {
        require(closedThreshold > openThreshold) {
            "closedThreshold must be greater than openThreshold"
        }
        require(cooldownMs >= 0) { "cooldownMs must not be negative" }
    }

    private enum class Phase {
        UNKNOWN,
        OPEN,
        CLOSED,
    }

    private var phase = Phase.UNKNOWN
    private var lastTriggerAtMs: Long? = null

    /**
     * 喂入一帧双眼分数，返回这一帧是否应触发一次翻页。
     *
     * [nowMs] 必须是单调时钟（毫秒）。
     */
    fun onEyes(nowMs: Long, scores: BlinkEyeScores): Boolean {
        val left = scores.left.coerceIn(0f, 1f)
        val right = scores.right.coerceIn(0f, 1f)
        if (!scores.left.isFinite() || !scores.right.isFinite()) {
            onFaceLost()
            return false
        }
        val bothClosed = left >= closedThreshold && right >= closedThreshold
        val bothOpen = left <= openThreshold && right <= openThreshold
        return when (phase) {
            Phase.UNKNOWN -> {
                if (bothOpen) phase = Phase.OPEN
                false
            }

            Phase.OPEN -> {
                if (bothClosed) phase = Phase.CLOSED
                false
            }

            Phase.CLOSED -> {
                if (!bothOpen) {
                    false
                } else {
                    phase = Phase.OPEN
                    val last = lastTriggerAtMs
                    if (last == null || nowMs - last >= cooldownMs) {
                        lastTriggerAtMs = nowMs
                        true
                    } else {
                        false
                    }
                }
            }
        }
    }

    /** 人脸丢失：取消进行中的闭合判定，冷却计时保留。 */
    fun onFaceLost() {
        phase = Phase.UNKNOWN
    }

    /** 停止检测：清空阶段与冷却。 */
    fun reset() {
        phase = Phase.UNKNOWN
        lastTriggerAtMs = null
    }

    companion object {
        const val DEFAULT_CLOSED_THRESHOLD = 0.5f
        // MediaPipe 官方 portrait 测试图的睁眼分数约 0.26～0.30，睁开阈值留出余量，
        // 避免睁眼分数贴近阈值造成闭眼后无法回到 OPEN。
        const val DEFAULT_OPEN_THRESHOLD = 0.4f
        const val DEFAULT_COOLDOWN_MS = 1_500L
    }
}

/** 把多张人脸观测收敛成主脸并喂给 [BlinkDetector]。 */
class BlinkFrameProcessor(
    private val detector: BlinkDetector = BlinkDetector(),
) {
    fun onFaces(nowMs: Long, faces: List<BlinkFaceObservation>): Boolean {
        val primary = selectPrimaryBlinkFace(faces)
        if (primary == null) {
            detector.onFaceLost()
            return false
        }
        return detector.onEyes(
            nowMs = nowMs,
            scores = BlinkEyeScores(primary.leftBlink, primary.rightBlink),
        )
    }

    fun onFaceLost() = detector.onFaceLost()

    fun reset() = detector.reset()
}
