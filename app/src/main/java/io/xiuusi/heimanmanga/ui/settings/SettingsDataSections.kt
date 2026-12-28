package io.xiuusi.heimanmanga.ui.settings

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.xiuusi.heimanmanga.data.model.ReadingStats
import kotlin.math.roundToInt

@Composable
fun SettingsDataSections(
    viewModel: SettingsViewModel?,
    onAboutClick: () -> Unit,
    onHistoryClick: (() -> Unit)? = null,
) {
    SettingsCardSection("通用") {
        SettingsActionRow(
            title = "关于应用",
            summary = "版本信息、项目链接和开源许可证",
            testTag = "about_entry",
            onClick = onAboutClick,
            trailing = {
                Icon(
                    Icons.AutoMirrored.Outlined.KeyboardArrowRight,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            },
        )
        if (viewModel != null) {
            HorizontalDivider()
            UpdateRow(viewModel)
        }
    }
    if (viewModel == null) return

    val state by viewModel.uiState.collectAsStateWithLifecycle()
    SettingsCardSection("阅读统计") {
        ReadingStatsContent(
            state = state,
            onRetry = { viewModel.refreshStats() },
        )
    }
    SettingsCardSection("数据管理") {
        var showClearHistory by remember { mutableStateOf(false) }
        var showClearCache by remember { mutableStateOf(false) }
        if (onHistoryClick != null) {
            SettingsActionRow(
                title = "阅读历史",
                summary = "查看与管理最近阅读的漫画与进度",
                testTag = "history_entry",
                onClick = onHistoryClick,
                trailing = {
                    Icon(
                        Icons.AutoMirrored.Outlined.KeyboardArrowRight,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                },
            )
            HorizontalDivider()
        }
        SettingsActionRow(
            title = "清除阅读历史",
            summary = "删除阅读进度与统计数据，收藏会保留",
            testTag = "clear_history_entry",
            enabled = !state.clearingHistory,
            destructive = true,
            onClick = { showClearHistory = true },
            trailing = {
                if (state.clearingHistory) {
                    CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                }
            },
        )
        HorizontalDivider()
        SettingsActionRow(
            title = "清除图片缓存",
            summary = when {
                state.clearingCache -> "正在清理内存与磁盘缓存…"
                state.cacheError -> "缓存大小查询失败，点按重试"
                state.cacheLoading -> "正在计算磁盘缓存…"
                state.cacheInfo != null ->
                    "磁盘 ${formatBytes(state.cacheInfo!!.sizeBytes)} / 上限 ${formatBytes(state.cacheInfo!!.maxSizeBytes)}"
                else -> "查看并释放图片缓存空间"
            },
            testTag = "clear_image_cache_entry",
            enabled = !state.clearingCache && !state.cacheLoading,
            destructive = true,
            onClick = {
                if (state.cacheError) viewModel.refreshCacheInfo() else showClearCache = true
            },
            trailing = {
                when {
                    state.clearingCache || state.cacheLoading -> CircularProgressIndicator(
                        modifier = Modifier.size(20.dp),
                        strokeWidth = 2.dp,
                    )
                    state.cacheError -> Text("重试", color = MaterialTheme.colorScheme.primary)
                    state.cacheInfo != null -> Text(formatBytes(state.cacheInfo!!.sizeBytes))
                }
            },
        )

        if (showClearHistory) {
            ConfirmDialog(
                title = "清除阅读历史",
                message = "将删除所有阅读进度与统计数据，此操作不可撤销；收藏不会删除。",
                confirmLabel = "清除",
                onDismiss = { showClearHistory = false },
                onConfirm = {
                    showClearHistory = false
                    viewModel.clearHistory()
                },
            )
        }
        if (showClearCache) {
            ConfirmDialog(
                title = "清除图片缓存",
                message = "将清除 Coil 内存与磁盘中的封面和章节图片，之后浏览时需要重新下载。",
                confirmLabel = "清除",
                onDismiss = { showClearCache = false },
                onConfirm = {
                    showClearCache = false
                    viewModel.clearImageCache()
                },
            )
        }
    }

    val release = state.availableRelease
    if (state.updateDialogVisible && release != null) {
        val context = LocalContext.current
        AlertDialog(
            onDismissRequest = viewModel::dismissUpdateDialog,
            title = { Text("发现原生新版本") },
            text = { Text("最新版本 ${release.version}，可前往 GitHub 下载。") },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.dismissUpdateDialog()
                        try {
                            context.startActivity(
                                Intent(Intent.ACTION_VIEW, Uri.parse(release.htmlUrl)),
                            )
                        } catch (_: Exception) {
                            viewModel.showNotice("无法打开下载页，请稍后重试")
                        }
                    },
                ) { Text("前往 GitHub") }
            },
            dismissButton = {
                TextButton(onClick = viewModel::dismissUpdateDialog) { Text("稍后") }
            },
        )
    }
}

@Composable
fun SettingsNoticeHost(viewModel: SettingsViewModel) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val hostState = remember { SnackbarHostState() }
    LaunchedEffect(state.notice) {
        val notice = state.notice ?: return@LaunchedEffect
        hostState.showSnackbar(notice)
        viewModel.consumeNotice()
    }
    SnackbarHost(hostState)
}

