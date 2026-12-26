package ru.n08i40k.recap.core.report

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import ru.n08i40k.recap.core.account.AccountStats
import ru.n08i40k.recap.core.account.LoginEvent
import ru.n08i40k.recap.core.account.LoginKind
import ru.n08i40k.recap.core.chat.ChatInfo
import ru.n08i40k.recap.core.chat.ChatType
import ru.n08i40k.recap.core.history.HistoryCoverage
import ru.n08i40k.recap.core.history.HistoryGap
import ru.n08i40k.recap.core.message.MessageFact
import ru.n08i40k.recap.core.message.MessageKind
import ru.n08i40k.recap.core.message.ReactionFact
import ru.n08i40k.recap.core.month.ChatHistoryBuilder
import ru.n08i40k.recap.core.month.ChatMonthCodec
import ru.n08i40k.recap.core.share.Redactor
import ru.n08i40k.recap.core.share.ShareOptions
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.util.Random

class ReportBuilderTest {
    private val zone = ZoneId.of("Europe/Berlin")
    private val now = LocalDateTime.of(2026, 12, 25, 12, 0).atZone(zone).toInstant()
    private val full = HistoryCoverage(emptyList(), isKnown = true)

    private var nextId = 1

    private fun at(month: Int, day: Int, hour: Int, minute: Int = 0, year: Int = 2026): Int =
        LocalDateTime.of(year, month, day, hour, minute).atZone(zone).toEpochSecond().toInt()

    private fun message(
        date: Int,
        isMine: Boolean = true,
        text: String = "привет",
        kind: MessageKind = MessageKind.TEXT,
        albumId: Long = 0L,
        isScheduled: Boolean = false,
        isForwarded: Boolean = false,
        isAutomatic: Boolean = false,
        durationSeconds: Int = 0,
        reactions: List<ReactionFact> = emptyList()
    ) = MessageFact(
        id = nextId++,
        date = date,
        isMine = isMine,
        senderId = if (isMine) 1L else 2L,
        kind = kind,
        text = text,
        albumId = albumId,
        isScheduled = isScheduled,
        isForwarded = isForwarded,
        isAutomatic = isAutomatic,
        durationSeconds = durationSeconds,
        reactions = reactions
    )

    private fun report(
        chats: Map<ChatInfo, List<MessageFact>>,
        period: RecapPeriod = RecapPeriod.ofYear(2026),
        coverage: HistoryCoverage = full,
        now: Instant = this.now,
        logins: List<LoginEvent> = emptyList()
    ): RecapReport {
        val builder = ReportBuilder(period, zone, now)

        for ((chat, facts) in chats) {
            val months = ChatHistoryBuilder(chat.type, zone)
                .apply { facts.forEach { add(it, chat.id) } }
                .build(listOf(coverage), now.epochSecond.toInt())
                .map { ChatMonthCodec.decode(ChatMonthCodec.encode(it)) }

            builder.addChat(chat, months)
        }

        return builder.build(logins)
    }

    private fun person(id: Long = 10L) = ChatInfo(id, ChatType.PERSON, isInDialogs = true)

    private fun report(vararg facts: MessageFact) = report(mapOf(person() to facts.toList()))

    @Test
    fun countsVolumeWithoutBotsAndAlbumParts() {
        val report = report(
            mapOf(
                person() to listOf(
                    message(at(3, 1, 10)),
                    message(at(3, 1, 11), isMine = false),
                    message(at(3, 2, 10), kind = MessageKind.PHOTO, albumId = 7),
                    message(at(3, 2, 10), kind = MessageKind.PHOTO, albumId = 7),
                    message(at(3, 2, 12), isAutomatic = true),
                    message(at(3, 2, 13), kind = MessageKind.SERVICE)
                ),
                ChatInfo(20L, ChatType.BOT, true) to listOf(message(at(3, 1, 10))),
                ChatInfo(1L, ChatType.SAVED, true) to listOf(message(at(3, 1, 10)))
            )
        )

        assertEquals(2, report.volume.sent)
        assertEquals(1, report.volume.received)
        assertEquals(1, report.volume.sentToBots)
        assertEquals(1, report.volume.savedNotes)
        assertEquals(2, report.media.sentByKind[MessageKind.PHOTO])
    }

    @Test
    fun periodBordersFollowTimeZone() {
        val report = report(
            message(at(12, 31, 23, 59, year = 2025)),
            message(at(1, 1, 0, 0)),
            message(at(12, 24, 23, 59))
        )

        assertEquals(2, report.volume.sent)
        assertEquals(at(1, 1, 0, 0), report.rhythm.firstMessageDate)
    }

