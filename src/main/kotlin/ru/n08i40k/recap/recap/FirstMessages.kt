package ru.n08i40k.recap.recap

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withTimeoutOrNull
import org.telegram.messenger.UserConfig
import org.telegram.tgnet.TLRPC
import ru.n08i40k.recap.cache.CacheDatabase
import ru.n08i40k.recap.cache.MessageFactMapper
import ru.n08i40k.recap.cache.messageAt
import ru.n08i40k.recap.core.message.MessageKind
import ru.n08i40k.recap.core.report.PersonStats
import ru.n08i40k.recap.download.FullHistorySource
import ru.n08i40k.recap.download.PeerResolver
import ru.n08i40k.recap.download.TelegramRequester
import ru.n08i40k.recap.i18n.Strings
import java.util.concurrent.ConcurrentHashMap

// тексты живут только в памяти, в базу плагина они не попадают
internal class FirstMessages(private val accountId: Int) {
    companion object {
        private const val TIMEOUT_MS = 2_500L
        private const val MAX_LENGTH = 120

        private const val QUERY =
            "SELECT data FROM messages_v2 WHERE uid = ? AND date = ? AND mid > 0 ORDER BY mid LIMIT 1"

        private val loaded: MutableMap<Key, String> = ConcurrentHashMap()

        fun clear() = loaded.clear()
    }

    private data class Key(val ownerUserId: Long, val chatId: Long, val date: Int)

    private val ownerUserId = UserConfig.getInstance(accountId).clientUserId
    private val mapper = MessageFactMapper(ownerUserId)

    suspend fun load(people: List<PersonStats>): Map<Long, String> {
        val missing = people.filter { keyOf(it) !in loaded }

        if (missing.isNotEmpty())
            withTimeoutOrNull(TIMEOUT_MS) {
                loadFromCache(missing)
                loadFromServer(missing.filter { keyOf(it) !in loaded })
            }

        return people
            .mapNotNull { person -> loaded[keyOf(person)]?.let { person.chatId to it } }
            .toMap()
    }

    suspend fun loadStarts(chatId: Long, dates: List<Int>, onLoaded: (date: Int, text: String) -> Unit) {
        fun publish() = dates.forEach { date -> loaded[keyOf(chatId, date)]?.let { onLoaded(date, it) } }

        fun missing() = dates.filter { keyOf(chatId, it) !in loaded }

        CacheDatabase.use(accountId) { database ->
            missing().forEach { loadFromCache(database, chatId, it) }
        }
        publish()

        val peer = PeerResolver(accountId).resolve(chatId)
            ?: return

        val source = FullHistorySource(createRequester(), peer)

        for (date in missing().sortedDescending()) {
            if (keyOf(chatId, date) in loaded)
                continue

            val page = loadPage(source, date)
                ?: return

            val wanted = missing().toSet()

            page.asReversed()
                .filter { it.date in wanted }
                .distinctBy { it.date }
                .forEach { remember(chatId, it) }
            publish()
        }
    }

    private fun keyOf(person: PersonStats) =
        keyOf(person.chatId, person.firstMessageDate)

    private fun keyOf(chatId: Long, date: Int) =
        Key(ownerUserId, chatId, date)

    private fun createRequester() =
        TelegramRequester(accountId, responseCache = null, awaitAllowed = {}, onWait = {})

    private suspend fun loadFromCache(people: List<PersonStats>) =
        CacheDatabase.use(accountId) { database ->
            for (person in people)
                loadFromCache(database, person.chatId, person.firstMessageDate)
        }

    private suspend fun loadFromCache(database: CacheDatabase, chatId: Long, date: Int) {
        database.query(QUERY, chatId, date) { it.messageAt(0) }
            .firstOrNull()
            ?.let { remember(chatId, it) }
    }

    private suspend fun loadPage(source: FullHistorySource, date: Int): List<TLRPC.Message>? =
        try {
            source.load(date + 1, offsetId = 0)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }

    private suspend fun loadFromServer(people: List<PersonStats>) {
        val requester = createRequester()
        val resolver = PeerResolver(accountId)

        for (person in people) {
            val peer = resolver.resolve(person.chatId)
                ?: continue

            val page = loadPage(FullHistorySource(requester, peer), person.firstMessageDate)
                ?: return

            page.lastOrNull { it.date == person.firstMessageDate }
                ?.let { remember(person.chatId, it) }
        }
    }

    private fun remember(chatId: Long, message: TLRPC.Message) {
        previewOf(message, chatId)?.let { loaded[keyOf(chatId, message.date)] = it }
    }

    private fun previewOf(message: TLRPC.Message, dialogId: Long): String? {
        val fact = mapper.map(message, dialogId)
            ?: return null

        if (fact.isProtected)
            return null

        val media = when (fact.kind) {
            MessageKind.PHOTO -> Strings.preview_photo()
            MessageKind.STICKER -> Strings.preview_sticker()
            MessageKind.VOICE -> Strings.preview_voice()
            MessageKind.GIF -> Strings.preview_gif()
            MessageKind.VIDEO -> Strings.preview_video()
            MessageKind.ROUND_VIDEO -> Strings.preview_round()
            MessageKind.MUSIC -> Strings.preview_music()
            MessageKind.FILE -> Strings.preview_file()
            else -> null
        }

        return listOfNotNull(media, fact.text.replace(Regex("\\s+"), " ").trim().ifEmpty { null })
            .joinToString(", ")
            .take(MAX_LENGTH)
            .ifEmpty { null }
    }
}