package ru.n08i40k.recap.ui.card.channel

import android.graphics.Canvas
import android.graphics.Paint
import android.text.Layout
import ru.n08i40k.recap.core.palette.CardTone
import ru.n08i40k.recap.i18n.Strings
import ru.n08i40k.recap.ui.card.BLACK
import ru.n08i40k.recap.ui.card.CardEnvironment
import ru.n08i40k.recap.ui.card.CardFonts
import ru.n08i40k.recap.ui.card.CardFrame
import ru.n08i40k.recap.ui.card.Easing
import ru.n08i40k.recap.ui.card.EmojiImage
import ru.n08i40k.recap.ui.card.HapticBeat
import ru.n08i40k.recap.ui.card.Label
import ru.n08i40k.recap.ui.card.Span
import ru.n08i40k.recap.ui.card.TextBlock
import ru.n08i40k.recap.ui.card.iconOf
import ru.n08i40k.recap.ui.card.lerp
import ru.n08i40k.recap.ui.card.placed
import ru.n08i40k.recap.ui.card.springAt
import ru.n08i40k.recap.ui.card.textPaint
import ru.n08i40k.recap.ui.card.withAlpha
import kotlin.math.exp
import kotlin.math.roundToInt
import kotlin.math.sin

internal class ChannelPaperCard private constructor(
    environment: CardEnvironment,
    content: ChannelContent
) : ChannelCard(environment, content) {
    companion object {
        private const val PAPER = 0xFFF4ECE2.toInt()
        private const val INK = 0xFF241B20.toInt()

        private const val EDGE = 148f
        private const val LANDS_AT = 1.2f
        private const val HEADLINES = 3
        private const val SMALL_WORDS = 3
        private const val SMALL_WORD_WIDTH = 84f
        private const val MIN_WORDS = HEADLINES + SMALL_WORDS
        private const val EXTRA_EMOJIS = 4
        private const val DETAILS_AT = 2.2f

        private val HEADLINE_SIZES = listOf(104f, 84f, 66f)
        private val HEADLINE_BASELINES = listOf(-138f, -62f, 4f)

        fun create(environment: CardEnvironment, content: ChannelContent): ChannelPaperCard? =
            content.report.content.text.favoriteWords
                .takeIf { it.size >= MIN_WORDS }
                ?.let { ChannelPaperCard(environment, content) }
    }

    private inner class Headline(index: Int, word: String, val count: Int) {
        val startsAt = LANDS_AT + index * 0.3f
        val baseline = HEADLINE_BASELINES[index]
        val color = if (index == 0) environment.palette.sticker.vivid else INK

        val countPaint = textPaint(30f, color, CardFonts.condensed)
            .apply { textAlign = Paint.Align.RIGHT }

        val word = Label(word, fittedSize(word, HEADLINE_SIZES[index]), color)

        private fun fittedSize(text: String, size: Float): Float {
            val available = EDGE * 2 - countPaint.measureText(labels.number(count)) - 14f

            return minOf(size, available / textPaint(100f, 0, CardFonts.condensed).measureText(text) * 100f)
        }
    }

    override val key = "channel_paper"
    override val palette = environment.palette.solid(CardTone.DEEP)
    override val settledAt = DETAILS_AT + 1.8f
    override val hapticBeats =
        listOf(HapticBeat(LANDS_AT, 1f, isBurst = true)) + List(HEADLINES) { HapticBeat(LANDS_AT + it * 0.3f + 0.3f, 0.4f) }

    private val words = channel.content.text.favoriteWords
    private val headlines = words.take(HEADLINES).mapIndexed { index, word -> Headline(index, word.term, word.count) }

    private val smallWords = words.drop(HEADLINES).take(SMALL_WORDS).map {
        val width = textPaint(32f, 0, CardFonts.condensed).measureText(it.term)

        Label(it.term, 32f * minOf(1f, SMALL_WORD_WIDTH / width), INK) to
                Label(labels.number(it.count), 24f, INK, align = Paint.Align.RIGHT)
    }

    private val emojis = channel.content.expression.emojis
    private val mainEmoji = emojis.firstOrNull()?.let { EmojiImage(environment, iconOf(it.term), 104f, INK) }

    private val emojiNote = emojis.firstOrNull()?.let {
        Label(Strings.card_channel_paper_emoji(it.count), 13f, INK, CardFonts.regular, maxWidth = 150f)
    }

    private val extraEmojis = emojis.drop(1).take(EXTRA_EMOJIS)
        .map { EmojiImage(environment, iconOf(it.term), 32f, INK) }

    override val images = listOfNotNull(mainEmoji) + extraEmojis

    private val name = channelName.ifEmpty { Strings.title_channel_paper() }.let {
        Label(it, minOf(46f, EDGE * 2 / textPaint(100f, 0, CardFonts.condensed).measureText(it) * 100f), INK, align = Paint.Align.CENTER)
    }

    private val date = Label(labels.periodName, 14f, INK, CardFonts.regular)
    private val issues = Label(
        Strings.card_channel_paper_issues(channel.posts, labels.number(channel.posts)),
        14f,
        INK,
        CardFonts.regular,
        Paint.Align.RIGHT
    )

    private val articles = channel.topPosts
        .mapNotNull { content.previews[it.id]?.text?.takeIf { text -> text.length > 20 } }
        .take(2)
        .map { TextBlock(it, 12.5f, INK, 138f, alignment = Layout.Alignment.ALIGN_NORMAL) }

    override val description =
        "${Strings.title_channel_paper()}: ${headlines.indices.joinToString { words[it].term }}"

    override fun draw(canvas: Canvas, frame: CardFrame) {
        val time = frame.time
        val landing = Easing.outCubic(Span(0.15f, 1.1f).at(time))
        val seconds = time - LANDS_AT

        val shake =
            if (seconds > 0f)
                exp(-seconds * 7) * sin(seconds * 40)
            else
                0f

        canvas.placed(180f, 324f, (1 - landing) * 515f - 1f + shake + frame.tilt, lerp(0.1f, 1f, landing)) {
            for (layer in 1..5)
                pen.box(canvas, -164f - layer * 2, -312f + layer * 2, 328f + layer * 4, 628f, 5f, BLACK, 0.07f)

            pen.box(canvas, -164f, -312f, 328f, 628f, 3f, PAPER)
            drawHeader(canvas)
            headlines.forEach { drawHeadline(canvas, it, time) }
            drawDetails(canvas, time)
        }
    }

    private fun rule(canvas: Canvas, y: Float, width: Float, alpha: Float = 1f) =
        pen.line(canvas, -EDGE, y, EDGE, y, width, INK, alpha)

    private fun drawHeader(canvas: Canvas) {
        name.draw(canvas, 0f, -262f)
        rule(canvas, -246f, 2.4f)
        date.draw(canvas, -EDGE, -228f)
        issues.draw(canvas, EDGE, -228f)
        rule(canvas, -218f, 1f)
    }

    private fun drawHeadline(canvas: Canvas, headline: Headline, time: Float) {
        val progress = Easing.outCubic(Span(headline.startsAt, 0.35f).at(time))

        if (progress <= 0f)
            return

        canvas.placed(-EDGE, headline.baseline, scaleX = lerp(1.25f, 1f, progress)) {
            headline.word.draw(canvas, 0f, 0f, progress * 2)
        }

        val counted = Easing.outCubic(Span(headline.startsAt, 1f).at(time))

        headline.countPaint.color = withAlpha(headline.color, progress)
        canvas.drawText(labels.number((headline.count * counted).roundToInt()), EDGE, headline.baseline, headline.countPaint)
    }

    private fun drawDetails(canvas: Canvas, time: Float) {
        val alpha = Span(DETAILS_AT, 0.4f).at(time)

        if (alpha <= 0f)
            return

        rule(canvas, 20f, 1f, alpha)

        val wordsLeft = if (mainEmoji != null) 16f else -EDGE

        if (mainEmoji != null) {
            pen.box(canvas, -EDGE, 32f, 150f, 132f, 4f, environment.palette.sticker.vivid, 0.16f * alpha)
            mainEmoji.draw(canvas, -73f, 98f, springAt(time - DETAILS_AT, 8f, 14f))
            emojiNote?.draw(canvas, -EDGE, 182f, alpha)
        }

        smallWords.forEachIndexed { index, (word, count) ->
            val baseline = 60f + index * 42f

            word.draw(canvas, wordsLeft, baseline, alpha)
            count.draw(canvas, EDGE, baseline, alpha)
            pen.line(canvas, wordsLeft, baseline + 10f, EDGE, baseline + 10f, 1f, INK, 0.25f * alpha)
        }

        rule(canvas, 196f, 1f, alpha)
        articles.forEachIndexed { index, article -> article.draw(canvas, -EDGE + index * 156f, 204f, alpha) }

        extraEmojis.forEachIndexed { index, emoji ->
            emoji.draw(canvas, -111f + index * 74f, 290f, springAt(time - DETAILS_AT - 0.4f - index * 0.12f, 8f, 14f))
        }
    }
}