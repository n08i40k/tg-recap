package ru.n08i40k.recap.recap

import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import ru.n08i40k.recap.core.channel.ChannelReport
import ru.n08i40k.recap.core.channel.ChannelReportBuilder
import ru.n08i40k.recap.core.channel.ChannelSnapshot
import ru.n08i40k.recap.core.month.monthOf
import ru.n08i40k.recap.core.report.PairReport
import ru.n08i40k.recap.core.report.RecapPeriod
import ru.n08i40k.recap.core.report.RecapReport
import ru.n08i40k.recap.storage.AccountStatsStorage
import ru.n08i40k.recap.storage.HiddenChats
import ru.n08i40k.recap.storage.MonthStorage
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArraySet

class RecapRepository(
    private val storage: MonthStorage
) {
    private companion object {
        val FRESHNESS: Duration = Duration.ofMinutes(10)
        val SHOWN_FRESHNESS: Duration = Duration.ofHours(3)
    }

    private val collectedAccounts = ConcurrentHashMap<Int, CollectedAccount>()
    private val progressListeners = CopyOnWriteArraySet<(done: Int, total: Int) -> Unit>()
    private val mutex = Mutex()

    suspend fun deleteAll() = mutex.withLock {
        collectedAccounts.clear()
        storage.deleteAll()
        FirstMessages.clear()
        ReceivedGifts.clear()
    }

    suspend fun load(
        accountId: Int,
        ownerUserId: Long,
        period: RecapPeriod? = null,
        chatId: Long? = null,
        onProgress: (done: Int, total: Int) -> Unit
    ): RecapReport = lockWithProgress(onProgress) {
        val account = findAccount(accountId, ownerUserId, SHOWN_FRESHNESS)

        val today = account.now.atZone(account.zone).toLocalDate()

        val requested = period ?: RecapPeriod.default(today)
        val loader = ReportLoader(storage)

        if (chatId != null)
            return@lockWithProgress loader.loadChat(account, resolve(requested, account, today), chatId)

        val resolved = resolve(requested, account, today)
        val hiddenChats = HiddenChats.get(ownerUserId)

        loader.load(account, resolved, hiddenChats).copy(
            account = AccountStatsStorage.load(ownerUserId, requested),
            streaks = StreaksPlugin.load(ownerUserId)?.within(resolved, hiddenChats)
        )
    }

    suspend fun findMonths(ownerUserId: Long): List<Int> =
        storage.findMonths(ownerUserId, ZoneId.systemDefault())

    private suspend fun resolve(
        period: RecapPeriod,
        account: CollectedAccount,
        today: LocalDate
    ): RecapPeriod {
        if (period != RecapPeriod.ALL_TIME)
            return period

        val firstMonth = storage.findMonths(account.ownerUserId, account.zone).firstOrNull()
            ?: monthOf(today.year, today.monthValue)

        return RecapPeriod.allTime(LocalDate.of(firstMonth / 12, firstMonth % 12 + 1, 1), today)
    }

    suspend fun loadPair(
        accountId: Int,
        ownerUserId: Long,
        period: RecapPeriod?,
        chatId: Long,
        onProgress: (done: Int, total: Int) -> Unit
    ): PairReport? = lockWithProgress(onProgress) {
        val account = findAccount(accountId, ownerUserId, SHOWN_FRESHNESS)

        val chat = account.findPerson(chatId)
            ?: return@lockWithProgress null

        CacheCollector(accountId, storage).collectMirrored(account, chat)

        val today = account.now.atZone(account.zone).toLocalDate()
        val requested = period ?: RecapPeriod.default(today)

        ReportLoader(storage).loadPair(account, resolve(requested, account, today), chat)
    }

    suspend fun loadChannel(
        ownerUserId: Long,
        channelId: Long,
        period: RecapPeriod
    ): ChannelReport? {
        val zone = ZoneId.systemDefault()

        val snapshot = storage.loadChannel(ownerUserId, channelId, period, zone)
            ?: return null

        return ChannelReportBuilder(shownPeriod(period, snapshot, zone), zone).build(channelId, snapshot)
    }

    private fun shownPeriod(period: RecapPeriod, snapshot: ChannelSnapshot, zone: ZoneId): RecapPeriod {
        if (period != RecapPeriod.ALL_TIME)
            return period

        fun dayOf(date: Int) = Instant.ofEpochSecond(date.toLong()).atZone(zone).toLocalDate()

        val firstPost = snapshot.posts.minOfOrNull { it.date } ?: snapshot.savedAt

        return RecapPeriod.allTime(dayOf(firstPost), dayOf(snapshot.savedAt))
    }

    fun isCollected(accountId: Int, ownerUserId: Long): Boolean =
        findCollected(accountId, ownerUserId, FRESHNESS) != null

    suspend fun collect(
        accountId: Int,
        ownerUserId: Long,
        onProgress: (done: Int, total: Int) -> Unit
    ): CollectedAccount = lockWithProgress(onProgress) { findAccount(accountId, ownerUserId, FRESHNESS) }

    // сбор мог начать другой экран, ожидающий тоже должен видеть его прогресс
    private suspend fun <T> lockWithProgress(
        onProgress: (done: Int, total: Int) -> Unit,
        block: suspend () -> T
    ): T {
        progressListeners.add(onProgress)

        try {
            return mutex.withLock { block() }
        } finally {
            progressListeners.remove(onProgress)
        }
    }

    private fun findCollected(accountId: Int, ownerUserId: Long, freshness: Duration): CollectedAccount? =
        collectedAccounts[accountId]
            ?.takeIf { it.ownerUserId == ownerUserId }
            ?.takeIf { Duration.between(it.now, Instant.now()) < freshness }

    private suspend fun findAccount(
        accountId: Int,
        ownerUserId: Long,
        freshness: Duration
    ): CollectedAccount =
        findCollected(accountId, ownerUserId, freshness)
            ?: CacheCollector(accountId, storage)
                .collect { done, total -> progressListeners.forEach { it(done, total) } }
                .also { collectedAccounts[accountId] = it }
}