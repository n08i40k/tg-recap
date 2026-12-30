package ru.n08i40k.recap.recap

import androidx.annotation.WorkerThread
import org.telegram.messenger.ChatObject
import org.telegram.messenger.ContactsController
import org.telegram.messenger.MessagesController
import org.telegram.messenger.MessagesStorage
import org.telegram.messenger.UserConfig
import org.telegram.messenger.UserObject
import org.telegram.tgnet.TLObject
import org.telegram.tgnet.TLRPC
import ru.n08i40k.recap.cache.CacheDatabase
import ru.n08i40k.recap.cache.DialogCatalog
import ru.n08i40k.recap.core.chat.ChatInfo
import ru.n08i40k.recap.core.chat.ChatType
import ru.n08i40k.recap.i18n.Strings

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
                    UserConfig.getInstance(accountId).currentUser
                )

            is RecapSubject.Person -> {
                val user = findUser(subject.chatId)

                SubjectOption(
                    subject,
                    user?.let(ContactsController::formatName).orEmpty(),
                    user,
                    UserObject.getPublicUsername(user)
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
                findUser(chat.id)
                    ?.takeUnless { UserObject.isDeleted(it) || it.support }
                    ?.let { find(RecapSubject.Person(chat.id)) }

            ChatType.CHANNEL ->
                ChannelAccess.find(accountId, chat.id)
                    ?.let { createChannel(RecapSubject.Channel(chat.id), it) }

            else -> null
        }

    private fun createChannel(subject: RecapSubject.Channel, chat: TLRPC.Chat?) =
        SubjectOption(
            subject,
            chat?.title.orEmpty(),
            chat,
            ChatObject.getPublicUsername(chat)
        )

    private fun findUser(userId: Long): TLRPC.User? =
        MessagesController.getInstance(accountId).getUser(userId)
            ?: MessagesStorage.getInstance(accountId).getUserSync(userId)
}