@Composable
private fun UpdateRow(viewModel: SettingsViewModel) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val secondaryStatus = when (state.updatePhase) {
        UpdatePhase.NO_NATIVE_RELEASE -> "暂无原生版本发布"
        UpdatePhase.UP_TO_DATE -> "已是最新原生版本"
        UpdatePhase.FAILED -> "检查失败，请重试"
        UpdatePhase.UPDATE_AVAILABLE -> "发现原生新版本 ${state.availableRelease?.version.orEmpty()}"
        else -> null
    }
    SettingsActionRow(
        title = "检查更新",
        summary = buildString {
            append("当前原生版本 ${viewModel.currentVersionLabel()}")
            if (secondaryStatus != null) append("\n$secondaryStatus")
        },
        testTag = "check_update_entry",
        enabled = state.updatePhase != UpdatePhase.CHECKING,
        onClick = {
            if (state.updatePhase == UpdatePhase.UPDATE_AVAILABLE) {
                viewModel.showUpdateDialog()
            } else {
                viewModel.checkForUpdates()
            }
        },
        trailing = {
            when (state.updatePhase) {
                UpdatePhase.CHECKING -> CircularProgressIndicator(
                    modifier = Modifier.size(20.dp).testTag("update_checking"),
                    strokeWidth = 2.dp,
                )
                UpdatePhase.FAILED -> Text(
                    "重试",
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.testTag("update_retry"),
                )
                UpdatePhase.UP_TO_DATE -> Text("已是最新")
                UpdatePhase.NO_NATIVE_RELEASE -> Text("暂无发布")
                UpdatePhase.UPDATE_AVAILABLE -> Text(
                    "有新版本",
                    color = MaterialTheme.colorScheme.primary,
                )
                UpdatePhase.IDLE -> Icon(
                    Icons.AutoMirrored.Outlined.KeyboardArrowRight,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        },
    )
}

@Composable
private fun ReadingStatsContent(state: SettingsUiState, onRetry: () -> Unit) {
    Box(
        modifier = Modifier.fillMaxWidth().heightIn(min = 88.dp).testTag("reading_stats"),
        contentAlignment = Alignment.Center,
    ) {
        when {
            state.statsLoading -> StatsSkeleton()
            state.statsError -> Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.padding(16.dp),
            ) {
                Icon(Icons.Outlined.ErrorOutline, contentDescription = null)
                Text("统计加载失败", modifier = Modifier.padding(top = 4.dp))
                TextButton(onClick = onRetry, modifier = Modifier.testTag("stats_retry")) {
                    Text("重试")
                }
            }
            state.stats == null || state.stats.isEmpty() -> Text(
                "暂无阅读数据\n开始阅读漫画后，这里会显示阅读统计",
                textAlign = TextAlign.Center,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(16.dp).testTag("stats_empty"),
            )
            else -> StatsValues(state.stats)
        }
    }
}

@Composable
private fun StatsSkeleton() {
    Row(
        modifier = Modifier.fillMaxWidth().padding(16.dp),
        horizontalArrangement = Arrangement.SpaceAround,
    ) {
        repeat(3) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Box(
                    Modifier.size(width = 40.dp, height = 24.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant),
                )
                Spacer(Modifier.height(8.dp))
                Box(
                    Modifier.size(width = 64.dp, height = 12.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant),
                )
            }
        }
    }
}

@Composable
private fun StatsValues(stats: ReadingStats) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(16.dp).testTag("stats_values"),
        horizontalArrangement = Arrangement.SpaceAround,
    ) {
        StatValue(stats.totalManga.toString(), "阅读漫画", Modifier.weight(1f))
        StatValue(stats.totalPagesReached.toString(), "已读页数", Modifier.weight(1f))
        StatValue("${(stats.averageProgress * 100).roundToInt()}%", "平均进度", Modifier.weight(1f))
    }
}

@Composable
private fun StatValue(value: String, label: String, modifier: Modifier = Modifier) {
    Column(modifier = modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, style = MaterialTheme.typography.titleLarge, maxLines = 1)
        Text(
            label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}

private fun ReadingStats?.isEmpty(): Boolean =
    this == null || (totalManga == 0 && totalPagesReached == 0L && averageProgress == 0.0)

@Composable
private fun SettingsActionRow(
    title: String,
    summary: String,
    testTag: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    destructive: Boolean = false,
    trailing: @Composable () -> Unit = {},
) {
    Row(
        modifier = modifier.fillMaxWidth()
            .clickable(enabled = enabled, onClick = onClick)
            .testTag(testTag)
            .padding(16.dp)
            .heightIn(min = 56.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                title,
                style = MaterialTheme.typography.bodyLarge,
                color = if (destructive) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
            )
            Text(
                summary,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 4.dp),
            )
        }
        Spacer(Modifier.width(16.dp))
        trailing()
    }
}

@Composable
private fun ConfirmDialog(
    title: String,
    message: String,
    confirmLabel: String,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Text(message) },
        confirmButton = {
            Button(
                onClick = onConfirm,
                colors = androidx.compose.material3.ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.error,
                    contentColor = MaterialTheme.colorScheme.onError,
                ),
            ) { Text(confirmLabel) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } },
    )
}
