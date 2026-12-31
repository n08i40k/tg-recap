package ru.n08i40k.recap.storage

import org.telegram.messenger.UserConfig
import ru.n08i40k.recap.core.account.LoginEvent
import ru.n08i40k.recap.core.channel.ChannelSnapshot
import ru.n08i40k.recap.core.channel.ChannelSnapshotCodec
import ru.n08i40k.recap.core.history.Coverage
import ru.n08i40k.recap.core.month.ChatMonth
import ru.n08i40k.recap.core.month.ChatMonthCodec
import ru.n08i40k.recap.core.month.TraceFlag
import ru.n08i40k.recap.core.month.startOfMonth
import ru.n08i40k.recap.core.report.RecapPeriod
import java.time.Instant
import java.time.ZoneId

class MonthStorage(
    private val dao: StoredMonthDao,
    private val loginDao: StoredLoginDao,
    private val channelDao: ChannelSnapshotDao
) {
    private companion object {
        const val OPEN_MONTH_FRESHNESS_SECONDS = 12 * 60 * 60
    }

    suspend fun save(
        ownerUserId: Long,
        chatId: Long,
        zone: ZoneId,
        months: List<ChatMonth>,
        readAt: Instant,
        isMirrored: Boolean = false
    ) {
        val stored = dao.findSummaries(ownerUserId, chatId, zone.id, isMirrored)
            .associateBy { it.month }

        val updated = months
            .map { toStored(ownerUserId, chatId, zone, it, readAt, isMirrored) }
            .filterNot { month -> stored[month.month]?.let { isPoorer(month, it, zone) } ?: false }

        dao.insert(updated)
    }

    suspend fun load(
        ownerUserId: Long,
        chatId: Long,
        zone: ZoneId,
        isMirrored: Boolean = false
    ): List<ChatMonth> =
        dao.findPayloads(ownerUserId, chatId, zone.id, isMirrored)
            .map(ChatMonthCodec::decode)

    suspend fun findMonths(ownerUserId: Long, zone: ZoneId): List<Int> =
        dao.findMonths(ownerUserId, zone.id)

    suspend fun saveLogins(ownerUserId: Long, logins: List<LoginEvent>) =
        loginDao.insert(
            logins.map { StoredLogin(ownerUserId, it.date, it.kind, it.device, it.place) }
        )

    suspend fun loadLogins(ownerUserId: Long): List<LoginEvent> =
        loginDao.find(ownerUserId)
            .map { LoginEvent(it.date, it.kind, it.device, it.place) }

    suspend fun saveChannel(
        ownerUserId: Long,
        channelId: Long,
        period: RecapPeriod,
        zone: ZoneId,
        snapshot: ChannelSnapshot
    ) =
        channelDao.insert(
            StoredChannelSnapshot(
                ownerUserId,
                channelId,
                period.start.toEpochDay(),
                period.endExclusive.toEpochDay(),
                zone.id,
                ChannelSnapshotCodec.VERSION,
                snapshot.savedAt,
                ChannelSnapshotCodec.encode(snapshot)
            )
        )

    suspend fun loadChannel(
        ownerUserId: Long,
        channelId: Long,
        period: RecapPeriod,
        zone: ZoneId
    ): ChannelSnapshot? =
        channelDao
            .find(
                ownerUserId,
                channelId,
                period.start.toEpochDay(),
                period.endExclusive.toEpochDay(),
                zone.id,
                ChannelSnapshotCodec.VERSION
            )
            ?.let { ChannelSnapshotCodec.decode(it.payload) }

    suspend fun findMissingMonths(
        ownerUserId: Long,
        chatId: Long,
        zone: ZoneId,
        months: IntRange,
        target: Coverage,
        lastMessageDate: Int?,
        isMirrored: Boolean = false
    ): List<Int> {
        val stored = dao.findSummaries(ownerUserId, chatId, zone.id, isMirrored)
        val historyStart = stored.firstOrNull { it.isHistoryStart }?.month ?: months.first
        val now = Instant.now().epochSecond.toInt()

        val ready = stored
            .filter { rankOf(it.coverage) >= rankOf(target) }
            .filter { isClosed(it, zone) || isOpenMonthFresh(it, zone, now, lastMessageDate) }
            .mapTo(HashSet()) { it.month }

        return months.filter { it >= historyStart && it !in ready }
    }

    suspend fun deleteUnusable() {
        dao.deleteOutdated(ChatMonthCodec.ALGORITHM_VERSION)
        channelDao.deleteOutdated(ChannelSnapshotCodec.VERSION)

        val activeUserIds = (0 until UserConfig.MAX_ACCOUNT_COUNT)
            .map { UserConfig.getInstance(it).apply { loadConfig() } }
            .filter { it.isClientActivated }
            .map { it.clientUserId }

        dao.deleteAllExcept(activeUserIds)
        loginDao.deleteAllExcept(activeUserIds)
        channelDao.deleteAllExcept(activeUserIds)
        HiddenChats.clearAllExcept(activeUserIds)
        AccountStatsStorage.deleteAllExcept(activeUserIds)
        CollectedChats.deleteAllExcept(activeUserIds)
    }

    suspend fun deleteAll() {
        dao.deleteAll()
        loginDao.deleteAll()
        channelDao.deleteAll()
        AccountStatsStorage.deleteAllExcept(emptyList())
        CollectedChats.deleteAllExcept(emptyList())
    }

    // клиент мог очистить кеш, и месяц прочитан хуже, чем в прошлый раз
    private fun isPoorer(month: StoredMonth, stored: StoredMonthSummary, zone: ZoneId): Boolean {
        val rank = rankOf(month.coverage)
        val storedRank = rankOf(stored.coverage)

        if (rank != 0 && rank >= storedRank)
            return false

        // чужих сообщений в кеше может прибавиться, а части моих там нет
        if (rank < storedRank)
            return isClosed(stored, zone)
                    || stored.ownMessages > month.ownMessages
                    || stored.messages >= month.messages

        return stored.messages > month.messages
    }

    private fun isClosed(stored: StoredMonthSummary, zone: ZoneId): Boolean =
        stored.savedAt >= startOfMonth(stored.month + 1, zone)

    private fun isOpenMonthFresh(
        stored: StoredMonthSummary,
        zone: ZoneId,
        now: Int,
        lastMessageDate: Int?
    ): Boolean {
        if (now >= startOfMonth(stored.month + 1, zone))
            return false

        val hasNoNewMessages = lastMessageDate != null && lastMessageDate < stored.savedAt

        return hasNoNewMessages || now - stored.savedAt < OPEN_MONTH_FRESHNESS_SECONDS
    }

    private fun rankOf(coverage: Coverage): Int =
        when (coverage) {
            Coverage.FULL -> 2
            Coverage.OWN -> 1
            Coverage.PARTIAL, Coverage.UNKNOWN -> 0
        }

    private fun toStored(
        ownerUserId: Long,
        chatId: Long,
        zone: ZoneId,
        month: ChatMonth,
        readAt: Instant,
        isMirrored: Boolean
    ) =
        StoredMonth(
            ownerUserId,
            chatId,
            month.month,
            zone.id,
            isMirrored,
            ChatMonthCodec.ALGORITHM_VERSION,
            month.coverage,
            month.isHistoryStart,
            savedAt = readAt.epochSecond.toInt(),
            messages = month.trace.size + month.othersByDay.sum(),
            ownMessages = (0 until month.trace.size).count { month.trace.has(it, TraceFlag.MINE) },
            payload = ChatMonthCodec.encode(month)
        )
}