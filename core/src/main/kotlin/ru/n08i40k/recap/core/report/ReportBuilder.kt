package ru.n08i40k.recap.core.report

import ru.n08i40k.recap.core.account.LoginEvent
import ru.n08i40k.recap.core.chat.ChatInfo
import ru.n08i40k.recap.core.chat.ChatType
import ru.n08i40k.recap.core.history.Coverage
import ru.n08i40k.recap.core.message.MessageKind
import ru.n08i40k.recap.core.month.ChatMonth
import ru.n08i40k.recap.core.month.CounterKind
import ru.n08i40k.recap.core.month.MessageRef
import ru.n08i40k.recap.core.month.TraceFlag
import ru.n08i40k.recap.core.month.monthOf
import ru.n08i40k.recap.core.text.VocabularySketch
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime

class ReportBuilder(
    private val requestedPeriod: RecapPeriod,
    private val zone: ZoneId,
    private val now: Instant
) {
    private companion object {
        const val TOP_LIMIT = 50
        const val PHRASE_LIMIT = 20

        const val FAVORITE_MIN_DAYS = 3

        const val SIGNATURE_MIN_COUNT = 10
        const val SIGNATURE_MIN_RATIO = 2.0

        val TALKING_TYPES = setOf(ChatType.PERSON, ChatType.GROUP, ChatType.UNKNOWN)

        val MESSAGE_KINDS = MessageKind.entries.toSet() - setOf(
            MessageKind.CALL,
            MessageKind.GROUP_CALL,
            MessageKind.JOIN,
            MessageKind.LEAVE,
            MessageKind.SERVICE
        )
    }

    private val today = now.atZone(zone).toLocalDate()
    private val period = requestedPeriod.clipTo(today)
    private val previousPeriod = requestedPeriod.previous(today)

    private val currentVolume = VolumeCounter()
    private val previousVolume = VolumeCounter()

    private val heatmap = List(7) { IntArray(24) }
    private val sentByMonth = sortedMapOf<Int, Int>()
    private val myActiveDays = HashSet<Long>()
    private var firstMessageDate: Int? = null
    private var lastMessageDate: Int? = null

    private val people = ArrayList<PersonStats>()
    private val myReplies = ArrayList<Int>()
    private val peerReplies = ArrayList<Int>()

    private val groups = ArrayList<GroupStats>()
    private var channels = 0
    private var joined = 0
    private var left = 0

    private val terms = CounterKind.entries.associateWith { TermMerger() }
    private val vocabulary = VocabularySketch()
    private var cyrillicLetters = 0L
    private var latinLetters = 0L
    private var laughs = 0
    private var profane = 0
    private var shouting = 0
    private var questions = 0
    private var edited = 0
    private var longestMessage: MessageRef? = null
    private var mostReactedMessage: MessageRef? = null

    private val sentByKind = HashMap<MessageKind, Int>()
    private val receivedByKind = HashMap<MessageKind, Int>()
    private val sentSeconds = HashMap<MessageKind, Int>()
    private val receivedSeconds = HashMap<MessageKind, Int>()

    private var calls = 0
    private var missedCalls = 0
    private var longestCall: ChatDuration? = null
    private val callSecondsByChat = HashMap<Long, Int>()

    private val daysWithData = HashSet<Long>()
    private val chatsByCoverage = HashMap<Coverage, Int>()
    private var isComparable = true

    private class VolumeCounter {
        var sent = 0
        var received = 0
        var chars = 0L
        var words = 0L
        var savedNotes = 0
        var sentToBots = 0
        val sentByDay = HashMap<LocalDate, Int>()

        fun toVolume(days: Int) = Volume(
            sent,
            received,
            chars,
            words,
            sentPerDay = sent.toDouble() / days.coerceAtLeast(1),
            recordDay = sentByDay.entries
                .sortedBy { it.key }
                .maxByOrNull { it.value }
                ?.let { DayCount(it.key, it.value) },
            savedNotes,
            sentToBots
        )
    }

    private operator fun RecapPeriod.contains(day: LocalDate): Boolean =
        day >= start && day < endExclusive

    private fun RecapPeriod.containsMonth(month: Int): Boolean =
        month in monthOf(start.year, start.monthValue)..endExclusive.minusDays(1)
            .let { monthOf(it.year, it.monthValue) }

    fun addChat(chat: ChatInfo, months: List<ChatMonth>) {
        val sorted = months.sortedBy { it.month }
        val periodMonths = sorted.filter { period.containsMonth(it.month) }

        if (chat.type == ChatType.CHANNEL && chat.isInDialogs)
            channels++

        if (chat.type == ChatType.SERVICE)
            return

        addTrace(chat, sorted)

        if (periodMonths.isEmpty())
            return

        if (chat.type in TALKING_TYPES) {
            chatsByCoverage.merge(coverageOf(period, sorted), 1, Int::plus)
            isComparable = isComparable && coverageOf(previousPeriod, sorted) == Coverage.FULL
            periodMonths.forEach { addCounters(chat, it) }
        }

        when (chat.type) {
            ChatType.PERSON -> addPerson(chat, sorted, periodMonths)
            ChatType.GROUP -> addGroup(chat, periodMonths)
            else -> Unit
        }
    }

    private fun coverageOf(period: RecapPeriod, months: List<ChatMonth>): Coverage {
        val coverages = months
            .filter { period.containsMonth(it.month) }
            .mapTo(HashSet()) { it.coverage }

        val first = months.first()

        if (!first.isHistoryStart && first.month > monthOf(period.start.year, period.start.monthValue)) {
            coverages.add(
                if (first.coverage == Coverage.UNKNOWN)
                    Coverage.UNKNOWN
                else
                    Coverage.PARTIAL
            )
        }

        return when {
            Coverage.PARTIAL in coverages -> Coverage.PARTIAL
            Coverage.UNKNOWN in coverages -> Coverage.UNKNOWN
            else -> Coverage.FULL
        }
    }

    private fun timeOf(date: Int): ZonedDateTime =
        Instant.ofEpochSecond(date.toLong()).atZone(zone)

    private fun addTrace(chat: ChatInfo, months: List<ChatMonth>) {
        for (month in months) {
            if (!period.containsMonth(month.month) && !previousPeriod.containsMonth(month.month))
                continue

            val trace = month.trace

            for (index in 0 until trace.size) {
                val time = timeOf(trace.dates[index])
                val day = time.toLocalDate()
                val isMine = trace.has(index, TraceFlag.MINE)
                val kind = trace.kind(index)
                val isMessage = kind in MESSAGE_KINDS && !trace.has(index, TraceFlag.ALBUM_PART)

                val counter = when (day) {
                    in period -> currentVolume
                    in previousPeriod -> previousVolume
                    else -> continue
                }

                if (isMessage)
                    countVolume(counter, chat.type, day, isMine)

                if (isMine && chat.type in TALKING_TYPES) {
                    counter.chars += trace.chars[index]
                    counter.words += trace.words[index]
                }

                if (counter !== currentVolume || chat.type !in TALKING_TYPES)
                    continue

                daysWithData.add(day.toEpochDay())

                if (kind in MESSAGE_KINDS)
                    countMedia(kind, isMine, trace.durations[index])

                when (kind) {
                    MessageKind.CALL -> countCall(chat, trace.flags[index], trace.durations[index])
                    MessageKind.JOIN -> if (isMine) joined++
                    MessageKind.LEAVE -> if (isMine) left++
                    else -> Unit
                }

                if (!isMine)
                    continue

                countTone(trace.flags[index])

                if (isMessage && !trace.has(index, TraceFlag.SCHEDULED))
                    countRhythm(time, trace.dates[index])
            }
        }
    }

    private fun countVolume(
        counter: VolumeCounter,
        type: ChatType,
        day: LocalDate,
        isMine: Boolean
    ) {
        when (type) {
            ChatType.SAVED -> counter.savedNotes++

            ChatType.BOT ->
                if (isMine)
                    counter.sentToBots++

            in TALKING_TYPES -> {
                if (!isMine) {
                    counter.received++
                    return
                }

                counter.sent++
                counter.sentByDay.merge(day, 1, Int::plus)
            }

            else -> Unit
        }
    }

    private fun countTone(flags: Int) {
        if (flags and TraceFlag.LAUGH != 0)
            laughs++

        if (flags and TraceFlag.PROFANE != 0)
            profane++

        if (flags and TraceFlag.SHOUTING != 0)
            shouting++

        if (flags and TraceFlag.QUESTION != 0)
            questions++

        if (flags and TraceFlag.EDITED != 0)
            edited++
    }

    private fun countRhythm(time: ZonedDateTime, date: Int) {
        heatmap[time.dayOfWeek.value - 1][time.hour]++
        sentByMonth.merge(monthOf(time.year, time.monthValue), 1, Int::plus)
        myActiveDays.add(time.toLocalDate().toEpochDay())

        firstMessageDate = minOf(firstMessageDate ?: date, date)
        lastMessageDate = maxOf(lastMessageDate ?: date, date)
    }

    private fun countMedia(kind: MessageKind, isMine: Boolean, duration: Int) {
        val (counts, seconds) =
            if (isMine)
                sentByKind to sentSeconds
            else
                receivedByKind to receivedSeconds

        counts.merge(kind, 1, Int::plus)
        seconds.merge(kind, duration, Int::plus)
    }

    private fun countCall(chat: ChatInfo, flags: Int, seconds: Int) {
        calls++

        if (flags and TraceFlag.MISSED_CALL != 0)
            missedCalls++

        if (seconds == 0)
            return

        callSecondsByChat.merge(chat.id, seconds, Int::plus)

        if (seconds > (longestCall?.seconds ?: 0))
            longestCall = ChatDuration(chat.id, seconds)
    }

    private fun addCounters(chat: ChatInfo, month: ChatMonth) {
        for ((kind, counts) in month.counters)
            terms.getValue(kind).add(chat.id, month.month, counts)

        vocabulary.merge(month.vocabulary)
        cyrillicLetters += month.cyrillicLetters
        latinLetters += month.latinLetters

        longestMessage = maxRef(longestMessage, month.longestMessage)
        mostReactedMessage = maxRef(mostReactedMessage, month.mostReactedMessage)
    }

    private fun maxRef(first: MessageRef?, second: MessageRef?): MessageRef? =
        listOfNotNull(first, second)
            .maxWithOrNull(compareBy({ it.value }, { it.dialogId }, { it.messageId }))

    private fun addGroup(chat: ChatInfo, months: List<ChatMonth>) {
        val sent = months.sumOf { month ->
            (0 until month.trace.size).count {
                month.trace.has(it, TraceFlag.MINE)
                        && !month.trace.has(it, TraceFlag.ALBUM_PART)
                        && month.trace.kind(it) in MESSAGE_KINDS
            }
        }

        if (sent > 0)
            groups.add(GroupStats(chat.id, sent, months.sumOf { it.othersByDay.sum() }))
    }

    private fun addPerson(chat: ChatInfo, allMonths: List<ChatMonth>, months: List<ChatMonth>) {
        val analyzer = ConversationAnalyzer()
        val myDays = HashSet<Long>()
        val peerDays = HashSet<Long>()
        val dates = ArrayList<Int>()
        val totalByMonth = sortedMapOf<Int, Int>()
        var sent = 0

        for (month in months) {
            val trace = month.trace

            for (index in 0 until trace.size) {
                if (trace.kind(index) !in MESSAGE_KINDS || trace.has(index, TraceFlag.ALBUM_PART))
                    continue

                val date = trace.dates[index]
                val day = timeOf(date).toLocalDate().toEpochDay()

                if (trace.has(index, TraceFlag.MINE)) {
                    sent++
                    myDays.add(day)
                } else {
                    peerDays.add(day)
                }

                dates.add(date)
                totalByMonth.merge(month.month, 1, Int::plus)
                analyzer.add(date, trace.flags[index])
            }
        }

        if (dates.isEmpty())
            return

        myReplies.addAll(analyzer.myReplies)
        peerReplies.addAll(analyzer.peerReplies)

        val relation = RelationRules(period, zone, isComplete = coverageOf(period, allMonths) == Coverage.FULL)

        people.add(
            PersonStats(
                chat.id,
                chat.isNameHidden,
                sent,
                received = dates.size - sent,
                analyzer.conversations,
                analyzer.startedByMe,
                analyzer.myReplies.median(),
                analyzer.peerReplies.median(),
                analyzer.longest,
                DayStreaks.longestStreak(myDays intersect peerDays),
                totalByMonth,
                firstMessageDate = dates.min(),
                lastMessageDate = dates.max(),
                isNew = allMonths.first().isHistoryStart && allMonths.first() === months.first(),
                relation.isFaded(dates),
                relation.isReturned(dates)
            )
        )
    }

    fun build(logins: List<LoginEvent>): RecapReport {
        return RecapReport(
            requestedPeriod,
            Completeness(
                period.days,
                daysWithData.size,
                chatsByCoverage[Coverage.FULL] ?: 0,
                chatsByCoverage[Coverage.PARTIAL] ?: 0,
                chatsByCoverage[Coverage.UNKNOWN] ?: 0
            ),
            currentVolume.toVolume(period.days),
            previousVolume.toVolume(previousPeriod.days)
                .takeIf { isComparable && it.sent + it.received > 0 },
            buildRhythm(),
            buildPeople(),
            buildText(),
            buildExpression(),
            buildMedia(),
            buildCalls(),
            buildGroups(),
            logins
                .filter { timeOf(it.date).toLocalDate() in period }
                .sortedBy { it.date }
        )
    }

    private fun buildRhythm(): Rhythm {
        val byHour = IntArray(24) { hour -> heatmap.sumOf { it[hour] } }
        val total = byHour.sum()

        val shares = DayPart.entries.associateWith { part ->
            byHour.indices.filter { dayPartOf(it) == part }.sumOf { byHour[it] } /
                    total.coerceAtLeast(1).toDouble()
        }

        val peak = heatmap.indices
            .flatMap { weekday -> (0 until 24).map { WeekHour(weekday, it) } }
            .maxBy { heatmap[it.weekday][it.hour] }

        return Rhythm(
            heatmap.map { it.toList() },
            sentByMonth,
            currentVolume.sentByDay.toSortedMap(),
            peak.takeIf { total > 0 },
            shares,
            shares.maxByOrNull { it.value }?.key.takeIf { total > 0 },
            myActiveDays.size,
            DayStreaks.longestStreak(myActiveDays),
            DayStreaks.longestPause(myActiveDays),
            firstMessageDate,
            lastMessageDate
        )
    }

    private fun dayPartOf(hour: Int): DayPart =
        when (hour) {
            in 5..10 -> DayPart.MORNING
            in 11..16 -> DayPart.DAY
            in 17..22 -> DayPart.EVENING
            else -> DayPart.NIGHT
        }

    private fun buildPeople(): People {
        val top = people.sortedWith(compareByDescending<PersonStats> { it.total }.thenBy { it.chatId })

        val bestByMonth = top
            .filterNot { it.isNameHidden }
            .flatMap { person -> person.totalByMonth.map { (month, count) -> Triple(month, count, person.chatId) } }
            .groupBy { it.first }
            .mapValues { (_, entries) -> entries.maxBy { it.second }.third }
            .toSortedMap()

        return People(top, bestByMonth, myReplies.median(), peerReplies.median())
    }

    private fun buildText(): TextStats {
        val myWords = terms.getValue(CounterKind.MY_WORDS)
        val letters = cyrillicLetters + latinLetters

        return TextStats(
            favoriteWords = myWords.all(FAVORITE_MIN_DAYS)
                .filterNot { myWords.isCommonEverywhere(it.term) }
                .sortedWith(compareByDescending<TermStats> { it.count }.thenBy { it.term })
                .take(TOP_LIMIT),
            signatureWords = buildSignatureWords(myWords, terms.getValue(CounterKind.PEER_WORDS)),
            wordByMonth = myWords.distinctiveByMonth(),
            phrases = terms.getValue(CounterKind.MY_PHRASES).top(PHRASE_LIMIT, FAVORITE_MIN_DAYS),
            vocabularySize = vocabulary.estimate(),
            laughs,
            profane,
            shouting,
            questions,
            edited,
            cyrillicShare = (cyrillicLetters.toDouble() / letters).takeIf { letters > 0 },
            longestMessage
        )
    }

    private fun buildSignatureWords(mine: TermMerger, peers: TermMerger): List<TermStats> {
        val myTotal = mine.total.toDouble()
        val peersTotal = peers.total.toDouble()

        if (peersTotal == 0.0)
            return emptyList()

        // единица сглаживает слова, которых у собеседников нет совсем
        fun ratioOf(word: TermStats): Double =
            (word.count / myTotal) / ((peers.countOf(word.term) + 1) / peersTotal)

        return mine.all(FAVORITE_MIN_DAYS)
            .filter { it.count >= SIGNATURE_MIN_COUNT }
            .map { it to ratioOf(it) }
            .filter { it.second >= SIGNATURE_MIN_RATIO }
            .sortedWith(
                compareByDescending<Pair<TermStats, Double>> { it.second }.thenBy { it.first.term }
            )
            .take(TOP_LIMIT)
            .map { it.first }
    }

    private fun topOf(kind: CounterKind): List<TermStats> =
        terms.getValue(kind).top(TOP_LIMIT)

    private fun buildExpression() = Expression(
        topOf(CounterKind.MY_EMOJIS),
        topOf(CounterKind.MY_STICKERS),
        topOf(CounterKind.MY_STICKER_SETS),
        topOf(CounterKind.MY_EFFECTS),
        topOf(CounterKind.MY_REACTIONS),
        topOf(CounterKind.RECEIVED_REACTIONS),
        mostReactedMessage
    )

    private fun buildMedia() = MediaStats(
        sentByKind,
        receivedByKind,
        sentSeconds[MessageKind.VOICE] ?: 0,
        receivedSeconds[MessageKind.VOICE] ?: 0,
        sentSeconds[MessageKind.ROUND_VIDEO] ?: 0,
        receivedSeconds[MessageKind.ROUND_VIDEO] ?: 0,
        topOf(CounterKind.MY_PERFORMERS),
        topOf(CounterKind.MY_DOMAINS)
    )

    private fun buildCalls() = CallStats(
        calls,
        missedCalls,
        callSecondsByChat.values.sum(),
        longestCall,
        callSecondsByChat
            .map { (chatId, seconds) -> ChatDuration(chatId, seconds) }
            .sortedWith(compareByDescending<ChatDuration> { it.seconds }.thenBy { it.chatId })
    )

    private fun buildGroups() = GroupsStats(
        groups.sortedWith(compareByDescending<GroupStats> { it.sent }.thenBy { it.chatId }),
        channels,
        joined,
        left,
        topOf(CounterKind.FORWARD_SOURCES)
    )
}