package ru.n08i40k.recap.debug

import org.telegram.messenger.ChatObject
import org.telegram.messenger.MessagesController
import org.telegram.messenger.UserConfig
import ru.n08i40k.recap.cache.CacheDatabase
import ru.n08i40k.recap.cache.CacheMessageReader
import ru.n08i40k.recap.cache.DialogCatalog
import ru.n08i40k.recap.cache.HistoryCoverageReader
import ru.n08i40k.recap.cache.MessageFactMapper
import ru.n08i40k.recap.core.chat.ChatInfo
import ru.n08i40k.recap.core.chat.ChatType
import ru.n08i40k.recap.core.history.Coverage
import ru.n08i40k.recap.download.FullHistorySource
import ru.n08i40k.recap.download.HistoryCursor
import ru.n08i40k.recap.download.HistorySource
import ru.n08i40k.recap.download.OwnMessagesSource
import ru.n08i40k.recap.download.PeerResolver
import ru.n08i40k.recap.download.RequestException
import ru.n08i40k.recap.download.TelegramRequester
import ru.n08i40k.recap.util.Logger

// сверяет ответы сервера с месяцем, который в кеше клиента есть целиком
internal class ServerProbe(private val accountId: Int) {
    private companion object {
        const val MAX_MESSAGES = 600
        const val CHATS_OF_TYPE = 8
        const val PERIOD_DAYS = 90
        const val DAY_SECONDS = 24 * 60 * 60
    }

    private val requester = TelegramRequester(
        accountId,
        FileResponseCache,
        awaitAllowed = {},
        onWait = { seconds -> seconds?.let { Logger.info("[Server] wait $it s") } }
    )

    private val ownerUserId = UserConfig.getInstance(accountId).clientUserId
    private val mapper = MessageFactMapper(ownerUserId)

    suspend fun run() = CacheDatabase.use(accountId) { database ->
        val to = (System.currentTimeMillis() / 1000).toInt() - DAY_SECONDS
        val from = to - PERIOD_DAYS * DAY_SECONDS

        val chats = DialogCatalog(accountId).load(database).filter { it.isInDialogs }

        val kinds = listOf(
            "person" to chats.filter { it.type == ChatType.PERSON },
            "basic group" to chats.filter { it.type == ChatType.GROUP && isBasic(it) },
            "supergroup" to chats.filter { it.type == ChatType.GROUP && !isBasic(it) }
        )

        for ((kind, candidates) in kinds) {
            var checked = 0

            for (chat in candidates) {
                if (checked == CHATS_OF_TYPE)
                    break

                if (HistoryCoverageReader.read(database, chat.id).of(from, to) != Coverage.FULL)
                    continue

                val cached = HashMap<Int, Boolean>()

                CacheMessageReader(database, mapper).read(chat.id, from, to + 1) {
                    cached[it.id] = it.isMine
                }

                if (cached.size !in 5..MAX_MESSAGES || cached.values.none { it })
                    continue

                checked++
                compare(kind, chat, from, to, cached)
            }

            Logger.info("[Server] $kind: checked $checked")
        }

        Logger.info("[Server] done, requests: ${requester.sentRequests}, ${FileResponseCache.describe()}")
    }

    private fun isBasic(chat: ChatInfo): Boolean =
        MessagesController.getInstance(accountId)
            .getChat(-chat.id)
            ?.let { !ChatObject.isChannel(it) }
            ?: false

    private suspend fun compare(
        kind: String,
        chat: ChatInfo,
        from: Int,
        to: Int,
        cached: Map<Int, Boolean>
    ) {
        val peer = PeerResolver(accountId).resolve(chat.id)
            ?: return

        val full = idsOf(FullHistorySource(requester, peer), chat, from, to)
        val own = idsOf(OwnMessagesSource(requester, peer, from), chat, from, to)
        val cachedOwn = cached.filterValues { it }.keys

        Logger.info(
            "[Server] $kind: history ${full?.size}, cache ${cached.size}, " +
                    "missing ${full?.let { (cached.keys - it).size }}, extra ${full?.let { (it - cached.keys).size }}; " +
                    "own ${own?.size}, cache ${cachedOwn.size}, " +
                    "missing ${own?.let { (cachedOwn - it).size }}, extra ${own?.let { (it - cachedOwn).size }}"
        )
    }

    private suspend fun idsOf(source: HistorySource, chat: ChatInfo, from: Int, to: Int): Set<Int>? =
        try {
            buildSet {
                HistoryCursor(source).read(from, to) { message ->
                    mapper.map(message, chat.id)?.let { add(it.id) }
                }
            }
        } catch (e: RequestException) {
            Logger.info("[Server] error ${e.reason}")
            null
        }
}
