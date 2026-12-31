package ru.n08i40k.recap.tl

import org.telegram.messenger.ChatObject
import org.telegram.messenger.MessagesController
import org.telegram.messenger.MessagesStorage
import org.telegram.tgnet.TLObject
import org.telegram.ui.ActionBar.BaseFragment
import org.telegram.ui.StatisticActivity
import java.lang.reflect.Method

@JvmInline
internal value class TlChat(val raw: TLObject) {
    companion object {
        private val CLASS = TlClass($$"TLRPC$Chat", "TLGen_Chat")
        private val INPUT_CHANNEL = TlClass($$"TLRPC$InputChannel", "TLGen_InputChannel")

        private val ID = CLASS.field<Long>("id")
        private val TITLE = CLASS.field<String?>("title")
        private val MIGRATED_TO = CLASS.field<TLObject?>("migrated_to")
        private val CHANNEL_ID = INPUT_CHANNEL.field<Long>("channel_id")

        private val GET_CACHED =
            MessagesController::class.java.getMethod("getChat", Long::class.javaObjectType)

        private val GET_STORED =
            MessagesStorage::class.java.getMethod("getChatSync", Long::class.javaPrimitiveType)

        private val GET_INPUT_PEER = MessagesController::class.java.getMethod("getInputPeer", CLASS.type)
        private val GET_INPUT_CHANNEL = MessagesController::class.java.getMethod("getInputChannel", CLASS.type)
        private val GET_USERNAME = chatMethod("getPublicUsername")
        private val HAS_ADMIN_RIGHTS = chatMethod("hasAdminRights")
        private val IS_CHANNEL = chatMethod("isChannel")
        private val IS_BROADCAST = chatMethod("isChannelAndNotMegaGroup")
        private val IS_MONO_FORUM = chatMethod("isMonoForum")
        private val IS_NOT_IN_CHAT = chatMethod("isNotInChat")
        private val IS_PUBLIC = chatMethod("isPublic")

        private val CREATE_STATISTICS = StatisticActivity::class.java
            .getMethod("create", CLASS.type, Boolean::class.javaPrimitiveType)

        private fun chatMethod(name: String): Method =
            ChatObject::class.java.getMethod(name, CLASS.type)

        fun from(peer: TLObject?): TlChat? =
            peer?.takeIf(CLASS::isInstance)?.let(::TlChat)

        fun findCached(accountId: Int, chatId: Long): TlChat? =
            from(GET_CACHED.invoke(MessagesController.getInstance(accountId), chatId) as TLObject?)

        fun find(accountId: Int, chatId: Long): TlChat? =
            findCached(accountId, chatId)
                ?: from(GET_STORED.invoke(MessagesStorage.getInstance(accountId), chatId) as TLObject?)
    }

    val id: Long
        get() = ID[raw]

    val title: String
        get() = TITLE[raw].orEmpty()

    val publicUsername: String?
        get() = GET_USERNAME.invoke(null, raw) as String?

    val inputPeer: TLObject
        get() = GET_INPUT_PEER.invoke(null, raw) as TLObject

    val inputChannel: TLObject
        get() = GET_INPUT_CHANNEL.invoke(null, raw) as TLObject

    val migratedToId: Long?
        get() = MIGRATED_TO[raw]?.let(CHANNEL_ID::get)

    val hasAdminRights: Boolean
        get() = HAS_ADMIN_RIGHTS.invoke(null, raw) as Boolean

    val isChannel: Boolean
        get() = IS_CHANNEL.invoke(null, raw) as Boolean

    val isBroadcast: Boolean
        get() = IS_BROADCAST.invoke(null, raw) as Boolean

    val isMonoForum: Boolean
        get() = IS_MONO_FORUM.invoke(null, raw) as Boolean

    val isNotInChat: Boolean
        get() = IS_NOT_IN_CHAT.invoke(null, raw) as Boolean

    val isPublic: Boolean
        get() = IS_PUBLIC.invoke(null, raw) as Boolean

    fun createStatistics(): BaseFragment =
        CREATE_STATISTICS.invoke(null, raw, false) as BaseFragment
}
