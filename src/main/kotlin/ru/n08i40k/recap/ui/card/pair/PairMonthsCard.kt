package ru.n08i40k.recap.ui.card.pair

import android.graphics.Canvas
import android.graphics.Paint
import kotlin.math.sin
import ru.n08i40k.recap.core.report.PairReport
import ru.n08i40k.recap.core.report.RecapPeriod
import ru.n08i40k.recap.i18n.Strings
import ru.n08i40k.recap.ui.card.CardEnvironment
import ru.n08i40k.recap.ui.card.CardFrame
import ru.n08i40k.recap.ui.card.Charge
import ru.n08i40k.recap.ui.card.HapticBeat
import ru.n08i40k.recap.ui.card.Label
import ru.n08i40k.recap.ui.card.LetterMotions
import ru.n08i40k.recap.ui.card.Slap
import ru.n08i40k.recap.ui.card.Span
import ru.n08i40k.recap.ui.card.WHITE
import ru.n08i40k.recap.ui.card.WordPlace
import ru.n08i40k.recap.ui.card.WordSticker
import ru.n08i40k.recap.ui.card.scatter
import ru.n08i40k.recap.ui.card.springAt

internal class PairMonthsCard private constructor(
    environment: CardEnvironment,
    pair: PairReport,
    private val months: List<Month>
) : PairCard(environment, pair) {
    private class Month(val index: Int, val mine: Int, val theirs: Int) {
        val total = mine + theirs
    }

    companion object {
        private const val MAX_MONTHS = 12
        private const val MIN_MONTHS = 4

        private const val WATER_Y = 330f
        private const val MAX_ABOVE = 206f
        private const val MAX_BELOW = 178f
        private const val SLICE = 3f

        private const val PEAK_AT = 2.6f

        fun create(environment: CardEnvironment, pair: PairReport): PairMonthsCard? {
            val mine = pair.mine.rhythm.sentByMonth
            val theirs = pair.theirs.rhythm.sentByMonth
            val known = (mine.keys + theirs.keys).sorted()

            if (known.size < MIN_MONTHS)
                return null

            val months = (known.first()..known.last())
                .toList()
                .takeLast(MAX_MONTHS)
                .map { Month(it, mine[it] ?: 0, theirs[it] ?: 0) }

            return PairMonthsCard(environment, pair, months)
        }
    }

    override val key = "months"
    override val palette = environment.palette.plain()

    private val step = (STAGE_WIDTH - SIDE * 2 + 4f) / months.size
    private val barWidth = step - 4f

    private val unit = minOf(
        MAX_ABOVE / months.maxOf { it.mine }.coerceAtLeast(1),
        MAX_BELOW / months.maxOf { it.theirs }.coerceAtLeast(1)
    )

    private val peak = months.maxBy { it.total }
    private val peakCharge = Charge(PEAK_AT + 0.45f, 1.3f)

    private val peakSticker = WordSticker(
        labels.monthName(peak.index).lowercase(),
        peak.total,
        WordPlace(centerX = 226f, centerY = 142f, maxSize = 46f, maxWidth = 180f, rotation = -4f, countSide = 1f),
        Slap(PEAK_AT),
        peakCharge,
        environment.palette.sticker.vivid,
        environment.palette.sticker.deep,
        environment.palette.sticker.die,
        isMain = false,
        formatCount = labels::number
    )

    override val settledAt = peakCharge.end + 1.4f
    override val hapticBeats =
        months.indices.map { HapticBeat(0.5f + it * 0.13f, 0.2f) } +
                HapticBeat(PEAK_AT + 0.24f, 0.5f) + peakCharge.beats

    private val isYear = pair.period == RecapPeriod.ofYear(pair.period.start.year)

    private val title = title(
        if (isYear) Strings.title_pair_months_year() else Strings.title_pair_months_lead(),
        Strings.title_pair_together(),
        LetterMotions.risen
    )

    private val monthLabels = months.map {
        Label(
            labels.shortMonth(it.index),
            15f,
            if (it == peak) palette.text else palette.secondaryText,
            align = Paint.Align.CENTER
        )
    }

    private val quietest = months.filter { it.index != months.last().index }.minBy { it.total }

    private val note = caption(
        Strings.card_pair_months_quietest(
            labels.number(quietest.total),
            labels.monthName(quietest.index).lowercase()
        ),
        peakCharge.end + 0.2f
    )

    override val description =
        "${labels.monthName(peak.index)}: ${Strings.pair_messages(peak.total, labels.number(peak.total))}"

    override fun draw(canvas: Canvas, frame: CardFrame) {
        val time = frame.time

        pen.box(
            canvas,
            -frame.sideBleed,
            WATER_Y,
            STAGE_WIDTH + frame.sideBleed * 2,
            STAGE_HEIGHT + frame.bottomBleed - WATER_Y,
            0f,
            colors.theirs,
            0.13f
        )

        months.forEachIndexed { index, month -> drawMonth(canvas, index, month, time) }
        drawGlints(canvas, time)

        drawLegend(canvas, 104f, Span(0.3f, 0.3f).at(time))
        peakSticker.draw(canvas, time, frame.tilt, Float.MAX_VALUE)
        title.draw(canvas, time)
        note.draw(canvas, time, SIDE, 612f)
    }

    private fun drawMonth(canvas: Canvas, index: Int, month: Month, time: Float) {
        val startsAt = 0.4f + index * 0.13f
        val growth = springAt(time - startsAt, 6f, 10f)
        val left = SIDE + index * step
        val above = month.mine * unit * growth
        val below = month.theirs * unit * growth

        pen.box(canvas, left, WATER_Y - above, barWidth, above + 1f, minOf(7f, above / 2), colors.mine)

        var depth = 0f

        while (depth < below) {
            val distance = depth / MAX_BELOW
            val sway = sin(time * 3f + depth * 0.11f + index * 0.5f) * (0.4f + distance * 2.2f)

            pen.box(
                canvas,
                left + sway,
                WATER_Y + 4f + depth,
                barWidth - distance * 3f,
                SLICE + 0.3f,
                0f,
                colors.theirs,
                1 - distance * 0.55f
            )
            depth += SLICE
        }

        monthLabels[index].draw(canvas, left + barWidth / 2, 540f, Span(startsAt, 0.3f).at(time))
    }

    private fun drawGlints(canvas: Canvas, time: Float) {
        for (index in 0 until 14)
            pen.box(
                canvas,
                (scatter(index) * 420f + time * 14f) % 420f - 30f,
                WATER_Y + 14f + scatter(index + 20) * 190f,
                18f + scatter(index + 5) * 34f,
                2f,
                1f,
                WHITE,
                0.18f
            )
    }
}
