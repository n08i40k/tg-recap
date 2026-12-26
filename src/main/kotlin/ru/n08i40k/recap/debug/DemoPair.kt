package ru.n08i40k.recap.debug

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.random.Random
import ru.n08i40k.recap.core.chat.ChatInfo
import ru.n08i40k.recap.core.chat.ChatType
import ru.n08i40k.recap.core.history.HistoryCoverage
import ru.n08i40k.recap.core.message.MessageFact
import ru.n08i40k.recap.core.message.MessageKind
import ru.n08i40k.recap.core.message.ReactionFact
import ru.n08i40k.recap.core.month.ChatHistoryBuilder
import ru.n08i40k.recap.core.report.PairReport
import ru.n08i40k.recap.core.report.PairReportBuilder
import ru.n08i40k.recap.core.report.RecapPeriod
import ru.n08i40k.recap.ui.card.pair.PairStartsCard

internal object DemoPair {
    private const val CHAT_ID = 10L
    private const val SEED = 7

    private val greetings = listOf(
        "привет",
        "ты где",
        "смотри что нашёл в кладовке у бабушки",
        "Фото",
        "о",
        "слушай, а во сколько завтра",
        "😂😂",
        "Голосовое",
        "проснулся?"
    )

    private val myWords = listOf("котик", "ладно", "короче", "пельмени", "деплой")
    private val theirWords = listOf("блин", "ужас", "спать", "пельмени", "завтра")
    private val myEmojis = listOf("😂", "😂", "😭", "❤", "👍")
    private val theirEmojis = listOf("🥺", "🥺", "😂", "✨", "🔥")

    private var random = Random(SEED)
    private val zone = ZoneId.systemDefault()
    private var nextId = 1

    fun build(): PairReport {
        random = Random(SEED)

        val today = LocalDate.now()
        val now = Instant.now()
        val chat = ChatInfo(CHAT_ID, ChatType.PERSON, isInDialogs = true)
        val facts = createHistory(today).filter { it.date <= now.epochSecond }

        fun monthsOf(sideFacts: List<MessageFact>) =
            ChatHistoryBuilder(chat.type, zone)
                .apply { sideFacts.forEach { add(it, chat.id) } }
                .build(listOf(HistoryCoverage(emptyList(), isKnown = true)), now.epochSecond.toInt())

        return PairReportBuilder(RecapPeriod.ofYear(today.year), zone, now)
            .build(chat, monthsOf(facts), monthsOf(facts.map { it.mirrored() }))!!
    }

    // часть сообщений остаётся без текста, как при обрыве загрузки
    fun startTexts(pair: PairReport): Map<Int, String> =
        PairStartsCard.shownStarts(pair)
            .mapIndexed { index, start -> start.date to greetings[index % greetings.size] }
            .filterIndexed { index, _ -> index % 8 != 7 }
            .toMap()

    private fun createHistory(today: LocalDate): List<MessageFact> = buildList {
        for (dayIndex in 0 until today.dayOfYear) {
            val day = LocalDate.ofYearDay(today.year, dayIndex + 1)
            val isStreak = dayIndex in 200..240

            if (dayIndex in 120..131 || !isStreak && random.nextFloat() < 0.2f)
                continue

            repeat(1 + random.nextInt(2 + day.monthValue / 4)) {
                addTalk(day, 9 + random.nextInt(14), 4 + random.nextInt(6 + day.monthValue), isStreak)
            }
        }

        val night = LocalDate.ofYearDay(today.year, minOf(300, today.dayOfYear - 1))
        var date = night.atTime(21, 14).atZone(zone).toEpochSecond().toInt()

        repeat(500) {
            add(createMessage(date, isMine = random.nextBoolean()))
            date += 20 + random.nextInt(70)
        }
    }

    private fun MutableList<MessageFact>.addTalk(day: LocalDate, hour: Int, size: Int, isStreak: Boolean) {
        var date = day.atTime(hour, random.nextInt(60)).atZone(zone).toEpochSecond().toInt()
        var isMine = random.nextFloat() < 0.45f

        repeat(size) { index ->
            add(createMessage(date, isMine))

            if (isStreak && index == 0 || random.nextFloat() < 0.6f)
                isMine = !isMine

            date += if (isMine) 60 + random.nextInt(500) else 20 + random.nextInt(150)
        }
    }

    private fun createMessage(date: Int, isMine: Boolean): MessageFact {
        val words = if (isMine) myWords else theirWords
        val kind = random.nextInt(100)

        val text = when {
            kind < 12 -> "а когда ${words.random(random)}?"
            kind < 20 -> "ахахах ${words.random(random)}"
            kind < 25 -> if (isMine) "НУ НАКОНЕЦ" else "АЛЛО ТЫ ГДЕ"
            else -> "${words.random(random)} ${words.random(random)}"
        }

        return MessageFact(
            id = nextId++,
            date = date,
            isMine = isMine,
            senderId = if (isMine) 1L else CHAT_ID,
            kind = when {
                kind == 40 -> MessageKind.CALL
                kind in 41..44 -> MessageKind.VOICE
                else -> MessageKind.TEXT
            },
            text = text,
            emojis = if (kind > 70) listOf((if (isMine) myEmojis else theirEmojis).random(random)) else emptyList(),
            durationSeconds = if (kind in 40..44) random.nextInt(20, if (isMine) 120 else 400) else 0,
            isEdited = kind in 50..53,
            reactions = if (kind in 60..64) listOf(ReactionFact("❤", 1, !isMine)) else emptyList()
        )
    }
}