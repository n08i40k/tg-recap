package ru.n08i40k.recap.ui.card

import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
import org.telegram.messenger.ImageLocation
import org.telegram.messenger.ImageReceiver
import org.telegram.messenger.MediaDataController
import org.telegram.messenger.MessageObject
import org.telegram.tgnet.TLObject
import org.telegram.tgnet.TLRPC
import org.telegram.ui.Components.AnimatedEmojiDrawable
import ru.n08i40k.recap.tl.TlClass
import ru.n08i40k.recap.util.runOnMainThread

internal object EmojiAnimation {
    private const val REPEAT_FOREVER = 1
    private const val CACHE_TYPE = 1
    private const val VARIATION_SELECTOR_CODE = 0xFE0F

    private val REACTION = TlClass($$"TLRPC$TL_availableReaction", "TLGen_AvailableReaction")
    private val REACTION_DOCUMENT = REACTION.field<TLRPC.Document?>("select_animation")

    fun bind(accountId: Int, emoji: String, receiver: ImageReceiver, sizeDp: Int) {
        findDocument(accountId, emoji)
            ?.let { setDocument(receiver, it, sizeDp) }
    }

    fun bindCustom(
        accountId: Int,
        documentId: Long,
        receiver: ImageReceiver,
        sizeDp: Int,
        textColor: Int
    ) {
        AnimatedEmojiDrawable.getDocumentFetcher(accountId).fetchDocument(documentId) { document ->
            runOnMainThread {
                if (MessageObject.isTextColorEmoji(document))
                    receiver.setColorFilter(PorterDuffColorFilter(textColor, PorterDuff.Mode.SRC_IN))

                setDocument(receiver, document, sizeDp)
            }
        }
    }

    private fun findDocument(accountId: Int, emoji: String): TLRPC.Document? {
        val controller = MediaDataController.getInstance(accountId)
        val plainEmoji = emoji.filter { it.code != VARIATION_SELECTOR_CODE }

        val reactions = controller.reactionsMap as Map<*, *>
        val reaction = reactions[emoji]
            ?: reactions[plainEmoji]

        return (reaction as? TLObject)
            ?.let(REACTION_DOCUMENT::get)
            ?: controller.getEmojiAnimatedSticker(emoji)
            ?: controller.getEmojiAnimatedSticker(plainEmoji)
    }

    fun setDocument(receiver: ImageReceiver, document: TLRPC.Document, sizeDp: Int) {
        val isVideo = document.mime_type == "video/webm"

        val filter =
            if (isVideo)
                "${sizeDp}_${sizeDp}_g"
            else
                "${sizeDp}_${sizeDp}"

        receiver.setAllowStartLottieAnimation(true)
        receiver.setAllowStartAnimation(true)
        receiver.setAllowDecodeSingleFrame(true)
        receiver.setAutoRepeat(REPEAT_FOREVER)
        receiver.setImage(
            ImageLocation.getForDocument(document),
            filter,
            null,
            null,
            null,
            document.size,
            null,
            document,
            CACHE_TYPE
        )
    }
}
