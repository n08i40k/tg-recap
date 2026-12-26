package ru.n08i40k.recap.ui.card

import android.graphics.Canvas
import ru.n08i40k.recap.core.report.DayCount
import ru.n08i40k.recap.core.report.RecapPeriod
import ru.n08i40k.recap.i18n.Strings
import java.time.LocalDate
import kotlin.math.floor
import kotlin.math.roundToInt

internal class DaysCard private constructor(environment: CardEnvironment) : RecapCard(environment) {
    companion object {
        private const val MIN_DAYS = 20

        private const val GRID_TOP = 114f
        private const val MONTH_WIDTH = 110.5f
        private const val MONTH_HEIGHT = 104f
        private const val CELL = 13f
        private const val CELL_GAP = 2f

        private const val RUN_START = 0.4f
        private const val RUN_SECONDS = 3.4f
        private const val RUN_END = RUN_START + RUN_SECONDS

        private val LEVEL_ALPHAS = listOf(0.18f, 0.36f, 0.55f, 0.76f, 1f)

        fun create(environment: CardEnvironment): DaysCard? {
            val report = environment.report
            val isYear = report.period == RecapPeriod.ofYear(report.period.start.year)

            return if (isYear && report.rhythm.sentByDay.size >= MIN_DAYS)
                DaysCard(environment)
            else
                null
        }
    }

    private class Cell(
        val month: Int,
        val column: Int,
        val row: Int,
        val level: Int?,
        val isPast: Boolean,
    )

    override val key = "days"
    override val palette = environment.palette.plain()
    override val settledAt = RUN_END + 2f
    override val hapticBeats =
        (0 until 12).map { HapticBeat(RUN_START + RUN_SECONDS * (it + 0.5f) / 12, 0.12f) } +
                HapticBeat(RUN_END, 0.9f)

    private val labels = environment.labels
    private val rhythm = environment.report.rhythm
    private val counts = rhythm.sentByDay
    private val start = environment.report.period.start
    private val elapsed = environment.report.completeness.elapsedDays

    private val loudest = counts.maxBy { it.value }.let { DayCount(it.key, it.value) }

    private val unfinishedDay = start.plusDays(elapsed - 1L)
        .takeIf { it == LocalDate.now() }

    private val quietest = counts
        .filterKeys { it != unfinishedDay }
        .minBy { it.value }
        .let { DayCount(it.key, it.value) }

    private val cells = buildCells()
    private val expectedDays =
        if (unfinishedDay != null && unfinishedDay !in counts)
            elapsed - 1
        else
            elapsed

    private val hasNoGaps = rhythm.longestStreakDays >= expectedDays
    private val total = if (hasNoGaps) expectedDays else rhythm.activeDays

    private val title =
        title(Strings.title_days_lead(), Strings.title_days_main(), LetterMotions.litUp)

    private val monthLabels = List(12) { Label(labels.brieflyMonth(it), 16f, palette.text) }

    private val totalPaint = textPaint(70f, palette.accent, CardFonts.condensed)
    private val totalWidth = totalPaint.measureText(total.toString())

    private val totalLabel = Label(
        if (hasNoGaps)
            Strings.card_days_in_row(total)
        else
            Strings.card_days_active(total),
        27f,
        palette.text,
        maxWidth = STAGE_WIDTH - SIDE * 2 - totalWidth - 12f
    )

    private val streakLabel = Label(
        if (hasNoGaps)
            environment.phrasing.pick("days.no_gaps", Strings.card_days_no_gaps())
        else
            Strings.card_days_streak(rhythm.longestStreakDays),
        16f,
        palette.text,
        CardFonts.regular,
        maxWidth = STAGE_WIDTH - SIDE * 2 - totalWidth - 12f
    )

    private val notes = listOf(
        Strings.card_days_most(labels.number(loudest.count), labels.dayAndMonth(loudest.day)),
        Strings.card_days_least(labels.number(quietest.count), labels.dayAndMonth(quietest.day))
    )
        .map { environment.phrasing.pick("days.extremes", it) }
        .mapIndexed { index, text -> caption(text, RUN_END + 0.4f + index * 0.35f, 15f, width = 330f) }

    override val description =
        "$total ${if (hasNoGaps) Strings.card_days_in_row(total) else Strings.card_days_active(total)}"

