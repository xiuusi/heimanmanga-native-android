package io.xiuusi.heimanmanga.ui.reader.blink

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Matrix
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import android.util.Size
import androidx.camera.core.Camera
import androidx.camera.core.CameraSelector
import androidx.camera.core.CameraState
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import androidx.camera.core.resolutionselector.ResolutionSelector
import androidx.camera.core.resolutionselector.ResolutionStrategy
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.Observer
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.google.mediapipe.framework.image.BitmapImageBuilder
import com.google.mediapipe.tasks.components.containers.Category
import com.google.mediapipe.tasks.components.containers.NormalizedLandmark
import com.google.mediapipe.tasks.core.BaseOptions
import com.google.mediapipe.tasks.core.Delegate
import com.google.mediapipe.tasks.vision.core.RunningMode
import com.google.mediapipe.tasks.vision.facelandmarker.FaceLandmarker
import com.google.mediapipe.tasks.vision.facelandmarker.FaceLandmarkerResult
import io.xiuusi.heimanmanga.BuildConfig
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

enum class BlinkCameraStatus {
    STOPPED,
    STARTING,
    RUNNING,
    UNAVAILABLE,
}

data class BlinkCameraState(
    val status: BlinkCameraStatus = BlinkCameraStatus.STOPPED,
    val message: String? = null,
)

fun blinkIndicatorState(
    enabled: Boolean,
    permissionGranted: Boolean,
    cameraState: BlinkCameraState,
    readingDirectionSupported: Boolean = true,
): BlinkIndicatorState = when {
    !enabled || !readingDirectionSupported -> BlinkIndicatorState.Hidden
    !permissionGranted -> BlinkIndicatorState.Unavailable("未授予相机权限")
    cameraState.status == BlinkCameraStatus.UNAVAILABLE ->
        BlinkIndicatorState.Unavailable(cameraState.message ?: "前置摄像头不可用")
    else -> BlinkIndicatorState.Active
}

/**
 * 阅读器内的眨眼相机会话：前置 CameraX ImageAnalysis + MediaPipe Face Landmarker。
 *
 * - 仅分析帧，不创建 Preview，不保存、不上传任何画面；
 * - 无脸时降频到 [NO_FACE_INTERVAL_MS]，看到脸后提高到 [FACE_INTERVAL_MS]；
 * - 通过 [BlinkFrameProcessor] 产出触发事件，交给调用方决定是否翻页。
 */
