package ru.n08i40k.recap.core.history

enum class Coverage {
    FULL,
    PARTIAL,
    UNKNOWN,

    // все мои сообщения и часть чужих
    OWN,
}

data class HistoryGap(
    val fromDate: Int,
    val toDate: Int,
)

class HistoryCoverage(
    private val gaps: List<HistoryGap>,
    private val isKnown: Boolean,
) {
    fun of(fromDate: Int, toDate: Int): Coverage {
        if (gaps.any { it.fromDate < toDate && it.toDate > fromDate })
            return Coverage.PARTIAL

        if (!isKnown)
            return Coverage.UNKNOWN

        return Coverage.FULL
    }

    fun gapsIn(fromDate: Int, toDate: Int): List<HistoryGap> {
        if (!isKnown)
            return listOf(HistoryGap(fromDate, toDate))

        val merged = ArrayList<HistoryGap>()

        gaps.filter { it.fromDate <= toDate && it.toDate >= fromDate }
            .map { HistoryGap(maxOf(it.fromDate, fromDate), minOf(it.toDate, toDate)) }
            .sortedBy { it.fromDate }
            .forEach { gap ->
                val last = merged.lastOrNull()

                if (last == null || gap.fromDate > last.toDate)
                    merged.add(gap)
                else
                    merged[merged.lastIndex] = last.copy(toDate = maxOf(last.toDate, gap.toDate))
            }

        return merged
    }
}
