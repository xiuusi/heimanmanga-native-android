package io.xiuusi.heimanmanga

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Log
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.google.mediapipe.framework.image.BitmapImageBuilder
import com.google.mediapipe.tasks.core.BaseOptions
import com.google.mediapipe.tasks.core.Delegate
import com.google.mediapipe.tasks.vision.core.RunningMode
import com.google.mediapipe.tasks.vision.facelandmarker.FaceLandmarker
import io.xiuusi.heimanmanga.ui.reader.blink.BlinkDetector
import io.xiuusi.heimanmanga.ui.reader.blink.BlinkEyeScores
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * 在真机/模拟器上直接跑 MediaPipe Face Landmarker，验证：
 * 1. 模型能从 assets 加载；
 * 2. 输出里能找到 eyeBlinkLeft / eyeBlinkRight 两个 blendshape。
 *
 * 图片来自 MediaPipe 官方测试素材 portrait.jpg（美国政府官方肖像，公有领域）；
 * portrait_closed.jpg 是基于它人工覆盖眼睑区域的合成闭眼图，仅用于验证模型分数变化方向。
 */
@RunWith(AndroidJUnit4::class)
class BlinkFaceLandmarkerTest {
    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val appContext: Context = instrumentation.targetContext
    private val testContext: Context = instrumentation.context

    @Test
    fun faceLandmarkerReportsEyeBlinkBlendshapes() {
        val landmarker = FaceLandmarker.createFromOptions(
            appContext,
            FaceLandmarker.FaceLandmarkerOptions.builder()
                .setBaseOptions(
                    BaseOptions.builder()
                        .setModelAssetPath("face_landmarker.task")
                        .setDelegate(Delegate.CPU)
                        .build(),
                )
                .setRunningMode(RunningMode.IMAGE)
                .setNumFaces(1)
                .setOutputFaceBlendshapes(true)
                .build(),
        )
        try {
            val open = eyeBlinkScores(landmarker, "portrait_open.jpg")
            val closed = eyeBlinkScores(landmarker, "portrait_closed.jpg")
            Log.i(TAG, "portrait open eyes: $open, closed eyes: $closed")
            val openScores = open ?: error("睁眼图应能检测到人脸与 eyeBlink 分数")
            val closedScores = closed ?: error("闭眼图应能检测到人脸与 eyeBlink 分数")
            assertTrue(
                "睁眼时双眼应低于默认睁开阈值 0.4：$openScores",
                openScores.first < 0.4f && openScores.second < 0.4f,
            )
            assertTrue(
                "闭眼合成图双眼应高于默认闭合阈值 0.5 并高于睁眼图（open=$openScores closed=$closedScores）",
                closedScores.first >= 0.5f &&
                    closedScores.second >= 0.5f &&
                    closedScores.first > openScores.first &&
                    closedScores.second > openScores.second,
            )
            // 用真实模型分数驱动生产用的眨眼状态机：睁 → 闭 → 睁应触发一次
            val detector = BlinkDetector()
            assertFalse(
                "先观测到睁眼不应触发",
                detector.onEyes(1_000L, BlinkEyeScores(openScores.first, openScores.second)),
            )
            assertFalse(
                "闭眼帧本身不应触发（在睁眼回落时才翻页）",
                detector.onEyes(1_100L, BlinkEyeScores(closedScores.first, closedScores.second)),
            )
            assertTrue(
                "睁眼回落应触发一次翻页",
                detector.onEyes(1_200L, BlinkEyeScores(openScores.first, openScores.second)),
            )
        } finally {
            landmarker.close()
        }
    }

    private fun eyeBlinkScores(
        landmarker: FaceLandmarker,
        assetName: String,
    ): Pair<Float, Float>? {
        val bitmap: Bitmap = testContext.assets.open(assetName).use { stream ->
            BitmapFactory.decodeStream(stream)
        }
        val result = landmarker.detect(BitmapImageBuilder(bitmap).build())
        val blendshapes = result.faceBlendshapes().orElse(null) ?: return null
        val shapes = blendshapes.firstOrNull() ?: return null
        val left = shapes.firstOrNull { it.categoryName() == "eyeBlinkLeft" }?.score()
        val right = shapes.firstOrNull { it.categoryName() == "eyeBlinkRight" }?.score()
        return if (left != null && right != null) left to right else null
    }

    private companion object {
        const val TAG = "BlinkModelTest"
    }
}
