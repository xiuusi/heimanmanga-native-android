package io.xiuusi.heimanmanga.ui.settings

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.outlined.Colorize
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.xiuusi.heimanmanga.ui.theme.DEFAULT_ACCENT_COLOR

private data class ThemeColorOption(val name: String, val color: Int)

private val themeColorOptions = listOf(
    ThemeColorOption("珊瑚红", DEFAULT_ACCENT_COLOR),
    ThemeColorOption("红色", 0xFFE53935.toInt()),
    ThemeColorOption("橙色", 0xFFFF9800.toInt()),
    ThemeColorOption("琥珀黄", 0xFFFFC107.toInt()),
    ThemeColorOption("绿色", 0xFF4CAF50.toInt()),
    ThemeColorOption("青色", 0xFF00BCD4.toInt()),
    ThemeColorOption("蓝色", 0xFF2196F3.toInt()),
    ThemeColorOption("靛蓝", 0xFF3F51B5.toInt()),
    ThemeColorOption("紫色", 0xFF9C27B0.toInt()),
    ThemeColorOption("粉色", 0xFFE91E63.toInt()),
    ThemeColorOption("棕色", 0xFF795548.toInt()),
    ThemeColorOption("蓝灰", 0xFF607D8B.toInt()),
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ThemeColorPicker(
    selectedColor: Int,
    enabled: Boolean,
    onColorSelected: (Int) -> Unit,
    onMoreColors: () -> Unit,
) {
    Column(modifier = Modifier.fillMaxWidth().padding(16.dp)) {
        Text("自定义主题色", style = MaterialTheme.typography.titleSmall)
        if (!enabled) {
            Text(
                "跟随壁纸取色中，关闭动态取色后可自定义",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 8.dp),
            )
        }
        FlowRow(
            modifier = Modifier.fillMaxWidth().padding(top = 12.dp)
                .alpha(if (enabled) 1f else 0.38f),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            themeColorOptions.forEach { option ->
                val selected = selectedColor == option.color
                Box(
                    modifier = Modifier.size(48.dp)
                        .testTag("theme_color_${option.name}")
                        .semantics {
                            contentDescription = "主题色 ${option.name}"
                            this.selected = selected
                        }
                        .clickable(enabled = enabled) { onColorSelected(option.color) },
                    contentAlignment = Alignment.Center,
                ) {
                    Box(
                        modifier = Modifier.size(40.dp)
                            .background(Color(option.color), CircleShape)
                            .then(
                                if (selected) Modifier.border(
                                    BorderStroke(2.dp, MaterialTheme.colorScheme.primary),
                                    CircleShape,
                                ) else Modifier
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (selected) {
                            Icon(
                                Icons.Filled.Check,
                                contentDescription = null,
                                tint = if (Color(option.color).luminance() > 0.5f) {
                                    Color(0xFF1B1B1B)
                                } else {
                                    Color.White
                                },
                            )
                        }
                    }
                }
            }
        }
        OutlinedButton(
            onClick = onMoreColors,
            enabled = enabled,
            modifier = Modifier.padding(top = 12.dp).testTag("custom_color_button"),
        ) {
            Icon(Icons.Outlined.Colorize, contentDescription = null)
            Text("更多颜色…", modifier = Modifier.padding(start = 8.dp))
        }
    }
}
