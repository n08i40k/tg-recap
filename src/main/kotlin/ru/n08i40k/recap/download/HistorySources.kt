package ru.n08i40k.recap.download

import org.telegram.tgnet.TLRPC

private const val PAGE_SIZE = 100

internal class FullHistorySource(
    private val requester: TelegramRequester,
    private val peer: TLRPC.InputPeer
) : HistorySource {
    override suspend fun load(offsetDate: Int, offsetId: Int): List<TLRPC.Message> {
        val request = TLRPC.TL_messages_getHistory().apply {
            peer = this@FullHistorySource.peer
            offset_date = offsetDate
            offset_id = offsetId
            limit = PAGE_SIZE
        }

        return requester.requestMessages(request).messages
    }
}

internal class OwnMessagesSource(
    private val requester: TelegramRequester,
    private val peer: TLRPC.InputPeer,
    private val fromDate: Int
) : HistorySource {
    private companion object {
        const val HAS_SENDER_FLAG = 1
    }

    override suspend fun load(offsetDate: Int, offsetId: Int): List<TLRPC.Message> {
        val request = TLRPC.TL_messages_search().apply {
            peer = this@OwnMessagesSource.peer
            q = ""
            filter = TLRPC.TL_inputMessagesFilterEmpty()
            from_id = TLRPC.TL_inputPeerSelf()
            flags = flags or HAS_SENDER_FLAG
            min_date = fromDate - 1
            max_date = offsetDate
            offset_id = offsetId
            limit = PAGE_SIZE
        }

        return requester.requestMessages(request).messages
    }
}