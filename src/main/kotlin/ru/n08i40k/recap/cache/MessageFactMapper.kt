package ru.n08i40k.recap.cache

import org.telegram.messenger.Emoji
import org.telegram.messenger.MessageObject
import org.telegram.tgnet.TLRPC
import ru.n08i40k.recap.core.message.MessageFact
import ru.n08i40k.recap.core.message.MessageKind
import ru.n08i40k.recap.core.message.MusicFact
import ru.n08i40k.recap.core.message.ReactionFact
import ru.n08i40k.recap.core.message.StickerFact
import ru.n08i40k.recap.tl.forwardedFromDialogId
import ru.n08i40k.recap.tl.isForwarded
import ru.n08i40k.recap.tl.isImported
import ru.n08i40k.recap.tl.reactionCounts
import ru.n08i40k.recap.tl.senderDialogId
import ru.n08i40k.recap.tl.serviceAction
import ru.n08i40k.recap.tl.stickerSetId

class MessageFactMapper(
    private val selfUserId: Long
) {
    fun map(message: TLRPC.Message, dialogId: Long): MessageFact? {
        if (message is TLRPC.TL_messageEmpty || message.isImported)
            return null

        val text = message.message.orEmpty()
        val document = MessageObject.getDocument(message)
        val action = message.serviceAction

        val kind =
            if (action != null && !action.isEmpty)
                action.kind
            else
                kindOf(message.media, document)

        return MessageFact(
            id = message.id,
            date = message.date,
            isMine = message.out,
            senderId = senderOf(message, dialogId),
            kind = kind,
            text = text,
            nonWordRanges = message.entities
                .filter(::isNonWord)
                .map { it.offset until it.offset + it.length },
            emojis = parseEmojis(message.entities, text),
            links = message.entities.mapNotNull { linkOf(it, text) },
            durationSeconds = action?.duration ?: durationOf(document),
            albumId = message.grouped_id,
            forwardedFromId = message.forwardedFromDialogId,
            isForwarded = message.isForwarded,
            isAutomatic = message.offline
                    || message.via_business_bot_id != 0L
                    || StreaksServiceMessage.matches(text),
            isScheduled = message.from_scheduled,
            isViaBot = message.via_bot_id != 0L,
            isEdited = message.edit_date != 0 && !message.edit_hide,
            isMissedCall = action?.isMissedCall == true,
            isProtected = message.noforwards,
            effectId = message.effect,
            sticker = document
                ?.takeIf { kind == MessageKind.STICKER }
                ?.let(::stickerOf),
            music = document
                ?.takeIf { kind == MessageKind.MUSIC }
                ?.let(::musicOf),
            reactions = message.reactionCounts.mapNotNull(::reactionOf)
        )
    }

    private fun senderOf(message: TLRPC.Message, dialogId: Long): Long {
        message.senderDialogId
            .takeIf { it != 0L }
            ?.let { return it }

        return if (message.out)
            selfUserId
        else
            dialogId
    }

    private fun kindOf(media: TLRPC.MessageMedia?, document: TLRPC.Document?): MessageKind =
        when {
            media == null
                    || media is TLRPC.TL_messageMediaEmpty
                    || media is TLRPC.TL_messageMediaWebPage -> MessageKind.TEXT

            media is TLRPC.TL_messageMediaPhoto -> MessageKind.PHOTO
            media is TLRPC.TL_messageMediaDocument -> kindOf(media, document)
            else -> MessageKind.OTHER_MEDIA
        }

    // у просмотренных одноразовых голосовых и кружков документа нет, остаётся только флаг
    private fun kindOf(
        media: TLRPC.TL_messageMediaDocument,
        document: TLRPC.Document?
    ): MessageKind =
        when {
            media.voice || MessageObject.isVoiceDocument(document) -> MessageKind.VOICE
            media.round || MessageObject.isRoundVideoDocument(document) -> MessageKind.ROUND_VIDEO
            isSticker(document) -> MessageKind.STICKER
            MessageObject.isGifDocument(document) -> MessageKind.GIF
            MessageObject.isMusicDocument(document) -> MessageKind.MUSIC
            media.video || MessageObject.isVideoDocument(document) -> MessageKind.VIDEO
            else -> MessageKind.FILE
        }

    private fun isSticker(document: TLRPC.Document?): Boolean =
        document?.attributes?.any { it is TLRPC.TL_documentAttributeSticker } == true

    private fun durationOf(document: TLRPC.Document?): Int =
        document?.attributes
            ?.maxOfOrNull { it.duration }
            ?.toInt()
            ?: 0

    private fun stickerOf(document: TLRPC.Document): StickerFact? =
        document.attributes
            .firstOrNull { it is TLRPC.TL_documentAttributeSticker }
            ?.let { StickerFact(document.id, it.stickerSetId, it.alt.orEmpty()) }

    private fun musicOf(document: TLRPC.Document): MusicFact? =
        document.attributes
            .firstOrNull { it is TLRPC.TL_documentAttributeAudio }
            ?.let { MusicFact(it.performer.orEmpty(), it.title.orEmpty()) }

    private fun reactionOf(result: TLRPC.ReactionCount): ReactionFact? {
        val key = when (val reaction = result.reaction) {
            is TLRPC.TL_reactionEmoji -> reaction.emoticon
            is TLRPC.TL_reactionCustomEmoji -> "custom:${reaction.document_id}"
            is TLRPC.TL_reactionPaid -> "paid"
            else -> return null
        }

        return ReactionFact(key, result.count, result.chosen)
    }

    private fun parseEmojis(entities: List<TLRPC.MessageEntity>, text: String): List<String> {
        if (text.isEmpty())
            return emptyList()

        val customEmojis = entities.filterIsInstance<TLRPC.TL_messageEntityCustomEmoji>()

        // под кастомным эмодзи в тексте лежит обычный
        val plainEmojis = Emoji.parseEmojis(text)
            .filter { emoji ->
                customEmojis.none { emoji.start in it.offset until it.offset + it.length }
            }
            .map { it.code.toString() }

        return plainEmojis + customEmojis.map { "custom:${it.document_id}" }
    }

    private fun linkOf(entity: TLRPC.MessageEntity, text: String): String? =
        when (entity) {
            is TLRPC.TL_messageEntityUrl ->
                text.drop(entity.offset).take(entity.length)

            is TLRPC.TL_messageEntityTextUrl -> entity.url
            else -> null
        }

    private fun isNonWord(entity: TLRPC.MessageEntity): Boolean =
        when (entity) {
            is TLRPC.TL_messageEntityUrl,
            is TLRPC.TL_messageEntityEmail,
            is TLRPC.TL_messageEntityPhone,
            is TLRPC.TL_messageEntityBankCard,
            is TLRPC.TL_messageEntityCode,
            is TLRPC.TL_messageEntityPre,
            is TLRPC.TL_messageEntitySpoiler,
            is TLRPC.TL_messageEntityBlockquote,
            is TLRPC.TL_messageEntityBotCommand,
            is TLRPC.TL_messageEntityMention,
            is TLRPC.TL_messageEntityMentionName,
            is TLRPC.TL_messageEntityHashtag,
            is TLRPC.TL_messageEntityCashtag -> true

            // этот класс есть только в новых версиях клиента
            else -> entity.javaClass.simpleName == "TL_messageEntityTonAddress"
        }
}
