package ru.n08i40k.recap.core.channel

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import ru.n08i40k.recap.core.message.MessageKind
import ru.n08i40k.recap.core.report.DayCount
import ru.n08i40k.recap.core.report.RecapPeriod
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneOffset

class ChannelReportTest {
    private val savedAt = dateOf(12, 20, 12)

    private fun dateOf(month: Int, day: Int, hour: Int): Int =
        LocalDateTime.of(2026, month, day, hour, 0).toEpochSecond(ZoneOffset.UTC).toInt()

    private fun post(id: Int, date: Int, views: Int, isRepost: Boolean = false, albumId: Long = 0L) =
        ChannelPost(
            id,
            date,
            MessageKind.TEXT,
            albumId,
            isRepost,
            views,
            forwards = views / 100,
            comments = 1,
            reactions = listOf(PostReaction("🔥", 2))
        )

    private fun snapshotOf(posts: List<ChannelPost>, audience: ChannelAudience? = null) =
        ChannelSnapshot(savedAt, subscribers = 1000, posts, emptyList(), audience)

    private fun build(posts: List<ChannelPost>) =
        ChannelReportBuilder(RecapPeriod.ofYear(2026), ZoneOffset.UTC).build(-5L, snapshotOf(posts))

    @Test
    fun albumIsOnePostAndItsViewsAreNotSummed() {
        val date = dateOf(3, 1, 10)
        val report = build(
            listOf(
                post(1, date, 100, albumId = 7L),
                post(2, date, 90, albumId = 7L),
                post(3, date + 60, 50)
            )
        )

        assertEquals(2, report.posts)
        assertEquals(150L, report.views)
        assertEquals(1, report.topPosts.first().id)
        assertEquals(4, report.mostReacted?.reactionCount)
    }

    @Test
    fun repostCountsAsPostButNotInViews() {
        val report = build(
            listOf(
                post(1, dateOf(3, 1, 10), 100),
                post(2, dateOf(3, 2, 10), 9000, isRepost = true)
            )
        )

        assertEquals(2, report.posts)
        assertEquals(100L, report.views)
        assertEquals(listOf(1), report.topPosts.map { it.id })
        assertEquals(2, report.reactionCount)
    }

    @Test
    fun freshPostDoesNotLowerTheAverage() {
        val report = build(
            listOf(
                post(1, dateOf(12, 1, 10), 100),
                post(2, savedAt - 3600, 4)
            )
        )

        assertEquals(100, report.typicalViews)
        assertEquals(0.1, report.reach!!, 1e-9)
        assertEquals(104L, report.views)
    }

    @Test
    fun postsOutsidePeriodAreIgnored() {
        val lastYear = LocalDateTime.of(2025, 12, 31, 23, 0).toEpochSecond(ZoneOffset.UTC).toInt()
        val report = build(listOf(post(1, lastYear, 500), post(2, dateOf(1, 1, 0), 10)))

        assertEquals(1, report.posts)
        assertEquals(10L, report.views)
    }

    @Test
    fun hoursAreComparedWithNeighbouringPosts() {
        // в июне канал вдесятеро больше, но вечер лучше утра в обоих месяцах
        val posts = listOf(3 to 100, 6 to 1000).flatMap { (month, views) ->
            (1..24).map { day ->
                val isEvening = day % 3 == 0

                post(
                    month * 100 + day,
                    dateOf(month, day, if (isEvening) 19 else 10),
                    if (isEvening) views * 2 else views
                )
            }
        }
        val hours = build(posts).hours!!

        assertEquals(10, hours.usualHour)
        assertEquals(19, hours.bestHour)
        assertEquals(1.0, hours.gain, 1e-9)
        assertNull(hours.viewsByHour[3])
    }

    @Test
    fun viralPostDoesNotChangeTypicalViews() {
        val posts = (1..4).map { post(it, dateOf(3, it, 10), 100) } + post(5, dateOf(3, 5, 10), 90_000)

        assertEquals(100, build(posts).typicalViews)
    }

    @Test
    fun emptyChannelBuilds() {
        val report = build(emptyList())

        assertEquals(0, report.posts)
        assertNull(report.typicalViews)
        assertNull(report.hours)
    }

    @Test
    fun snapshotSurvivesEncoding() {
        val day = LocalDate.of(2026, 10, 1)
        val audience = ChannelAudience(
            day,
            day.plusDays(1),
            growth = listOf(DayCount(day, 10)),
            joined = listOf(DayCount(day, 3)),
            left = listOf(DayCount(day, 1)),
            followerSources = listOf(NamedCount("Поиск", 5L)),
            languages = emptyList(),
            notificationsShare = null
        )
        val source = snapshotOf(listOf(post(1, dateOf(3, 1, 10), 100, isRepost = true, albumId = 7L)), audience)
        val decoded = ChannelSnapshotCodec.decode(ChannelSnapshotCodec.encode(source))

        assertEquals(source.posts, decoded.posts)
        assertEquals(source.audience, decoded.audience)
        assertEquals(source.savedAt, decoded.savedAt)
        assertEquals(source.subscribers, decoded.subscribers)
    }
}