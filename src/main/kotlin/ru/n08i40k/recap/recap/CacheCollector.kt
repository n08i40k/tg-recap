package ru.n08i40k.recap.recap

import org.telegram.messenger.UserConfig
import ru.n08i40k.recap.cache.CacheDatabase
import ru.n08i40k.recap.cache.CacheMessageReader
import ru.n08i40k.recap.cache.DialogCatalog
import ru.n08i40k.recap.cache.DialogFingerprintReader
import ru.n08i40k.recap.cache.HistoryCoverageReader
import ru.n08i40k.recap.cache.MessageFactMapper
import ru.n08i40k.recap.core.account.LoginEvent
import ru.n08i40k.recap.core.account.LoginMessageParser
import ru.n08i40k.recap.core.chat.ChatInfo
import ru.n08i40k.recap.core.chat.ChatType
import ru.n08i40k.recap.core.month.ChatHistoryBuilder
import ru.n08i40k.recap.core.text.MessageTone
import ru.n08i40k.recap.storage.CollectedChats
import ru.n08i40k.recap.storage.MonthStorage
import java.time.Instant
import java.time.ZoneId

class CollectedAccount(
    val ownerUserId: Long,
    val zone: ZoneId,
    val now: Instant,
    val chats: List<ChatInfo>,
) {
    fun findPerson(chatId: Long): ChatInfo? =
        chats.firstOrNull { it.id == chatId && it.type == ChatType.PERSON }
}

class CacheCollector(
    private val accountId: Int,
    private val storage: MonthStorage
) {
    private companion object {
        const val SERVICE_NOTIFICATIONS_ID = 777000L
    }

    suspend fun collect(
        onProgress: (done: Int, total: Int) -> Unit = { _, _ -> }
    ): CollectedAccount = CacheDatabase.use(accountId) { database ->
        val ownerUserId = UserConfig.getInstance(accountId).clientUserId
        val zone = ZoneId.systemDefault()
        val now = Instant.now()

        val reader = CacheMessageReader(database, MessageFactMapper(ownerUserId))
        val chats = DialogCatalog(accountId).load(database)
        val tone = MessageTone()

        val version = CollectedChats.versionOf(zone, now.atZone(zone).toLocalDate())
        val fingerprints = DialogFingerprintReader.read(database)
        val collected = HashMap<Long, String>()

        if (storage.findMonths(ownerUserId, zone).isNotEmpty())
            collected.putAll(CollectedChats.load(ownerUserId, version))

        try {
            for ((index, chat) in chats.withIndex()) {
                onProgress(index, chats.size)

                val fingerprint = chat.sourceIds
                    .joinToString("|", prefix = "${chat.type}|") { fingerprints[it].orEmpty() }

                if (collected[chat.id] == fingerprint)
                    continue

                val history = ChatHistoryBuilder(chat.type, zone, tone)
                val logins = ArrayList<LoginEvent>()

                for (dialogId in chat.sourceIds) {
                    reader.read(dialogId, 0, now.epochSecond.toInt()) { fact ->
                        history.add(fact, dialogId)

                        if (dialogId == SERVICE_NOTIFICATIONS_ID)
                            LoginMessageParser.parse(fact.text, fact.date)?.let(logins::add)
                    }
                }

                val coverages = chat.sourceIds.map { HistoryCoverageReader.read(database, it) }
                val months = history.build(coverages, now.epochSecond.toInt())

                storage.save(ownerUserId, chat.id, zone, months, readAt = now)
                storage.saveLogins(ownerUserId, logins)

                collected[chat.id] = fingerprint
            }
        } finally {
            CollectedChats.save(ownerUserId, version, collected)
        }

        CollectedAccount(ownerUserId, zone, now, chats)
    }

    suspend fun collectMirrored(account: CollectedAccount, chat: ChatInfo) =
        CacheDatabase.use(accountId) { database ->
            val reader = CacheMessageReader(database, MessageFactMapper(account.ownerUserId))
            val history = ChatHistoryBuilder(chat.type, account.zone)
            val untilDate = account.now.epochSecond.toInt()

            for (dialogId in chat.sourceIds)
                reader.read(dialogId, 0, untilDate) { history.add(it.mirrored(), dialogId) }

            val coverages = chat.sourceIds.map { HistoryCoverageReader.read(database, it) }

            storage.save(
                account.ownerUserId,
                chat.id,
                account.zone,
                history.build(coverages, untilDate),
                readAt = account.now,
                isMirrored = true
            )
        }
}
