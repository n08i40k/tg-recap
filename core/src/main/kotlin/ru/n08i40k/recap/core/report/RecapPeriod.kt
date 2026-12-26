package ru.n08i40k.recap.core.report

import java.time.LocalDate
import java.time.Month
import java.time.temporal.ChronoUnit

data class RecapPeriod(
    val start: LocalDate,
    val endExclusive: LocalDate,
) {
    companion object {
        // первые сообщения в Telegram появились в августе 2013
        val ALL_TIME = RecapPeriod(LocalDate.of(2013, 8, 1), LocalDate.of(9999, 1, 1))

        fun ofYear(year: Int) =
            RecapPeriod(LocalDate.of(year, 1, 1), LocalDate.of(year + 1, 1, 1))

        fun ofMonth(year: Int, month: Int) =
            LocalDate.of(year, month, 1)
                .let { RecapPeriod(it, it.plusMonths(1)) }

        fun allTime(firstDay: LocalDate, today: LocalDate) =
            RecapPeriod(firstDay.withDayOfMonth(1), today.plusDays(1))

        // в январе итоги подводят за прошлый год
        fun default(today: LocalDate) =
            ofYear(
                if (today.month == Month.JANUARY)
                    today.year - 1
                else
                    today.year
            )
    }

    fun clipTo(today: LocalDate): RecapPeriod =
        copy(endExclusive = minOf(endExclusive, today.plusDays(1)))

    // незаконченный период сравнивается с той же частью прошлого
    fun previous(today: LocalDate): RecapPeriod {
        val months = ChronoUnit.MONTHS.between(start, endExclusive).coerceAtLeast(1)
        val elapsedEnd = clipTo(today).endExclusive

        return RecapPeriod(start.minusMonths(months), elapsedEnd.minusMonths(months))
    }

    val days: Int
        get() = ChronoUnit.DAYS.between(start, endExclusive).toInt()
}
