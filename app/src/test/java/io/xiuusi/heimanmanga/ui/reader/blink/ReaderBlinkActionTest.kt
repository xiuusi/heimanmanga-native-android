package io.xiuusi.heimanmanga.ui.reader.blink

import io.xiuusi.heimanmanga.data.local.ReadingDirection
import io.xiuusi.heimanmanga.ui.reader.ReaderUiState
import io.xiuusi.heimanmanga.ui.reader.ResumeReadingPrompt
import org.junit.Assert.assertEquals
import org.junit.Test

class ReaderBlinkActionTest {
    private fun state(
        readingDirection: ReadingDirection = ReadingDirection.RIGHT_TO_LEFT,
        imageFiles: List<String> = listOf("1.jpg", "2.jpg"),
        currentPage: Int = 0,
        loading: Boolean = false,
        error: String? = null,
        settingsOpen: Boolean = false,
        chapterListOpen: Boolean = false,
        blinkGuideVisible: Boolean = false,
        resumePrompt: ResumeReadingPrompt? = null,
    ) = ReaderUiState(
        readingDirection = readingDirection,
        imageFiles = imageFiles,
        currentPage = currentPage,
        loading = loading,
        error = error,
        settingsOpen = settingsOpen,
        chapterListOpen = chapterListOpen,
        blinkGuideVisible = blinkGuideVisible,
        resumePrompt = resumePrompt,
        imagesReady = true,
    )

    @Test
    fun horizontalTurnOnlyWhenIdle() {
        assertEquals(
            ReaderBlinkAction.TURN_PAGE,
            decideReaderBlinkAction(state(), zoomed = false, scrollInProgress = false),
        )
    }

    @Test
    fun dialogsLoadingAndErrorsDropTrigger() {
        val blocked = listOf(
            state(settingsOpen = true),
            state(chapterListOpen = true),
            state(blinkGuideVisible = true),
            state(resumePrompt = ResumeReadingPrompt("c1", 1, 10)),
            state(loading = true),
            state(error = "boom"),
        )
        blocked.forEach { blockedState ->
            assertEquals(
                "阻塞状态不应翻页：$blockedState",
                ReaderBlinkAction.NONE,
                decideReaderBlinkAction(
                    state = blockedState,
                    zoomed = false,
                    scrollInProgress = false,
                ),
            )
        }
    }

    @Test
    fun zoomedOrManuallyScrollingDropsTrigger() {
        assertEquals(
            ReaderBlinkAction.NONE,
            decideReaderBlinkAction(state(), zoomed = true, scrollInProgress = false),
        )
        assertEquals(
            ReaderBlinkAction.NONE,
            decideReaderBlinkAction(state(), zoomed = false, scrollInProgress = true),
        )
    }

    @Test
    fun emptyOrChapterEndDoesNothing() {
        assertEquals(
            ReaderBlinkAction.NONE,
            decideReaderBlinkAction(
                state(imageFiles = emptyList()),
                zoomed = false,
                scrollInProgress = false,
            ),
        )
        assertEquals(
            ReaderBlinkAction.NONE,
            decideReaderBlinkAction(
                state(currentPage = 2),
                zoomed = false,
                scrollInProgress = false,
            ),
        )
    }

    @Test
    fun verticalModesAreTemporarilyUnsupported() {
        assertEquals(
            ReaderBlinkAction.NONE,
            decideReaderBlinkAction(
                state(readingDirection = ReadingDirection.VERTICAL),
                zoomed = false,
                scrollInProgress = false,
            ),
        )
        assertEquals(
            ReaderBlinkAction.NONE,
            decideReaderBlinkAction(
                state(readingDirection = ReadingDirection.WEBTOON),
                zoomed = false,
                scrollInProgress = false,
            ),
        )
    }
}
