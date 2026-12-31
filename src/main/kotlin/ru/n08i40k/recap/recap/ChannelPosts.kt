package ru.n08i40k.recap.recap

import android.graphics.drawable.Drawable
import kotlinx.coroutines.withTimeoutOrNull
import org.telegram.messenger.FileLoader
import org.telegram.messenger.ImageLocation
import org.telegram.messenger.MessageObject
import org.telegram.messenger.UserConfig
import org.telegram.tgnet.TLObject
import org.telegram.tgnet.TLRPC
import ru.n08i40k.recap.cache.MessageFactMapper
import ru.n08i40k.recap.core.channel.ChannelReport
import ru.n08i40k.recap.core.message.MessageKind
import ru.n08i40k.recap.download.RequestException
import ru.n08i40k.recap.download.TelegramRequester
import ru.n08i40k.recap.i18n.Strings
import ru.n08i40k.recap.tl.TlChannels
import ru.n08i40k.recap.tl.TlChat
import ru.n08i40k.recap.tl.TlMessages
import ru.n08i40k.recap.tl.TlPoll
import ru.n08i40k.recap.ui.card.channel.PollPreview
import ru.n08i40k.recap.ui.card.channel.PostPicture
import ru.n08i40k.recap.ui.card.channel.PostPreview

// тексты и картинки постов живут только в памяти, в базу плагина они не попадают
internal class ChannelPosts(
    private val accountId: Int,
    private val channel: TlChat
) {
    private companion object {
        const val TIMEOUT_MS = 4_000L
        const val MAX_LENGTH = 220
        const val PICTURE_SIDE = 640
        const val PICTURE_FILTER = "240_240"
        const val SUBSCRIBERS_LIMIT = 60
        const val SHOWN_SUBSCRIBERS = 16
    }

    private val mapper = MessageFactMapper(UserConfig.getInstance(accountId).clientUserId)
    private val requester =
        TelegramRequester(accountId, responseCache = null, awaitAllowed = {}, onWait = {})

    suspend fun loadPreviews(report: ChannelReport): Map<Int, PostPreview> {
        val ids = (report.topPosts + report.gallery + listOfNotNull(report.mostReacted)).map { it.id }.distinct()

        if (ids.isEmpty())
            return emptyMap()

        return request(TlChannels.messagesRequest(channel, ids))
            ?.let(TlMessages::messagesOf)
            .orEmpty()
            .mapNotNull { message -> previewOf(message)?.let { message.id to it } }
            .toMap()
    }

    suspend fun loadSubscribers(): List<Long> {
        val response = request(TlChannels.subscribersRequest(channel, SUBSCRIBERS_LIMIT))

        return TlChannels.takeSubscribers(accountId, response)
            .filter { !it.isBot && !it.isDeleted && it.hasPhoto }
            .take(SHOWN_SUBSCRIBERS)
            .map { it.id }
    }

    private suspend fun request(request: TLObject): TLObject? =
        try {
            withTimeoutOrNull(TIMEOUT_MS) { requester.request(request) }
        } catch (_: RequestException) {
            null
        }

    private fun previewOf(message: TLRPC.Message): PostPreview? {
        val fact = mapper.map(message, -channel.id)
            ?: return null

        val poll = (message.media as? TLRPC.TL_messageMediaPoll)?.let(::pollOf)

        val text = fact.text
            .replace(Regex("\\s+"), " ")
            .trim()
            .take(MAX_LENGTH)
            .ifEmpty { poll?.question ?: labelOf(fact.kind) }

        return PostPreview(
            text,
            pictureOf(message),
            fact.durationSeconds.takeIf { fact.kind == MessageKind.VIDEO },
            poll
        )
    }

    private fun labelOf(kind: MessageKind): String =
        when (kind) {
            MessageKind.PHOTO -> Strings.preview_photo()
            MessageKind.STICKER -> Strings.preview_sticker()
            MessageKind.VOICE -> Strings.preview_voice()
            MessageKind.GIF -> Strings.preview_gif()
            MessageKind.VIDEO -> Strings.preview_video()
            MessageKind.ROUND_VIDEO -> Strings.preview_round()
            MessageKind.MUSIC -> Strings.preview_music()
            MessageKind.FILE -> Strings.preview_file()
            else -> ""
        }

    private fun pictureOf(message: TLRPC.Message): PostPicture? {
        val photo = message.media?.photo
        val document = MessageObject.getDocument(message)

        val (owner, sizes) = when {
            photo != null -> photo to photo.sizes
            document != null && !MessageObject.isStickerDocument(document) -> document to document.thumbs
            else -> return null
        }

        val size = FileLoader.getClosestPhotoSizeWithSize(sizes, PICTURE_SIDE)
            ?: return null

        val location = ImageLocation.getForObject(size, owner)
            ?: return null

        return PostPicture { receiver ->
            receiver.setImage(location, PICTURE_FILTER, null, null, null as Drawable?, message, 0)
        }
    }

    private fun pollOf(media: TLRPC.TL_messageMediaPoll): PollPreview {
        val poll = TlPoll(media)
        val total = poll.totalVoters.coerceAtLeast(1)

        return PollPreview(
            poll.question,
            poll.answers.map { it.text.text to poll.votersOf(it) / total.toFloat() }
        )
    }
}