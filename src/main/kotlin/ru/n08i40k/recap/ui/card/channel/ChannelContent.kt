package ru.n08i40k.recap.ui.card.channel

import org.telegram.messenger.ImageReceiver
import ru.n08i40k.recap.core.channel.ChannelReport

internal fun interface PostPicture {
    fun bind(receiver: ImageReceiver)
}

internal class PollPreview(
    val question: String,
    val answers: List<Pair<String, Float>>,
)

internal class PostPreview(
    val text: String,
    val picture: PostPicture? = null,
    val videoSeconds: Int? = null,
    val poll: PollPreview? = null,
)

internal class ChannelContent(
    val report: ChannelReport,
    val previews: Map<Int, PostPreview> = emptyMap(),
    val subscriberIds: List<Long> = emptyList(),
)
