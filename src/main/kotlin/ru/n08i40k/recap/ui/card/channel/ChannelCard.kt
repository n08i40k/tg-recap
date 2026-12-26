package ru.n08i40k.recap.ui.card.channel

import android.graphics.Canvas
import android.graphics.Paint
import ru.n08i40k.recap.core.channel.ChannelPost
import ru.n08i40k.recap.i18n.Strings
import ru.n08i40k.recap.ui.card.CardEnvironment
import ru.n08i40k.recap.ui.card.CardFonts
import ru.n08i40k.recap.ui.card.Label
import ru.n08i40k.recap.ui.card.PeerImage
import ru.n08i40k.recap.ui.card.RecapCard
import ru.n08i40k.recap.ui.card.Slap
import ru.n08i40k.recap.ui.card.Sticker
import ru.n08i40k.recap.ui.card.textPaint

internal class CompactNumber(
    val digits: String,
    val unit: String,
) {
    override fun toString(): String =
        "$digits $unit".trim()
}

internal abstract class ChannelCard(
    environment: CardEnvironment,
    protected val content: ChannelContent
) : RecapCard(environment) {
    protected val labels = environment.labels
    protected val channel = content.report
    protected val channelName = environment.peers.nameOf(channel.channelId).trim().replace("*", "")

    protected fun channelPhoto(radius: Float) =
        PeerImage(environment, channel.channelId, radius * 2)

    protected fun compact(value: Long): CompactNumber =
        when {
            value < 10_000 -> CompactNumber(labels.number(value), "")
            value < 100_000 -> CompactNumber(labels.decimal(value / 1000.0), Strings.number_thousands())
            value < 1_000_000 -> CompactNumber(labels.number(value / 1000), Strings.number_thousands())
            else -> CompactNumber(labels.decimal(value / 1_000_000.0), Strings.number_millions())
        }

    protected fun tileOf(
        post: ChannelPost,
        width: Float,
        height: Float,
        textSize: Float = 12f,
        paper: Int = palette.surface,
        ink: Int = palette.surfaceText
    ) =
        PostTile(
            environment,
            content.previews[post.id],
            labels.dayAndMonth(post.date),
            width,
            height,
            paper,
            ink,
            palette.surfaceHighlight,
            textSize
        )

    protected fun stickerOf(text: String, size: Float, maxWidth: Float = 280f) =
        Sticker(
            listOf(text),
            minOf(size, maxWidth / textPaint(100f, 0, CardFonts.display).measureText(text) * 100f),
            environment.palette.sticker.vivid,
            environment.palette.sticker.die
        )

    protected fun Sticker.drawSlapped(
        canvas: Canvas,
        slap: Slap,
        time: Float,
        x: Float,
        y: Float,
        rotation: Float
    ) {
        if (slap.isVisible(time))
            draw(canvas, x, y, rotation, slap.scaleAt(time), slap.liftAt(time))
    }

    protected fun statsDates(size: Float = 14f, align: Paint.Align = Paint.Align.LEFT): Label? =
        channel.audience?.let {
            Label(
                Strings.card_channel_stats_dates(labels.dayAndMonth(it.firstDay), labels.dayAndMonth(it.lastDay)),
                size,
                palette.secondaryText,
                CardFonts.regular,
                align,
                maxWidth = STAGE_WIDTH - SIDE * 2
            )
        }
}

internal fun createChannelCards(environment: CardEnvironment, content: ChannelContent): List<RecapCard> {
    if (content.report.posts < MIN_CHANNEL_POSTS)
        return emptyList()

    return listOfNotNull(
        ChannelPostsCard.create(environment, content),
        ChannelViewsCard.create(environment, content),
        ChannelTopCard.create(environment, content),
        ChannelReactionsCard.create(environment, content),
        ChannelHoursCard.create(environment, content),
        ChannelPaperCard.create(environment, content),
        ChannelSubscribersCard.create(environment, content),
        ChannelSourcesCard.create(environment, content),
        ChannelBellCard.create(environment, content),
        ChannelSummaryCard(environment, content)
    )
}

private const val MIN_CHANNEL_POSTS = 5
