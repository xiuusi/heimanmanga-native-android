package io.xiuusi.heimanmanga.data.repository

import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ReadingProgressWriteCoordinatorTest {
    @Test
    fun mangaDeleteOnlyInvalidatesThatManga() = runTest {
        val coordinator = ReadingProgressWriteCoordinator()
        val deleted = coordinator.snapshot("m1")
        val other = coordinator.snapshot("m2")

        coordinator.invalidateAndWrite("m1") { }

        assertNull(coordinator.write(deleted) { "stale" })
        assertEquals("valid", coordinator.write(other) { "valid" })
    }

    @Test
    fun clearAllInvalidatesEveryPendingSnapshot() = runTest {
        val coordinator = ReadingProgressWriteCoordinator()
        val first = coordinator.snapshot("m1")
        val second = coordinator.snapshot("m2")

        coordinator.invalidateAndWrite(null) { }

        assertNull(coordinator.write(first) { "stale" })
        assertNull(coordinator.write(second) { "stale" })
        assertEquals("new", coordinator.write(coordinator.snapshot("m1")) { "new" })
    }

    @Test
    fun readWaitsForCurrentWrite() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val coordinator = ReadingProgressWriteCoordinator()
        val events = mutableListOf<String>()
        launch(dispatcher) {
            coordinator.write(coordinator.snapshot("m1")) {
                delay(100)
                events += "write"
            }
        }
        runCurrent()
        launch(dispatcher) {
            coordinator.read { events += "read" }
        }
        advanceUntilIdle()

        assertEquals(listOf("write", "read"), events)
    }
}
