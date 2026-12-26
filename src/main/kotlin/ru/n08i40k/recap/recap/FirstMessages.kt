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

        private val loaded: MutableMap<Pair<Long, Long>, String> = ConcurrentHashMap()

        fun clear() = loaded.clear()
    }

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

    private fun keyOf(person: PersonStats) = ownerUserId to person.chatId

    private suspend fun loadFromCache(people: List<PersonStats>) =
        CacheDatabase.use(accountId) { database ->
            for (person in people)
                database.query(QUERY, person.chatId, person.firstMessageDate) { it.messageAt(0) }
                    .firstOrNull()
                    ?.let { remember(person, it) }
        }

    private suspend fun loadFromServer(people: List<PersonStats>) {
        val requester = TelegramRequester(accountId, responseCache = null, awaitAllowed = {}, onWait = {})
        val resolver = PeerResolver(accountId)

        for (person in people) {
            val peer = resolver.resolve(person.chatId)
                ?: continue

            try {
                FullHistorySource(requester, peer)
                    .load(person.firstMessageDate + 1, offsetId = 0)
                    .lastOrNull { it.date == person.firstMessageDate }
                    ?.let { remember(person, it) }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                return
            }
        }
    }

    private fun remember(person: PersonStats, message: TLRPC.Message) {
        previewOf(message, person.chatId)?.let { loaded[keyOf(person)] = it }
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