    @Test
    fun comparesWithSamePartOfPreviousYear() {
        val report = report(
            message(at(12, 20, 10, year = 2025)),
            message(at(12, 30, 10, year = 2025)),
            message(at(5, 1, 10))
        )

        assertEquals(1, report.previousVolume?.sent)
        assertEquals(359, report.completeness.elapsedDays)
    }

    @Test
    fun keepsDailyCountsAndEdgeDates() {
        val report = report(
            message(at(3, 1, 10)),
            message(at(3, 1, 11)),
            message(at(3, 4, 11)),
            message(at(3, 9, 9), isMine = false)
        )

        assertEquals(
            mapOf(LocalDate.of(2026, 3, 1) to 2, LocalDate.of(2026, 3, 4) to 1),
            report.rhythm.sentByDay
        )
        assertEquals(at(3, 1, 10), report.people.top.single().firstMessageDate)
        assertEquals(at(3, 9, 9), report.people.top.single().lastMessageDate)
    }

    @Test
    fun streakSurvivesDaylightSavingChange() {
        val facts = (27..31).map { message(at(3, it, 2, 30)) }

        assertEquals(5, report(*facts.toTypedArray()).rhythm.longestStreakDays)
    }

    @Test
    fun replyCountsFromFirstUnansweredMessage() {
        val report = report(
            message(at(3, 1, 10, 0), isMine = false),
            message(at(3, 1, 10, 5), isMine = false),
            message(at(3, 1, 10, 10)),
            message(at(3, 1, 10, 11), isMine = false),
            // ответ через двое суток в медиану не входит
            message(at(3, 3, 12, 0))
        )

        val person = report.people.top.single()

        assertEquals(600, person.myReplyMedianSeconds)
        assertEquals(60, person.peerReplyMedianSeconds)
        assertEquals(2, person.conversations)
        assertEquals(1, person.startedByMe)
        assertEquals(4, person.longestConversation?.messages)
    }

    @Test
    fun scheduledMessagesDoNotAffectRhythm() {
        val report = report(
            message(at(3, 1, 4), isScheduled = true),
            message(at(3, 1, 15))
        )

        assertEquals(2, report.volume.sent)
        assertEquals(15, report.rhythm.peak?.hour)
        assertEquals(0.0, report.rhythm.shareByDayPart.getValue(DayPart.NIGHT), 0.0)
    }

    @Test
    fun favoriteWordNeedsThreeDays() {
        val report = report(
            message(at(3, 1, 10), text = "спам ".repeat(100)),
            message(at(3, 1, 11), text = "кофе"),
            message(at(3, 2, 11), text = "кофе"),
            message(at(4, 2, 11), text = "Кофе!")
        )

        assertEquals(listOf(TermStats("кофе", 3, 3)), report.text.favoriteWords)
    }

    @Test
    fun sameDayInDifferentChatsCountsOnce() {
        val facts = listOf(message(at(3, 1, 10), text = "кофе"))

        val report = report(mapOf(person(10) to facts, person(11) to facts, person(12) to facts))

        assertTrue(report.text.favoriteWords.isEmpty())
    }

    @Test
    fun forwardedTextIsNotMine() {
        val report = report(message(at(3, 1, 10), text = "длинный чужой текст", isForwarded = true))

        assertEquals(0L, report.volume.sentWords)
        assertNull(report.text.longestMessage)
    }

    @Test
    fun ownReactionIsNotReceived() {
        val report = report(
            message(
                at(3, 1, 10),
                reactions = listOf(ReactionFact("a", 3, true), ReactionFact("b", 1, true))
            )
        )

        assertEquals(listOf(TermStats("a", 2, 1)), report.expression.receivedReactions)
        assertEquals(2, report.expression.mostReactedMessage?.value)
        assertEquals(setOf("a", "b"), report.expression.myReactions.map { it.term }.toSet())
    }

    @Test
    fun callsAreSeparateFromMessages() {
        val report = report(
            message(at(3, 1, 10), kind = MessageKind.CALL, text = "", durationSeconds = 120),
            message(at(3, 1, 11), kind = MessageKind.CALL, text = "", durationSeconds = 60)
        )

        assertEquals(0, report.volume.sent)
        assertEquals(180, report.calls.totalSeconds)
        assertEquals(120, report.calls.longest?.seconds)
    }

    @Test
    fun newPersonNeedsKnownHistoryStart() {
        val facts = mapOf(person() to listOf(message(at(3, 1, 10))))

        assertTrue(report(facts).people.top.single().isNew)
        assertFalse(
            report(facts, coverage = HistoryCoverage(emptyList(), isKnown = false)).people.top.single().isNew
        )
    }

