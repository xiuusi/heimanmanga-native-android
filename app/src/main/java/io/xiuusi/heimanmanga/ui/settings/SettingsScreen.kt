package io.xiuusi.heimanmanga.ui.settings

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import io.xiuusi.heimanmanga.ui.theme.ThemeMode
import io.xiuusi.heimanmanga.ui.theme.ThemeSettings

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    settings: ThemeSettings,
    onSettingsChange: (ThemeSettings) -> Unit,
    onBack: () -> Unit,
    onAboutClick: () -> Unit = {},
    onHistoryClick: (() -> Unit)? = null,
    settingsViewModel: SettingsViewModel? = null,
) {
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        settingsViewModel?.refreshStats(showLoading = false)
    }
    val dynamicColorAvailable = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
    val dark = when (settings.mode) {
        ThemeMode.AUTO -> isSystemInDarkTheme()
        ThemeMode.LIGHT -> false
        ThemeMode.DARK -> true
    }
    var showCustomColor by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("设置") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "返回")
                    }
                },
            )
        },
        snackbarHost = {
            settingsViewModel?.let { SettingsNoticeHost(it) }
        },
        modifier = Modifier.testTag("settings_screen"),
    ) { padding ->
        LazyColumn(
            modifier = Modifier.padding(padding).fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            item {
                Column(
                    modifier = Modifier.widthIn(max = 680.dp).fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(20.dp),
                ) {
                    SettingsCardSection("显示") {
                        ThemeMode.entries.forEachIndexed { index, mode ->
                            ThemeModeRow(
                                mode = mode,
                                selected = settings.mode == mode,
                                onSelect = {
                                    onSettingsChange(settings.copy(mode = mode))
                                },
                            )
                            if (index < ThemeMode.entries.lastIndex) HorizontalDivider()
                        }
                        HorizontalDivider()
                        SettingsSwitchRow(
                            title = "纯黑暗色模式",
                            summary = if (dark) "OLED 屏幕更省电，黑色更深邃" else "仅深色模式生效",
                            checked = settings.pureBlack,
                            enabled = dark,
                            onCheckedChange = { enabled ->
                                onSettingsChange(settings.copy(pureBlack = enabled))
                            },
                            testTag = "pure_black_switch",
                        )
                    }
                    SettingsCardSection("主题") {
                        SettingsSwitchRow(
                            title = "跟随系统主题色",
                            summary = if (dynamicColorAvailable) {
                                "在 Android 12+ 上提取壁纸颜色"
                            } else {
                                "当前设备不支持动态取色"
                            },
                            checked = settings.dynamicColor,
                            enabled = true,
                            onCheckedChange = { enabled ->
                                onSettingsChange(settings.copy(dynamicColor = enabled))
                            },
                            testTag = "dynamic_color_switch",
                        )
                        HorizontalDivider()
                        ThemeColorPicker(
                            selectedColor = settings.accentColor,
                            enabled = !settings.dynamicColor || !dynamicColorAvailable,
                            onColorSelected = { color ->
                                onSettingsChange(settings.copy(accentColor = color))
                            },
                            onMoreColors = { showCustomColor = true },
                        )
                    }
                    SettingsDataSections(
                        viewModel = settingsViewModel,
                        onAboutClick = onAboutClick,
                        onHistoryClick = onHistoryClick,
                    )
                }
            }
        }
    }

    if (showCustomColor) {
        CustomColorSheet(
            initialColor = settings.accentColor,
            onDismiss = { showCustomColor = false },
            onApply = { color ->
                onSettingsChange(settings.copy(accentColor = color))
            },
        )
    }
}

@Composable
private fun ThemeModeRow(mode: ThemeMode, selected: Boolean, onSelect: () -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth()
            .testTag("theme_mode_${mode.name}")
            .selectable(
                selected = selected,
                enabled = true,
                role = Role.RadioButton,
                onClick = onSelect,
            )
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected = selected, onClick = null)
        Text(
            when (mode) {
                ThemeMode.AUTO -> "跟随系统"
                ThemeMode.LIGHT -> "浅色模式"
                ThemeMode.DARK -> "深色模式"
            },
            modifier = Modifier.padding(start = 12.dp),
        )
    }
}

@Composable
private fun SettingsSwitchRow(
    title: String,
    summary: String,
    checked: Boolean,
    enabled: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String,
) {
    Row(
        modifier = Modifier.fillMaxWidth().testTag(testTag).toggleable(
            value = checked,
            enabled = enabled,
            role = Role.Switch,
            onValueChange = onCheckedChange,
        ).padding(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(
                summary,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 4.dp),
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = null,
            enabled = enabled,
            modifier = Modifier.padding(start = 16.dp),
        )
    }
}

@Composable
internal fun SettingsCardSection(title: String, content: @Composable () -> Unit) {
    Column {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(start = 8.dp, bottom = 8.dp),
        )
        Card(modifier = Modifier.fillMaxWidth()) { Column { content() } }
    }
}
