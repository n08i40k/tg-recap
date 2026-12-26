package ru.n08i40k.recap.ui.card.pair

import android.graphics.Canvas
import android.graphics.Path
import ru.n08i40k.recap.core.report.PairReport
import ru.n08i40k.recap.core.report.RecapPeriod
import ru.n08i40k.recap.i18n.Strings
import ru.n08i40k.recap.ui.card.CardEnvironment
import ru.n08i40k.recap.ui.card.CardFonts
import ru.n08i40k.recap.ui.card.CardFrame
import ru.n08i40k.recap.ui.card.Easing
import ru.n08i40k.recap.ui.card.HapticBeat
import ru.n08i40k.recap.ui.card.Label
import ru.n08i40k.recap.ui.card.LetterMotions
import ru.n08i40k.recap.ui.card.Span
import ru.n08i40k.recap.ui.card.WHITE
import ru.n08i40k.recap.ui.card.YearGrid
import ru.n08i40k.recap.ui.card.lerp
import ru.n08i40k.recap.ui.card.placed
import ru.n08i40k.recap.ui.card.springAt
import ru.n08i40k.recap.ui.card.textPaint

internal class PairDaysCard private constructor(
    environment: CardEnvironment,
    pair: PairReport
) : PairCard(environment, pair) {
    companion object {
        private const val MIN_DAYS = 20
        private const val MIN_STREAK = 2
        private const val MIN_PAUSE = 2

        private const val RUN_START = 0.4f
        private const val RUN_SECONDS = 3.4f
        private const val FINALE = 3.9f
        private const val STREAK_SECONDS = 0.5f

        fun create(environment: CardEnvironment, pair: PairReport): PairDaysCard? {
            val isYear = pair.period == RecapPeriod.ofYear(pair.period.start.year)
            val days = pair.mine.rhythm.sentByDay.keys + pair.theirs.rhythm.sentByDay.keys

            return if (isYear && days.size >= MIN_DAYS)
                PairDaysCard(environment, pair)
            else
                null
        }
    }

    override val key = "days"
    override val palette = environment.palette.plain()

    private val start = pair.period.start
    private val elapsed = pair.mine.completeness.elapsedDays
    private val grid = YearGrid(start, labels, palette.text)

    private val wrote = grid.days.map { index ->
        val day = start.plusDays(index.toLong())

        (day in pair.mine.rhythm.sentByDay) to (day in pair.theirs.rhythm.sentByDay)
    }

    private val streak = pair.streak?.takeIf { it.days >= MIN_STREAK }
    private val streakCells = streak
        ?.let { it.first.dayOfYear - 1..it.last.dayOfYear - 1 }
        ?: IntRange.EMPTY

    override val settledAt = FINALE + 2f
    override val hapticBeats =
        (0 until 12).map { HapticBeat(RUN_START + RUN_SECONDS * (it + 0.5f) / 12, 0.12f) } +
                HapticBeat(FINALE + STREAK_SECONDS, 0.9f)

    private val title =
        title(Strings.title_pair_days_lead(), Strings.title_pair_together(), LetterMotions.litUp)

    private val total = streak?.days ?: wrote.count { it.first && it.second }

    private val totalPaint = textPaint(70f, palette.accent, CardFonts.condensed)
    private val textLeft = SIDE + totalPaint.measureText(total.toString()) + 12f

    private val totalLabel = Label(
        if (streak != null) Strings.card_days_in_row(total) else Strings.card_pair_days_both(total),
        27f,
        palette.text,
        maxWidth = STAGE_WIDTH - SIDE - textLeft
    )

    private val rangeLabel = streak?.let {
        Label(
            Strings.card_pair_days_range(labels.dayAndMonth(it.first), labels.dayAndMonth(it.last)),
            15.5f,
            palette.text,
            CardFonts.regular,
            maxWidth = STAGE_WIDTH - SIDE - textLeft
        )
    }

    private val pause = pair.pause
        ?.takeIf { it.days >= MIN_PAUSE }
        ?.let { caption(Strings.card_pair_days_pause(it.days), FINALE + 1f, 15.5f, width = 330f) }

    override val description =
        "$total ${if (streak != null) Strings.card_days_in_row(total) else Strings.card_pair_days_both(total)}"

    private val triangle = Path()

    override fun draw(canvas: Canvas, frame: CardFrame) {
        val time = frame.time
        val run = Easing.inOut(Span(RUN_START, RUN_SECONDS).at(time)) * elapsed
        val size = grid.cellSize(frame.pixelScale)

        for (day in grid.days)
            drawDay(
                canvas,
                day,
                grid.leftOf(day, frame.pixelScale),
                grid.topOf(day, frame.pixelScale),
                size,
                run - day,
                time
            )

        grid.drawMonths(canvas, run)
        title.draw(canvas, time)
        drawLegend(canvas, 534f, Span(0.3f, 0.3f).at(time))
        drawTotal(canvas, time)
        pause?.draw(canvas, time, SIDE, 627f)
    }

    private fun drawDay(
        canvas: Canvas,
        day: Int,
        left: Float,
        top: Float,
        size: Float,
        age: Float,
        time: Float
    ) {
        val isPast = day < elapsed

        pen.box(canvas, left, top, size, size, 0f, palette.text, if (isPast) 0.1f else 0.06f)

        if (!isPast || age <= 0f)
            return

        if (day in streakCells && time > FINALE + (day - streakCells.first) * STREAK_SECONDS / streakCells.count()) {
            pen.box(canvas, left - 1f, top - 1f, size + 2f, size + 2f, 0f, palette.outBubble)
            return
        }

        val (isMine, isTheirs) = wrote[day]

        if (isMine)
            drawCorner(canvas, left, top, size - 1f, 1f, colors.mine)

        if (isTheirs)
            drawCorner(canvas, left + size, top + size, size - 1f, -1f, colors.theirs)

        if (isMine || isTheirs)
            pen.box(canvas, left, top, size, size, 0f, WHITE, 1 - age / 7f)
    }

    private fun drawCorner(canvas: Canvas, x: Float, y: Float, size: Float, direction: Float, color: Int) {
        triangle.rewind()
        triangle.moveTo(x, y)
        triangle.lineTo(x + size * direction, y)
        triangle.lineTo(x, y + size * direction)
        triangle.close()
        pen.shape(canvas, triangle, color)
    }

    private fun drawTotal(canvas: Canvas, time: Float) {
        if (time < FINALE)
            return

        val landedAt = FINALE + STREAK_SECONDS
        val value = (total * Span(FINALE, STREAK_SECONDS).at(time)).toInt()
        val scale = if (time > landedAt) lerp(1.2f, 1f, springAt(time - landedAt, 8f, 17f)) else 1f

        canvas.placed(SIDE, 596f, scaleX = scale) {
            canvas.drawText(value.toString(), 0f, 0f, totalPaint)
        }

        totalLabel.draw(canvas, textLeft, if (rangeLabel == null) 584f else 571f)
        rangeLabel?.draw(canvas, textLeft, 594f)
    }
}
