package ru.n08i40k.recap.tl

import org.telegram.messenger.MessagesController
import org.telegram.tgnet.TLObject
import org.telegram.tlgen.TLGen_InputMessage_inputMessageID

internal object TlChannels {
    private val GET_FULL = TlClass($$"TLRPC$TL_channels_getFullChannel", "TLMethod_channels_getFullChannel")
    private val GET_MESSAGES = TlClass($$"TLRPC$TL_channels_getMessages", "TLMethod_channels_getMessages")

    private val GET_PARTICIPANTS =
        TlClass($$"TLRPC$TL_channels_getParticipants", "TLMethod_channels_getParticipants")

    private val RECENT_PARTICIPANTS = TlClass(
        $$"TLRPC$TL_channelParticipantsRecent",
        "TLGen_ChannelParticipantsFilter_channelParticipantsRecent"
    )

    private val RESOLVE_USERNAME =
        TlClass($$"TLRPC$TL_contacts_resolveUsername", "TLMethod_contacts_resolveUsername")

    private val FULL_RESPONSE = TlClass($$"TLRPC$TL_messages_chatFull", "TLGen_messages_ChatFull")
    private val FULL_CHAT = FULL_RESPONSE.field<TLObject>("full_chat")

    private val PARTICIPANTS_RESPONSE = TlClass(
        $$"TLRPC$TL_channels_channelParticipants",
        "TLGen_channels_ChannelParticipants_channelParticipants"
    )
    private val PARTICIPANT_USERS = PARTICIPANTS_RESPONSE.field<ArrayList<TLObject>>("users")

    private val RESOLVED_RESPONSE = TlClass($$"TLRPC$TL_contacts_resolvedPeer", "TLGen_contacts_ResolvedPeer")
    private val RESOLVED_CHATS = RESOLVED_RESPONSE.field<ArrayList<TLObject>>("chats")

    fun fullRequest(channel: TlChat): TLObject =
        GET_FULL.create("channel" to channel.inputChannel)

    fun fullOf(response: TLObject): TlChannelFull =
        TlChannelFull(FULL_CHAT[response])

    fun messagesRequest(channel: TlChat, ids: List<Int>): TLObject =
        GET_MESSAGES.create(
            "channel" to channel.inputChannel,
            "id" to inputMessagesOf(ids)
        )

    // до 13.5.0 идентификаторы лежат в запросе числами
    private fun inputMessagesOf(ids: List<Int>): ArrayList<*> =
        if (GET_MESSAGES.isGenerated)
            ids.mapTo(ArrayList()) { id ->
                TLGen_InputMessage_inputMessageID().also { it.id = id }
            }
        else
            ArrayList(ids)

    fun subscribersRequest(channel: TlChat, limit: Int): TLObject =
        GET_PARTICIPANTS.create(
            "channel" to channel.inputChannel,
            "filter" to RECENT_PARTICIPANTS.create(),
            "limit" to limit
        )

    fun takeSubscribers(accountId: Int, response: TLObject?): List<TlUser> {
        if (response == null || !PARTICIPANTS_RESPONSE.isInstance(response))
            return emptyList()

        val users = PARTICIPANT_USERS[response]

        MessagesController.getInstance(accountId).putUsers(users.unchecked(), false)

        return users.map(::TlUser)
    }

    fun resolveRequest(username: String): TLObject =
        RESOLVE_USERNAME.create("username" to username)

    fun takeResolved(accountId: Int, response: TLObject): List<TlChat> {
        val chats = RESOLVED_CHATS[response]

        MessagesController.getInstance(accountId).putChats(chats.unchecked(), false)

        return chats.map(::TlChat)
    }

    // тип элементов списка зависит от версии клиента
    @Suppress("UNCHECKED_CAST")
    private fun <T> ArrayList<TLObject>.unchecked(): ArrayList<T> =
        this as ArrayList<T>
}

@JvmInline
internal value class TlChannelFull(private val raw: TLObject) {
    private companion object {
        val CLASS = TlClass($$"TLRPC$ChatFull", "TLGen_ChatFull")

        val PARTICIPANT_COUNT = CLASS.field<Int>("participants_count")
        val HAS_STATS = CLASS.field<Boolean>("can_view_stats")
        val STATS_DATACENTER = CLASS.field<Int>("stats_dc")
    }

    val participantCount: Int
        get() = PARTICIPANT_COUNT[raw]

    val hasStats: Boolean
        get() = HAS_STATS[raw]

    val statsDatacenterId: Int
        get() = STATS_DATACENTER[raw]
}
