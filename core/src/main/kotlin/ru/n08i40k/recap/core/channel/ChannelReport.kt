package ru.n08i40k.recap.core.channel

import ru.n08i40k.recap.core.chat.ChatInfo
import ru.n08i40k.recap.core.chat.ChatType
import ru.n08i40k.recap.core.message.MessageKind
import ru.n08i40k.recap.core.report.DayRange
import ru.n08i40k.recap.core.report.DayStreaks
import ru.n08i40k.recap.core.report.RecapPeriod
import ru.n08i40k.recap.core.report.RecapReport
import ru.n08i40k.recap.core.report.ReportBuilder
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime

data class PostingHours(
    val postsByHour: List<Int>,
    // просмотры поста относительно соседних постов, null там, где постов нет
    val viewsByHour: List<Double?>,
    val usualHour: Int,
    val bestHour: Int?,
    val gain: Double,
)

data class ChannelReport(
    val channelId: Long,
    val period: RecapPeriod,
    val savedAt: Int,
    val subscribers: Int,
    // слова, эмодзи и тон постов
    val content: RecapReport,
    val posts: Int,
    val postsByMonth: Map<Int, Int>,
    val pause: DayRange?,
    val views: Long,
    val typicalViews: Int?,
    val reach: Double?,
    val topPosts: List<ChannelPost>,
    // посты с картинками и опросами для первого и последнего экрана
    val gallery: List<ChannelPost>,
    val mostForwarded: ChannelPost?,
    val mostReacted: ChannelPost?,
    val reactions: List<PostReaction>,
    val comments: Int,
    val hours: PostingHours?,
    val audience: ChannelAudience?,
) {
    val reactionCount: Int
        get() = reactions.sumOf { it.count }
}

class ChannelReportBuilder(
    private val period: RecapPeriod,
    private val zone: ZoneId
) {
    private companion object {
        const val SETTLING_SECONDS = 2 * 24 * 60 * 60
        const val TOP_LIMIT = 20
        const val GALLERY_LIMIT = 12
        const val MIN_POSTS_PER_HOUR = 5
        const val MIN_POSTS_FOR_HOURS = 20
        const val NEIGHBOURS = 11

        val GALLERY_KINDS = setOf(MessageKind.PHOTO, MessageKind.VIDEO, MessageKind.OTHER_MEDIA)
    }

    fun build(channelId: Long, snapshot: ChannelSnapshot): ChannelReport {
        val posts = mergeAlbums(snapshot.posts).filter { timeOf(it).toLocalDate() in period }

        // счётчик репоста может принадлежать оригиналу
        val own = posts.filterNot { it.isRepost }
        val settled = own.filter { snapshot.savedAt - it.date >= SETTLING_SECONDS && it.views > 0 }
        val typicalViews = medianOf(settled.map { it.views.toDouble() })
        val byViews = own.filter { it.views > 0 }.sortedByDescending { it.views }

        val chat = ChatInfo(channelId, ChatType.UNKNOWN, isInDialogs = true)

        val content = ReportBuilder(period, zone, Instant.ofEpochSecond(snapshot.savedAt.toLong()))
            .apply { addChat(chat, snapshot.months) }
            .build(emptyList())

        return ChannelReport(
            channelId,
            period,
            snapshot.savedAt,
            snapshot.subscribers,
            content,
            posts = posts.size,
            postsByMonth = posts.groupingBy { timeOf(it).let { time -> time.year * 12 + time.monthValue - 1 } }.eachCount(),
            pause = DayStreaks.findLongestPause(posts.mapTo(HashSet()) { timeOf(it).toLocalDate().toEpochDay() }),
            views = own.sumOf { it.views.toLong() },
            typicalViews = typicalViews?.toInt(),
            reach = typicalViews
                ?.takeIf { snapshot.subscribers > 0 }
                ?.let { it / snapshot.subscribers },
            topPosts = byViews.take(TOP_LIMIT),
            gallery = byViews.filter { it.kind in GALLERY_KINDS }.take(GALLERY_LIMIT),
            mostForwarded = own.filter { it.forwards > 0 }.maxByOrNull { it.forwards },
            mostReacted = own.filter { it.reactionCount > 0 }.maxByOrNull { it.reactionCount },
            reactions = own
                .flatMap { it.reactions }
                .groupBy { it.key }
                .map { (key, reactions) -> PostReaction(key, reactions.sumOf { it.count }) }
                .sortedByDescending { it.count },
            comments = own.sumOf { it.comments },
            hours = findHours(posts, settled),
            audience = snapshot.audience
        )
    }

    // один разлетевшийся пост не должен менять картину
    private fun medianOf(values: List<Double>): Double? {
        if (values.isEmpty())
            return null

        val sorted = values.sorted()
        val middle = sorted.size / 2

        return if (sorted.size % 2 == 1)
            sorted[middle]
        else
            (sorted[middle - 1] + sorted[middle]) / 2
    }

    private fun timeOf(post: ChannelPost): ZonedDateTime =
        Instant.ofEpochSecond(post.date.toLong()).atZone(zone)

    private operator fun RecapPeriod.contains(day: LocalDate): Boolean =
        day >= start && day < endExclusive

    private fun findHours(posts: List<ChannelPost>, settled: List<ChannelPost>): PostingHours? {
        if (posts.size < MIN_POSTS_FOR_HOURS || settled.size < MIN_POSTS_FOR_HOURS)
            return null

        // просмотры идут волнами, поэтому пост сравнивается с соседними, а не со всем годом
        val relativeViews = settled
            .mapIndexed { index, post ->
                val first = (index - NEIGHBOURS / 2).coerceIn(0, settled.size - NEIGHBOURS)
                val typical = medianOf(settled.subList(first, first + NEIGHBOURS).map { it.views.toDouble() })!!

                timeOf(post).hour to post.views / typical
            }
            .groupBy({ it.first }, { it.second })

        val typicalByHour = relativeViews.mapValues { medianOf(it.value)!! }

        val postsByHour = posts.groupingBy { timeOf(it).hour }.eachCount()
            .let { counts -> List(24) { counts[it] ?: 0 } }

        val usualHour = postsByHour.indices.maxBy { postsByHour[it] }
        val usualViews = typicalByHour[usualHour]

        val best = typicalByHour
            .filterKeys { relativeViews.getValue(it).size >= MIN_POSTS_PER_HOUR }
            .maxByOrNull { it.value }

        return PostingHours(
            postsByHour,
            viewsByHour = List(24) { typicalByHour[it] },
            usualHour,
            bestHour = best?.key,
            gain =
                if (best != null && usualViews != null)
                    best.value / usualViews - 1
                else
                    0.0
        )
    }
}