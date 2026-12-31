package ru.n08i40k.recap.tl

import org.telegram.tgnet.TLObject

internal object TlInputPeer {
    private val SELF = TlClass($$"TLRPC$TL_inputPeerSelf", "TLGen_InputPeer_inputPeerSelf")
    private val CHANNEL = TlClass($$"TLRPC$TL_inputPeerChannel", "TLGen_InputPeer_inputPeerChannel")

    fun self(): TLObject =
        SELF.create()

    fun isChannel(peer: TLObject): Boolean =
        CHANNEL.isInstance(peer)
}
