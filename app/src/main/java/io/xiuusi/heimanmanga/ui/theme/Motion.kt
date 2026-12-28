package io.xiuusi.heimanmanga.ui.theme

import android.content.ContentResolver
import android.content.Context
import android.database.ContentObserver
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.accessibility.AccessibilityManager
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.getSystemService
import kotlin.math.roundToInt

const val PageEnterDurationMillis = 260
const val PageExitDurationMillis = 200
const val ControlsTransitionDurationMillis = 200

val EmphasizedDecelerateEasing = CubicBezierEasing(0.16f, 1f, 0.30f, 1f)
val EmphasizedAccelerateEasing = CubicBezierEasing(0.40f, 0f, 0.20f, 1f)

@Immutable
data class MotionSettings(
    val durationScale: Float = 1f,
    val accessibilityReduceMotion: Boolean = false,
) {
    val reduceMotion: Boolean
        get() = accessibilityReduceMotion || !durationScale.isFinite() || durationScale <= 0f

    fun durationMillis(baseDurationMillis: Int): Int = scaledMotionDuration(
        baseDurationMillis = baseDurationMillis,
        durationScale = durationScale,
        accessibilityReduceMotion = accessibilityReduceMotion,
    )
}

val LocalMotionSettings = compositionLocalOf<MotionSettings?> { null }

fun scaledMotionDuration(
    baseDurationMillis: Int,
    durationScale: Float,
    accessibilityReduceMotion: Boolean = false,
): Int {
    val base = baseDurationMillis.coerceAtLeast(0)
    if (accessibilityReduceMotion || !durationScale.isFinite() || durationScale <= 0f) return 0
    return (base * durationScale).roundToInt().coerceIn(0, Int.MAX_VALUE)
}

@Composable
fun MotionProvider(content: @Composable () -> Unit) {
    CompositionLocalProvider(
        LocalMotionSettings provides rememberSystemMotionSettings(),
        content = content,
    )
}

@Composable
fun currentMotionSettings(): MotionSettings =
    LocalMotionSettings.current ?: rememberSystemMotionSettings()

@Composable
fun rememberSystemMotionSettings(): MotionSettings {
    val context = LocalContext.current
    var settings by remember { mutableStateOf(readSystemMotionSettings(context)) }
    DisposableEffect(context) {
        val resolver = context.contentResolver
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) {
                settings = readSystemMotionSettings(context)
            }
        }
        motionSettingUris().forEach { uri ->
            resolver.registerContentObserver(uri, false, observer)
        }
        settings = readSystemMotionSettings(context)
        onDispose { resolver.unregisterContentObserver(observer) }
    }
    return settings
}

@Composable
fun rememberTouchExplorationEnabled(): Boolean {
    val context = LocalContext.current
    val accessibilityManager = remember(context) { context.getSystemService<AccessibilityManager>() }
    var enabled by remember(accessibilityManager) {
        mutableStateOf(accessibilityManager.isTouchExplorationActive)
    }
    DisposableEffect(accessibilityManager) {
        if (accessibilityManager == null) return@DisposableEffect onDispose {}
        val touchListener = AccessibilityManager.TouchExplorationStateChangeListener {
            enabled = accessibilityManager.isTouchExplorationActive
        }
        val accessibilityListener = AccessibilityManager.AccessibilityStateChangeListener {
            enabled = accessibilityManager.isTouchExplorationActive
        }
        accessibilityManager.addTouchExplorationStateChangeListener(touchListener)
        accessibilityManager.addAccessibilityStateChangeListener(accessibilityListener)
        enabled = accessibilityManager.isTouchExplorationActive
        onDispose {
            accessibilityManager.removeTouchExplorationStateChangeListener(touchListener)
            accessibilityManager.removeAccessibilityStateChangeListener(accessibilityListener)
        }
    }
    return enabled
}

private val AccessibilityManager?.isTouchExplorationActive: Boolean
    get() = this?.isEnabled == true && this.isTouchExplorationEnabled

private fun readSystemMotionSettings(context: Context): MotionSettings {
    val resolver = context.contentResolver
    val animatorScale = resolver.readScale(Settings.Global.ANIMATOR_DURATION_SCALE)
    val transitionScale = resolver.readScale(Settings.Global.TRANSITION_ANIMATION_SCALE)
    return MotionSettings(durationScale = minOf(animatorScale, transitionScale))
}

private fun ContentResolver.readScale(name: String): Float =
    runCatching { Settings.Global.getFloat(this, name, 1f) }
        .getOrDefault(1f)
        .takeIf { it.isFinite() && it >= 0f }
        ?: 1f

private fun motionSettingUris(): List<Uri> = listOf(
    Settings.Global.getUriFor(Settings.Global.ANIMATOR_DURATION_SCALE),
    Settings.Global.getUriFor(Settings.Global.TRANSITION_ANIMATION_SCALE),
)
