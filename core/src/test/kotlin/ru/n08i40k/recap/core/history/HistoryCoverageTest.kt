package ru.n08i40k.recap.core.history

import org.junit.Assert.assertEquals
import org.junit.Test

class HistoryCoverageTest {
    @Test
    fun gapTouchingPeriodMakesItPartial() {
        val coverage = HistoryCoverage(listOf(HistoryGap(100, 200)), isKnown = true)

        assertEquals(Coverage.PARTIAL, coverage.of(150, 300))
        assertEquals(Coverage.PARTIAL, coverage.of(120, 130))
        assertEquals(Coverage.PARTIAL, coverage.of(0, 1000))
    }

    @Test
    fun periodNextToGapIsFull() {
        val coverage = HistoryCoverage(listOf(HistoryGap(100, 200)), isKnown = true)

        assertEquals(Coverage.FULL, coverage.of(200, 300))
        assertEquals(Coverage.FULL, coverage.of(0, 100))
    }

    @Test
    fun gapsAreClippedAndMerged() {
        val coverage = HistoryCoverage(
            listOf(HistoryGap(500, 900), HistoryGap(0, 120), HistoryGap(100, 200)),
            isKnown = true
        )

        assertEquals(
            listOf(HistoryGap(50, 200), HistoryGap(500, 600)),
            coverage.gapsIn(50, 600)
        )
        assertEquals(emptyList<HistoryGap>(), coverage.gapsIn(300, 400))
    }

    @Test
    fun unknownHistoryIsOneGap() {
        val coverage = HistoryCoverage(emptyList(), isKnown = false)

        assertEquals(listOf(HistoryGap(10, 20)), coverage.gapsIn(10, 20))
    }

    @Test
    fun chatWithoutHoleRecordsIsUnknown() {
        assertEquals(Coverage.UNKNOWN, HistoryCoverage(emptyList(), isKnown = false).of(0, 100))
    }
}
