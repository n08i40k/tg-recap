package ru.n08i40k.recap.cache

import org.telegram.SQLite.SQLiteCursor
import org.telegram.tgnet.TLRPC
import ru.n08i40k.recap.core.message.MessageFact

class CacheMessageReader(
    private val database: CacheDatabase,
    private val mapper: MessageFactMapper
) {
    private companion object {
        const val PAGE_SIZE = 2000

        const val HISTORY_QUERY =
            """
            SELECT mid, date, send_state, out, data
            FROM messages_v2
            WHERE uid = ? AND date >= ? AND date <= ? AND (date < ? OR mid < ?) AND mid > 0
            ORDER BY date DESC, mid DESC
            LIMIT ?
            """

        // сообщения форума обычно лежат в обеих таблицах
        const val TOPICS_QUERY =
            """
            SELECT mid, date, send_state, out, data
            FROM messages_topics AS topic
            WHERE uid = ? AND date >= ? AND date < ? AND mid > 0 AND mid < ?
                AND NOT EXISTS (
                    SELECT 1 FROM messages_v2 AS message
                    WHERE message.uid = topic.uid AND message.mid = topic.mid
                )
            GROUP BY mid
            ORDER BY mid DESC
            LIMIT ?
            """
    }

    private class Row(
        val id: Int,
        val date: Int,
        val fact: MessageFact?
    )

    var brokenRows = 0
        private set

    suspend fun read(
        dialogId: Long,
        fromDate: Int,
        toDate: Int,
        onMessage: (MessageFact) -> Unit
    ) {
        var lastDate = toDate
        var lastId = 0

        do {
            val page = database.query(
                HISTORY_QUERY,
                dialogId,
                fromDate,
                lastDate,
                lastDate,
                lastId,
                PAGE_SIZE
            ) { readRow(it, dialogId) }

            page.forEach { row -> row.fact?.let(onMessage) }

            page.lastOrNull()?.let {
                lastDate = it.date
                lastId = it.id
            }
        } while (page.size == PAGE_SIZE)

        readTopics(dialogId, fromDate, toDate, onMessage)
    }

    private suspend fun readTopics(
        dialogId: Long,
        fromDate: Int,
        toDate: Int,
        onMessage: (MessageFact) -> Unit
    ) {
        var lastId = Int.MAX_VALUE

        do {
            val page = database.query(
                TOPICS_QUERY,
                dialogId,
                fromDate,
                toDate,
                lastId,
                PAGE_SIZE
            ) { readRow(it, dialogId) }

            page.forEach { row -> row.fact?.let(onMessage) }
            page.lastOrNull()?.let { lastId = it.id }
        } while (page.size == PAGE_SIZE)
    }

    private fun readRow(cursor: SQLiteCursor, dialogId: Long): Row {
        val id = cursor.intValue(0)
        val isSent = cursor.intValue(2) == 0

        val fact =
            if (isSent)
                readFact(cursor, dialogId, id)
            else
                null

        return Row(id, date = cursor.intValue(1), fact)
    }

    private fun readFact(cursor: SQLiteCursor, dialogId: Long, id: Int): MessageFact? =
        try {
            val message = cursor.messageAt(4)
                .apply {
                    this.id = id
                    this.out = cursor.intValue(3) != 0
                }

            mapper.map(message, dialogId)
        } catch (_: Exception) {
            brokenRows++
            null
        }
}

internal fun SQLiteCursor.messageAt(column: Int): TLRPC.Message {
    val buffer = byteBufferValue(column)

    try {
        return TLRPC.Message.TLdeserialize(buffer, buffer.readInt32(false), false)
    } finally {
        buffer?.reuse()
    }
}
