package ru.n08i40k.recap.download

import org.telegram.tgnet.TLRPC
import org.telegram.tgnet.tl.TL_account
import org.telegram.tgnet.tl.TL_stars
import org.telegram.tgnet.tl.TL_stories
import ru.n08i40k.recap.core.account.AccountStats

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

    private suspend fun loadSessions(): Int {
        val response = requester.request(TL_account.getAuthorizations())

        return (response as TL_account.authorizations).authorizations.size
    }

    private suspend fun loadStars(): Stars {
        var offset: String? = ""
        var spent = 0L
        var received = 0L

        repeat(MAX_PAGES) {
            val request = TL_stars.TL_payments_getStarsTransactions().apply {
                peer = TLRPC.TL_inputPeerSelf()
                this.offset = offset
                limit = PAGE_SIZE
            }

            val page = requester.request(request) as TL_stars.StarsStatus

            page.history
                .filter { it.date in fromDate..toDate }
                .filterNot { it.failed || it.pending || it.refund }
                .forEach {
                    if (it.amount.amount < 0)
                        spent -= it.amount.amount
                    else
                        received += it.amount.amount
                }

            offset = page.next_offset

            if (offset.isNullOrEmpty() || page.history.any { it.date < fromDate })
                return Stars(spent, received)
        }

        return Stars(spent, received)
    }

    private suspend fun loadGifts(): Int {
        var offset: String? = ""
        var gifts = 0

        repeat(MAX_PAGES) {
            val request = TL_stars.getSavedStarGifts().apply {
                peer = TLRPC.TL_inputPeerSelf()
                this.offset = offset
                limit = PAGE_SIZE
            }

            val page = requester.request(request) as TL_stars.TL_payments_savedStarGifts

            gifts += page.gifts.count { it.date in fromDate..toDate }
            offset = page.next_offset

            if (offset.isNullOrEmpty())
                return gifts
        }

        return gifts
    }

    private suspend fun loadStories(): Int {
        var offsetId = 0
        var stories = 0

        repeat(MAX_PAGES) {
            val request = TL_stories.TL_stories_getStoriesArchive().apply {
                peer = TLRPC.TL_inputPeerSelf()
                offset_id = offsetId
                limit = PAGE_SIZE
            }

            val page = (requester.request(request) as TL_stories.TL_stories_stories).stories

            stories += page.count { it.date in fromDate..toDate }

            if (page.isEmpty() || page.any { it.date in 1 until fromDate })
                return stories

            offsetId = page.last().id
        }

        return stories
    }
}
