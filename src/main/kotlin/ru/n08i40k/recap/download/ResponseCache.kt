package ru.n08i40k.recap.download

import org.telegram.tgnet.TLObject
import org.telegram.tgnet.TLRPC

interface ResponseCache {
    fun read(request: TLObject): List<TLRPC.Message>?

    fun write(request: TLObject, messages: List<TLRPC.Message>)
}
