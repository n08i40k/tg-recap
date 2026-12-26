package ru.n08i40k.recap.download

import org.telegram.tgnet.TLObject
import org.telegram.tgnet.TLRPC

interface ResponseCache {
    fun read(request: TLObject): TLRPC.messages_Messages?

    fun write(request: TLObject, response: TLRPC.messages_Messages)
}
