package ru.n08i40k.recap.recap

import androidx.annotation.WorkerThread
import org.telegram.tgnet.TLObject
import ru.n08i40k.recap.cache.CacheDatabase
import ru.n08i40k.recap.cache.DialogCatalog
import ru.n08i40k.recap.core.chat.ChatInfo
import ru.n08i40k.recap.core.chat.ChatType
import ru.n08i40k.recap.i18n.Strings
import ru.n08i40k.recap.tl.TlChat
import ru.n08i40k.recap.tl.TlUser

internal class SubjectOption(
    val subject: RecapSubject,
    val title: String,
    val peer: TLObject?,
    val username: String? = null,
) {
    fun matches(query: String): Boolean =
        title.contains(query, ignoreCase = true)
                || username?.contains(query.removePrefix("@"), ignoreCase = true) == true
}

internal class SubjectCatalog(
    private val accountId: Int
) {
    fun find(subject: RecapSubject): SubjectOption =
        when (subject) {
            RecapSubject.Account ->
                SubjectOption(
                    subject,
                    Strings.build_subject_account(),
                    TlUser.current(accountId)?.raw
                )

            is RecapSubject.Person -> {
                val user = TlUser.find(accountId, subject.chatId)

                SubjectOption(
                    subject,
                    user?.name.orEmpty(),
                    user?.raw,
                    user?.publicUsername
                )
            }

            is RecapSubject.Channel ->
                createChannel(subject, ChannelAccess.find(accountId, subject.chatId))
        }

    @WorkerThread
    suspend fun load(): List<SubjectOption> =
        CacheDatabase.use(accountId) { DialogCatalog(accountId).loadDialogs(it) }
            .sortedByDescending { it.lastMessageDate ?: 0 }
            .mapNotNull(::createOption)

    private fun createOption(chat: ChatInfo): SubjectOption? =
        when (chat.type) {
            ChatType.PERSON ->
                TlUser.find(accountId, chat.id)
                    ?.takeUnless { it.isDeleted || it.isSupport }
                    ?.let { find(RecapSubject.Person(chat.id)) }

            ChatType.CHANNEL ->
                ChannelAccess.find(accountId, chat.id)
                    ?.let { createChannel(RecapSubject.Channel(chat.id), it) }

            else -> null
        }

    private fun createChannel(subject: RecapSubject.Channel, chat: TlChat?) =
        SubjectOption(
            subject,
            chat?.title.orEmpty(),
            chat?.raw,
            chat?.publicUsername
        )
}
