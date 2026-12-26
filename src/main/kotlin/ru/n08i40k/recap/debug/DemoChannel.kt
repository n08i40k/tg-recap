package ru.n08i40k.recap.debug

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import ru.n08i40k.recap.core.channel.ChannelAudience
import ru.n08i40k.recap.core.channel.ChannelPost
import ru.n08i40k.recap.core.channel.ChannelReportBuilder
import ru.n08i40k.recap.core.channel.ChannelSnapshot
import ru.n08i40k.recap.core.channel.NamedCount
import ru.n08i40k.recap.core.channel.PostReaction
import ru.n08i40k.recap.core.chat.ChatType
import ru.n08i40k.recap.core.history.Coverage
import ru.n08i40k.recap.core.message.MessageFact
import ru.n08i40k.recap.core.message.MessageKind
import ru.n08i40k.recap.core.month.ChatHistoryBuilder
import ru.n08i40k.recap.core.month.monthOf
import ru.n08i40k.recap.core.report.DayCount
import ru.n08i40k.recap.core.report.RecapPeriod
import ru.n08i40k.recap.ui.card.channel.ChannelContent
import ru.n08i40k.recap.ui.card.channel.PollPreview
import ru.n08i40k.recap.ui.card.channel.PostPicture
import ru.n08i40k.recap.ui.card.channel.PostPreview
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.random.Random

internal object DemoChannel {
    private const val CHANNEL_ID = -20L
    private const val SEED = 5
    private const val PICTURE_SIDE = 320

    private val texts = listOf(
        "Кот снова уснул на клавиатуре и закоммитил в main",
        "Релиз 2.4 уже в канале. Поменяли почти всё, кроме багов",
        "Почему сервер лежал всю ночь: короткая история про один пробел",
        "Собрал плагин, который считает ваши плагины",
        "Завтра стрим, буду чинить то, что сломал сегодня"
    )
    private val words = listOf("релиз", "котики", "починил", "сервер", "плагин", "ночью", "стрим")
    private val emojis = listOf("🐈", "🚀", "🔥", "🛠", "😂")

    fun build(): ChannelContent {
        val random = Random(SEED)
        val zone = ZoneId.systemDefault()
        val today = LocalDate.now()
        val now = Instant.now().epochSecond.toInt()
        val history = ChatHistoryBuilder(ChatType.UNKNOWN, zone)

        val posts = (0 until 312).map { index ->
            val day = LocalDate.of(today.year, 1, 1).plusDays(random.nextLong(today.dayOfYear.toLong()))
            val hour = listOf(0, 1, 10, 11, 11, 12, 12, 12, 13, 13, 14, 15, 17, 18, 19, 20, 21, 22, 23).random(random)
            val date = day.atTime(hour, random.nextInt(60)).atZone(zone).toEpochSecond().toInt()
            val text = List(4) { words[(random.nextFloat() * random.nextFloat() * words.size).toInt()] }.joinToString(" ")
            val emoji = emojis[(random.nextFloat() * random.nextFloat() * emojis.size).toInt()]

            history.add(
                MessageFact(index + 1, date, isMine = true, 1L, MessageKind.TEXT, text, emojis = listOf(emoji)),
                CHANNEL_ID
            )

            ChannelPost(
                index + 1,
                date,
                listOf(MessageKind.PHOTO, MessageKind.TEXT, MessageKind.PHOTO, MessageKind.VIDEO, MessageKind.OTHER_MEDIA)[index % 5],
                views = (2500 + random.nextInt(3000)) * (if (hour == 19) 16 else 10) / 10,
                forwards = random.nextInt(640),
                comments = random.nextInt(12),
                reactions = listOf("❤", "🔥", "😂", "👍", "🤯")
                    .mapIndexed { place, key -> PostReaction(key, random.nextInt(60) / (place + 1)) }
            )
        }.filter { it.date <= now }

        val months = (1..today.monthValue).map { history.buildMonth(monthOf(today.year, it), Coverage.FULL, false) }
        val snapshot = ChannelSnapshot(now, 12_960, posts, months, buildAudience(random, today))
        val report = ChannelReportBuilder(RecapPeriod.ofYear(today.year), zone).build(CHANNEL_ID, snapshot)

        val previews = (report.topPosts + report.gallery + listOfNotNull(report.mostReacted)).associate { it.id to previewOf(it.id - 1) }

        return ChannelContent(report, previews, subscriberIds = (1L..6L).toList())
    }

    private fun buildAudience(random: Random, today: LocalDate): ChannelAudience {
        val days = (92L downTo 0L).map(today::minusDays)
        val joined = days.map { DayCount(it, 20 + random.nextInt(90)) }
        val left = days.map { DayCount(it, 5 + random.nextInt(24)) }
        var count = 8_420

        return ChannelAudience(
            days.first(),
            days.last(),
            days.indices.map { index ->
                count += joined[index].count - left[index].count
                DayCount(days[index], count)
            },
            joined,
            left,
            listOf("Поиск" to 38L, "Каналы" to 27L, "URL" to 19L, "Группы" to 11L, "Личные чаты" to 3L, "Папки" to 2L)
                .map { NamedCount(it.first, it.second) },
            listOf(NamedCount("Русский", 91L), NamedCount("English", 9L)),
            notificationsShare = 0.34
        )
    }

    private fun previewOf(index: Int): PostPreview {
        val text = texts[index % texts.size]

        return when (index % 5) {
            1 -> PostPreview(text)
            3 -> PostPreview(text, pictureOf(index), videoSeconds = 134)
            4 -> PostPreview("Табы или пробелы?", poll = PollPreview("Табы или пробелы?", listOf("Табы" to 0.62f, "Пробелы" to 0.38f)))
            else -> PostPreview(text, pictureOf(index))
        }
    }

    private fun pictureOf(index: Int): PostPicture {
        val colors = listOf(0xFF4C6EF5 to 0xFFF783AC, 0xFF12B886 to 0xFFFFD43B, 0xFFFA5252 to 0xFF7048E8)[index % 3]
        val side = PICTURE_SIDE.toFloat()

        val bitmap = Bitmap.createBitmap(PICTURE_SIDE, PICTURE_SIDE, Bitmap.Config.ARGB_8888)
        Canvas(bitmap).drawPaint(
            Paint().apply {
                shader = LinearGradient(0f, 0f, side, side, colors.first.toInt(), colors.second.toInt(), Shader.TileMode.CLAMP)
            }
        )

        return PostPicture { it.setImageBitmap(bitmap) }
    }
}