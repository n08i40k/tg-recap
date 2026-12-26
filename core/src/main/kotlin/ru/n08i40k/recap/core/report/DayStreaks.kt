package ru.n08i40k.recap.core.report

import java.time.LocalDate

data class DayRange(
    val first: LocalDate,
    val last: LocalDate,
) {
    val days: Int
        get() = (last.toEpochDay() - first.toEpochDay() + 1).toInt()

    operator fun contains(day: LocalDate): Boolean =
        day in first..last
}

internal object DayStreaks {
    fun longestStreak(epochDays: Set<Long>): Int =
        findLongestStreak(epochDays)?.days ?: 0

    fun findLongestStreak(epochDays: Set<Long>): DayRange? {
        var longest: DayRange? = null

        for (day in epochDays.sorted()) {
            if (day - 1 in epochDays)
                continue

            var length = 1

            while (day + length in epochDays)
                length++

            if (length > (longest?.days ?: 0))
                longest = rangeOf(day, day + length - 1)
        }

        return longest
    }

    fun longestPause(epochDays: Set<Long>): Int =
        findLongestPause(epochDays)?.days ?: 0

    fun findLongestPause(epochDays: Set<Long>): DayRange? =
        epochDays.sorted()
            .zipWithNext()
            .filter { (previous, next) -> next - previous > 1 }
            .maxByOrNull { (previous, next) -> next - previous }
            ?.let { (previous, next) -> rangeOf(previous + 1, next - 1) }

    private fun rangeOf(first: Long, last: Long) =
        DayRange(LocalDate.ofEpochDay(first), LocalDate.ofEpochDay(last))
}
