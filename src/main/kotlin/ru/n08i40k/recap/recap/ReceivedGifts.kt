package ru.n08i40k.recap.recap

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withTimeoutOrNull
import org.telegram.messenger.UserConfig
import org.telegram.tgnet.TLRPC
import org.telegram.tgnet.tl.TL_stars
import ru.n08i40k.recap.core.report.RecapPeriod
import ru.n08i40k.recap.download.TelegramRequester
import java.time.LocalDate
import java.time.ZoneId
import java.util.concurrent.ConcurrentHashMap

// ссылки на файлы подарков устаревают, поэтому список запрашивается при показе
internal class ReceivedGifts(private val accountId: Int) {
    companion object {
        private const val TIMEOUT_MS = 2_500L
        private const val PAGE_SIZE = 100
        private const val MAX_PAGES = 10
        private const val MAX_GIFTS = 7

        private val loaded: MutableMap<Pair<Long, RecapPeriod>, List<TLRPC.Document>> = ConcurrentHashMap()

        fun clear() = loaded.clear()
    }

    private val ownerUserId = UserConfig.getInstance(accountId).clientUserId

    suspend fun load(period: RecapPeriod): List<TLRPC.Document> {
        val key = ownerUserId to period

        loaded[key]?.let { return it }

        return try {
            withTimeoutOrNull(TIMEOUT_MS) { mostValuable(request(period)) }
                ?.also { loaded[key] = it }
                .orEmpty()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            emptyList()
        }
    }

    private suspend fun request(period: RecapPeriod): List<TL_stars.StarGift> {
        val requester = TelegramRequester(accountId, responseCache = null, awaitAllowed = {}, onWait = {})
        val dates = secondsOf(period.start) until secondsOf(period.endExclusive)
        val gifts = ArrayList<TL_stars.StarGift>()
        var offset: String? = ""

        repeat(MAX_PAGES) {
            val request = TL_stars.getSavedStarGifts().apply {
                peer = TLRPC.TL_inputPeerSelf()
                this.offset = offset
                limit = PAGE_SIZE
            }

            val page = requester.request(request) as TL_stars.TL_payments_savedStarGifts

            page.gifts
                .filter { it.date in dates }
                .mapTo(gifts) { it.gift }

            offset = page.next_offset

            if (offset.isNullOrEmpty())
                return gifts
        }

        return gifts
    }

    private fun secondsOf(day: LocalDate): Int =
        day.atStartOfDay(ZoneId.systemDefault()).toEpochSecond().toInt()

    private fun mostValuable(gifts: List<TL_stars.StarGift>): List<TLRPC.Document> =
        gifts
            .sortedWith(
                compareByDescending<TL_stars.StarGift> { it is TL_stars.TL_starGiftUnique }
                    .thenByDescending { it.stars }
            )
            .mapNotNull { it.document }
            .distinctBy { it.id }
            .take(MAX_GIFTS)
}
