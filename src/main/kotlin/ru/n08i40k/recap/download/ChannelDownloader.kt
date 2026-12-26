package ru.n08i40k.recap.download

import org.telegram.messenger.MessagesController
import org.telegram.messenger.UserConfig
import org.telegram.tgnet.TLRPC
import ru.n08i40k.recap.cache.MessageFactMapper
import ru.n08i40k.recap.core.channel.ChannelAudience
import ru.n08i40k.recap.core.channel.ChannelPost
import ru.n08i40k.recap.core.channel.ChannelSnapshot
import ru.n08i40k.recap.core.channel.PostReaction
import ru.n08i40k.recap.core.chat.ChatType
import ru.n08i40k.recap.core.history.Coverage
import ru.n08i40k.recap.core.message.MessageFact
import ru.n08i40k.recap.core.message.MessageKind
import ru.n08i40k.recap.core.month.ChatHistoryBuilder
import ru.n08i40k.recap.core.month.monthOf
import ru.n08i40k.recap.core.report.RecapPeriod
import ru.n08i40k.recap.recap.ChannelAccess
import ru.n08i40k.recap.storage.MonthStorage
import ru.n08i40k.recap.util.Logger
import java.time.Instant
import java.time.ZoneId

internal class ChannelDownloader(
    private val accountId: Int,
    private val dialogId: Long,
    private val period: RecapPeriod,
    private val storage: MonthStorage,
    private val requester: TelegramRequester,
    private val onProgress: (Float) -> Unit
) {
    private companion object {
        val SKIPPED_KINDS = setOf(
            MessageKind.SERVICE,
            MessageKind.JOIN,
            MessageKind.LEAVE,
            MessageKind.CALL,
            MessageKind.GROUP_CALL
        )
    }

    private val ownerUserId = UserConfig.getInstance(accountId).clientUserId
    private val mapper = MessageFactMapper(ownerUserId)
    private val zone = ZoneId.systemDefault()
    private val now = Instant.now().epochSecond.toInt()

    private val posts = ArrayList<ChannelPost>()
    private val history = ChatHistoryBuilder(ChatType.UNKNOWN, zone)

    suspend fun download() {
        val chat = ChannelAccess.find(accountId, dialogId)
            ?: throw RequestException("CHAT_ADMIN_REQUIRED")

        val full = requester.request(
            TLRPC.TL_channels_getFullChannel().apply { channel = MessagesController.getInputChannel(chat) }
        ) as TLRPC.TL_messages_chatFull

        downloadPosts(FullHistorySource(requester, MessagesController.getInputPeer(chat)))

        val snapshot = ChannelSnapshot(
            now,
            full.full_chat.participants_count,
            posts,
            buildMonths(),
            loadAudience(chat, full.full_chat)
        )

        storage.saveChannel(ownerUserId, dialogId, period, zone, snapshot)
        Logger.info("[Channel] posts: ${posts.size}, stats: ${snapshot.audience != null}")
    }

    private suspend fun downloadPosts(source: HistorySource) {
        val fromDate = period.start.atStartOfDay(zone).toEpochSecond().toInt()
        val toDate = minOf(period.endExclusive.atStartOfDay(zone).toEpochSecond() - 1, now.toLong()).toInt()

        HistoryCursor(source).read(fromDate, toDate) { message ->
            mapper.map(message, dialogId)
                ?.takeIf { it.kind !in SKIPPED_KINDS }
                ?.let { add(it, message) }

            onProgress((toDate - message.date) / (toDate - fromDate).toFloat())
        }
    }

    private fun add(fact: MessageFact, message: TLRPC.Message) {
        posts.add(
            ChannelPost(
                fact.id,
                fact.date,
                fact.kind,
                fact.albumId,
                fact.isForwarded,
                message.views,
                message.forwards,
                message.replies?.takeIf { it.comments }?.replies ?: 0,
                fact.reactions.map { PostReaction(it.key, it.count) }
            )
        )

        // посты считаются как свои сообщения, отложенные для канала обычны
        history.add(fact.copy(isMine = true, isAutomatic = false, reactions = emptyList()), dialogId)
    }

    private fun buildMonths() =
        posts
            .map { Instant.ofEpochSecond(it.date.toLong()).atZone(zone).toLocalDate() }
            .map { monthOf(it.year, it.monthValue) }
            .distinct()
            .map { history.buildMonth(it, Coverage.FULL, isHistoryStart = false) }

    private suspend fun loadAudience(chat: TLRPC.Chat, full: TLRPC.ChatFull): ChannelAudience? {
        if (!full.can_view_stats)
            return null

        return try {
            ChannelStatsLoader(requester, chat, full.stats_dc).load()
        } catch (e: AccountUnavailableException) {
            throw e
        } catch (e: RequestException) {
            Logger.info("[Channel] stats are unavailable: ${e.reason}")
            null
        }
    }
}