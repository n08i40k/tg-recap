package ru.n08i40k.recap.ui.stats

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import ru.n08i40k.recap.util.dp

@SuppressLint("ViewConstructor")
internal class BarChartView(
    context: Context,
    private val chart: StatsItem.Bars
) : ChartView(context, HEIGHT) {
    private companion object {
        const val HEIGHT = 184
        const val UNSELECTED_TINT = 0.55f
    }

    private val max = chart.values.max().coerceAtLeast(1)
    private var selected = chart.values.indexOf(chart.values.max())

    private val axisPaint = paint(12f, colors.secondaryText, Paint.Align.CENTER)
    private val path = Path()

    init {
        contentDescription = chart.values.indices.joinToString { chart.describe(it) }
    }

    private val slotWidth: Float
        get() = (width - side * 2) / chart.values.size

    override fun select(x: Float, y: Float) {
        selected = ((x - side) / slotWidth).toInt().coerceIn(chart.values.indices)
    }

    override fun onDraw(canvas: Canvas) {
        drawSelection(canvas, chart.describe(selected))

        val baseline = height - dp(28).toFloat()
        val gap = minOf(dp(2).toFloat(), slotWidth / 4)
        val barWidth = minOf(slotWidth - gap, dp(24).toFloat())

        fill.color = colors.track
        canvas.drawRect(side, baseline, width - side, baseline + dp(1), fill)

        chart.values.forEachIndexed { index, value ->
            val center = side + slotWidth * (index + 0.5f)

            chart.axisLabels[index]
                ?.let { canvas.drawText(it, center, baseline + dp(18), axisPaint) }

            if (value == 0)
                return@forEachIndexed

            val barHeight = ((baseline - plotTop) * value / max).coerceAtLeast(dp(2).toFloat())

            fill.color =
                if (index == selected)
                    colors.mark
                else
                    colors.tint(UNSELECTED_TINT)

            drawBar(canvas, center - barWidth / 2, baseline - barHeight, barWidth, barHeight)
        }
    }

    private fun drawBar(canvas: Canvas, left: Float, top: Float, width: Float, height: Float) {
        val radius = minOf(dp(4).toFloat(), width / 2, height)

        path.rewind()
        path.addRoundRect(
            left,
            top,
            left + width,
            top + height,
            floatArrayOf(radius, radius, radius, radius, 0f, 0f, 0f, 0f),
            Path.Direction.CW
        )

        canvas.drawPath(path, fill)
    }
}
