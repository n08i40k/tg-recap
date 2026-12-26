package ru.n08i40k.recap.download

import org.telegram.messenger.ChatObject
import org.telegram.messenger.DialogObject
import org.telegram.messenger.MessagesController
import org.telegram.messenger.MessagesStorage
import org.telegram.tgnet.TLRPC

internal class PeerResolver(
    accountId: Int
) {
    private val controller = MessagesController.getInstance(accountId)
    private val storage = MessagesStorage.getInstance(accountId)

    fun resolve(dialogId: Long): TLRPC.InputPeer? {
        if (DialogObject.isUserDialog(dialogId)) {
            val user = controller.getUser(dialogId)
                ?: storage.getUserSync(dialogId)
                ?: return null

            return MessagesController.getInputPeer(user)
        }

        val chat = controller.getChat(-dialogId)
            ?: storage.getChatSync(-dialogId)
            ?: return null

        // у старой группы остаётся история, даже когда она стала супергруппой
        if (chat.migrated_to == null && ChatObject.isNotInChat(chat) && !ChatObject.isPublic(chat))
            return null

        return MessagesController.getInputPeer(chat)
    }
}
