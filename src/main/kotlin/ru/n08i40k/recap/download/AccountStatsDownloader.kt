package ru.n08i40k.recap.download

import ru.n08i40k.recap.core.account.AccountStats
import ru.n08i40k.recap.tl.TlGifts
import ru.n08i40k.recap.tl.TlSessions
import ru.n08i40k.recap.tl.TlStars
import ru.n08i40k.recap.tl.TlStories

internal class AccountStatsDownloader(
    private val requester: TelegramRequester,
    private val fromDate: Int,
    private val toDate: Int
) {
    private companion object {
        const val PAGE_SIZE = 100
        const val MAX_PAGES = 50
    }

    private class Stars(val spent: Long, val received: Long)

    suspend fun download(): AccountStats {
        val stars = orNull { loadStars() }

        return AccountStats(
            sessions = orNull { loadSessions() },
            starsSpent = stars?.spent,
            starsReceived = stars?.received,
            gifts = orNull { loadGifts() },
            stories = orNull { loadStories() }
        )
    }

    private suspend fun <T> orNull(load: suspend () -> T): T? =
        try {
            load()
        } catch (e: AccountUnavailableException) {
            throw e
        } catch (_: RequestException) {
            null
        }

    private suspend fun loadSessions(): Int =
        TlSessions.countOf(requester.request(TlSessions.request()))

    private suspend fun loadStars(): Stars {
        var offset: String? = ""
        var spent = 0L
        var received = 0L

        repeat(MAX_PAGES) {
            val page = requester.request(TlStars.request(offset, PAGE_SIZE))
            val transactions = TlStars.transactionsOf(page)

            transactions
                .filter { it.date in fromDate..toDate }
                .filterNot { it.failed || it.pending || it.refund }
                .forEach {
                    if (it.amount.amount < 0)
                        spent -= it.amount.amount
                    else
                        received += it.amount.amount
                }

            offset = TlStars.nextOffsetOf(page)

            if (offset.isNullOrEmpty() || transactions.any { it.date < fromDate })
                return Stars(spent, received)
        }

        return Stars(spent, received)
    }

    private suspend fun loadGifts(): Int {
        var offset: String? = ""
        var gifts = 0

        repeat(MAX_PAGES) {
            val page = requester.request(TlGifts.request(offset, PAGE_SIZE))

            gifts += TlGifts.giftsOf(page).count { it.date in fromDate..toDate }
            offset = TlGifts.nextOffsetOf(page)

            if (offset.isNullOrEmpty())
                return gifts
        }

        return gifts
    }

    private suspend fun loadStories(): Int {
        var offsetId = 0
        var stories = 0

        repeat(MAX_PAGES) {
            val response = requester.request(TlStories.archiveRequest(offsetId, PAGE_SIZE))
            val page = TlStories.storiesOf(response)

            stories += page.count { it.date in fromDate..toDate }

            if (page.isEmpty() || page.any { it.date in 1 until fromDate })
                return stories

            offsetId = page.last().id
        }

        return stories
    }
}
