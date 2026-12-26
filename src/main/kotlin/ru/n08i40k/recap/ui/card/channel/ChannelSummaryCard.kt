package ru.n08i40k.recap.ui.card.channel

import android.graphics.Canvas
import android.graphics.Path
import android.graphics.RectF
import ru.n08i40k.recap.i18n.Strings
import ru.n08i40k.recap.ui.card.CardEnvironment
import ru.n08i40k.recap.ui.card.CardFonts
import ru.n08i40k.recap.ui.card.CardFrame
import ru.n08i40k.recap.ui.card.Easing
import ru.n08i40k.recap.ui.card.EmojiImage
import ru.n08i40k.recap.ui.card.EmojiPill
import ru.n08i40k.recap.ui.card.HapticBeat
import ru.n08i40k.recap.ui.card.Label
import ru.n08i40k.recap.ui.card.Slap
import ru.n08i40k.recap.ui.card.Span
import ru.n08i40k.recap.ui.card.iconOf
import ru.n08i40k.recap.ui.card.lerp
import ru.n08i40k.recap.ui.card.placed
import ru.n08i40k.recap.ui.card.springAt
import ru.n08i40k.recap.ui.card.textPaint

internal class ChannelSummaryCard(
    environment: CardEnvironment,
    content: ChannelContent
) : ChannelCard(environment, content) {
    private companion object {
        const val EDGE = 164f
        const val WINDOW_TOP = -282f
        const val WINDOW_HEIGHT = 554f
        const val GRID_TOP = -218f
        const val GRID_HEIGHT = 232f
        const val GRID_GAP = 3f
        const val FIGURE_WIDTH = 142f
        const val PILLS = 3
        const val PILLS_AT = 2.2f
        const val STATS_AT = 1.3f
        const val COMMENTS_AT = 2.9f
    }

    private class Figure(val number: Label, val name: Label)

    override val key = "channel_summary"
    override val palette = environment.palette.plain()

    private val slap = Slap(1f)

    override val settledAt = COMMENTS_AT + 1.4f
    override val hapticBeats =
        listOf(HapticBeat(0.35f, 0.7f), HapticBeat(slap.landsAt, 1f, isBurst = true)) +
                List(PILLS) { HapticBeat(PILLS_AT + it * 0.2f, 0.5f) }

    private val photo = channelPhoto(19f)
    private val commentPhoto = channelPhoto(12f)
    private val name = Label(channelName, 19f, palette.surfaceAccent, CardFonts.medium, maxWidth = 250f)

    private val pictures = channel.gallery
        .mapNotNull { content.previews[it.id]?.picture }
        .take(3)
        .map { PostImage(environment, it) }

    private val cells = cellsFor(pictures.size)
    private val sticker = stickerOf(labels.periodName, 56f, 240f)

    private val figures = listOfNotNull(
        channel.posts.toLong() to Strings.card_channel_summary_posts(channel.posts),
        channel.views to Strings.card_channel_summary_views(),
        (channel.subscribers.toLong() to Strings.card_channel_summary_subscribers(channel.subscribers))
            .takeIf { channel.subscribers > 0 },
        (channel.reactionCount.toLong() to Strings.card_channel_summary_reactions(channel.reactionCount))
            .takeIf { channel.reactionCount > 0 }
    ).map { (value, name) ->
        val shown = compact(value).toString()
        val width = textPaint(40f, 0, CardFonts.condensed).measureText(shown)

        Figure(
            Label(shown, 40f * minOf(1f, FIGURE_WIDTH / width), palette.surfaceText),
            Label(name, 17f, palette.surfaceText, CardFonts.regular, maxWidth = 146f)
        )
    }

    private val pills = channel.reactions.take(PILLS).mapIndexed { index, reaction ->
        val ink = if (index == 0) palette.onAccent else palette.surfaceText

        EmojiPill(
            EmojiImage(environment, iconOf(reaction.key), 24f, ink),
            compact(reaction.count.toLong()).toString(),
            textPaint(20f, ink, CardFonts.condensed),
            -103f + index * 102f,
            233f,
            94f,
            42f,
            if (index == 0) palette.accent else palette.surfaceHighlight
        )
    }

    override val images = listOf(photo, commentPhoto) + pictures + pills.map { it.image }

    private val comments = channel.comments
        .takeIf { it > 0 }
        ?.let {
            Label(
                Strings.card_channel_summary_comments(it, labels.number(it)),
                18f,
                palette.surfaceAccent,
                CardFonts.regular
            )
        }

    private val window = Path().apply {
        addRoundRect(
            RectF(-EDGE, WINDOW_TOP, EDGE, WINDOW_TOP + WINDOW_HEIGHT),
            20f,
            20f,
            Path.Direction.CW
        )
    }

    override val description =
        "$channelName, ${labels.periodName}: ${Strings.title_channel_posts_main(channel.posts, labels.number(channel.posts))}"

    private fun cellsFor(count: Int): List<RectF> {
        val bottom = GRID_TOP + GRID_HEIGHT
        val middle = GRID_TOP + GRID_HEIGHT / 2

        return when (count) {
            3 -> listOf(
                RectF(-EDGE, GRID_TOP, 48f, bottom),
                RectF(48f + GRID_GAP, GRID_TOP, EDGE, middle - GRID_GAP / 2),
                RectF(48f + GRID_GAP, middle + GRID_GAP / 2, EDGE, bottom)
            )

            2 -> listOf(
                RectF(-EDGE, GRID_TOP, -GRID_GAP / 2, bottom),
                RectF(GRID_GAP / 2, GRID_TOP, EDGE, bottom)
            )

            else -> listOf(RectF(-EDGE, GRID_TOP, EDGE, bottom))
        }
    }

    override fun draw(canvas: Canvas, frame: CardFrame) {
        val time = frame.time
        val arrival = springAt(time - 0.1f, 7f, 11f).coerceAtMost(1.02f)

        canvas.placed(180f, 290f + (1 - arrival) * 400f, frame.tilt * 0.6f) {
            pen.shape(canvas, window, palette.surface)
            photo.draw(canvas, -128f, -250f)
            name.draw(canvas, -100f, -244f)

            cells.forEachIndexed { index, cell -> drawCell(canvas, cell, index, time) }
            sticker.drawSlapped(canvas, slap, time, if (pictures.size == 3) -58f else 0f, -30f, -6f)

            figures.forEachIndexed { index, figure -> drawFigure(canvas, figure, index, time) }
            pills.forEachIndexed { index, pill ->
                pill.draw(canvas, pen, index, time - PILLS_AT - index * 0.2f, time)
            }
        }

        drawComments(canvas, time)
    }

    private fun drawCell(canvas: Canvas, cell: RectF, index: Int, time: Float) {
        val progress = Easing.outCubic(Span(0.4f + index * 0.18f, 0.4f).at(time))

        if (progress <= 0f)
            return

        val scale = lerp(1.2f, 1f, progress)

        canvas.save()
        canvas.clipRect(cell)
        pen.box(canvas, cell.left, cell.top, cell.width(), cell.height(), 0f, palette.outBubble, progress)
        canvas.scale(scale, scale, cell.centerX(), cell.centerY())
        pictures.getOrNull(index)?.draw(canvas, cell.left, cell.top, cell.width(), cell.height(), progress)
        canvas.restore()
    }

    private fun drawFigure(canvas: Canvas, figure: Figure, index: Int, time: Float) {
        val progress = Easing.outCubic(Span(STATS_AT + index * 0.18f, 0.5f).at(time))
        val left = -146f + index % 2 * 158f
        val baseline = 74f + index / 2 * 76f

        figure.number.draw(canvas, left, baseline + (1 - progress) * 18f, progress)
        figure.name.draw(canvas, left, baseline + 22f, progress)
    }

    private fun drawComments(canvas: Canvas, time: Float) {
        val alpha = Easing.outCubic(Span(COMMENTS_AT, 0.5f).at(time))

        if (comments == null || alpha <= 0f)
            return

        pen.box(canvas, 16f, 576f, 328f, 50f, 16f, palette.surface, alpha)
        commentPhoto.draw(canvas, 46f, 601f, alpha = alpha)
        comments.draw(canvas, 70f, 607f, alpha)
        pen.line(canvas, 316f, 594f, 323f, 601f, 2.4f, palette.surfaceAccent, alpha)
        pen.line(canvas, 323f, 601f, 316f, 608f, 2.4f, palette.surfaceAccent, alpha)
    }
}
