package ru.n08i40k.recap.download

import org.telegram.messenger.DialogObject
import org.telegram.tgnet.TLObject
import ru.n08i40k.recap.tl.TlChat
import ru.n08i40k.recap.tl.TlUser

internal class PeerResolver(
    private val accountId: Int
) {
    fun resolve(dialogId: Long): TLObject? {
        if (DialogObject.isUserDialog(dialogId))
            return TlUser.find(accountId, dialogId)?.inputPeer

        val chat = TlChat.find(accountId, -dialogId)
            ?: return null

        // у старой группы остаётся история, даже когда она стала супергруппой
        if (chat.migratedToId == null && chat.isNotInChat && !chat.isPublic)
            return null

        return chat.inputPeer
    }
}
