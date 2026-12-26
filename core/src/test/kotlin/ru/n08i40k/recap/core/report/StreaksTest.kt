package ru.n08i40k.recap.core.report

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate

class StreaksTest {
    private val year = RecapPeriod.ofYear(2026)

    private fun streak(
        chatId: Long,
        firstDay: LocalDate,
        lastDay: LocalDate,
        restoredDays: List<LocalDate> = emptyList()
    ) = Streak(
        chatId,
        firstDay,
        lastDay,
        (lastDay.toEpochDay() - firstDay.toEpochDay()).toInt() + 1 - restoredDays.size,
        restoredDays,
        petPoints = null
    )

    private fun streaks(vararg active: Streak) =
        Streaks(active.toList(), listOf(StreakLevel(10, 2L, null), StreakLevel(3, 1L, null)))

    @Test
    fun longestComesFirstAndHiddenChatsAreSkipped() {
        val day = LocalDate.of(2026, 5, 1)
        val shown = streaks(
            streak(1L, day, day.plusDays(9)),
            streak(2L, day, day.plusDays(99)),
            streak(3L, day, day.plusDays(49))
        ).within(year, setOf(2L))!!

        assertEquals(listOf(3L, 1L), shown.active.map { it.chatId })
        assertEquals(2L, shown.levelOf(10)?.emojiId)
        assertEquals(1L, shown.levelOf(9)?.emojiId)
        assertNull(shown.levelOf(2))
    }

    @Test
    fun streakIsCutToEndOfPeriod() {
        val streak = streak(
            1L,
            LocalDate.of(2026, 12, 22),
            LocalDate.of(2027, 1, 10),
            listOf(LocalDate.of(2026, 12, 25), LocalDate.of(2027, 1, 5))
        )
        val shown = streaks(streak).within(year, emptySet())!!

        assertEquals(9, shown.active.single().days)
        assertEquals(1, shown.restoredDays)
    }

    @Test
    fun streakStartedAfterPeriodIsNotShown() {
        val day = LocalDate.of(2027, 1, 2)

        assertNull(streaks(streak(1L, day, day.plusDays(30))).within(year, emptySet()))
    }
}
