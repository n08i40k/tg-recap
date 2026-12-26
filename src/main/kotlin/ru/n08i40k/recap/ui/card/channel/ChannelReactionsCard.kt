package ru.n08i40k.recap.ui.card.channel

import android.graphics.Canvas
import ru.n08i40k.recap.core.report.TermStats
import ru.n08i40k.recap.i18n.Strings
import ru.n08i40k.recap.ui.card.CardEnvironment
import ru.n08i40k.recap.ui.card.CardImage
import ru.n08i40k.recap.ui.card.ReactionsCard

internal class ChannelReactionsCard private constructor(
    environment: CardEnvironment,
    content: ChannelContent
) : ReactionsCard(
    environment,
    content.report.reactions.map { TermStats(it.key, it.count, days = 0) },
    Strings.title_reactions_lead(),
    Strings.title_channel_reactions_main(),
    content.report.reactionCount to Strings.card_channel_reactions_total(),
    content.report.mostReacted?.let { it.reactionCount to Strings.card_channel_reactions_record() }
) {
    companion object {
        private const val TILE_WIDTH = 200f
        private const val TILE_HEIGHT = 172f

        fun create(environment: CardEnvironment, content: ChannelContent): ChannelReactionsCard? =
            content.report
                .takeIf { it.reactionCount >= MIN_COUNT }
                ?.let { ChannelReactionsCard(environment, content) }
    }

    override val key = "channel_reactions"

    private val tile = content.report.mostReacted?.let {
        PostTile(
            environment,
            content.previews[it.id],
            environment.labels.dayAndMonth(it.date),
            TILE_WIDTH,
            TILE_HEIGHT,
            palette.surface,
            palette.surfaceText,
            palette.surfaceHighlight,
            textSize = 14f
        )
    }

    override val images: List<CardImage>
        get() = super.images + listOfNotNull(tile?.image)

    override fun drawSample(canvas: Canvas, alpha: Float) {
        tile?.draw(canvas, pen, TILE_WIDTH / 2, 42f - TILE_HEIGHT / 2, scale = alpha)
    }
}
