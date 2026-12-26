package ru.n08i40k.recap.ui.card.channel

import android.graphics.Canvas
import android.graphics.Paint
import ru.n08i40k.recap.core.channel.ChannelAudience
import ru.n08i40k.recap.i18n.Strings
import ru.n08i40k.recap.ui.card.CardEnvironment
import ru.n08i40k.recap.ui.card.CardFonts
import ru.n08i40k.recap.ui.card.CardFrame
import ru.n08i40k.recap.ui.card.Easing
import ru.n08i40k.recap.ui.card.HapticBeat
import ru.n08i40k.recap.ui.card.Label
import ru.n08i40k.recap.ui.card.LetterMotions
import ru.n08i40k.recap.ui.card.PeerImage
import ru.n08i40k.recap.ui.card.Span
import ru.n08i40k.recap.ui.card.WHITE
import ru.n08i40k.recap.ui.card.lerp
import ru.n08i40k.recap.ui.card.placed
import ru.n08i40k.recap.ui.card.textPaint
import kotlin.math.atan2
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin

internal class ChannelSubscribersCard private constructor(
    environment: CardEnvironment,
    content: ChannelContent,
    private val audience: ChannelAudience
) : ChannelCard(environment, content) {
    companion object {
        private const val SPEED = 46f
        private const val MIN_GAP = 33f
        private const val MAX_GAP = 260f
        private const val STAIR_STEP = 16f
        private const val HEAD_RADIUS = 17f
        private const val COUNT_AT = 0.4f
        private const val COUNT_SECONDS = 3.4f

        fun create(environment: CardEnvironment, content: ChannelContent): ChannelSubscribersCard? =
            content.report.audience
                ?.takeIf { it.growth.size >= 2 }
                ?.let { ChannelSubscribersCard(environment, content, it) }
    }

    private class Escalator(
        val fromX: Float,
        val fromY: Float,
        toX: Float,
        toY: Float,
        val direction: Int,
        val gap: Float,
        val color: Int,
        val seed: Int,
    ) {
        val angle = atan2(toY - fromY, toX - fromX)
        val length = hypot(toX - fromX, toY - fromY)
    }

    override val key = "channel_subscribers"
    override val palette = environment.palette.plain()
    override val settledAt = COUNT_AT + COUNT_SECONDS + 1.6f
    override val hapticBeats =
        List(10) { HapticBeat(COUNT_AT + it * COUNT_SECONDS / 10, 0.15f) } + HapticBeat(COUNT_AT + COUNT_SECONDS, 0.7f)

    private val joined = audience.joined.sumOf { it.count }
    private val left = audience.left.sumOf { it.count }

    // толпа на лентах относится так же, как пришедшие к ушедшим
    private fun gapOf(count: Int): Float =
        (MIN_GAP * maxOf(joined, left) / count.coerceAtLeast(1)).coerceAtMost(MAX_GAP)

    private val up = Escalator(-30f, 322f, 390f, 172f, 1, gapOf(joined), palette.outBubble, seed = 0)
    private val down = Escalator(-30f, 494f, 390f, 344f, -1, gapOf(left), palette.surfaceHighlight, seed = 40)

    private val faces = content.subscriberIds.map { PeerImage(environment, it, HEAD_RADIUS * 2) }
    private val clothes = List(6) { environment.palette.companion(it * 60.0) }

    override val images = faces

    private val title = title(
        Strings.title_channel_subscribers_lead(),
        Strings.title_channel_subscribers_main(),
        LetterMotions.risen
    )

    private val countPaint = textPaint(72f, palette.accent, CardFonts.condensed)
    private val dates = statsDates()

    private val upLabel = Label(Strings.card_channel_subscribers_joined(), 28f, palette.text, align = Paint.Align.RIGHT)
    private val downLabel = Label(Strings.card_channel_subscribers_left(), 28f, palette.text, align = Paint.Align.RIGHT)

    private val joinedStat = stat(joined, Strings.card_channel_subscribers_joined(), COUNT_AT + COUNT_SECONDS) {
        "+${labels.number(it)}"
    }

    private val leftStat = stat(
        left,
        Strings.card_channel_subscribers_left(),
        COUNT_AT + COUNT_SECONDS + 0.2f,
        align = Paint.Align.RIGHT
    ) { "−${labels.number(it)}" }

    private val bestDay = audience.joined
        .maxByOrNull { it.count }
        ?.takeIf { it.count > 0 }
        ?.let {
            caption(Strings.card_channel_subscribers_best(it.count, labels.dayAndMonth(it.day)), COUNT_AT + COUNT_SECONDS + 0.6f)
        }

    private val first = audience.growth.first().count
    private val last = audience.growth.last().count

    override val description =
        "${Strings.title_channel_subscribers_lead()} ${Strings.title_channel_subscribers_main()}: ${labels.number(last)}"

    override fun draw(canvas: Canvas, frame: CardFrame) {
        val time = frame.time

        drawEscalator(canvas, up, time)
        drawEscalator(canvas, down, time)

        val counted = Easing.outCubic(Span(COUNT_AT, COUNT_SECONDS).at(time))
        canvas.drawText(
            labels.number(lerp(first.toFloat(), last.toFloat(), counted).roundToInt()),
            SIDE,
            154f,
            countPaint
        )

        upLabel.draw(canvas, STAGE_WIDTH - SIDE, 312f, Span(0.6f, 0.3f).at(time))
        downLabel.draw(canvas, STAGE_WIDTH - SIDE, 484f, Span(0.8f, 0.3f).at(time))

        title.draw(canvas, time)
        joinedStat.draw(canvas, time, SIDE, 556f)
        leftStat.draw(canvas, time, STAGE_WIDTH - SIDE, 556f)
        bestDay?.draw(canvas, time, SIDE, 612f)
        dates?.draw(canvas, SIDE, 635f, Span(0.5f, 0.4f).at(time))
    }

    private fun drawEscalator(canvas: Canvas, escalator: Escalator, time: Float) {
        val travelled = escalator.direction * time * SPEED

        var stair = Math.floorMod(travelled.toInt(), STAIR_STEP.toInt()).toFloat()

        while (stair < escalator.length) {
            pen.box(
                canvas,
                escalator.fromX + cos(escalator.angle) * stair - 10f,
                escalator.fromY + sin(escalator.angle) * stair,
                20f,
                14f,
                0f,
                palette.surface
            )
            stair += STAIR_STEP
        }

        canvas.placed(escalator.fromX, escalator.fromY, Math.toDegrees(escalator.angle.toDouble()).toFloat()) {
            pen.box(canvas, -20f, 12f, escalator.length + 40f, 30f, 10f, escalator.color)
            pen.box(canvas, -14f, 17f, escalator.length + 28f, 3f, 1.5f, WHITE, 0.25f)
        }

        val places = ceil(escalator.length / escalator.gap).toInt() + 1
        val loop = places * escalator.gap

        for (place in 0 until places) {
            val raw = place * escalator.gap + travelled
            val laps = floor(raw / loop).toInt()
            val distance = raw - laps * loop

            if (distance > escalator.length + 40f)
                continue

            // на каждом круге на то же место встаёт другой человек
            drawPerson(
                canvas,
                escalator.fromX + cos(escalator.angle) * distance,
                escalator.fromY + sin(escalator.angle) * distance,
                Math.floorMod(place - laps * places + escalator.seed, 1000)
            )
        }
    }

    private fun drawPerson(canvas: Canvas, x: Float, y: Float, id: Int) {
        val color = clothes[(id * 5 + 1) % clothes.size]

        pen.box(canvas, x - 14f, y - 26f, 28f, 28f, 10f, color)
        pen.circle(canvas, x, y - 38f, HEAD_RADIUS + 1.6f, palette.gradient.first())

        if (faces.isEmpty())
            pen.circle(canvas, x, y - 38f, HEAD_RADIUS - 1f, color)
        else
            faces[(id * 7 + id / 6) % faces.size].draw(canvas, x, y - 38f)
    }
}