package ru.n08i40k.recap.core.report

internal object DayStreaks {
    fun longestStreak(epochDays: Set<Long>): Int {
        var longest = 0

        for (day in epochDays) {
            if (day - 1 in epochDays)
                continue

            var length = 1

            while (day + length in epochDays)
                length++

            longest = maxOf(longest, length)
        }

        return longest
    }

    fun longestPause(epochDays: Set<Long>): Int =
        epochDays.sorted()
            .zipWithNext { previous, next -> (next - previous - 1).toInt() }
            .maxOrNull()
            ?: 0
}
