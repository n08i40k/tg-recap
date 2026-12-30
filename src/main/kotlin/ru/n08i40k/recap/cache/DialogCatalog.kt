package ru.n08i40k.recap.cache

import org.telegram.messenger.ChatObject
import org.telegram.messenger.DialogObject
import org.telegram.messenger.MessagesController
import org.telegram.messenger.MessagesStorage
import org.telegram.messenger.UserConfig
import org.telegram.messenger.UserObject
import org.telegram.tgnet.TLRPC
import ru.n08i40k.recap.core.chat.ChatCandidate
import ru.n08i40k.recap.core.chat.ChatInfo
import ru.n08i40k.recap.core.chat.ChatType
import ru.n08i40k.recap.core.chat.mergeMigratedChats

class DialogCatalog(
    accountId: Int
) {
    private companion object {
        const val DIALOGS_QUERY = "SELECT did, folder_id, date FROM dialogs"
        const val CACHED_CHATS_QUERY = "SELECT DISTINCT uid FROM messages_v2"

        const val ARCHIVE_FOLDER_ID = 1

        val SERVICE_USER_IDS = setOf(
            UserObject.REPLY_BOT,
            UserObject.ANONYMOUS,
            UserObject.VERIFY,
            UserObject.OAUTH
        )
    }

    private class DialogRow(val folderId: Int, val lastMessageDate: Int)

    private val messagesController = MessagesController.getInstance(accountId)
    private val messagesStorage = MessagesStorage.getInstance(accountId)
    private val selfUserId = UserConfig.getInstance(accountId).clientUserId

    suspend fun load(database: CacheDatabase): List<ChatInfo> =
        createChats(
            readDialogs(database),
            database.query(CACHED_CHATS_QUERY) { it.longValue(0) }
        )

    suspend fun loadDialogs(database: CacheDatabase): List<ChatInfo> =
        createChats(readDialogs(database), cachedIds = emptyList())

    private suspend fun readDialogs(database: CacheDatabase): Map<Long, DialogRow> =
        database
            .query(DIALOGS_QUERY) { it.longValue(0) to DialogRow(it.intValue(1), it.intValue(2)) }
            .toMap()

    private fun createChats(dialogs: Map<Long, DialogRow>, cachedIds: List<Long>): List<ChatInfo> {
        val candidates = (dialogs.keys + cachedIds)
            .filter { DialogObject.isUserDialog(it) || DialogObject.isChatDialog(it) }
            .map { createCandidate(it, dialogs[it]) }

        return mergeMigratedChats(candidates)
    }

    private fun createCandidate(dialogId: Long, dialog: DialogRow?): ChatCandidate {
        val info = ChatInfo(
            dialogId,
            ChatType.UNKNOWN,
            isInDialogs = dialog != null,
            isArchived = dialog?.folderId == ARCHIVE_FOLDER_ID,
            lastMessageDate = dialog?.lastMessageDate?.takeIf { it > 0 }
        )

        if (DialogObject.isUserDialog(dialogId)) {
            val user = messagesController.getUser(dialogId)
                ?: messagesStorage.getUserSync(dialogId)

            return ChatCandidate(
                info.copy(
                    type = typeOf(dialogId, user),
                    isNameHidden = user == null
                            || UserObject.isDeleted(user)
                            || messagesController.blockePeers.indexOfKey(dialogId) >= 0
                )
            )
        }

        val chat = messagesController.getChat(-dialogId)
            ?: messagesStorage.getChatSync(-dialogId)

        return ChatCandidate(
            info.copy(type = typeOf(chat)),
            migratedToId = chat?.migrated_to?.channel_id
                ?.takeIf { it != 0L }
                ?.let { -it }
        )
    }

    private fun typeOf(userId: Long, user: TLRPC.User?): ChatType =
        when {
            userId == selfUserId -> ChatType.SAVED
            UserObject.isService(userId) || userId in SERVICE_USER_IDS -> ChatType.SERVICE
            user == null -> ChatType.UNKNOWN
            user.bot -> ChatType.BOT
            else -> ChatType.PERSON
        }

    private fun typeOf(chat: TLRPC.Chat?): ChatType =
        when {
            chat == null || ChatObject.isMonoForum(chat) -> ChatType.UNKNOWN
            ChatObject.isChannelAndNotMegaGroup(chat) -> ChatType.CHANNEL
            else -> ChatType.GROUP
        }
}
