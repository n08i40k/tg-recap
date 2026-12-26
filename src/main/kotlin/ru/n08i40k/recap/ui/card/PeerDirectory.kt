package ru.n08i40k.recap.ui.card

import androidx.annotation.WorkerThread
import org.telegram.messenger.ContactsController
import org.telegram.messenger.DialogObject
import org.telegram.messenger.ImageReceiver
import org.telegram.messenger.MessagesController
import org.telegram.messenger.MessagesStorage
import org.telegram.messenger.UserConfig
import org.telegram.tgnet.TLObject
import org.telegram.tgnet.TLRPC
import org.telegram.ui.Components.AvatarDrawable
import ru.n08i40k.recap.i18n.Strings
import kotlin.math.abs

internal interface PeerDirectory {
    fun nameOf(dialogId: Long): String

    fun shortNameOf(dialogId: Long): String =
        nameOf(dialogId).substringBefore(' ')

    fun bindAvatar(dialogId: Long, receiver: ImageReceiver, textSize: Int)

    fun bindSelf(receiver: ImageReceiver, textSize: Int)
}

internal class TelegramPeerDirectory private constructor(
    private val self: TLRPC.User?,
    private val peers: Map<Long, TLObject>
) : PeerDirectory {
    companion object {
        @WorkerThread
        fun load(accountId: Int, dialogIds: List<Long>): TelegramPeerDirectory {
            val controller = MessagesController.getInstance(accountId)
            val storage = MessagesStorage.getInstance(accountId)

            val peers = HashMap<Long, TLObject>()

            for (id in dialogIds) {
                val peer: TLObject? =
                    if (DialogObject.isUserDialog(id))
                        controller.getUser(id) ?: storage.getUserSync(id)
                    else
                        controller.getChat(-id) ?: storage.getChatSync(-id)

                peer?.let { peers[id] = it }
            }

            return TelegramPeerDirectory(
                UserConfig.getInstance(accountId).currentUser,
                peers
            )
        }
    }

    override fun nameOf(dialogId: Long): String =
        when (val peer = peers[dialogId]) {
            is TLRPC.User -> ContactsController.formatName(peer)
            is TLRPC.Chat -> peer.title.orEmpty()
            else -> ""
        }

    override fun bindAvatar(dialogId: Long, receiver: ImageReceiver, textSize: Int) =
        bind(peers[dialogId], receiver, textSize)

    override fun bindSelf(receiver: ImageReceiver, textSize: Int) =
        bind(self, receiver, textSize)

    private fun bind(peer: TLObject?, receiver: ImageReceiver, textSize: Int) {
        val placeholder = AvatarDrawable().apply {
            setInfo(peer)
            setTextSize(textSize)
        }

        receiver.setForUserOrChat(peer, placeholder)
    }
}
internal class VisiblePeerDirectory(
    private val peers: PeerDirectory,
    private val self: PeerDirectory?
) : PeerDirectory by peers {
    override fun bindSelf(receiver: ImageReceiver, textSize: Int) =
        bindSelfOrStub(self, receiver, textSize)
}

internal class AnonymousPeerDirectory(
    private val self: PeerDirectory?
) : PeerDirectory {
    override fun nameOf(dialogId: Long): String =
        if (dialogId > 0)
            Strings.peer_person(dialogId)
        else
            Strings.peer_group(-dialogId)

    override fun shortNameOf(dialogId: Long): String =
        Strings.peer_short(abs(dialogId))

    override fun bindAvatar(dialogId: Long, receiver: ImageReceiver, textSize: Int) =
        bindStub(abs(dialogId), abs(dialogId).toString(), receiver, textSize)

    override fun bindSelf(receiver: ImageReceiver, textSize: Int) =
        bindSelfOrStub(self, receiver, textSize)
}

private fun bindSelfOrStub(self: PeerDirectory?, receiver: ImageReceiver, textSize: Int) =
    if (self != null)
        self.bindSelf(receiver, textSize)
    else
        bindStub(1L, Strings.peer_self(), receiver, textSize)

private fun bindStub(colorId: Long, name: String, receiver: ImageReceiver, textSize: Int) =
    receiver.setImageBitmap(
        AvatarDrawable().apply {
            setInfo(colorId, name, null)
            setTextSize(textSize)
        }
    )
