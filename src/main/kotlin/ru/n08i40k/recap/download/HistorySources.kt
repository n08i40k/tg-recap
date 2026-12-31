package ru.n08i40k.recap.download

import org.telegram.tgnet.TLObject
import org.telegram.tgnet.TLRPC
import ru.n08i40k.recap.tl.TlMessages

private const val PAGE_SIZE = 100

internal class FullHistorySource(
    private val requester: TelegramRequester,
    private val peer: TLObject
) : HistorySource {
    override suspend fun load(offsetDate: Int, offsetId: Int): List<TLRPC.Message> =
        requester.requestMessages(
            TlMessages.historyRequest(peer, offsetDate, offsetId, PAGE_SIZE)
        )
}

internal class OwnMessagesSource(
    private val requester: TelegramRequester,
    private val peer: TLObject,
    private val fromDate: Int
) : HistorySource {
    override suspend fun load(offsetDate: Int, offsetId: Int): List<TLRPC.Message> =
        requester.requestMessages(
            TlMessages.ownMessagesRequest(peer, fromDate, offsetDate, offsetId, PAGE_SIZE)
        )
}