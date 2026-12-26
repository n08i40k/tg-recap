package ru.n08i40k.recap.core.share

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import ru.n08i40k.recap.core.channel.ChannelAudience
import ru.n08i40k.recap.core.channel.ChannelPost
import ru.n08i40k.recap.core.channel.ChannelReportBuilder
import ru.n08i40k.recap.core.channel.ChannelSnapshot
import ru.n08i40k.recap.core.message.MessageKind
import ru.n08i40k.recap.core.report.RecapPeriod
import java.time.LocalDate
import java.time.ZoneOffset

class ChannelRedactorTest {
    private val date = LocalDate.of(2026, 3, 1).atStartOfDay(ZoneOffset.UTC).toEpochSecond().toInt()

    private val report = ChannelReportBuilder(RecapPeriod.ofYear(2026), ZoneOffset.UTC).build(
        -5L,
        ChannelSnapshot(
            savedAt = date + 30 * 24 * 60 * 60,
            subscribers = 1000,
            posts = listOf(ChannelPost(1, date, MessageKind.TEXT, views = 100)),
            months = emptyList(),
            audience = LocalDate.of(2026, 3, 1).let {
                ChannelAudience(it, it, emptyList(), emptyList(), emptyList(), emptyList(), emptyList(), 0.3)
            }
        )
    )

    @Test
    fun audienceIsHiddenByDefault() {
        val redacted = Redactor.redact(report, ShareOptions())

        assertNull(redacted.audience)
        assertNull(redacted.reach)
        assertEquals(0, redacted.subscribers)
        assertEquals(100L, redacted.views)
    }

    @Test
    fun audienceIsShownWhenAllowed() {
        assertNotNull(Redactor.redact(report, ShareOptions(showsAudience = true)).audience)
    }

    @Test
    fun wordsAreHiddenWithPosts() {
        val redacted = Redactor.redact(report, ShareOptions(showsPosts = false))

        assertTrue(redacted.content.text.favoriteWords.isEmpty())
    }
}