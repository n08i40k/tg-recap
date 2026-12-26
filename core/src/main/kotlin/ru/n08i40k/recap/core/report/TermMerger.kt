package ru.n08i40k.recap.core.report

import ru.n08i40k.recap.core.month.TermCount
import kotlin.math.ln

internal class TermMerger {
    private companion object {
        const val COMMON_TERM_MIN_CHATS = 10
        const val COMMON_TERM_CHAT_SHARE = 0.8

        const val MONTH_WORD_MIN_COUNT = 5
        const val MONTH_WORD_MIN_DAYS = 3
    }

    // день месяца в разных чатах один и тот же, поэтому маски объединяются по месяцу
    private val daysByMonth = HashMap<String, HashMap<Int, Int>>()
    private val countsByMonth = HashMap<Int, HashMap<String, Int>>()
    private val counts = HashMap<String, Int>()
    private val chats = HashMap<String, HashSet<Long>>()
    private val allChats = HashSet<Long>()

    fun add(chatId: Long, month: Int, terms: List<TermCount>?) {
        if (terms.isNullOrEmpty())
            return

        allChats.add(chatId)

        for (term in terms) {
            counts.merge(term.term, term.count, Int::plus)
            countsByMonth.getOrPut(month, ::HashMap).merge(term.term, term.count, Int::plus)
            daysByMonth.getOrPut(term.term, ::HashMap).merge(month, term.days, Int::or)
            chats.getOrPut(term.term, ::HashSet).add(chatId)
        }
    }

    val total: Int
        get() = counts.values.sum()

    fun countOf(term: String): Int =
        counts[term] ?: 0

    fun top(limit: Int, minDays: Int = 1): List<TermStats> =
        all(minDays)
            .sortedWith(compareByDescending<TermStats> { it.count }.thenBy { it.term })
            .take(limit)

    fun all(minDays: Int): List<TermStats> =
        counts
            .map { (term, count) -> TermStats(term, count, daysOf(term)) }
            .filter { it.days >= minDays }

    fun isCommonEverywhere(term: String): Boolean =
        allChats.size >= COMMON_TERM_MIN_CHATS
                && chats[term].orEmpty().size >= allChats.size * COMMON_TERM_CHAT_SHARE

    fun distinctiveByMonth(): Map<Int, TermStats> {
        if (countsByMonth.size < 2)
            return emptyMap()

        val total = total.toDouble()

        return countsByMonth
            .mapNotNull { (month, monthCounts) ->
                val monthTotal = monthCounts.values.sum().toDouble()

                monthCounts
                    .filter { (term, count) ->
                        count >= MONTH_WORD_MIN_COUNT
                                && Integer.bitCount(daysByMonth[term]!![month]!!) >= MONTH_WORD_MIN_DAYS
                    }
                    .map { (term, count) ->
                        term to count * ln((count / monthTotal) / (countOf(term) / total))
                    }
                    .filter { it.second > 0 }
                    .sortedWith(compareByDescending<Pair<String, Double>> { it.second }.thenBy { it.first })
                    .firstOrNull()
                    ?.let { (term, _) ->
                        month to TermStats(
                            term,
                            monthCounts.getValue(term),
                            Integer.bitCount(daysByMonth[term]!![month]!!)
                        )
                    }
            }
            .toMap()
            .toSortedMap()
    }

    private fun daysOf(term: String): Int =
        daysByMonth[term].orEmpty().values.sumOf(Integer::bitCount)
}