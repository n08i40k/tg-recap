package ru.n08i40k.recap.recap

import ru.n08i40k.recap.tl.TlChat

// рекап канала видят только его админы
internal object ChannelAccess {
    fun find(accountId: Int, dialogId: Long): TlChat? =
        TlChat.find(accountId, -dialogId)
            ?.takeIf { it.isBroadcast && it.hasAdminRights }
}