    private fun buildCells(): List<Cell> {
        val sorted = counts.values.sorted()

        fun levelOf(day: LocalDate): Int? {
            val count = counts[day]
                ?: return null

            val rank = sorted.binarySearch(count).coerceAtLeast(0)

            return rank * LEVEL_ALPHAS.size / sorted.size
        }

        return (0 until start.lengthOfYear()).map { index ->
            val day = start.plusDays(index.toLong())
            val firstColumn = day.withDayOfMonth(1).dayOfWeek.value - 1
            val position = firstColumn + day.dayOfMonth - 1

            Cell(day.monthValue - 1, position % 7, position / 7, levelOf(day), index < elapsed)
        }
    }

    override fun draw(canvas: Canvas, frame: CardFrame) {
        val time = frame.time
        val run = Easing.inOut(Span(RUN_START, RUN_SECONDS).at(time)) * elapsed

        // дробные границы клеток на экранах с низкой плотностью расплываются
        fun snap(value: Float): Float =
            (value * frame.pixelScale).roundToInt() / frame.pixelScale

        val size = snap(CELL - CELL_GAP)

        title.draw(canvas, time)

        cells.forEachIndexed { index, cell ->
            val monthLeft = SIDE + cell.month % 3 * MONTH_WIDTH
            val monthTop = GRID_TOP + cell.month / 3 * MONTH_HEIGHT

            drawCell(
                canvas,
                cell,
                snap(monthLeft + cell.column * CELL),
                snap(monthTop + cell.row * CELL),
                size,
                run - index
            )
        }

        monthLabels.forEachIndexed { month, label ->
            val firstDay = start.withMonth(month + 1).dayOfYear - 1

            label.draw(
                canvas,
                SIDE + month % 3 * MONTH_WIDTH,
                GRID_TOP + month / 3 * MONTH_HEIGHT - 6f,
                if (run >= firstDay) 1f else 0.4f
            )
        }

        drawMark(canvas, quietest.day, palette.text, time - RUN_END - 0.1f)
        drawMark(canvas, loudest.day, palette.outBubble, time - RUN_END - 0.5f)
        drawTotal(canvas, time, run)
        notes.forEachIndexed { index, note -> note.draw(canvas, time, SIDE, 611f + index * 24f) }
    }

    private fun drawCell(canvas: Canvas, cell: Cell, left: Float, top: Float, size: Float, age: Float) {
        if (!cell.isPast) {
            pen.box(canvas, left, top, size, size, 2f, palette.text, 0.07f)
            return
        }

        pen.box(canvas, left, top, size, size, 2f, palette.text, 0.1f)

        if (age <= 0f || cell.level == null)
            return

        pen.box(canvas, left, top, size, size, 2f, palette.accent, LEVEL_ALPHAS[cell.level])
        pen.box(canvas, left, top, size, size, 2f, palette.text, 1 - age / 7f)
    }

    private fun drawMark(canvas: Canvas, day: LocalDate, color: Int, seconds: Float) {
        if (seconds <= 0f)
            return

        val cell = cells[day.dayOfYear - 1]
        val centerX = SIDE + cell.month % 3 * MONTH_WIDTH + cell.column * CELL + (CELL - CELL_GAP) / 2
        val centerY = GRID_TOP + cell.month / 3 * MONTH_HEIGHT + cell.row * CELL + (CELL - CELL_GAP) / 2
        val half = lerp(20f, 8f, springAt(seconds, 8f, 14f))

        pen.stroke.color = color
        pen.stroke.strokeWidth = 3f
        canvas.drawRoundRect(
            centerX - half,
            centerY - half,
            centerX + half,
            centerY + half,
            4f,
            4f,
            pen.stroke
        )
        pen.shockwave(canvas, centerX, centerY, 46f, seconds / 0.6f, color)
    }

    private fun drawTotal(canvas: Canvas, time: Float, run: Float) {
        val value =
            if (hasNoGaps)
                floor(run).toInt()
            else
                (total * run / elapsed).toInt()

        val scale = if (time > RUN_END) lerp(1.18f, 1f, springAt(time - RUN_END, 8f, 17f)) else 1f

        canvas.placed(SIDE, 572f, scaleX = scale) {
            canvas.drawText(value.toString(), 0f, 0f, totalPaint)
        }

        totalLabel.draw(canvas, SIDE + totalWidth + 12f, 548f, Span(0.6f, 0.3f).at(time))
        streakLabel.draw(canvas, SIDE + totalWidth + 12f, 571f, Span(RUN_END + 0.1f, 0.3f).at(time))
    }
}