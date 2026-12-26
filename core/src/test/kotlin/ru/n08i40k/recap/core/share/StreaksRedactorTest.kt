package ru.n08i40k.recap.core.share

import org.junit.Assert.assertEquals
import org.junit.Test
import ru.n08i40k.recap.core.report.RecapPeriod
import ru.n08i40k.recap.core.report.ReportBuilder
import ru.n08i40k.recap.core.report.Streak
import ru.n08i40k.recap.core.report.Streaks
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

class StreaksRedactorTest {
    private val day = LocalDate.of(2026, 5, 1)

    private val report = ReportBuilder(
        RecapPeriod.ofYear(2026),
        ZoneOffset.UTC,
        Instant.parse("2026-12-26T00:00:00Z")
    )
        .build(emptyList())
        .copy(
            streaks = Streaks(
                listOf(777L, 888L).map { Streak(it, day, day.plusDays(9), 10, emptyList(), null) },
                emptyList()
            )
        )

    private fun chatIds(options: ShareOptions) =
        Redactor.redact(report, options).streaks?.active?.map { it.chatId }

    @Test
    fun peopleAreHiddenByDefault() =
        assertEquals(listOf(1L, 2L), chatIds(ShareOptions()))

    @Test
    fun peopleAreShownWhenAllowed() =
        assertEquals(listOf(777L, 888L), chatIds(ShareOptions(showsNames = true)))
}
