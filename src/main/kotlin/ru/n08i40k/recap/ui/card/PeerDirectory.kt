package ru.n08i40k.recap.ui.card

import androidx.annotation.WorkerThread
import org.telegram.messenger.DialogObject
import org.telegram.messenger.ImageLocation
import org.telegram.messenger.ImageReceiver
import org.telegram.tgnet.TLObject
import org.telegram.ui.Components.AvatarDrawable
import ru.n08i40k.recap.i18n.Strings
import ru.n08i40k.recap.tl.TlChat
import ru.n08i40k.recap.tl.TlUser
import kotlin.math.abs

internal interface PeerDirectory {
    fun nameOf(dialogId: Long): String

    fun shortNameOf(dialogId: Long): String =
        nameOf(dialogId).substringBefore(' ')

    fun bindAvatar(dialogId: Long, receiver: ImageReceiver, textSize: Int, isLarge: Boolean = false)

    fun bindSelf(receiver: ImageReceiver, textSize: Int, isLarge: Boolean = false)
}

internal class TelegramPeerDirectory private constructor(
    private val self: TLObject?,
    private val peers: Map<Long, TLObject>
) : PeerDirectory {
    companion object {
        private const val SMALL_PHOTO_FILTER = "50_50"

        @WorkerThread
        fun load(accountId: Int, dialogIds: List<Long>): TelegramPeerDirectory {
            val peers = HashMap<Long, TLObject>()

            for (id in dialogIds) {
                val peer: TLObject? =
                    if (DialogObject.isUserDialog(id))
                        TlUser.find(accountId, id)?.raw
                    else
                        TlChat.find(accountId, -id)?.raw

                peer?.let { peers[id] = it }
            }

            return TelegramPeerDirectory(
                TlUser.current(accountId)?.raw,
                peers
            )
        }
    }

    override fun nameOf(dialogId: Long): String {
        val peer = peers[dialogId]

        return TlUser.from(peer)?.name
            ?: TlChat.from(peer)?.title.orEmpty()
    }

    override fun bindAvatar(dialogId: Long, receiver: ImageReceiver, textSize: Int, isLarge: Boolean) =
        bind(peers[dialogId], receiver, textSize, isLarge)

    override fun bindSelf(receiver: ImageReceiver, textSize: Int, isLarge: Boolean) =
        bind(self, receiver, textSize, isLarge)

    private fun bind(peer: TLObject?, receiver: ImageReceiver, textSize: Int, isLarge: Boolean) {
        val placeholder = AvatarDrawable().apply {
            setInfo(peer)
            setTextSize(textSize)
        }

        val photo = ImageLocation.getForUserOrChat(peer, ImageLocation.TYPE_BIG)
            ?.takeIf { isLarge }

        if (photo == null) {
            receiver.setForUserOrChat(peer, placeholder)
            return
        }

        receiver.setImage(
            photo,
            null,
            ImageLocation.getForUserOrChat(peer, ImageLocation.TYPE_SMALL),
            SMALL_PHOTO_FILTER,
            placeholder,
            peer,
            0
        )
    }
}
internal class VisiblePeerDirectory(
    private val peers: PeerDirectory,
    private val self: PeerDirectory?
) : PeerDirectory by peers {
    override fun bindSelf(receiver: ImageReceiver, textSize: Int, isLarge: Boolean) =
        bindSelfOrStub(self, receiver, textSize, isLarge)
}

internal class AnonymousPartnerDirectory(
    private val self: PeerDirectory?
) : PeerDirectory {
    override fun nameOf(dialogId: Long): String =
        Strings.peer_partner()

    override fun bindAvatar(dialogId: Long, receiver: ImageReceiver, textSize: Int, isLarge: Boolean) =
        bindStub(PARTNER_COLOR_ID, nameOf(dialogId), receiver, textSize)

    override fun bindSelf(receiver: ImageReceiver, textSize: Int, isLarge: Boolean) =
        bindSelfOrStub(self, receiver, textSize, isLarge)

    private companion object {
        const val PARTNER_COLOR_ID = 5L
    }
}

// подписчики на картинках не показываются никогда, а канал только с разрешения
internal class SharedChannelDirectory(
    private val peers: PeerDirectory?
) : PeerDirectory {
    private companion object {
        const val COLORS = 7
    }

    override fun nameOf(dialogId: Long): String =
        peers?.nameOf(dialogId)?.takeIf { dialogId < 0 }
            ?: Strings.peer_channel()

    override fun bindAvatar(dialogId: Long, receiver: ImageReceiver, textSize: Int, isLarge: Boolean) =
        if (peers != null && dialogId < 0)
            peers.bindAvatar(dialogId, receiver, textSize, isLarge)
        else
            bindStub(abs(dialogId) % COLORS, nameOf(-1L), receiver, textSize)

    override fun bindSelf(receiver: ImageReceiver, textSize: Int, isLarge: Boolean) =
        bindStub(1L, nameOf(-1L), receiver, textSize)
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

    override fun bindAvatar(dialogId: Long, receiver: ImageReceiver, textSize: Int, isLarge: Boolean) =
        bindStub(abs(dialogId), abs(dialogId).toString(), receiver, textSize)

    override fun bindSelf(receiver: ImageReceiver, textSize: Int, isLarge: Boolean) =
        bindSelfOrStub(self, receiver, textSize, isLarge)
}

private fun bindSelfOrStub(
    self: PeerDirectory?,
    receiver: ImageReceiver,
    textSize: Int,
    isLarge: Boolean
) =
    if (self != null)
        self.bindSelf(receiver, textSize, isLarge)
    else
        bindStub(1L, Strings.peer_self(), receiver, textSize)

private fun bindStub(colorId: Long, name: String, receiver: ImageReceiver, textSize: Int) =
    receiver.setImageBitmap(
        AvatarDrawable().apply {
            setInfo(colorId, name, null)
            setTextSize(textSize)
        }
    )