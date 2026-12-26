package ru.n08i40k.recap.core.report

import java.time.LocalDate
import java.time.temporal.ChronoUnit

data class StreakLevel(
    val days: Int,
    val emojiId: Long,
    val color: Int?,
)

data class Streak(
    val chatId: Long,
    val firstDay: LocalDate,
    val lastDay: LocalDate,
    val days: Int,
    val restoredDays: List<LocalDate>,
    val petPoints: Int?,
)

data class Streaks(
    val active: List<Streak>,
    val levels: List<StreakLevel>,
) {
    companion object {
        const val MIN_DAYS = 3
    }

    val restoredDays: Int
        get() = active.sumOf { it.restoredDays.size }

    val bestPetPoints: Int?
        get() = active.mapNotNull { it.petPoints }.maxOrNull()

    fun levelOf(days: Int): StreakLevel? =
        levels.lastOrNull { it.days <= days }

    // длина серий известна на сегодня, а период мог закончиться раньше
    fun within(period: RecapPeriod, hiddenChats: Set<Long>): Streaks? {
        val lastDay = period.endExclusive.minusDays(1)

        val shown = active
            .filter { it.chatId !in hiddenChats }
            .map { it.endingOn(lastDay) }
            .filter { it.days >= MIN_DAYS }
            .map { streak -> streak.copy(restoredDays = streak.restoredDays.filter { it >= period.start }) }
            .sortedByDescending { it.days }

        return copy(active = shown, levels = levels.sortedBy { it.days })
            .takeIf { shown.isNotEmpty() }
    }

    private fun Streak.endingOn(day: LocalDate): Streak {
        if (lastDay <= day)
            return this

        val restoredLater = restoredDays.count { it > day }

        return copy(
            lastDay = day,
            days = days - ChronoUnit.DAYS.between(day, lastDay).toInt() + restoredLater,
            restoredDays = restoredDays.filter { it <= day }
        )
    }
}
