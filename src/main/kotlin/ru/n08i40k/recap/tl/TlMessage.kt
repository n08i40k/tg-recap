package ru.n08i40k.recap.tl

import org.telegram.messenger.DialogObject
import org.telegram.tgnet.TLObject
import org.telegram.tgnet.TLRPC
import ru.n08i40k.recap.core.message.MessageKind

private val PEER = TlClass($$"TLRPC$Peer", "TLGen_Peer")
private val FORWARD_HEADER = TlClass($$"TLRPC$MessageFwdHeader", "TLGen_MessageFwdHeader")
private val REACTIONS = TlClass($$"TLRPC$MessageReactions", "TLGen_MessageReactions")
private val REPLIES = TlClass($$"TLRPC$MessageReplies", "TLGen_MessageReplies")
private val STICKER_SET = TlClass($$"TLRPC$InputStickerSet", "TLGen_InputStickerSet")

private val MESSAGE_SENDER = messageField("from_id")
private val MESSAGE_FORWARD = messageField("fwd_from")
private val MESSAGE_REACTIONS = messageField("reactions")
private val MESSAGE_REPLIES = messageField("replies")
private val MESSAGE_ACTION = messageField("action")

private val FORWARD_SENDER = FORWARD_HEADER.field<TLObject?>("from_id")
private val FORWARD_IS_IMPORTED = FORWARD_HEADER.field<Boolean>("imported")
private val REACTION_COUNTS = REACTIONS.field<List<TLRPC.ReactionCount>?>("results")
private val REPLIES_ARE_COMMENTS = REPLIES.field<Boolean>("comments")
private val REPLY_COUNT = REPLIES.field<Int>("replies")
private val STICKER_SET_ID = STICKER_SET.field<Long>("id")

private val DOCUMENT_STICKER_SET =
    TlField<TLObject?>(TLRPC.DocumentAttribute::class.java, "stickerset")

private val GET_PEER_DIALOG_ID =
    DialogObject::class.java.getMethod("getPeerDialogId", PEER.type)

private fun messageField(name: String): TlField<TLObject?> =
    TlField(TLRPC.Message::class.java, name)

private fun dialogIdOf(peer: TLObject): Long =
    GET_PEER_DIALOG_ID.invoke(null, peer) as Long

internal val TLRPC.Message.senderDialogId: Long
    get() = MESSAGE_SENDER[this]?.let(::dialogIdOf) ?: 0L

internal val TLRPC.Message.isForwarded: Boolean
    get() = MESSAGE_FORWARD[this] != null

internal val TLRPC.Message.isImported: Boolean
    get() = MESSAGE_FORWARD[this]?.let(FORWARD_IS_IMPORTED::get) == true

internal val TLRPC.Message.forwardedFromDialogId: Long
    get() = MESSAGE_FORWARD[this]
        ?.let(FORWARD_SENDER::get)
        ?.let(::dialogIdOf)
        ?: 0L

internal val TLRPC.Message.reactionCounts: List<TLRPC.ReactionCount>
    get() = MESSAGE_REACTIONS[this]?.let(REACTION_COUNTS::get).orEmpty()

internal val TLRPC.Message.commentCount: Int
    get() = MESSAGE_REPLIES[this]
        ?.takeIf(REPLIES_ARE_COMMENTS::get)
        ?.let(REPLY_COUNT::get)
        ?: 0

internal val TLRPC.Message.serviceAction: TlAction?
    get() = MESSAGE_ACTION[this]?.let(::TlAction)

internal val TLRPC.DocumentAttribute.stickerSetId: Long
    get() = DOCUMENT_STICKER_SET[this]?.let(STICKER_SET_ID::get) ?: 0L

@JvmInline
internal value class TlAction(private val raw: TLObject) {
    private companion object {
        val CLASS = TlClass($$"TLRPC$MessageAction", "TLGen_MessageAction")

        val DURATION = CLASS.field<Int>("duration")
        val REASON = CLASS.field<TLObject?>("reason")

        val EMPTY = actionClass("Empty")
        val PHONE_CALL = actionClass("PhoneCall")
        val GROUP_CALLS = listOf("GroupCall", "ConferenceCall").map(::actionClass)
        val JOINS = listOf("ChatAddUser", "ChatJoinedByLink", "ChatJoinedByRequest").map(::actionClass)
        val LEAVE = actionClass("ChatDeleteUser")
        val MISSED_REASONS = listOf("Missed", "Busy").map(::reasonClass)

        fun actionClass(name: String) =
            TlClass("TLRPC\$TL_messageAction$name", "TLGen_MessageAction_messageAction$name")

        fun reasonClass(name: String) =
            TlClass(
                "TLRPC\$TL_phoneCallDiscardReason$name",
                "TLGen_PhoneCallDiscardReason_phoneCallDiscardReason$name"
            )
    }

    val isEmpty: Boolean
        get() = EMPTY.isInstance(raw)

    val duration: Int
        get() = DURATION[raw]

    val isMissedCall: Boolean
        get() = REASON[raw].let { reason -> MISSED_REASONS.any { it.isInstance(reason) } }

    val kind: MessageKind
        get() = when {
            PHONE_CALL.isInstance(raw) -> MessageKind.CALL
            GROUP_CALLS.any { it.isInstance(raw) } -> MessageKind.GROUP_CALL
            JOINS.any { it.isInstance(raw) } -> MessageKind.JOIN
            LEAVE.isInstance(raw) -> MessageKind.LEAVE
            else -> MessageKind.SERVICE
        }
}
