package ru.n08i40k.recap.core.report

import java.time.ZoneId

internal class RelationRules(
    period: RecapPeriod,
    zone: ZoneId,
    private val isComplete: Boolean
) {
    private companion object {
        const val FADED_MIN_MESSAGES = 50
        const val FADED_REST_SHARE = 0.05

        const val RETURN_PAUSE_SECONDS = 60 * 24 * 60 * 60
        const val RETURN_MIN_MESSAGES = 20
    }

    private val start = period.start.atStartOfDay(zone).toEpochSecond()
    private val end = period.endExclusive.atStartOfDay(zone).toEpochSecond()

    fun isFaded(dates: List<Int>): Boolean {
        if (!isComplete)
            return false

        val early = dates.count { it < start + (end - start) / 2 }
        val late = dates.count { it >= end - (end - start) / 4 }

        return early >= FADED_MIN_MESSAGES && late < early * FADED_REST_SHARE
    }

    fun isReturned(dates: List<Int>): Boolean {
        if (!isComplete)
            return false

        val resumedAt = (1 until dates.size)
            .lastOrNull { dates[it] - dates[it - 1] >= RETURN_PAUSE_SECONDS }
            ?: return false

        return dates.size - resumedAt >= RETURN_MIN_MESSAGES
    }
}