package ru.n08i40k.recap.tl

import org.telegram.messenger.ContactsController
import org.telegram.messenger.MessagesController
import org.telegram.messenger.MessagesStorage
import org.telegram.messenger.UserConfig
import org.telegram.messenger.UserObject
import org.telegram.tgnet.TLObject
import org.telegram.tgnet.TLRPC

@JvmInline
internal value class TlUser(val raw: TLObject) {
    companion object {
        private val CLASS = TlClass($$"TLRPC$User", "TLGen_User")
        private val FULL_CLASS = TlClass($$"TLRPC$TL_user", "TLGen_User_user")

        private val ID = CLASS.field<Long>("id")
        private val FIRST_NAME = CLASS.field<String?>("first_name")
        private val PHOTO = CLASS.field<TLRPC.UserProfilePhoto?>("photo")
        private val IS_BOT = CLASS.field<Boolean>("bot")
        private val IS_SUPPORT = CLASS.field<Boolean>("support")

        private val GET_CACHED =
            MessagesController::class.java.getMethod("getUser", Long::class.javaObjectType)

        private val GET_STORED =
            MessagesStorage::class.java.getMethod("getUserSync", Long::class.javaPrimitiveType)

        private val GET_CURRENT = UserConfig::class.java.getMethod("getCurrentUser")
        private val GET_INPUT_PEER = MessagesController::class.java.getMethod("getInputPeer", CLASS.type)
        private val FORMAT_NAME = ContactsController::class.java.getMethod("formatName", CLASS.type)
        private val GET_USERNAME = UserObject::class.java.getMethod("getPublicUsername", CLASS.type)
        private val IS_DELETED = UserObject::class.java.getMethod("isDeleted", CLASS.type)
        private val IS_SELF = UserObject::class.java.getMethod("isUserSelf", CLASS.type)

        val isGenerated: Boolean
            get() = CLASS.isGenerated

        val type: Class<*>
            get() = CLASS.type

        fun from(peer: TLObject?): TlUser? =
            peer?.takeIf(CLASS::isInstance)?.let(::TlUser)

        fun findCached(accountId: Int, userId: Long): TlUser? =
            from(GET_CACHED.invoke(MessagesController.getInstance(accountId), userId) as TLObject?)

        fun find(accountId: Int, userId: Long): TlUser? =
            findCached(accountId, userId)
                ?: from(GET_STORED.invoke(MessagesStorage.getInstance(accountId), userId) as TLObject?)

        fun current(accountId: Int): TlUser? =
            from(GET_CURRENT.invoke(UserConfig.getInstance(accountId)) as TLObject?)

        fun create(id: Long, firstName: String): TlUser =
            TlUser(FULL_CLASS.create("id" to id, "first_name" to firstName))
    }

    val id: Long
        get() = ID[raw]

    val firstName: String?
        get() = FIRST_NAME[raw]

    val name: String
        get() = FORMAT_NAME.invoke(null, raw) as String? ?: ""

    val publicUsername: String?
        get() = GET_USERNAME.invoke(null, raw) as String?

    val inputPeer: TLObject
        get() = GET_INPUT_PEER.invoke(null, raw) as TLObject

    val hasPhoto: Boolean
        get() = PHOTO[raw]?.photo_small != null

    val isBot: Boolean
        get() = IS_BOT[raw]

    val isSupport: Boolean
        get() = IS_SUPPORT[raw]

    val isSelf: Boolean
        get() = IS_SELF.invoke(null, raw) as Boolean

    val isDeleted: Boolean
        get() = IS_DELETED.invoke(null, raw) as Boolean
}
