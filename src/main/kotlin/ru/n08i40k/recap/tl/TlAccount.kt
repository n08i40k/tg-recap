package ru.n08i40k.recap.tl

import org.telegram.tgnet.TLObject
import org.telegram.tgnet.tl.TL_stars
import org.telegram.tgnet.tl.TL_stories

internal object TlSessions {
    private val GET_SESSIONS =
        TlClass($$"tl.TL_account$getAuthorizations", "TLMethod_account_getAuthorizations")

    private val RESPONSE = TlClass($$"tl.TL_account$authorizations", "TLGen_account_Authorizations")
    private val SESSIONS = RESPONSE.field<List<TLObject>>("authorizations")

    fun request(): TLObject =
        GET_SESSIONS.create()

    fun countOf(response: TLObject): Int =
        SESSIONS[response].size
}

internal object TlStars {
    private val GET_TRANSACTIONS = TlClass(
        $$"tl.TL_stars$TL_payments_getStarsTransactions",
        "TLMethod_payments_getStarsTransactions"
    )

    private val RESPONSE = TlClass($$"tl.TL_stars$StarsStatus", "TLGen_payments_StarsStatus")
    private val HISTORY = RESPONSE.field<List<TL_stars.StarsTransaction>>("history")
    private val NEXT_OFFSET = RESPONSE.field<String?>("next_offset")

    fun request(offset: String?, limit: Int): TLObject =
        GET_TRANSACTIONS.create(
            "peer" to TlInputPeer.self(),
            "offset" to offset,
            "limit" to limit
        )

    fun transactionsOf(response: TLObject): List<TL_stars.StarsTransaction> =
        HISTORY[response]

    fun nextOffsetOf(response: TLObject): String? =
        NEXT_OFFSET[response]
}

internal object TlGifts {
    private val GET_GIFTS =
        TlClass($$"tl.TL_stars$getSavedStarGifts", "TLMethod_payments_getSavedStarGifts")

    private val RESPONSE =
        TlClass($$"tl.TL_stars$TL_payments_savedStarGifts", "TLGen_payments_SavedStarGifts")

    private val GIFTS = RESPONSE.field<List<TLObject>>("gifts")
    private val NEXT_OFFSET = RESPONSE.field<String?>("next_offset")

    fun request(offset: String?, limit: Int): TLObject =
        GET_GIFTS.create(
            "peer" to TlInputPeer.self(),
            "offset" to offset,
            "limit" to limit
        )

    fun giftsOf(response: TLObject): List<TlSavedGift> =
        GIFTS[response].map(::TlSavedGift)

    fun nextOffsetOf(response: TLObject): String? =
        NEXT_OFFSET[response]
}

@JvmInline
internal value class TlSavedGift(private val raw: TLObject) {
    private companion object {
        val CLASS = TlClass($$"tl.TL_stars$SavedStarGift", "TLGen_SavedStarGift")

        val DATE = CLASS.field<Int>("date")
        val GIFT = CLASS.field<TL_stars.StarGift>("gift")
    }

    val date: Int
        get() = DATE[raw]

    val gift: TL_stars.StarGift
        get() = GIFT[raw]
}

internal object TlStories {
    private val GET_ARCHIVE =
        TlClass($$"tl.TL_stories$TL_stories_getStoriesArchive", "TLMethod_stories_getStoriesArchive")

    private val RESPONSE = TlClass($$"tl.TL_stories$TL_stories_stories", "TLGen_stories_Stories")
    private val STORIES = RESPONSE.field<List<TL_stories.StoryItem>>("stories")

    fun archiveRequest(offsetId: Int, limit: Int): TLObject =
        GET_ARCHIVE.create(
            "peer" to TlInputPeer.self(),
            "offset_id" to offsetId,
            "limit" to limit
        )

    fun storiesOf(response: TLObject): List<TL_stories.StoryItem> =
        STORIES[response]
}
