package io.xiuusi.heimanmanga.ui.settings

import androidx.core.graphics.ColorUtils as AndroidColor
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import io.xiuusi.heimanmanga.ui.theme.DEFAULT_ACCENT_COLOR

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CustomColorSheet(
    initialColor: Int,
    onDismiss: () -> Unit,
    onApply: (Int) -> Unit,
) {
    val initialHsl = remember(initialColor) {
        FloatArray(3).also { AndroidColor.colorToHSL(initialColor, it) }
    }
    var hue by remember(initialColor) { mutableFloatStateOf(initialHsl[0]) }
    var lightness by remember(initialColor) {
        mutableFloatStateOf(initialHsl[2].coerceIn(0.2f, 0.8f))
    }
    val saturation = initialHsl[1]
    val currentColor = AndroidColor.HSLToColor(floatArrayOf(hue, saturation, lightness))
    val previewColor = Color(currentColor)

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        modifier = Modifier.testTag("custom_color_sheet"),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().navigationBarsPadding()
                .padding(horizontal = 24.dp, vertical = 12.dp),
        ) {
            Text("自定义主题色", style = MaterialTheme.typography.titleLarge)
            Box(
                modifier = Modifier.fillMaxWidth().padding(top = 20.dp).height(56.dp)
                    .background(previewColor, RoundedCornerShape(12.dp))
                    .border(
                        1.dp,
                        MaterialTheme.colorScheme.outlineVariant,
                        RoundedCornerShape(12.dp),
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    colorHex(currentColor),
                    color = if (previewColor.luminance() > 0.5f) Color(0xFF1B1B1B) else Color.White,
                    style = MaterialTheme.typography.labelLarge,
                )
            }
            Text(
                "色相",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 20.dp),
            )
            Slider(
                value = hue,
                onValueChange = { hue = it },
                valueRange = 0f..360f,
                modifier = Modifier.testTag("custom_hue_slider"),
            )
            Text("明度", color = MaterialTheme.colorScheme.onSurfaceVariant)
            Slider(
                value = lightness,
                onValueChange = { lightness = it },
                valueRange = 0.2f..0.8f,
                modifier = Modifier.testTag("custom_lightness_slider"),
            )
            Row(modifier = Modifier.fillMaxWidth().padding(top = 12.dp)) {
                TextButton(onClick = {
                    onApply(DEFAULT_ACCENT_COLOR)
                    onDismiss()
                }) {
                    Text("恢复默认")
                }
                Spacer(Modifier.weight(1f))
                TextButton(onClick = onDismiss) { Text("取消") }
                Button(
                    onClick = {
                        onApply(currentColor)
                        onDismiss()
                    },
                    modifier = Modifier.testTag("apply_custom_color"),
                ) {
                    Text("应用")
                }
            }
        }
    }
}

private fun colorHex(color: Int): String = String.format("#%06X", color and 0xFFFFFF)
