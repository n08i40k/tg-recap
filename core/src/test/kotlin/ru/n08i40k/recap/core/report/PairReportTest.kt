package ru.n08i40k.recap.core.report

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import ru.n08i40k.recap.core.chat.ChatInfo
import ru.n08i40k.recap.core.chat.ChatType
import ru.n08i40k.recap.core.history.HistoryCoverage
import ru.n08i40k.recap.core.message.MessageFact
import ru.n08i40k.recap.core.message.MessageKind
import ru.n08i40k.recap.core.message.ReactionFact
import ru.n08i40k.recap.core.month.ChatHistoryBuilder
import ru.n08i40k.recap.core.share.Redactor
import ru.n08i40k.recap.core.share.ShareOptions
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

class PairReportTest {
    private val zone = ZoneId.of("Europe/Berlin")
    private val now = LocalDateTime.of(2026, 12, 25, 12, 0).atZone(zone).toInstant()
    private val chat = ChatInfo(10L, ChatType.PERSON, isInDialogs = true)

    private var nextId = 1

    private fun message(
        day: Int,
        isMine: Boolean,
        text: String = "привет",
        hour: Int = 12,
        reactions: List<ReactionFact> = emptyList()
    ) = MessageFact(
        id = nextId++,
        date = LocalDateTime.of(2026, 3, day, hour, 0).atZone(zone).toEpochSecond().toInt(),
        isMine = isMine,
        senderId = if (isMine) 1L else 10L,
        kind = MessageKind.TEXT,
        text = text,
        emojis = if (isMine) listOf("🔥") else listOf("🥺"),
        reactions = reactions
    )

    private fun pair(facts: List<MessageFact>): PairReport? {
        fun monthsOf(sideFacts: List<MessageFact>) =
            ChatHistoryBuilder(chat.type, zone)
                .apply { sideFacts.forEach { add(it, chat.id) } }
                .build(listOf(HistoryCoverage(emptyList(), isKnown = true)), now.epochSecond.toInt())

        return PairReportBuilder(RecapPeriod.ofYear(2026), zone, now)
            .build(chat, monthsOf(facts), monthsOf(facts.map { it.mirrored() }))
    }

    @Test
    fun mirroringTwiceRestoresMessage() {
        val reactions = listOf(
            ReactionFact("mine", 1, isMine = true),
            ReactionFact("theirs", 1, isMine = false),
            ReactionFact("both", 2, isMine = true)
        )
        val fact = message(1, isMine = true, reactions = reactions)

        assertEquals(fact, fact.mirrored().mirrored())
        assertEquals(listOf(false, true, true), fact.mirrored().reactions.map { it.isMine })
    }

    @Test
    fun sidesAreConsistent() {
        val report = pair(
            listOf(
                message(1, isMine = true, reactions = listOf(ReactionFact("❤", 1, isMine = false))),
                message(1, isMine = false, text = "ПРИВЕТ ТЫ ГДЕ", hour = 13),
                message(2, isMine = false, text = "ты тут?"),
                message(2, isMine = true, hour = 13)
            )
        )!!

        assertEquals(report.mine.volume.sent, report.theirs.volume.received)
        assertEquals(report.mine.volume.received, report.theirs.volume.sent)
        assertEquals(4, report.total)

        assertEquals("🔥", report.mine.expression.emojis.single().term)
        assertEquals("🥺", report.theirs.expression.emojis.single().term)

        assertEquals(1, report.theirs.expression.myReactions.single().count)
        assertEquals(1, report.mine.expression.receivedReactions.single().count)
        assertEquals(1, report.theirs.text.questions)
        assertEquals(1, report.person.startedByMe)
        assertEquals(report.person.conversations, report.person.conversationStarts.size)
        assertEquals(2, report.person.conversations)
    }

    @Test
    fun findsStreakPauseAndRecord() {
        val report = pair(
            listOf(1, 2, 3, 10, 11).flatMap { listOf(message(it, true), message(it, false)) } +
                    message(4, isMine = true) + message(10, isMine = true)
        )!!

        assertEquals(DayRange(LocalDate.of(2026, 3, 1), LocalDate.of(2026, 3, 3)), report.streak)
        assertEquals(DayRange(LocalDate.of(2026, 3, 5), LocalDate.of(2026, 3, 9)), report.pause)
        assertEquals(DayCount(LocalDate.of(2026, 3, 10), 3), report.recordDay)
    }

    @Test
    fun commonWordsNeedBothSides() {
        val report = pair(
            (1..4).flatMap {
                listOf(message(it, true, "пельмени котик"), message(it, false, "пельмени ужас"))
            }
        )!!

        assertEquals(listOf(CommonWord("пельмени", 4, 4)), report.commonWords)
    }

    @Test
    fun sharedHoursWrapAroundMidnight() {
        val report = pair(
            listOf(22, 23, 0, 1).flatMap { listOf(message(5, true, hour = it), message(5, false, hour = it)) } +
                    message(6, isMine = true, hour = 12) + message(7, isMine = false, hour = 9)
        )!!

        assertEquals(SharedHours(22, 4, 0.8), report.sharedHours)
        assertEquals(2, report.sharedHours!!.end)
    }

    @Test
    fun redactionHidesPeerAndWords() {
        val report = pair(
            (1..4).flatMap { listOf(message(it, true, "пельмени"), message(it, false, "пельмени")) }
        )!!
        val hidden = Redactor.redact(report, ShareOptions())

        assertEquals(1L, hidden.person.chatId)
        assertEquals(listOf(1L, 1L), listOf(hidden.mine, hidden.theirs).map { it.people.top.single().chatId })
        assertEquals(emptyList<CommonWord>(), hidden.commonWords)
        assertEquals(emptyList<TermStats>(), hidden.theirs.text.favoriteWords)
        assertEquals(report.total, hidden.total)
    }

    @Test
    fun emptyChatHasNoReport() =
        assertNull(pair(emptyList()))
}