class BlinkCameraSession(
    context: Context,
    private val lifecycleOwner: LifecycleOwner,
    private val onTrigger: () -> Unit,
    private val onState: (BlinkCameraState) -> Unit,
    private val delegate: Delegate = Delegate.CPU,
) {
    private val appContext = context.applicationContext
    private val mainHandler = Handler(Looper.getMainLooper())
    private val analysisExecutor: ExecutorService = Executors.newSingleThreadExecutor()
    private val frameProcessor = BlinkFrameProcessor()
    private val busy = AtomicBoolean(false)

    @Volatile private var closed = false
    @Volatile private var lastFrameHadFace = false
    @Volatile private var lastAnalyzeAtMs = 0L
    @Volatile private var engineErrored = false
    @Volatile private var resultLogAtMs = 0L
    @Volatile private var resultCount = 0
    @Volatile private var active = lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)
    private val lifecycleObserver = LifecycleEventObserver { _, event ->
        when (event) {
            Lifecycle.Event.ON_START -> {
                active = true
                frameProcessor.onFaceLost()
                busy.set(false)
                lastFrameHadFace = false
                lastAnalyzeAtMs = 0L
            }

            Lifecycle.Event.ON_STOP -> {
                active = false
                frameProcessor.onFaceLost()
                busy.set(false)
            }

            else -> Unit
        }
    }
    private var faceLandmarker: FaceLandmarker? = null
    private var cameraProvider: ProcessCameraProvider? = null
    private var analysis: ImageAnalysis? = null
    private var observedCamera: Camera? = null
    private var cameraStateObserver: Observer<CameraState>? = null

    fun start() {
        if (BuildConfig.DEBUG) Log.d(TAG, "start delegate=$delegate")
        publish(BlinkCameraState(BlinkCameraStatus.STARTING))
        lifecycleOwner.lifecycle.addObserver(lifecycleObserver)
        analysisExecutor.execute {
            try {
                val landmarker = createFaceLandmarker()
                if (closed) {
                    landmarker.close()
                    return@execute
                }
                faceLandmarker = landmarker
                if (BuildConfig.DEBUG) Log.d(TAG, "FaceLandmarker ready")
                mainHandler.post { bindCamera() }
            } catch (error: Throwable) {
                Log.w(TAG, "Unable to create FaceLandmarker", error)
                publish(BlinkCameraState(BlinkCameraStatus.UNAVAILABLE, "人脸检测模型加载失败"))
            }
        }
    }

    fun close() {
        if (closed) return
        closed = true
        active = false
        runCatching { lifecycleOwner.lifecycle.removeObserver(lifecycleObserver) }
        runCatching {
            observedCamera?.let { camera ->
                cameraStateObserver?.let { camera.cameraInfo.cameraState.removeObserver(it) }
            }
            analysis?.clearAnalyzer()
            cameraProvider?.unbindAll()
        }
        observedCamera = null
        cameraStateObserver = null
        analysis = null
        cameraProvider = null
        analysisExecutor.execute {
            runCatching { faceLandmarker?.close() }
            faceLandmarker = null
        }
        analysisExecutor.shutdown()
    }

    private fun createFaceLandmarker(): FaceLandmarker {
        val baseOptions = BaseOptions.builder()
            .setModelAssetPath(MODEL_ASSET)
            .setDelegate(delegate)
            .build()
        val options = FaceLandmarker.FaceLandmarkerOptions.builder()
            .setBaseOptions(baseOptions)
            .setRunningMode(RunningMode.LIVE_STREAM)
            .setNumFaces(MAX_FACES)
            .setMinFaceDetectionConfidence(MIN_FACE_CONFIDENCE)
            .setMinFacePresenceConfidence(MIN_FACE_CONFIDENCE)
            .setMinTrackingConfidence(MIN_FACE_CONFIDENCE)
            .setOutputFaceBlendshapes(true)
            .setResultListener { result, _ -> onResult(result) }
            .setErrorListener { error -> onEngineError(error) }
            .build()
        return FaceLandmarker.createFromOptions(appContext, options)
    }

    private fun bindCamera() {
        if (closed) return
        val providerFuture = ProcessCameraProvider.getInstance(appContext)
        providerFuture.addListener(
            {
                try {
                    if (closed) return@addListener
                    val provider = providerFuture.get()
                    cameraProvider = provider
                    if (!provider.hasCamera(CameraSelector.DEFAULT_FRONT_CAMERA)) {
                        publish(
                            BlinkCameraState(
                                BlinkCameraStatus.UNAVAILABLE,
                                "未找到可用的前置摄像头",
                            ),
                        )
                        return@addListener
                    }
                    val imageAnalysis = ImageAnalysis.Builder()
                        .setBackpressureStrategy(ImageAnalysis.STRATEGY_KEEP_ONLY_LATEST)
                        .setResolutionSelector(
                            ResolutionSelector.Builder()
                                .setResolutionStrategy(
                                    ResolutionStrategy(
                                        Size(ANALYSIS_WIDTH, ANALYSIS_HEIGHT),
                                        ResolutionStrategy.FALLBACK_RULE_CLOSEST_HIGHER_THEN_LOWER,
                                    ),
                                )
                                .build(),
                        )
                        .build()
                    imageAnalysis.setAnalyzer(analysisExecutor, ::analyze)
                    analysis = imageAnalysis
                    provider.unbindAll()
                    val camera = provider.bindToLifecycle(
                        lifecycleOwner,
                        CameraSelector.DEFAULT_FRONT_CAMERA,
                        imageAnalysis,
                    )
                    observedCamera = camera
                    observeCameraState(camera)
                    if (BuildConfig.DEBUG) Log.d(TAG, "front camera bound")
                    publish(BlinkCameraState(BlinkCameraStatus.RUNNING))
                } catch (error: Throwable) {
                    Log.w(TAG, "Unable to bind front camera", error)
                    publish(
                        BlinkCameraState(
                            BlinkCameraStatus.UNAVAILABLE,
                            "前置摄像头启动失败",
                        ),
                    )
                }
            },
            ContextCompat.getMainExecutor(appContext),
        )
    }

    private fun observeCameraState(camera: Camera) {
        val observer = Observer<CameraState> { state ->
            if (closed) return@Observer
            val code = state.error?.code ?: 0
            if (code != 0) {
                publish(
                    BlinkCameraState(
                        BlinkCameraStatus.UNAVAILABLE,
                        cameraErrorMessage(code),
                    ),
                )
            } else if (state.type == CameraState.Type.OPEN) {
                publish(BlinkCameraState(BlinkCameraStatus.RUNNING))
            }
        }
        cameraStateObserver = observer
        camera.cameraInfo.cameraState.observe(lifecycleOwner, observer)
    }

    private fun analyze(image: ImageProxy) {
        val landmarker = faceLandmarker
        if (landmarker == null || closed || busy.get()) {
            image.close()
            return
        }
        val nowMs = SystemClock.elapsedRealtime()
        val frameIntervalMs = if (lastFrameHadFace) FACE_INTERVAL_MS else NO_FACE_INTERVAL_MS
        if (nowMs - lastAnalyzeAtMs < frameIntervalMs) {
            image.close()
            return
        }
        lastAnalyzeAtMs = nowMs
        val rotationDegrees = image.imageInfo.rotationDegrees
        val bitmap = try {
            image.toBitmap()
        } catch (error: Throwable) {
            Log.w(TAG, "Unable to convert camera frame", error)
            null
        } finally {
            image.close()
        }
        if (bitmap == null) return
        val upright = rotate(bitmap, rotationDegrees)
        if (!busy.compareAndSet(false, true)) {
            upright.recycle()
            return
        }
        try {
            landmarker.detectAsync(BitmapImageBuilder(upright).build(), nowMs)
        } catch (error: Throwable) {
            busy.set(false)
            upright.recycle()
            Log.w(TAG, "FaceLandmarker detectAsync failed", error)
            publish(BlinkCameraState(BlinkCameraStatus.UNAVAILABLE, "人脸检测失败"))
        }
    }

    private fun onResult(result: FaceLandmarkerResult) {
        try {
            val landmarks = result.faceLandmarks()
            val blendshapes = result.faceBlendshapes().orElse(null)
            val observations = ArrayList<BlinkFaceObservation>(landmarks.size)
            if (blendshapes != null) {
                for (index in landmarks.indices) {
                    val shapes = blendshapes.getOrNull(index) ?: continue
                    val left = blinkScore(shapes, "eyeBlinkLeft") ?: continue
                    val right = blinkScore(shapes, "eyeBlinkRight") ?: continue
                    observations += BlinkFaceObservation(
                        leftBlink = left,
                        rightBlink = right,
                        area = faceArea(landmarks[index]),
                    )
                }
            }
            lastFrameHadFace = landmarks.isNotEmpty()
            val nowMs = SystemClock.elapsedRealtime()
            resultCount++
            if (nowMs - resultLogAtMs >= RESULT_LOG_INTERVAL_MS) {
                if (BuildConfig.DEBUG) Log.d(TAG, "results=$resultCount faces=${landmarks.size} in 5s")
                resultLogAtMs = nowMs
                resultCount = 0
            }
            val trigger = frameProcessor.onFaces(nowMs, observations)
            busy.set(false)
            if (trigger && active && !closed) {
                if (BuildConfig.DEBUG) Log.d(TAG, "blink trigger")
                mainHandler.post {
                    if (!closed && active) onTrigger()
                }
            }
            if (engineErrored) {
                engineErrored = false
                publish(BlinkCameraState(BlinkCameraStatus.RUNNING))
            }
        } catch (error: Throwable) {
            busy.set(false)
            lastFrameHadFace = false
            Log.w(TAG, "Unable to process FaceLandmarker result", error)
        }
    }

    private fun onEngineError(error: RuntimeException) {
        busy.set(false)
        lastFrameHadFace = false
        frameProcessor.onFaceLost()
        engineErrored = true
        Log.w(TAG, "FaceLandmarker error", error)
        publish(BlinkCameraState(BlinkCameraStatus.UNAVAILABLE, "人脸检测引擎出错"))
    }

    private fun publish(state: BlinkCameraState) {
        if (closed) return
        if (Looper.myLooper() == Looper.getMainLooper()) {
            onState(state)
        } else {
            mainHandler.post { if (!closed) onState(state) }
        }
    }

    private fun blinkScore(categories: List<Category>, name: String): Float? =
        categories.firstOrNull { it.categoryName() == name }?.score()?.takeIf { it.isFinite() }

    private fun faceArea(landmarks: List<NormalizedLandmark>): Float {
        if (landmarks.isEmpty()) return 0f
        var minX = Float.MAX_VALUE
        var minY = Float.MAX_VALUE
        var maxX = -Float.MAX_VALUE
        var maxY = -Float.MAX_VALUE
        for (landmark in landmarks) {
            minX = minOf(minX, landmark.x())
            minY = minOf(minY, landmark.y())
            maxX = maxOf(maxX, landmark.x())
            maxY = maxOf(maxY, landmark.y())
        }
        val width = (maxX - minX).coerceAtLeast(0f)
        val height = (maxY - minY).coerceAtLeast(0f)
        return width * height
    }

    private fun rotate(source: Bitmap, degrees: Int): Bitmap {
        val normalized = ((degrees % 360) + 360) % 360
        if (normalized == 0) return source
        val matrix = Matrix().apply { postRotate(normalized.toFloat()) }
        val rotated = Bitmap.createBitmap(source, 0, 0, source.width, source.height, matrix, true)
        if (rotated !== source) source.recycle()
        return rotated
    }

    private fun cameraErrorMessage(code: Int): String = when (code) {
        CameraState.ERROR_CAMERA_IN_USE, CameraState.ERROR_MAX_CAMERAS_IN_USE ->
            "前置摄像头被其它应用占用"

        CameraState.ERROR_CAMERA_DISABLED, CameraState.ERROR_DO_NOT_DISTURB_MODE_ENABLED ->
            "系统已禁用相机"

        CameraState.ERROR_CAMERA_REMOVED, CameraState.ERROR_CAMERA_FATAL_ERROR ->
            "前置摄像头不可用"

        else -> "前置摄像头不可用"
    }

    private companion object {
        const val TAG = "BlinkCamera"
        const val MODEL_ASSET = "face_landmarker.task"
        const val MAX_FACES = 3
        const val MIN_FACE_CONFIDENCE = 0.5f
        const val ANALYSIS_WIDTH = 320
        const val ANALYSIS_HEIGHT = 240
        const val FACE_INTERVAL_MS = 66L
        const val NO_FACE_INTERVAL_MS = 200L
        const val RESULT_LOG_INTERVAL_MS = 5_000L
    }
}

/**
 * 把相机会话接到 Compose 生命周期。仅在 [enabled] 为 true 时启动；
 * 离开组合（离开阅读器或关闭开关）时释放相机与模型。
 */
@Composable
fun rememberBlinkCameraState(
    enabled: Boolean,
    retryKey: Int,
    onTrigger: () -> Unit,
): BlinkCameraState {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val currentOnTrigger by rememberUpdatedState(onTrigger)
    var state by remember {
        mutableStateOf(BlinkCameraState(BlinkCameraStatus.STOPPED))
    }
    DisposableEffect(enabled, retryKey, lifecycleOwner) {
        if (!enabled) {
            state = BlinkCameraState(BlinkCameraStatus.STOPPED)
            onDispose { }
        } else {
            state = BlinkCameraState(BlinkCameraStatus.STARTING)
            val session = BlinkCameraSession(
                context = context,
                lifecycleOwner = lifecycleOwner,
                onTrigger = { currentOnTrigger() },
                onState = { next -> state = next },
            )
            session.start()
            onDispose {
                session.close()
                state = BlinkCameraState(BlinkCameraStatus.STOPPED)
            }
        }
    }
    return state
}
