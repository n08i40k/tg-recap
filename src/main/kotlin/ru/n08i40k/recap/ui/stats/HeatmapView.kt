package ru.n08i40k.recap.ui.stats

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import ru.n08i40k.recap.util.dp

@SuppressLint("ViewConstructor")
internal class HeatmapView(
    context: Context,
    private val chart: StatsItem.Heatmap
) : ChartView(context, HEIGHT) {
    private companion object {
        const val HEIGHT = 226
        const val LABEL_WIDTH = 28
        const val HOUR_LABEL_STEP = 6

        const val EMPTY_TINT = 0.05f
        const val MIN_TINT = 0.16f
    }

    private val max = chart.values.maxOf { it.max() }.coerceAtLeast(1)
    private val columns = chart.values.first().size

    private var selectedRow = chart.values.indexOfFirst { max in it }.coerceAtLeast(0)
    private var selectedColumn = chart.values[selectedRow].indexOf(max).coerceAtLeast(0)

    private val rowPaint = paint(12f, colors.secondaryText, Paint.Align.LEFT)
    private val hourPaint = paint(12f, colors.secondaryText, Paint.Align.CENTER)
    private val outline = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = dp(2).toFloat()
        color = colors.text
    }

    init {
        contentDescription = chart.describe(selectedRow, selectedColumn)
    }

    private val plotLeft: Float
        get() = side + dp(LABEL_WIDTH)

    private val cellWidth: Float
        get() = (width - side - plotLeft) / columns

    private val cellHeight: Float
        get() = (height - dp(28) - plotTop) / chart.values.size

    override fun select(x: Float, y: Float) {
        selectedRow = ((y - plotTop) / cellHeight).toInt().coerceIn(chart.values.indices)
        selectedColumn = ((x - plotLeft) / cellWidth).toInt().coerceIn(0, columns - 1)
    }

    override fun onDraw(canvas: Canvas) {
        drawSelection(canvas, chart.describe(selectedRow, selectedColumn))

        val gap = dp(1).toFloat()
        val radius = dp(3).toFloat()

        for ((row, values) in chart.values.withIndex()) {
            val top = plotTop + cellHeight * row

            canvas.drawText(chart.rowLabels[row], side, top + cellHeight / 2 + dp(4), rowPaint)

            for ((column, value) in values.withIndex()) {
                val left = plotLeft + cellWidth * column

                fill.color = colors.tint(tintOf(value))
                canvas.drawRoundRect(
                    left + gap,
                    top + gap,
                    left + cellWidth - gap,
                    top + cellHeight - gap,
                    radius,
                    radius,
                    fill
                )
            }
        }

        for (hour in 0 until columns step HOUR_LABEL_STEP) {
            val center = plotLeft + cellWidth * (hour + 0.5f)
            canvas.drawText(hour.toString(), center, height - dp(10).toFloat(), hourPaint)
        }

        drawSelectedCell(canvas, radius)
    }

    private fun tintOf(value: Int): Float =
        if (value == 0)
            EMPTY_TINT
        else
            MIN_TINT + (1 - MIN_TINT) * value / max

    private fun drawSelectedCell(canvas: Canvas, radius: Float) {
        val left = plotLeft + cellWidth * selectedColumn
        val top = plotTop + cellHeight * selectedRow

        canvas.drawRoundRect(left, top, left + cellWidth, top + cellHeight, radius, radius, outline)
    }
}
