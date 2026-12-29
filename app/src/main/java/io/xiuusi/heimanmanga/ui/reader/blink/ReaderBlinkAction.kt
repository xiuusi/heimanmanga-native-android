package io.xiuusi.heimanmanga.ui.reader.blink

import io.xiuusi.heimanmanga.ui.reader.ReaderUiState

enum class ReaderBlinkAction {
    NONE,
    TURN_PAGE,
}

/**
 * 眨眼触发后是否真正执行翻页。
 *
 * v1 仅在横向单页/双页生效（竖向/网漫模式暂不支持）；保护规则（用户已确认）：
 * - 设置/目录/恢复阅读/引导等阻塞弹窗、加载中和出错时丢弃触发（相机与提示照常运行）；
 * - 缩放状态或用户正在拖动/惯性滚动时忽略触发；
 * - 章节结束页不再翻页；
 * - 其余情况走现有 nextPage()。
 */
fun decideReaderBlinkAction(
    state: ReaderUiState,
    zoomed: Boolean,
    scrollInProgress: Boolean,
): ReaderBlinkAction {
    if (state.vertical) return ReaderBlinkAction.NONE
    if (state.hasBlockingDialog || state.loading || state.error != null) return ReaderBlinkAction.NONE
    if (state.imageFiles.isEmpty() || state.currentPage >= state.imageFiles.size) {
        return ReaderBlinkAction.NONE
    }
    if (zoomed || scrollInProgress) return ReaderBlinkAction.NONE
    return ReaderBlinkAction.TURN_PAGE
}
