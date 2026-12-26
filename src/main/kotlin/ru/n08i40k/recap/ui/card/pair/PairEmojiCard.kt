package ru.n08i40k.recap.ui.card.pair

import android.graphics.Canvas
import android.graphics.Paint
import kotlin.math.roundToInt
import ru.n08i40k.recap.core.report.PairReport
import ru.n08i40k.recap.core.report.RecapReport
import ru.n08i40k.recap.core.report.TermStats
import ru.n08i40k.recap.i18n.Strings
import ru.n08i40k.recap.ui.card.CardEnvironment
import ru.n08i40k.recap.ui.card.CardFrame
import ru.n08i40k.recap.ui.card.Easing
import ru.n08i40k.recap.ui.card.EmojiImage
import ru.n08i40k.recap.ui.card.EmojiPill
import ru.n08i40k.recap.ui.card.HapticBeat
import ru.n08i40k.recap.ui.card.Label
import ru.n08i40k.recap.ui.card.LetterMotions
import ru.n08i40k.recap.ui.card.Span
import ru.n08i40k.recap.ui.card.drawBurst
import ru.n08i40k.recap.ui.card.iconOf
import ru.n08i40k.recap.ui.card.lerp
import ru.n08i40k.recap.ui.card.noise
import ru.n08i40k.recap.ui.card.placed
import ru.n08i40k.recap.ui.card.springAt

