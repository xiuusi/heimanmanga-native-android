package io.xiuusi.heimanmanga.ui.reader

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.xiuusi.heimanmanga.data.model.Chapter
import kotlin.math.roundToInt

fun Modifier.readerReadingAreaSemantics(
    page: Int,
    pageCount: Int,
    onPreviousPage: () -> Unit,
    onNextPage: () -> Unit,
    onToggleControls: () -> Unit,
): Modifier = semantics {
    contentDescription = if (page >= pageCount) {
        "阅读区，本章末尾"
    } else {
        "阅读区，第 ${page + 1} 页，共 $pageCount 页"
    }
    onClick(label = "显示或隐藏阅读控制栏") {
        onToggleControls()
        true
    }
    customActions = listOf(
        CustomAccessibilityAction("上一页") {
            onPreviousPage()
            true
        },
        CustomAccessibilityAction("下一页") {
            onNextPage()
            true
        },
    )
}

@Composable
fun ReaderProgressHairline(progress: Float, modifier: Modifier = Modifier) {
    Box(
        modifier.fillMaxWidth().height(2.dp)
            .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.18f))
            .clearAndSetSemantics {}
            .testTag("reader_progress_hairline"),
    ) {
        Box(
            Modifier.fillMaxHeight()
                .fillMaxWidth(progress.coerceIn(0f, 1f))
                .background(MaterialTheme.colorScheme.primary),
        )
    }
}

@Composable
fun ReaderResumeDialog(
    prompt: ResumeReadingPrompt,
    onRestart: () -> Unit,
    onResume: () -> Unit,
) {
    val percentage = (prompt.percentage * 1000).roundToInt() / 10.0
    val haptic = LocalHapticFeedback.current
    AlertDialog(
        onDismissRequest = {},
        title = { Text("检测到阅读进度") },
        text = {
            Text(
                "上次阅读到第 ${prompt.displayPage}/${prompt.totalPages} 页（$percentage%）\n" +
                    "是否跳转到上次阅读位置？",
            )
        },
        confirmButton = {
            Button(
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    onResume()
                },
                modifier = Modifier.testTag("reader_resume_accept"),
            ) {
                Text("跳转")
            }
        },
        dismissButton = {
            TextButton(
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    onRestart()
                },
                modifier = Modifier.testTag("reader_resume_restart"),
            ) {
                Text("从头阅读")
            }
        },
        modifier = Modifier.testTag("reader_resume_dialog"),
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReaderChapterListSheet(
    chapters: List<Chapter>,
    currentIndex: Int,
    onDismiss: () -> Unit,
    onSelect: (Int) -> Unit,
) {
    val haptic = LocalHapticFeedback.current
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        modifier = Modifier.testTag("reader_chapter_sheet"),
        containerColor = MaterialTheme.colorScheme.surfaceContainer,
    ) {
        val listState = rememberLazyListState()
        LaunchedEffect(currentIndex, chapters) {
            if (currentIndex in chapters.indices) listState.scrollToItem(currentIndex)
        }
        Column(Modifier.fillMaxWidth().navigationBarsPadding()) {
            Text(
                "章节目录 · 共 ${chapters.size} 章",
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp),
            )
            LazyColumn {
                itemsIndexed(chapters, key = { index, chapter -> "${chapter.id}_$index" }) { index, chapter ->
                    val current = index == currentIndex
                    ListItem(
                        headlineContent = {
                            Text(chapter.displayTitle, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        },
                        supportingContent = if (current) ({ Text("当前章节") }) else null,
                        trailingContent = if (current) ({
                            Icon(Icons.Outlined.Check, contentDescription = "当前章节")
                        }) else null,
                        colors = ListItemDefaults.colors(
                            containerColor = if (current) {
                                MaterialTheme.colorScheme.secondaryContainer
                            } else {
                                Color.Transparent
                            },
                        ),
                        modifier = Modifier.fillMaxWidth()
                            .clickable(onClickLabel = "阅读章节") {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                onSelect(index)
                            }
                            .testTag("reader_chapter_${chapter.id}"),
                    )
                    HorizontalDivider()
                }
            }
        }
    }
}
