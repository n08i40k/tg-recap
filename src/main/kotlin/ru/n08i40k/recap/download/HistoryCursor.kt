package ru.n08i40k.recap.download

import org.telegram.tgnet.TLRPC

internal fun interface HistorySource {
    // страница от новых сообщений к старым: до даты, если id равен нулю, иначе старше этого id
    suspend fun load(offsetDate: Int, offsetId: Int): List<TLRPC.Message>
}

internal class HistoryCursor(
    private val source: HistorySource
) {
    private class Page(val messages: List<TLRPC.Message>, val untilDate: Int) {
        val isEmpty = messages.isEmpty()

        // у пустых заглушек нет даты
        val oldestDate = messages
            .lastOrNull { it !is TLRPC.TL_messageEmpty }
            ?.date
            ?: untilDate
    }

    private var page: Page? = null

    val isStartReached: Boolean
        get() = page?.isEmpty == true

    // периоды запрашиваются от новых к старым
    suspend fun read(
        fromDate: Int,
        toDate: Int,
        onMessage: (TLRPC.Message) -> Unit
    ) {
        var current = page
            ?.takeIf { toDate <= it.untilDate && (it.isEmpty || toDate >= it.oldestDate) }
            ?: open(Page(source.load(toDate + 1, 0), toDate))

        while (true) {
            current.messages
                .filter { it.date in fromDate..toDate }
                .forEach(onMessage)

            if (current.isEmpty || current.oldestDate < fromDate)
                return

            current = open(Page(source.load(0, current.messages.last().id), current.oldestDate))
        }
    }

    fun restart() {
        page = page?.takeIf { it.isEmpty }
    }

    private fun open(page: Page): Page {
        this.page = page
        return page
    }
}