internal class PairEmojiCard private constructor(
    environment: CardEnvironment,
    pair: PairReport,
    mine: List<TermStats>,
    theirs: List<TermStats>
) : PairCard(environment, pair) {
    companion object {
        private const val MIN_COUNT = 20
        private const val MAX_OTHERS = 3

        private const val MAIN_SIZE = 72f
        private const val PLATE_WIDTH = STAGE_WIDTH - SIDE * 2
        private const val PLATE_HEIGHT = 88f
        private const val PILL_HEIGHT = 50f
        private const val PILL_GAP = 9f

        fun create(environment: CardEnvironment, pair: PairReport): PairEmojiCard? {
            val mine = termsOf(pair.mine)
            val theirs = termsOf(pair.theirs)
            val total = (mine + theirs).sumOf { it.count }

            return if (mine.isNotEmpty() && theirs.isNotEmpty() && total >= MIN_COUNT)
                PairEmojiCard(environment, pair, mine, theirs)
            else
                null
        }

        private fun termsOf(report: RecapReport): List<TermStats> =
            (report.expression.emojis + report.expression.myReactions)
                .groupBy { it.term }
                .map { (term, stats) -> TermStats(term, stats.sumOf { it.count }, stats.maxOf { it.days }) }
                .sortedByDescending { it.count }
    }

    private inner class Side(terms: List<TermStats>, val isMine: Boolean, val top: Float, val startsAt: Float) {
        val hitAt = startsAt + 0.9f
        val centerY = top + 98f
        val color = if (isMine) colors.mine else colors.theirs
        val avatarX = if (isMine) STAGE_WIDTH - 44f else 44f
        val avatar = Avatar(isMine, 19f)

        val name = Label(
            if (isMine) Strings.pair_you() else peerName,
            22f,
            palette.text,
            align = if (isMine) Paint.Align.RIGHT else Paint.Align.LEFT,
            maxWidth = 220f
        )

        val main = EmojiImage(environment, iconOf(terms.first().term), MAIN_SIZE, colors.ink)
        val spark = EmojiImage(environment, iconOf(terms.first().term), 24f, palette.text)
        val count = terms.first().count
        val countPaint = fittedPaint(labels.number(count), 68f, 150f, colors.ink, Paint.Align.CENTER)

        val pills = terms.drop(1).take(MAX_OTHERS).let { others ->
            val width = (PLATE_WIDTH - PILL_GAP * (MAX_OTHERS - 1)) / MAX_OTHERS

            others.mapIndexed { index, term ->
                val number = labels.number(term.count)

                EmojiPill(
                    EmojiImage(environment, iconOf(term.term), 28f, palette.surfaceText),
                    number,
                    fittedPaint(number, 23f, width - 58f, palette.surfaceText),
                    SIDE + width / 2 + index * (width + PILL_GAP),
                    top + 178f,
                    width,
                    PILL_HEIGHT,
                    palette.surfaceHighlight
                )
            }
        }

        val images = listOf(avatar.image, main, spark) + pills.map { it.image }
    }

    override val key = "emojis"
    override val palette = environment.palette.plain()

    private val sides = listOf(
        Side(theirs, isMine = false, top = 96f, startsAt = 0.2f),
        Side(mine, isMine = true, top = 334f, startsAt = 2.2f)
    )

    override val images = sides.flatMap { it.images }
    override val settledAt = 5.6f
    override val hapticBeats = sides.flatMap { side ->
        listOf(HapticBeat(side.hitAt, 1f, isBurst = true)) +
                side.pills.indices.map { HapticBeat(side.hitAt + 0.8f + it * 0.2f, 0.4f) }
    }

    private val title =
        title(Strings.title_pair_emojis_lead(), Strings.title_pair_emojis_main(), LetterMotions.hopping)

    private val note = caption(
        Strings.card_pair_emojis_total(labels.number((mine + theirs).sumOf { it.count })),
        4.6f,
        17f
    )

    override val description =
        "${Strings.title_pair_emojis_lead()} ${Strings.title_pair_emojis_main()}"

    override fun draw(canvas: Canvas, frame: CardFrame) {
        val time = frame.time

        sides.forEach { drawSide(canvas, it, time) }
        title.draw(canvas, time)
        note.draw(canvas, time, SIDE, 606f)
    }

    private fun drawSide(canvas: Canvas, side: Side, time: Float) {
        val seconds = time - side.hitAt
        val entrance = Span(side.startsAt, 0.3f).at(time)

        if (entrance <= 0f)
            return

        side.avatar.draw(canvas, side.avatarX, side.top + 24f, alpha = entrance)
        side.name.draw(
            canvas,
            if (side.isMine) side.avatarX - 32f else side.avatarX + 32f,
            side.top + 32f,
            entrance
        )

        drawBurst(
            canvas,
            side.spark,
            seconds,
            180f,
            side.centerY,
            24,
            190f,
            1f,
            seed = if (side.isMine) 0 else 60
        )
        pen.shockwave(canvas, 180f, side.centerY, 190f, seconds / 0.65f, side.color)

        if (seconds > 0f)
            drawPlate(canvas, side, seconds)
        else
            drawFlight(canvas, side, time)

        side.pills.forEachIndexed { index, pill ->
            pill.draw(canvas, pen, index, seconds - 0.8f - index * 0.2f, time)
        }
    }

    private fun drawPlate(canvas: Canvas, side: Side, seconds: Float) {
        val width = PLATE_WIDTH * Easing.outCubic((seconds / 0.45f).coerceAtMost(1f))

        pen.box(
            canvas,
            180f - width / 2,
            side.centerY - PLATE_HEIGHT / 2,
            width,
            PLATE_HEIGHT,
            PLATE_HEIGHT / 2,
            side.color
        )
        side.main.draw(canvas, 98f, side.centerY, lerp(1.35f, 1f, springAt(seconds, 6f, 13f)), -5f)

        val counted = Easing.outCubic(((seconds - 0.1f) / 1f).coerceIn(0f, 1f))
        val scale = springAt(seconds - 0.1f, 8f, 14f)

        if (scale <= 0f)
            return

        canvas.placed(226f, side.centerY, scaleX = scale) {
            canvas.drawText(
                labels.number((side.count * counted).roundToInt()),
                0f,
                side.countPaint.textSize * 0.36f,
                side.countPaint
            )
        }
    }

    private fun drawFlight(canvas: Canvas, side: Side, time: Float) {
        val flight = Easing.inOut(Span(side.startsAt + 0.5f, 0.4f).at(time))
        val scale = springAt(time - side.startsAt - 0.3f, 9f, 15f) * lerp(0.5f, 0.8f, flight)

        side.main.draw(
            canvas,
            lerp(side.avatarX, 180f, flight),
            lerp(side.top + 24f, side.centerY, flight),
            scale + noise(time * 60f) * 0.03f * flight
        )
    }
}
