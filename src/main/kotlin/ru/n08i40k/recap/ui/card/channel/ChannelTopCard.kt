package ru.n08i40k.recap.ui.card.channel

import android.graphics.Canvas
import android.graphics.Paint
import ru.n08i40k.recap.core.channel.ChannelPost
import ru.n08i40k.recap.core.month.MessageRef
import ru.n08i40k.recap.i18n.Strings
import ru.n08i40k.recap.ui.card.CardEnvironment
import ru.n08i40k.recap.ui.card.CardFonts
import ru.n08i40k.recap.ui.card.CardFrame
import ru.n08i40k.recap.ui.card.Easing
import ru.n08i40k.recap.ui.card.HapticBeat
import ru.n08i40k.recap.ui.card.Label
import ru.n08i40k.recap.ui.card.LetterMotions
import ru.n08i40k.recap.ui.card.Slap
import ru.n08i40k.recap.ui.card.Span
import ru.n08i40k.recap.ui.card.springAt
import ru.n08i40k.recap.ui.card.textPaint
import ru.n08i40k.recap.ui.card.withAlpha
import kotlin.math.exp
import kotlin.math.roundToInt
import kotlin.math.sin

internal class ChannelTopCard private constructor(
    environment: CardEnvironment,
    content: ChannelContent
) : ChannelCard(environment, content) {
    companion object {
        private const val PLACES = 3
        private const val STEP_WIDTH = 116f
        private const val FLOOR = 520f
        private const val TILE_WIDTH = 104f
        private const val TILE_HEIGHT = 138f
        private const val TILE_LIFT = 72f

        private val LEFTS = listOf(122f, 14f, 230f)
        private val HEIGHTS = listOf(236f, 164f, 120f)
        private val STARTS = listOf(1.6f, 0.9f, 0.35f)

        fun create(environment: CardEnvironment, content: ChannelContent): ChannelTopCard? =
            content.report
                .takeIf { it.topPosts.size >= PLACES }
                ?.let { ChannelTopCard(environment, content) }
    }

    override val key = "channel_top"
    override val palette = environment.palette.plain()

    private inner class Step(val place: Int, val post: ChannelPost) {
        val left = LEFTS[place]
        val center = left + STEP_WIDTH / 2
        val startsAt = STARTS[place]
        val slap = Slap(startsAt + 0.7f)
        val tile = tileOf(post, TILE_WIDTH, TILE_HEIGHT, 11f)

        val background = listOf(palette.outBubble, palette.accent, palette.surfaceHighlight)[place]
        val ink = listOf(palette.onOutBubble, palette.onAccent, palette.surfaceText)[place]

        val number = Label((place + 1).toString(), if (place == 0) 74f else 52f, ink, align = Paint.Align.CENTER)

        val views = textPaint(if (place == 0) 36f else 31f, ink, CardFonts.condensed).apply {
            textAlign = Paint.Align.CENTER

            val width = measureText(labels.number(post.views))

            if (width > STEP_WIDTH - 14f)
                textSize *= (STEP_WIDTH - 14f) / width
        }
    }

    private val steps = channel.topPosts.take(PLACES).mapIndexed(::Step)
    private val impact = steps.first().slap.landsAt

    override val settledAt = impact + 1.9f
    override val hapticBeats = steps.map { HapticBeat(it.slap.landsAt, if (it.place == 0) 1f else 0.6f, isBurst = it.place == 0) }
    override val images = steps.mapNotNull { it.tile.image }

    private val title = title(
        Strings.title_channel_top_lead(),
        Strings.title_channel_top_main(),
        LetterMotions.blastedAt(impact)
    )

    private val forwarded = channel.mostForwarded
        ?.let { caption(Strings.card_channel_top_forwarded(it.forwards, labels.dayAndMonth(it.date)), impact + 0.6f) }

    override val description =
        "${Strings.title_channel_top_lead()} ${Strings.title_channel_top_main()}: " +
                steps.joinToString { labels.number(it.post.views) }

    override fun draw(canvas: Canvas, frame: CardFrame) {
        val time = frame.time
        val seconds = time - impact

        val shake =
            if (seconds > 0f)
                exp(-seconds * 7) * sin(seconds * 50) * 7f
            else
                0f

        canvas.save()
        canvas.translate(0f, shake)
        steps.asReversed().forEach { drawStep(canvas, it, time, frame.tilt) }
        canvas.restore()

        pen.shockwave(canvas, 180f, 214f, 220f, Span(impact, 0.65f).at(time), palette.accent)
        title.draw(canvas, time)
        forwarded?.draw(canvas, time, SIDE, 562f)
    }

    private fun drawStep(canvas: Canvas, step: Step, time: Float, tilt: Float) {
        val growth = springAt(time - step.startsAt, 6f, 9f).coerceAtMost(1.03f)

        if (growth <= 0f)
            return

        val top = FLOOR - HEIGHTS[step.place] * growth

        canvas.save()
        canvas.clipRect(0f, 0f, STAGE_WIDTH, FLOOR)
        pen.box(canvas, step.left, top, STEP_WIDTH, FLOOR - top + 20f, 10f, step.background)
        canvas.restore()

        if (step.slap.isVisible(time))
            step.tile.draw(
                canvas,
                pen,
                step.center,
                top - TILE_LIFT,
                (step.place - 1) * 3f + tilt * 2f,
                step.slap.scaleAt(time),
                step.slap.liftAt(time)
            )

        val counted = Easing.outCubic(Span(step.startsAt + 0.3f, 0.9f).at(time))

        if (counted <= 0f)
            return

        step.views.color = withAlpha(step.ink, counted * 3)
        canvas.drawText(labels.number((step.post.views * counted).roundToInt()), step.center, top + 44f, step.views)
        step.number.draw(canvas, step.center, FLOOR - 12f, 0.3f * counted)
    }

    override fun onTap(x: Float, y: Float, time: Float): Boolean {
        val open = environment.openMessage
            ?: return false

        val step = steps.firstOrNull { step ->
            time > step.slap.landsAt
                    && x in step.left..step.left + STEP_WIDTH
                    && y in FLOOR - HEIGHTS[step.place] - TILE_LIFT - TILE_HEIGHT / 2..FLOOR
        } ?: return false

        open(MessageRef(channel.channelId, step.post.id, step.post.views), key)

        return true
    }
}