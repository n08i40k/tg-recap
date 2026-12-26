package ru.n08i40k.recap.recap

import org.telegram.messenger.ChatObject
import org.telegram.messenger.MessagesController
import org.telegram.messenger.MessagesStorage
import org.telegram.tgnet.TLRPC

// рекап канала видят только его админы
internal object ChannelAccess {
    fun find(accountId: Int, dialogId: Long): TLRPC.Chat? {
        val chat = MessagesController.getInstance(accountId).getChat(-dialogId)
            ?: MessagesStorage.getInstance(accountId).getChatSync(-dialogId)
            ?: return null

        return chat.takeIf { ChatObject.isChannelAndNotMegaGroup(it) && ChatObject.hasAdminRights(it) }
    }
}
