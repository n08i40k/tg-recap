package ru.n08i40k.recap.core.month

import ru.n08i40k.recap.core.chat.ChatType
import ru.n08i40k.recap.core.history.Coverage
import ru.n08i40k.recap.core.history.HistoryCoverage
import ru.n08i40k.recap.core.message.MessageFact
import ru.n08i40k.recap.core.text.MessageTone
import java.time.Instant
import java.time.ZoneId

class ChatHistoryBuilder(
    chatType: ChatType,
    private val zone: ZoneId,
    private val tone: MessageTone = MessageTone()
) {
    private val keepsOthersTrace = chatType != ChatType.GROUP && chatType != ChatType.CHANNEL

    private val months = HashMap<Int, ChatMonthBuilder>()

    fun add(fact: MessageFact, dialogId: Long) {
        if (fact.isAutomatic)
            return

        val day = Instant.ofEpochSecond(fact.date.toLong()).atZone(zone).toLocalDate()
        val month = monthOf(day.year, day.monthValue)

        months
            .getOrPut(month) { ChatMonthBuilder(month, keepsOthersTrace, tone) }
            .add(fact, dialogId, day.dayOfMonth)
    }

    fun build(coverages: List<HistoryCoverage>, untilDate: Int): List<ChatMonth> {
        val firstMonth = months.keys.minOrNull()
            ?: return emptyList()

        val lastDay = Instant.ofEpochSecond(untilDate.toLong()).atZone(zone).toLocalDate()

        return (firstMonth..monthOf(lastDay.year, lastDay.monthValue)).mapNotNull { month ->
            val to = minOf(startOfMonth(month + 1, zone), untilDate)
            val coverage = worstOf(coverages.map { it.of(startOfMonth(month, zone), to) })

            // пустой месяц нужен, только чтобы отличить тишину от незагруженной истории
            if (month !in months && coverage == Coverage.FULL)
                return@mapNotNull null

            (months[month] ?: ChatMonthBuilder(month, keepsOthersTrace, tone)).build(
                coverage,
                isHistoryStart = month == firstMonth
                        && coverages.all { it.of(0, to) == Coverage.FULL }
            )
        }
    }

    fun buildMonth(month: Int, coverage: Coverage, isHistoryStart: Boolean): ChatMonth =
        (months[month] ?: ChatMonthBuilder(month, keepsOthersTrace, tone))
            .build(coverage, isHistoryStart)

    private fun worstOf(coverages: List<Coverage>): Coverage =
        when {
            Coverage.PARTIAL in coverages -> Coverage.PARTIAL
            Coverage.UNKNOWN in coverages -> Coverage.UNKNOWN
            else -> Coverage.FULL
        }
}