    @Test
    fun reportDoesNotDependOnLoadOrder() {
        val random = Random(42)
        val words = listOf("кофе", "код", "релиз", "баг", "котики", "деплой")

        val facts = List(2000) {
            message(
                at(1 + random.nextInt(11), 1 + random.nextInt(28), random.nextInt(24), random.nextInt(60)),
                isMine = random.nextBoolean(),
                text = List(1 + random.nextInt(5)) { words[random.nextInt(words.size)] }.joinToString(" ")
            )
        }

        val expected = report(mapOf(person() to facts))

        assertEquals(expected, report(mapOf(person() to facts.shuffled(random))))
    }

    @Test
    fun codecKeepsBytesStable() {
        val month = ChatHistoryBuilder(ChatType.PERSON, zone)
            .apply { add(message(at(3, 1, 10), text = "кофе и код"), 10L) }
            .build(listOf(full), now.epochSecond.toInt())
            .single()

        val bytes = ChatMonthCodec.encode(month)

        assertArrayEquals(bytes, ChatMonthCodec.encode(ChatMonthCodec.decode(bytes)))
    }

    @Test
    fun albumCaptionCountsWhereverItIs() {
        val photo = message(at(3, 1, 10), text = "", kind = MessageKind.PHOTO, albumId = 7)
        val captioned = message(at(3, 1, 10), text = "наш кот", kind = MessageKind.PHOTO, albumId = 7)

        for (report in listOf(report(photo, captioned), report(captioned, photo))) {
            assertEquals(1, report.volume.sent)
            assertEquals(2L, report.volume.sentWords)
        }
    }

    @Test
    fun missingMonthsMakeChatPartial() {
        val coverage = HistoryCoverage(listOf(HistoryGap(0, at(12, 1, 0))), isKnown = true)
        val facts = mapOf(person() to listOf(message(at(12, 5, 10))))

        val completeness = report(facts, coverage = coverage).completeness

        assertEquals(0, completeness.fullChats)
        assertEquals(1, completeness.partialChats)
        assertNull(report(facts, coverage = coverage).previousVolume)
    }

    @Test
    fun gapBetweenMonthsMakesChatPartial() {
        val coverage = HistoryCoverage(listOf(HistoryGap(at(4, 1, 0), at(6, 1, 0))), isKnown = true)
        val facts = mapOf(person() to listOf(message(at(3, 5, 10)), message(at(7, 5, 10))))

        assertEquals(1, report(facts, coverage = coverage).completeness.partialChats)
        assertEquals(1, report(facts).completeness.fullChats)
    }

    @Test
    fun redactedReportHasNoHiddenValues() {
        val personId = 987654321L
        val groupId = -1234567890L
        val login = LoginEvent(at(3, 2, 10), LoginKind.ACCOUNT, "Nokia 3310", "Reykjavik")

        val facts = (1..5).map {
            message(at(3, it, 10), text = "тайна пароль тайна", reactions = listOf(ReactionFact("a", 3, false)))
        } + message(at(3, 2, 11), kind = MessageKind.CALL, text = "", durationSeconds = 90)

        val report = report(
            mapOf(
                person(personId) to facts,
                ChatInfo(groupId, ChatType.GROUP, true) to facts.dropLast(1)
            ),
            logins = listOf(login)
        )

        val secrets = listOf(personId, groupId, "тайна", "пароль", login.device, login.place)
            .map { it.toString() }

        for (secret in secrets)
            assertTrue(secret, secret in report.toString())

        val redacted = Redactor.redact(
            report.copy(account = AccountStats(3, 100, 50, 2, 1)),
            ShareOptions()
        )

        assertNull(redacted.account)

        for (secret in secrets)
            assertFalse(secret, secret in redacted.toString())

        assertEquals(report.volume, redacted.volume)
        assertEquals(redacted.people.top.single().chatId, redacted.calls.top.single().chatId)
    }

    @Test
    fun emptyAccountHasNoRhythm() {
        val report = report(emptyMap())

        assertNull(report.previousVolume)
        assertNull(report.rhythm.peak)
    }

    @Test
    fun januaryDefaultsToPreviousYear() {
        assertEquals(RecapPeriod.ofYear(2026), RecapPeriod.default(LocalDate.of(2027, 1, 5)))
        assertEquals(RecapPeriod.ofYear(2027), RecapPeriod.default(LocalDate.of(2027, 2, 1)))
    }
}