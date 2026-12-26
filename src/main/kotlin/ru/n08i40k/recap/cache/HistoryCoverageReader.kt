package ru.n08i40k.recap.cache

import ru.n08i40k.recap.core.history.HistoryCoverage
import ru.n08i40k.recap.core.history.HistoryGap

object HistoryCoverageReader {
    private const val HOLES_QUERY = "SELECT start, end FROM messages_holes WHERE uid = ?"

    private const val DATE_BEFORE_QUERY =
        "SELECT date FROM messages_v2 WHERE uid = ? AND mid > 0 AND mid <= ? ORDER BY mid DESC LIMIT 1"

    private const val DATE_AFTER_QUERY =
        "SELECT date FROM messages_v2 WHERE uid = ? AND mid >= ? ORDER BY mid ASC LIMIT 1"

    suspend fun read(database: CacheDatabase, dialogId: Long): HistoryCoverage {
        val holes = database.query(HOLES_QUERY, dialogId) { it.intValue(0) to it.intValue(1) }

        // пара (1, 1) отмечает, что загружено начало истории
        val gaps = holes
            .filter { (start, end) -> start != end }
            .map { (start, end) ->
                HistoryGap(
                    fromDate = findDate(database, DATE_BEFORE_QUERY, dialogId, start) ?: 0,
                    toDate = findDate(database, DATE_AFTER_QUERY, dialogId, end) ?: Int.MAX_VALUE
                )
            }

        return HistoryCoverage(gaps, isKnown = holes.isNotEmpty())
    }

    private suspend fun findDate(
        database: CacheDatabase,
        query: String,
        dialogId: Long,
        messageId: Int
    ): Int? =
        database.query(query, dialogId, messageId) { it.intValue(0) }
            .firstOrNull()
}
