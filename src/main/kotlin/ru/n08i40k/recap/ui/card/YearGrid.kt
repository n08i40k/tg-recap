package ru.n08i40k.recap.ui.card

import android.graphics.Canvas
import java.time.LocalDate
import kotlin.math.roundToInt

internal class YearGrid(private val start: LocalDate, labels: CardLabels, color: Int) {
    private companion object {
        const val TOP = 114f
        const val MONTH_WIDTH = 110.5f
        const val MONTH_HEIGHT = 104f
        const val CELL = 13f
        const val CELL_GAP = 2f
        const val LABEL_GAP = 6f
    }

    private class Place(val left: Float, val top: Float)

    private val places = List(start.lengthOfYear()) { index ->
        val day = start.plusDays(index.toLong())
        val month = day.monthValue - 1
        val firstColumn = day.withDayOfMonth(1).dayOfWeek.value - 1
        val position = firstColumn + day.dayOfMonth - 1

        Place(
            monthLeft(month) + position % 7 * CELL,
            monthTop(month) + position / 7 * CELL
        )
    }

    private val monthLabels = List(12) { Label(labels.brieflyMonth(it), 16f, color) }

    val days: IntRange
        get() = places.indices

    private fun monthLeft(month: Int): Float =
        RecapCard.SIDE + month % 3 * MONTH_WIDTH

    private fun monthTop(month: Int): Float =
        TOP + month / 3 * MONTH_HEIGHT

    // дробные границы клеток на экранах с низкой плотностью расплываются
    private fun snap(value: Float, pixelScale: Float): Float =
        (value * pixelScale).roundToInt() / pixelScale

    fun leftOf(day: Int, pixelScale: Float): Float =
        snap(places[day].left, pixelScale)

    fun topOf(day: Int, pixelScale: Float): Float =
        snap(places[day].top, pixelScale)

    fun cellSize(pixelScale: Float): Float =
        snap(CELL - CELL_GAP, pixelScale)

    fun centerXOf(day: Int): Float =
        places[day].left + (CELL - CELL_GAP) / 2

    fun centerYOf(day: Int): Float =
        places[day].top + (CELL - CELL_GAP) / 2

    fun drawMonths(canvas: Canvas, run: Float) =
        monthLabels.forEachIndexed { month, label ->
            val firstDay = start.withMonth(month + 1).dayOfYear - 1

            label.draw(
                canvas,
                monthLeft(month),
                monthTop(month) - LABEL_GAP,
                if (run >= firstDay) 1f else 0.4f
            )
        }
}
