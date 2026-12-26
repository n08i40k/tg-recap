package ru.n08i40k.recap.debug

import ru.n08i40k.recap.core.report.Streak
import ru.n08i40k.recap.core.report.StreakLevel
import ru.n08i40k.recap.core.report.Streaks
import java.time.LocalDate

private val demoLevels = listOf(
    StreakLevel(3, 5285079178964672780L, 0xFFFF9A00.toInt()),
    StreakLevel(10, 5285274844789777412L, 0xFFFF6400.toInt()),
    StreakLevel(30, 5285076623459129616L, 0xFFFF3D00.toInt()),
    StreakLevel(100, 5285003347022093599L, 0xFFFF00C8.toInt()),
    StreakLevel(200, 5285514817497504375L, 0xFFB000FF.toInt())
)

internal fun demoStreaks(): Streaks {
    val today = LocalDate.now()

    val active = listOf(247, 118, 41, 12, 5).mapIndexed { index, days ->
        Streak(
            chatId = 9001L + index,
            firstDay = today.minusDays(days + 2L),
            lastDay = today,
            days = days,
            restoredDays = listOf(today.minusDays(4)),
            petPoints = 640.takeIf { index == 0 }
        )
    }

    return Streaks(active, demoLevels)
}
