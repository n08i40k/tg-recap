package ru.n08i40k.recap.core.report

import ru.n08i40k.recap.core.chat.ChatInfo
import ru.n08i40k.recap.core.month.ChatMonth
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

data class CommonWord(
    val term: String,
    val mine: Int,
    val theirs: Int,
) {
    val total: Int
        get() = mine + theirs
}

data class SharedHours(
    val start: Int,
    val length: Int,
    val share: Double,
) {
    val end: Int
        get() = (start + length) % 24

    operator fun contains(hour: Int): Boolean =
        Math.floorMod(hour - start, 24) < length
}

data class PairReport(
    val person: PersonStats,
    val mine: RecapReport,
    val theirs: RecapReport,
    val recordDay: DayCount?,
    val streak: DayRange?,
    val pause: DayRange?,
    val commonWords: List<CommonWord>,
    val sharedHours: SharedHours?,
) {
    val period: RecapPeriod
        get() = mine.period

    val total: Int
        get() = mine.volume.sent + theirs.volume.sent
}

class PairReportBuilder(
    private val period: RecapPeriod,
    private val zone: ZoneId,
    private val now: Instant
) {
    private companion object {
        const val MIN_OVERLAP = 0.6
        const val MAX_SHARED_HOURS = 8
    }

    fun build(chat: ChatInfo, myMonths: List<ChatMonth>, theirMonths: List<ChatMonth>): PairReport? {
        if (myMonths.isEmpty() || theirMonths.isEmpty())
            return null

        val mine = buildSide(chat, myMonths)
        val theirs = buildSide(chat, theirMonths)

        val person = mine.people.top.firstOrNull()
            ?: return null

        val myDays = mine.rhythm.sentByDay
        val theirDays = theirs.rhythm.sentByDay

        return PairReport(
            person,
            mine,
            theirs,
            recordDay = (myDays.keys + theirDays.keys)
                .sorted()
                .map { DayCount(it, (myDays[it] ?: 0) + (theirDays[it] ?: 0)) }
                .maxByOrNull { it.count },
            streak = DayStreaks.findLongestStreak(epochDaysOf(myDays.keys intersect theirDays.keys)),
            pause = DayStreaks.findLongestPause(epochDaysOf(myDays.keys + theirDays.keys)),
            commonWords = findCommonWords(mine.text.favoriteWords, theirs.text.favoriteWords),
            sharedHours = findSharedHours(mine.rhythm.sentByHour, theirs.rhythm.sentByHour)
        )
    }

    private fun buildSide(chat: ChatInfo, months: List<ChatMonth>): RecapReport =
        ReportBuilder(period, zone, now)
            .apply { addChat(chat, months) }
            .build(emptyList())

    private fun epochDaysOf(days: Set<LocalDate>): Set<Long> =
        days.mapTo(HashSet()) { it.toEpochDay() }

    // активность каждого берётся в долях, иначе часы выбирал бы тот, кто пишет больше
    private fun findSharedHours(mine: List<Int>, theirs: List<Int>): SharedHours? {
        if (mine.sum() == 0 || theirs.sum() == 0)
            return null

        val overlap = List(24) {
            minOf(mine[it] / mine.sum().toDouble(), theirs[it] / theirs.sum().toDouble())
        }

        val peak = overlap.indices.maxBy { overlap[it] }

        if (overlap[peak] == 0.0)
            return null

        fun isBusy(hour: Int) =
            overlap[Math.floorMod(hour, 24)] >= overlap[peak] * MIN_OVERLAP

        var start = peak
        var length = 1

        while (length < MAX_SHARED_HOURS) {
            val canGrowBack = isBusy(start - 1)
            val canGrowForward = isBusy(start + length)

            if (!canGrowBack && !canGrowForward)
                break

            val previous = overlap[Math.floorMod(start - 1, 24)]
            val next = overlap[Math.floorMod(start + length, 24)]

            if (canGrowBack && (!canGrowForward || previous > next))
                start--

            length++
        }

        val hours = (start until start + length).map { Math.floorMod(it, 24) }
        val messages = hours.sumOf { mine[it] + theirs[it] }

        return SharedHours(
            hours.first(),
            length,
            messages / (mine.sum() + theirs.sum()).toDouble()
        )
    }

    private fun findCommonWords(mine: List<TermStats>, theirs: List<TermStats>): List<CommonWord> {
        val theirCounts = theirs.associate { it.term to it.count }

        return mine
            .mapNotNull { word -> theirCounts[word.term]?.let { CommonWord(word.term, word.count, it) } }
            .sortedWith(compareByDescending<CommonWord> { minOf(it.mine, it.theirs) }.thenBy { it.term })
    }
}