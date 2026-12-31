package ru.n08i40k.recap.tl

import org.telegram.tgnet.TLObject
import org.telegram.tgnet.TLRPC

internal object TlMessages {
    private const val HAS_SENDER_FLAG = 1

    private val GET_HISTORY = TlClass($$"TLRPC$TL_messages_getHistory", "TLMethod_messages_getHistory")
    private val SEARCH = TlClass($$"TLRPC$TL_messages_search", "TLMethod_messages_search")

    private val EMPTY_FILTER =
        TlClass($$"TLRPC$TL_inputMessagesFilterEmpty", "TLGen_MessagesFilter_inputMessagesFilterEmpty")

    private val RESPONSE = TlClass($$"TLRPC$messages_Messages", "TLGen_messages_Messages")
    private val MESSAGES = RESPONSE.field<List<TLRPC.Message>>("messages")

    fun historyRequest(peer: TLObject, offsetDate: Int, offsetId: Int, limit: Int): TLObject =
        GET_HISTORY.create(
            "peer" to peer,
            "offset_date" to offsetDate,
            "offset_id" to offsetId,
            "limit" to limit
        )

    fun ownMessagesRequest(
        peer: TLObject,
        fromDate: Int,
        offsetDate: Int,
        offsetId: Int,
        limit: Int
    ): TLObject =
        SEARCH.create(
            "peer" to peer,
            "q" to "",
            "filter" to EMPTY_FILTER.create(),
            "from_id" to TlInputPeer.self(),
            "flags" to HAS_SENDER_FLAG,
            "min_date" to fromDate - 1,
            "max_date" to offsetDate,
            "offset_id" to offsetId,
            "limit" to limit
        )

    fun messagesOf(response: TLObject): List<TLRPC.Message> =
        MESSAGES[response]
}
